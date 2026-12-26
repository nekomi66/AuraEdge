# AuraEdge · 灵光环

[![Android CI](https://github.com/nekomi66/AuraEdge/actions/workflows/android-ci.yml/badge.svg)](https://github.com/nekomi66/AuraEdge/actions/workflows/android-ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026–35)-3DDC84.svg)](https://developer.android.com/)

**AuraEdge** is a clean-room, open-source Android edge lighting & gesture bar app inspired by **Material Design 3** and **Apple Intelligence** fluid aesthetics — engineered from the ground up for **100% click-through touch passthrough** while active.

> **中文简介**：AuraEdge（灵光环）是一款开源的 Android 语音助手边缘流光与底部灵动小白条应用，采用 **Material Design 3 + Apple 视觉美学**设计，底层重构渲染管线与窗口参数，彻底解决同类悬浮流光在唤起时**遮挡触控、无法点击屏幕**的问题。

---

## Key Highlights · 核心亮点

- **100% Touch-Passthrough Overlay（唤起时屏幕完全可点击）**
  - Eliminates `GLSurfaceView` + `setZOrderOnTop(true)` (which creates a separate child `SurfaceView` that triggers touch interception and Android 12+ untrusted-touch drops).
  - Uses native **AGSL `RuntimeShader`** directly on a hardware-accelerated `View` on Android 13+ (API 33+) and a non-opaque **`TextureView` OpenGL ES 2.0** fallback on Android 8–12 (API 26–32).
  - Combines `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL` with Android 12+ `InputManager.maximumObscuringOpacityForTouch` safe window alpha + automatic shader luminance compensation so every tap, scroll, and gesture passes straight through without dimming the glow.
- **Upgraded Optical Prism Visual Engine（升级光学棱镜流光引擎）**
  - **8 Curated Color Palettes**: Apple Prism, Prism Spectrum, Northern Aurora, Solar Coral, Deep Ocean, Cyber Neon, Liquid Silver, Bioluminescent.
  - **Optical Prism Chromatic Dispersion**: Adjustable RGB micro-refraction fringe hugging the screen bezel.
  - **3 Cinematic Entrance Animations**:
    1. **Rim Connect（沿边相连）**: Radial iridescent veil sweeps from the origin edge and wraps light cleanly around the bezel.
    2. **Full Bloom（整圈渐显）**: Translucent glass veil fills the screen and dissolves smoothly into the glowing frame.
    3. **Dual Orbit（双轨彗星）**: Two high-energy luminous comets race around the rounded corners in opposite directions and merge in a soft starburst.
  - **Auto Display Corner Matching**: Reads physical rounded corners via `WindowInsets.getRoundedCorner()` on Android 12+, with manual override.
  - **Voice Reactivity**: Supports real-time microphone RMS tracking or zero-permission organic synthetic speech waves.
- **Apple-Style Floating Home Bar（灵动小白条）**
  - Compact bottom pill with spring-physics press feedback: swipe up for Home, swipe up & pause for Recents, swipe left/right to switch recent apps, and long-press to ignite bottom-origin edge glow and launch your voice assistant.
  - Full customization (width, height, margin, tint, opacity, border, shadow, landscape auto-hide).
- **Original Studio Chimes & Custom Audio（原创唤醒音效 + 自定义音频）**
  - Ships with 4 clean-room synthesized chimes (*Prism Chime*, *Aurora Bloom*, *Crystal Bell*, *Soft Pulse*) plus custom MP3/WAV/OGG file import and configurable delay.
- **Material Design 3 UI & Bilingual Support**
  - Built with Jetpack Compose + Material 3, supporting OLED Dark, Pure Light, System theme, and Material You Dynamic Color (Android 12+), with an interactive **real-time GPU phone preview stage**.
  - Zero ads, zero analytics, zero internet permission.

---

## Building from Source · 构建指南

```bash
git clone https://github.com/nekomi66/AuraEdge.git
cd AuraEdge
./gradlew assembleRelease
```

The compiled APK will be generated at:
`app/build/outputs/apk/release/app-release.apk`

---

## Privacy · 隐私承诺

AuraEdge declares **no `INTERNET` permission**. Its Accessibility Service only inspects foreground window package names to detect when a voice assistant opens and listens for assistant/power key presses to determine the animation origin. It never reads screen text, passwords, or notifications.

---

## License

Released under the [MIT License](LICENSE).
