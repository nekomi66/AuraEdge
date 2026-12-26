# AuraEdge · 灵光环

[![Android CI](https://github.com/nekomi66/AuraEdge/actions/workflows/android-ci.yml/badge.svg)](https://github.com/nekomi66/AuraEdge/actions/workflows/android-ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026–35)-3DDC84.svg)](https://developer.android.com/)

**AuraEdge（灵光环）** 是一款完全开源的 Android 语音助手屏幕边缘流光与底部灵动小白条应用。项目融合 **Material Design 3** 与 **Apple 流体光学美学**设计，底层重构渲染管线与悬浮窗口机制，彻底解决同类边缘流光在唤起期间**无法点击屏幕、阻挡触控操作**的痛点。

---

## 核心特性

- **100% 全屏触控穿透（唤起时屏幕可自由点击与滑动）**
  - 彻底摒弃会导致触控拦截与 Android 12+ 不可信触控过滤的 `GLSurfaceView` + `setZOrderOnTop(true)` 独立 Surface 方案。
  - **Android 13+（API 33+）** 采用原生硬件加速 `View` + **AGSL `RuntimeShader`** 直接在窗口硬件 Canvas 上以屏幕原生刷新率（60/90/120/144Hz）绘制。
  - **Android 8–12（API 26–32）** 自动回退至透明 **`TextureView` + OpenGL ES 2.0** 渲染层，同样不产生阻塞触控的独立 SurfaceView。
  - 结合 `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL` 与 Android 12+ `InputManager.maximumObscuringOpacityForTouch` 安全透明度阈值，并在着色器中自动进行亮度补偿，确保既不挡点击，又保持通透高亮的发光质感。

- **光学棱镜边缘流光引擎**
  - **8 套精选流光配色**：灵动虹彩（Apple Prism）、全彩光谱、北境极光、日落珊瑚、深海蔚蓝、赛博霓虹、液态钛银、荧光翡翠。
  - **光学棱镜色散（Prism Dispersion）**：支持独立调节 RGB 边缘微折射色散感，叠加 4 层光学光晕堆栈（锐利内丝 + 棱镜色带 + 中层霓虹 + 柔和氛围晕染）。
  - **3 种丝滑入场动效**：
    1. **沿边相连**：虹彩薄膜从起光点径向铺开，触边后光带沿四边环绕相接。
    2. **整圈渐显**：半透明薄膜轻盈覆屏后，整圈流光同步渐显并与薄膜自然融合。
    3. **双轨彗星**：两道高光彗星从起光点向正反两侧沿屏幕圆角疾驰，在对侧交汇绽放星芒。
  - **物理圆角自动适配**：Android 12+ 自动读取系统 `WindowInsets` 四角真实物理圆角弧度，也支持手动精确微调。
  - **声波律动**：支持关闭麦克风使用有机模拟音浪（不抢占语音助手录音通道），也支持开启真实麦克风随说话声实时呼吸起伏。

- **Apple 风格灵动小白条**
  - 底部悬浮手势横条，支持上滑回桌面、上滑悬停打开最近任务、左右滑动切换最近应用，以及长按从底部点亮流光并直达语音助手。
  - 支持小爱同学、小艺、YOYO、小布、Jovi、Bixby、Google Assistant、Gemini、ChatGPT、豆包等 35+ 语音/AI 助手自动识别，并支持添加自定义包名。
  - 支持横屏自动隐藏，宽度、高度、底边距、颜色、不透明度、玻璃描边、阴影与长按时长均可实时调节。

- **原创唤醒音效 & 自定义音频**
  - 内置 4 套原创合成清脆流光音效（棱镜清音、极光和弦、水晶铃音、柔波轻鸣），并支持导入任意本地 MP3/WAV/OGG 音频及延迟微调。

- **Material Design 3 现代界面**
  - 基于 Jetpack Compose 与 Material 3 构建，支持深邃暗夜、纯净浅色、跟随系统及 Android 12+ Material You 壁纸动态取色。
  - 内置 **实时 GPU 锁屏预览舞台**，修改参数即时呈现，轻触即可重播入场动画。

---

## 下载安装

前往本仓库的 [Releases 页面](https://github.com/nekomi66/AuraEdge/releases) 下载最新版本的 `AuraEdge-v*.apk` 安装即可。

首次使用步骤：
1. 打开 **AuraEdge（灵光环）**，点击顶部的无障碍状态卡片，前往系统无障碍设置中开启「AuraEdge · 语音助手灵光环」。
2. 返回应用点击 **「全屏演示」** 即可体验流光效果，并可直接点击屏幕上的任意按钮验证触控穿透。
3. 建议在设置页中开启「电池优化白名单」与「厂商自启动管理」，防止后台被系统清理。

---

## 从源码构建

需要 JDK 17 与 Android SDK（compileSdk 35）：

```bash
git clone https://github.com/nekomi66/AuraEdge.git
cd AuraEdge
./gradlew testDebugUnitTest assembleRelease
```

编译生成的 Release APK 位于：
`app/build/outputs/apk/release/app-release.apk`

---

## 隐私声明

AuraEdge **不申请网络权限（无 `INTERNET` 权限）**，无任何广告、统计或遥测代码。无障碍服务仅用于读取前台窗口包名以识别语音助手唤醒状态，以及监听电源键/助手键按下以判断起光位置，绝不读取屏幕文字、密码或通知内容。

---

## 开源许可

本项目基于 **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)** 协议开源。
