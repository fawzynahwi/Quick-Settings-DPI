# QS DPI (LSPosed module)

Gives the HyperOS control center / quick settings panel its own DPI, independent of the system DPI.
Higher DPI = smaller padding, tiles and text. Example: system 440 -> panel 480 makes the panel ~92% of its size.

## Build
- Open this folder in Android Studio (JDK 17) and run **Build > Build APK(s)**, or `gradle assembleDebug`.
- If `api.xposed.info` can't be reached, download `api-82.jar`, put it in `app/libs/` and replace the
  dependency in `app/build.gradle.kts` with `compileOnly(files("libs/api-82.jar"))`.
- Rename the package (`com.example.qsdpi`) if you like; keep `xposed_init`, `Prefs.MODULE_PACKAGE`
  and the manifest/namespace in sync.

## Install
1. Install the APK, enable it in LSPosed, tick **System UI (com.android.systemui)** in its scope.
2. Open the app, enter the panel DPI, press **Save and restart System UI** (needs root), or restart SystemUI/reboot yourself.
3. Pull down the control center.

## Check it works
LSPosed > Logs (Modules), search for `QsDpi`. You should see:
```
[QsDpi] hooks installed in com.android.systemui
[QsDpi] miui.systemui.plugin: density 440 -> 480
```
No second line? Tick "Verbose logging", restart SystemUI again and look at which package contexts are created.

## App
Big animated DPI dial, 400-600 slider (with a marker for your system DPI), +/- fine steps, an on/off switch,
and two round buttons: **Save** and **Save + restart System UI** (root). "Advanced" has the target package and verbose logging.

## How it works
The control center plugin (`miui.systemui.plugin`) ships Xiaomi's AutoDensity (`miui.systemui.autodensity` + `miuix.autodensity`).
It recomputes the density the UI is drawn with from the real system configuration whenever something changes
(dark mode, display change...) and applies it to the plugin's resources in place, which undid earlier versions of this module.

1. When SystemUI creates the plugin's Context it is wrapped in a density-only configuration override (what AutoDensity reads at startup).
2. `miuix.autodensity.DisplayDensityConfig.updateTargetConfig(int dpi, double scale)` is hooked (found through the plugin's class loader):
   the density it is about to use is replaced by the DPI chosen in the app.
3. `createConfigurationContext()` on plugin contexts keeps the density too.

Look for `[QsDpi] plugin auto-density hook installed` and `[QsDpi] auto-density target 528 -> 510` in the LSPosed log.

## Known limits
- Everything that the plugin builds from its own Context is affected, not strictly the QS tiles.
- Text sizes follow the DPI too (sp is density-scaled).
- Untested on 3.0.305: class/loader details can differ between builds.
