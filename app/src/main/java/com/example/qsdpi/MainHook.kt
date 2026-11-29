package com.example.qsdpi

import android.content.Context
import android.content.res.Configuration
import android.os.SystemClock
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "QsDpi"
private const val BUILD = "build 4"

/** Xiaomi's AutoDensity: decides the density the plugin UI is drawn with. */
private const val PLUGIN_DENSITY_CLASS = "miuix.autodensity.DisplayDensityConfig"
private const val PLUGIN_DENSITY_METHOD = "updateTargetConfig"

private fun log(msg: String) = XposedBridge.log("[$TAG] $msg")
private fun log(msg: String, t: Throwable) = XposedBridge.log("[$TAG] $msg\n${t.stackTraceToString()}")

/** Short "who called this" string for the log (framework / hook frames removed). */
private fun callers(): String =
    Throwable().stackTrace
        .map { "${it.className}.${it.methodName}" }
        .filterNot { n ->
            n.startsWith("com.example.qsdpi") || n.startsWith("de.robv") || n.startsWith("org.lsposed") ||
                n.startsWith("org.matrix") || n.startsWith("LSP") || n.startsWith("java.lang.reflect") ||
                n.startsWith("android.app.ContextImpl") || n.startsWith("android.content.ContextWrapper")
        }
        .take(8)
        .joinToString(" < ")

/**
 * HyperOS keeps the control center (quick settings) in a separate plugin APK that SystemUI
 * loads into its own process. That plugin ships Xiaomi's AutoDensity, which re-computes the
 * density it draws with from the REAL system configuration every time something changes
 * (dark mode, display change, ...) and applies it to the plugin's resources in place.
 * That is what silently undid the override, so this module works on two levels:
 *
 * 1. The plugin's Context is wrapped in a density-only configuration override when it is
 *    created (this is what AutoDensity reads when it starts up).
 * 2. AutoDensity's "target density" step is hooked, so whenever it decides on a density it
 *    ends up with yours.
 */
class MainHook : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != Prefs.SYSTEMUI || installed) return
        installed = true

        try {
            val contextImpl = XposedHelpers.findClass("android.app.ContextImpl", lpparam.classLoader)
            XposedBridge.hookAllMethods(contextImpl, "createApplicationContext", ContextHook)
            XposedBridge.hookAllMethods(contextImpl, "createPackageContextAsUser", ContextHook)
            XposedBridge.hookAllMethods(contextImpl, "createConfigurationContext", ConfigContextHook)
            log("context hooks installed in ${lpparam.processName} - $BUILD")
        } catch (t: Throwable) {
            log("failed to install context hooks", t)
        }

        // Find the plugin's class loader when it is created, then hook AutoDensity inside it.
        for (name in listOf(
            "dalvik.system.PathClassLoader",
            "dalvik.system.DexClassLoader",
            "dalvik.system.DelegateLastClassLoader",
        )) {
            try {
                XposedBridge.hookAllConstructors(XposedHelpers.findClass(name, lpparam.classLoader), LoaderHook)
            } catch (t: Throwable) {
                log("class loader hook for $name unavailable", t)
            }
        }
        log("class loader hooks installed")
    }

    private companion object {
        @Volatile var installed = false
    }
}

internal data class Snapshot(val dpi: Int, val target: String, val debug: Boolean)

/** Reads the module's settings from inside SystemUI (re-checked at most every 2 s). */
internal object Settings {
    private val prefs by lazy { XSharedPreferences(Prefs.MODULE_PACKAGE, Prefs.FILE) }

    @Volatile private var cached = Snapshot(0, Prefs.DEFAULT_TARGET, false)
    @Volatile private var lastCheck = 0L
    @Volatile private var warned = false

    fun get(): Snapshot {
        val now = SystemClock.elapsedRealtime()
        if (now - lastCheck < 2_000L) return cached
        lastCheck = now
        try {
            val p = prefs
            if (!p.file.canRead()) {
                if (!warned) {
                    warned = true
                    log("settings file ${p.file} is not readable yet - keeping last known values")
                }
                return cached
            }
            warned = false
            if (p.hasFileChanged()) p.reload()
            cached = Snapshot(
                dpi = p.getInt(Prefs.KEY_DPI, 0),
                target = (p.getString(Prefs.KEY_TARGET, Prefs.DEFAULT_TARGET) ?: "").trim()
                    .ifEmpty { Prefs.DEFAULT_TARGET },
                debug = p.getBoolean(Prefs.KEY_DEBUG, false),
            )
        } catch (t: Throwable) {
            log("failed to read settings", t)
        }
        return cached
    }
}

/** Hooks AutoDensity inside the plugin's class loader (retries if the class isn't loadable yet). */
internal object PluginHooks {
    private const val MAX_ATTEMPTS = 8

    // loader -> attempts so far, or -1 once hooked
    private val state: MutableMap<ClassLoader, Int> = Collections.synchronizedMap(WeakHashMap<ClassLoader, Int>())

    fun offer(loader: ClassLoader) {
        if (state.containsKey(loader)) return
        state[loader] = 0
        tryInstall(loader)
    }

    fun retryPending() {
        val pending = synchronized(state) { state.filter { it.value in 0 until MAX_ATTEMPTS }.keys.toList() }
        for (loader in pending) tryInstall(loader)
    }

    private fun tryInstall(loader: ClassLoader) {
        val n = state[loader] ?: return
        if (n < 0 || n >= MAX_ATTEMPTS) return
        state[loader] = n + 1
        try {
            val cls = XposedHelpers.findClass(PLUGIN_DENSITY_CLASS, loader)
            val hooks = XposedBridge.hookAllMethods(cls, PLUGIN_DENSITY_METHOD, TargetConfigHook)
            if (hooks.isEmpty()) {
                if (n + 1 >= MAX_ATTEMPTS) log("$PLUGIN_DENSITY_CLASS.$PLUGIN_DENSITY_METHOD not found")
                return
            }
            state[loader] = -1
            log("plugin auto-density hook installed (${hooks.size} method)")
        } catch (t: Throwable) {
            if (n + 1 >= MAX_ATTEMPTS) log("plugin auto-density hook failed", t)
        }
    }
}

/** Watches class loader creation and picks out the plugin's loader. */
private object LoaderHook : XC_MethodHook() {
    override fun afterHookedMethod(param: MethodHookParam) {
        val loader = param.thisObject as? ClassLoader ?: return
        val dexPath = param.args.getOrNull(0) as? String ?: return
        if (!dexPath.contains("SystemUIPlugin", ignoreCase = true)) return
        PluginHooks.offer(loader)
    }
}

/**
 * DisplayDensityConfig.updateTargetConfig(int densityDpi, double scale) sets the density the
 * plugin's UI is drawn with. Swap the int for the DPI chosen in the app.
 */
private object TargetConfigHook : XC_MethodHook() {
    private val logged = AtomicInteger(0)

    override fun beforeHookedMethod(param: MethodHookParam) {
        val s = Settings.get()
        if (s.dpi !in Prefs.MIN_DPI..Prefs.MAX_DPI) return
        val idx = param.args.indexOfFirst { it is Int }
        if (idx < 0) return
        val old = param.args[idx] as Int
        if (old == s.dpi) return
        param.args[idx] = s.dpi
        if (logged.getAndIncrement() < (if (s.debug) 60 else 12)) {
            log("auto-density target $old -> ${s.dpi}")
        }
    }
}

private object ContextHook : XC_MethodHook() {
    private val seen: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val created = AtomicInteger(0)

    override fun afterHookedMethod(param: MethodHookParam) {
        val base = param.result as? Context ?: return
        val pkg = when (val first = param.args.getOrNull(0)) {
            is android.content.pm.ApplicationInfo -> first.packageName
            is String -> first
            else -> return
        }

        val s = Settings.get()
        if (s.debug) {
            if (pkg == s.target) {
                if (created.getAndIncrement() < 60) log("${param.method.name}($pkg) via ${callers()}")
            } else if (seen.add("${param.method.name}:$pkg")) {
                log("${param.method.name}($pkg)")
            }
        }
        if (pkg != s.target) return

        PluginHooks.retryPending()
        if (s.dpi !in Prefs.MIN_DPI..Prefs.MAX_DPI) return
        param.result = withDensity(base, pkg, s.dpi)
    }
}

/**
 * createConfigurationContext() builds its Resources from the given configuration only, so it would
 * silently drop the density override of the context it is called on. Inject the density again.
 */
private object ConfigContextHook : XC_MethodHook() {
    private val logged = AtomicInteger(0)

    override fun beforeHookedMethod(param: MethodHookParam) {
        val ctx = param.thisObject as? Context ?: return
        val s = Settings.get()
        if (s.dpi !in Prefs.MIN_DPI..Prefs.MAX_DPI) return
        if (ctx.packageName != s.target) return
        val cfg = param.args.getOrNull(0) as? Configuration ?: return

        val needsFix = cfg.densityDpi != s.dpi
        if (s.debug && logged.getAndIncrement() < 60) {
            log("createConfigurationContext on ${ctx.packageName}: density ${cfg.densityDpi}" +
                (if (needsFix) " -> ${s.dpi}" else " (ok)") + " via ${callers()}")
        }
        if (needsFix) param.args[0] = Configuration(cfg).apply { densityDpi = s.dpi }
    }
}

private fun withDensity(base: Context, pkg: String, dpi: Int): Context {
    return try {
        val before = base.resources.configuration.densityDpi
        if (before == dpi) return base
        val wrapped = base.createConfigurationContext(Configuration().apply { densityDpi = dpi })
        log("$pkg: density $before -> ${wrapped.resources.configuration.densityDpi}")
        wrapped
    } catch (t: Throwable) {
        log("failed to override density for $pkg", t)
        base
    }
}
