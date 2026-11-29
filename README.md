<div align="center">

<img src="docs/images/banner.png" alt="QS DPI" width="100%">

<br>

![Android 12+](https://img.shields.io/badge/Android-12%2B-3B82F6?style=for-the-badge&logo=android&logoColor=white)
![HyperOS](https://img.shields.io/badge/HyperOS-control%20center-000000?style=for-the-badge&logo=xiaomi&logoColor=white)
![LSPosed](https://img.shields.io/badge/LSPosed-module-3B82F6?style=for-the-badge)
![Root](https://img.shields.io/badge/Root-optional-000000?style=for-the-badge)

**Give the HyperOS control center / quick settings panel its own DPI, independent of the system DPI.**

Higher DPI means smaller padding, tiles and text.
Example: system **440** → panel **480** makes the panel about **92 %** of its size.

</div>

---

## ✨ Features

- 🎚️ **Panel-only DPI**: change the control center without touching the system DPI
- 🧭 **Big animated dial** with a 400–600 slider, a marker for your system DPI and ± fine steps
- 🔘 **One-tap apply**: *Save*, or *Save + restart System UI* (root)
- 🎨 **White + one accent**: pick any accent colour, or follow your phone's Material You accent
- 🌑 **True AMOLED black** dark mode, plus a light theme and *System* mode
- ⚙️ **Dedicated settings page** for theme, accent, target package and verbose logging

## 📱 Screens

<!-- Illustrations of the layout. Replace with real screenshots using the same file names if you like. -->

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/images/main-dark.png" width="240" alt="Main screen, AMOLED dark"></td>
    <td align="center"><img src="docs/images/main-light.png" width="240" alt="Main screen, light"></td>
    <td align="center"><img src="docs/images/settings-dark.png" width="240" alt="Settings page, AMOLED dark"></td>
  </tr>
  <tr>
    <td align="center"><sub><b>Dial &amp; slider</b><br>AMOLED dark</sub></td>
    <td align="center"><sub><b>Dial &amp; slider</b><br>Light</sub></td>
    <td align="center"><sub><b>Settings page</b><br>theme, accent, advanced</sub></td>
  </tr>
</table>
</div>

## 🚀 Install

1. Install the APK and enable it in **LSPosed**, ticking **System UI (`com.android.systemui`)** in its scope.
2. Open the app, set the panel DPI, then press **Save and restart System UI** (needs root), or restart System UI / reboot yourself.
3. Pull down the control center.

### ✅ Check it works

In **LSPosed → Logs (Modules)** search for `QsDpi`. You should see:

```
[QsDpi] hooks installed in com.android.systemui
[QsDpi] miui.systemui.plugin: density 440 -> 480
```

No second line? Turn on **Verbose logging** in the app's settings page, restart System UI again and check which package contexts are created.

## ⚙️ Settings page

Tap the gear in the top right of the main screen.

| Section | What it does |
| --- | --- |
| **Theme** | *System*, *Light* or *Dark*. Dark is pure `#000000` for AMOLED screens. |
| **Accent color** | Preset swatches, the system (Material You) accent, or any hex colour. Type the hex and press Done. |
| **Target package** | The package whose density is overridden. Default: `miui.systemui.plugin`. |
| **Verbose logging** | Writes `QsDpi` lines to the LSPosed log. |

Theme and accent apply instantly. Target package and logging save on their own; restart System UI to apply them.

## 🛠️ Build

- Open this folder in Android Studio (JDK 17) and run **Build → Build APK(s)**, or run `gradle assembleDebug`.
- If `api.xposed.info` can't be reached, download `api-82.jar`, put it in `app/libs/` and replace the dependency in `app/build.gradle.kts` with `compileOnly(files("libs/api-82.jar"))`.
- Rename the package (`com.example.qsdpi`) if you like; keep `xposed_init`, `Prefs.MODULE_PACKAGE` and the manifest/namespace in sync.

## 🔬 How it works

The control center plugin (`miui.systemui.plugin`) ships Xiaomi's AutoDensity (`miui.systemui.autodensity` + `miuix.autodensity`). It recomputes the density the UI is drawn with from the real system configuration whenever something changes (dark mode, display change…) and applies it to the plugin's resources in place, which undid earlier versions of this module.

1. When SystemUI creates the plugin's `Context`, it is wrapped in a density-only configuration override (what AutoDensity reads at startup).
2. `miuix.autodensity.DisplayDensityConfig.updateTargetConfig(int dpi, double scale)` is hooked (found through the plugin's class loader): the density it is about to use is replaced by the DPI chosen in the app.
3. `createConfigurationContext()` on plugin contexts keeps the density too.

Look for `[QsDpi] plugin auto-density hook installed` and `[QsDpi] auto-density target 528 -> 510` in the LSPosed log.

## ⚠️ Known limits

- Everything the plugin builds from its own `Context` is affected, not strictly the QS tiles.
- Text sizes follow the DPI too (sp is density-scaled).
- Untested on 3.0.305: class/loader details can differ between builds.
