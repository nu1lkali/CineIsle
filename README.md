<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp" width="96" alt="影屿 · CineIsle" />
</p>

<h1 align="center">影屿 · CineIsle</h1>

<p align="center">
  <b>面向 Emby 的高性能本地播放器 · 基于 mpvEx 构建</b>
</p>

<p align="center">
  <a href="https://developer.android.com"><img src=".github/badges/platform-android.svg" alt="Platform: Android" /></a>
  <a href="https://developer.android.com"><img src=".github/badges/minsdk-26.svg" alt="minSdk: 26" /></a>
  <a href="https://kotlinlang.org"><img src=".github/badges/kotlin-2.3.20.svg" alt="Kotlin: 2.3.20" /></a>
  <a href="https://developer.android.com/jetpack/compose"><img src=".github/badges/compose-material3.svg" alt="Compose: Material 3" /></a>
  <a href="LICENSE"><img src=".github/badges/license-apache2.svg" alt="License: Apache-2.0" /></a>
</p>

<p align="center">
  <a href="https://github.com/nu1lkali/CineIsle/releases"><img src=".github/badges/release-1.7.0.svg" alt="Release: v1.7.0" /></a>
  <img src=".github/badges/flavor-standard.svg" alt="Flavor: standard" />
  <img src=".github/badges/package-cineisle.svg" alt="Package: app.cineisle.player" />
  <img src=".github/badges/kernel-mpv-gsy-vlc.svg" alt="Kernel: mpv / GSY / VLC" />
</p>

<p align="center">
  <a href="#项目定位">项目定位</a> ·
  <a href="#核心优势">核心优势</a> ·
  <a href="#功能概览">功能概览</a> ·
  <a href="#界面预览">界面预览</a> ·
  <a href="#技术栈">技术栈</a> ·
  <a href="#自行编译">自行编译</a> ·
  <a href="#项目结构">项目结构</a> ·
  <a href="#版本">版本</a> ·
  <a href="#致谢">致谢</a>
</p>

<hr />

## 项目定位

影屿是一款 Android 平台上的本地播放器，在 [mpvEx](https://github.com/marlboro-advance/mpvEx)（基于 mpv-android / libmpv）之上补齐了一整套 Emby 客户端能力。它既能直接播放 Emby 媒体库，也支持 SMB、FTP、WebDAV、AList 等网络存储，播放走直链、不经服务端转码。

项目专注于三件事：稳定且可切换的播放内核、深入 Emby 的客户端体验，以及跨协议的本地媒体访问。

## 核心优势

**1. 三内核播放，彼此隔离**

mpv（默认）、GSYVideoPlayer、libVLC 各有独立播放页，刻意隔离——单套内核出问题时不会波及另外两套。默认内核可在设置中指定，详情页长按可用备用内核临时起播；mpv 与 GSY 之间还能在播放中切换，队列、进度与弹幕信息随交接单带过去，接着放不中断。直链播放不转码，并通过本地 FFmpeg 扩展覆盖冷门编码。

**2. 完整的 Emby 客户端，而不只是播放入口**

多服务器管理、主备自动接管、同机多入口择优；媒体库浏览、筛选、排序与进度回传。多台服务器支持并发聚合检索，跨服重复条目归并为一条展示。

**3. 字幕全链路**

服务端字幕自动挂载、外挂字幕智能匹配与绑定记忆、网络字幕检索下载，并提供字幕时间线——跟随播放高亮、点句精确跳转、台词检索与主副轨切换。字幕编码统一归一为 UTF-8。

**4. 保留本地播放器的底色**

除 Emby 外，原生支持 SMB / FTP / WebDAV，并为 AList 实现独立 API 客户端；配有照片查看器、离线下载与批量整理工具箱。

**5. 双界面风格与隐私保护**

Classic / Cine 两套界面共用同一数据层；应用锁支持 PIN、图案与敲地鼠，密码经 Keystore 加密落盘；交给外部播放器的是仅本机有效的一次性链接，不含服务器密钥。

## 功能概览

### 播放

- 三内核（mpv / GSY / VLC）独立播放页、可切换，直链不转码，多版本与剧集连播，进度回传 Emby
- 字幕：服务端挂载、外挂智能匹配与绑定记忆、网络字幕下载、字幕实验室、字幕时间线、编码归一、中字角标
- 弹幕（自动匹配、按剧记忆偏移）、视界流（竖屏上下滑连播）、远程 ISO、DLNA 投屏
- 解码卡死自动恢复、解码器徽章单击切换、HDR / 杜比视界、Anime4K、画中画与后台播放
- 画面旋转、睡眠定时、耳机断开自动暂停、宽范围倍速、倍速浮窗、章节导航、GIF 录制
- 音画延迟调节、网络测速、片头片尾跳过

### Emby 客户端

- 多服务器管理、主备接管、剪贴板导入；媒体库浏览、筛选、排序、聚合库、随机抽卡与全局搜索
- 详情页与剧照查看、演职员合并、智能媒体合并（实验性）、花絮绑定、标记为不喜欢
- 多服务器聚合检索：并发查询、跨服条目归并、逐台副本与分组视图
- 未刮削扫描与一键刮削、卸载重装后恢复本地字幕库
- 离线下载（断点续传）、设置搜索、桌面「继续观看」小组件

### 网络存储

- SMB / FTP / WebDAV，以及 AList 原生 API；AList 上传、复制、移动与批量整理
- 目录浏览、文件夹宫格封面、照片查看器、随机播放与视界流、平板双栏布局
- 批量重命名、压缩包解压、OTP 码等工具箱

### 界面与其它

- Classic / Cine 两套界面风格，共用数据层，未迁移页面自动回落；控件布局自定义、应用图标切换
- 应用锁（PIN / 图案 / 敲地鼠）、密码 Keystore 加密、任务视图自动遮挡
- 客户端身份与 API 协议可切换、应用内自动更新、中文本地化

## 界面预览

<p align="center">
  <a href="https://img.cdn1.vip/i/6ad5640a2a11d_1792369674.webp"><img src="https://img.cdn1.vip/i/6ad5640a2a11d_1792369674.webp" width="32.5%" alt="首页与媒体库" /></a>
  <a href="https://img.cdn1.vip/i/6ad5640acfc4c_1792369674.webp"><img src="https://img.cdn1.vip/i/6ad5640acfc4c_1792369674.webp" width="32.5%" alt="媒体库详情" /></a>
  <a href="https://img.cdn1.vip/i/6ad56404e622b_1792369668.webp"><img src="https://img.cdn1.vip/i/6ad56404e622b_1792369668.webp" width="32.5%" alt="剧集详情页" /></a>
</p>

<p align="center">
  <a href="https://img.cdn1.vip/i/6ad56404f41e5_1792369668.webp"><img src="https://img.cdn1.vip/i/6ad56404f41e5_1792369668.webp" width="100%" alt="mpv 内核播放页" /></a>
</p>

<p align="center">
  <a href="https://img.cdn1.vip/i/6ad60927a712d_1792411943.webp"><img src="https://img.cdn1.vip/i/6ad60927a712d_1792411943.webp" width="100%" alt="弹幕渲染" /></a>
</p>

<p align="center">
  <img src=".github/badges/shots-caption.svg" alt="首页 · 媒体库 · 详情页 · 播放页" />
</p>

## 技术栈

| 领域 | 选型 |
| :-- | :-- |
| 语言 / UI | Kotlin · Jetpack Compose（Material 3）· 单 Activity + Navigation 3 |
| 架构 | `domain` / `ui` / `database` / `preferences` 分层 · Koin · 协程 + Flow |
| 持久化 | Room 2.8（KSP）· `me.zhanghai.compose.preference` |
| 网络 | OkHttp 5 + kotlinx.serialization · SMBJ / Sardine / Commons Net · NanoHTTPD |
| 播放 | libmpv · GSYVideoPlayer · libVLC · Media3 ExoPlayer + NextLib FFmpeg 扩展 |
| 图像 | Coil 3（按显示尺寸分桶缓存）· haze（实时背景模糊） |
| 构建 | AGP 9.4.0 · Kotlin 2.3.20 · Compose BOM 2026.03.00 · JDK 17 · R8 混淆与资源裁剪 |
| 设备 | minSdk 26 · targetSdk 36 · compileSdk 37 · flavor `standard` / `playstore` / `fdroid` |
| 测试 | JUnit4 + Robolectric + Truth · Room `MigrationTestHelper` |

## 自行编译

需要 JDK 17 与 Android SDK（compileSdk 37）。

```bash
# 只出 arm64-v8a 的 release 包
./gradlew assembleStandardRelease -Pabi=arm64-v8a

# 不带参数 = 按 4 个 ABI 拆包 + universal
./gradlew assembleStandardRelease
```

- 产物在 `app/build/outputs/apk/standard/release/`；debug 用 `./gradlew assembleStandardDebug`
- APK 里的 versionCode = gradle 中的 versionCode × 10 + ABI 码（arm64-v8a 为 2）
- 签名读仓库根的 `keystore.properties`（已被 `.gitignore` 屏蔽）。没有该文件时 release 仍会出包，但未签名、无法安装

## 项目结构

| 路径 | 职责 |
| :-- | :-- |
| `domain/emby` | Emby 客户端：条目 / 媒体库 / 搜索 / 播放列表 / 会话端点，主备接管、双入口择优、聚合检索 |
| `domain/subtitle` · `online` | 字幕编码归一、时间线解析、网络字幕检索与下载 |
| `domain/iso` · `dislike` · `media` · `network` | 远程 ISO、标记不喜欢、媒体信息、网络存储等 |
| `ui/browser/emby` | Emby 页面：首页、媒体库、详情、搜索、聚合检索、演职员合并 |
| `ui/browser/networkstreaming` | 网络存储四套客户端、上传引擎、整理工具箱、照片查看器 |
| `ui/player` | 播放页：三内核抽象、视界流、字幕时间线、弹幕、控件布局 |
| `ui/cine` | Cine 界面：设计令牌、玻璃组件、各页面与路由回落 |
| `ui/preferences` · `ui/lock` | 设置页（含搜索）、应用锁 |
| `database` · `di` · `dlna` · `widget` | Room 持久化、Koin、DLNA 投屏、桌面小组件 |
| `nextlib-patched` | Media3 FFmpeg 本地补丁（GPL-3.0），扩展冷门编码映射 |

## 版本

当前版本 **v1.7.0**（versionCode 4050）。逐版说明见仓库内的 `RELEASE_NOTES_*.md`，历史安装包与完整变更记录见 [Releases](https://github.com/nu1lkali/CineIsle/releases)。

## 致谢

| 项目 | 用途 |
| :-- | :-- |
| [mpvEx](https://github.com/marlboro-advance/mpvEx) | 直接的上游 |
| [mpv-android](https://github.com/mpv-android) | mpv 绑定与 libmpv 集成（主播放内核） |
| [GSYVideoPlayer](https://github.com/CarGuo/GSYVideoPlayer) · [libVLC](https://code.videolan.org/videolan/vlc) | 第二、第三播放内核 |
| [AndroidX Media3 / ExoPlayer](https://github.com/androidx/media) | 视界流的多实例播放 |
| [Emby Java SDK](https://github.com/MediaBrowser/Emby.SDK) | 客户端接口层参考 |
| [UPnPCast](https://github.com/yinnho/UPnPCast) · [AboutLibraries](https://github.com/mikepenz/AboutLibraries) | DLNA 投屏、开源许可清单 |
| [SMBJ](https://github.com/hierynomus/smbj) · [Sardine](https://github.com/lookfirst/sardine) · [Commons Net](https://commons.apache.org/proper/commons-net/) · [NanoHTTPD](https://github.com/NanoHttpd/nanohttpd) | 网络存储与本地服务 |
| [AList](https://github.com/AlistGo/alist) | 网盘聚合服务端；客户端按其公开 API 独立实现 |
| [mpvKt](https://github.com/abdallahmehiz/mpvKt) · [Next player](https://github.com/anilbeesetti/nextplayer) · [Gramophone](https://github.com/FoedusProgramme/Gramophone) | 界面参考 |

> 上游项目的开源许可（见 [LICENSE](LICENSE)）继续适用。

## 支持

影屿是业余时间维护的独立项目。如果它对你有所帮助，欢迎自愿赞赏。

<p align="center">
  <img src=".github/assets/wechat-reward.png" width="320" alt="微信赞赏码" />
</p>
