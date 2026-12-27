# NetMusicLite

手表端音乐播放器客户端界面与本地播放工程。Kotlin + Jetpack Compose 单模块 Android 工程，适配 Wear OS 圆形表盘与方形表盘。

本源码树对应 v1.93（versionCode 139）版本，展示客户端界面、本地播放器与手表交互功能的实现。

## 功能说明

- **表冠与震动适配**：使用 `cnwearoverlay` 1.3.1 处理非小米机型的表冠与震动反馈；小米机型保持原有设定；内置平滑惯性参数作为全机型兜底（设置内可调校）。
- **本地播放器**：基于 ExoPlayer (Media3) 的本地音乐扫描与播放、MediaSession 系统媒体卡片、播放队列、八段均衡器、响度均衡、睡眠定时、本地歌曲管理。
- **歌词功能**：LRC 逐行与逐字歌词、翻译与罗马音显示、桌面悬浮窗歌词与翻译开关、本地 TTML 歌词解析。
- **双主题界面**：经典主题与 Material 3 Expressive 主题；封面主色取色、封面模糊背景、自定义壁纸、玻璃材质与异形屏安全区适配。
- **本地交互**：表冠滚动曲线调节、圆形侧边进度环、方屏进度条、按压缩放与回弹手势、双指捏合手势识别（本地传感器算法，默认关闭）。
- **打赏页面**：包含微信与支付宝收款码展示页。

## 构建说明

仓库自带 Gradle Wrapper（Gradle 8.10.2 / AGP 8.6.1 / Kotlin 2.0.21 / JDK 17），依赖均可从 Maven Central 与 Google Maven 拉取：

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

`release` 构建未配置发布签名，会自动使用本机默认的 debug 签名。请勿相信任何声称基于本仓库编译出的“官方原版安装包”。

## 使用说明

本工程为个人学习与技术研究项目，与任何音乐平台或硬件厂商均无隶属、合作或授权关系。相关名称与商标权利归其各自权利人所有。请勿将本工程用于任何侵犯著作权或商业用途的二次分发。

## 开源协议

本项目以 [GPL-3.0](LICENSE) 协议开源。`com/google/android/material/color/utilities/` 下的色度学工具来自 Material Components for Android，按其原有的 Apache-2.0 许可使用。
