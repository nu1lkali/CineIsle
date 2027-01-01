import com.android.build.api.variant.FilterConfiguration
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose.compiler)
  alias(libs.plugins.kotlinx.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.room)
  alias(libs.plugins.aboutlibraries)
}

aboutLibraries {
  collect {
    configPath.set(rootProject.layout.projectDirectory.dir("gradle/aboutlibraries"))
  }
}

// ── release lint 开关（清单 1.2）──
// 定义在 android {} 之前，好让 lint { checkReleaseBuilds } 和下面的
// tasks.matching { lintVital } 共用同一个值，避免两处各读一遍属性。
// 取普通 Boolean 而非 Provider：checkReleaseBuilds 的签名不接受 Provider。
// 这里用 orNull 而不是 .get()，是为了不强制求值、不打断配置缓存。
val lintVitalOn: Boolean = providers.gradleProperty("lintVital").orNull?.toBoolean() ?: false

android {
  namespace = "app.marlboroadvance.mpvex"
  compileSdk = 37

  // 开发期快速出包开关（只打单个 ABI 包，避免 4×151MB 原生库合并把构建拖超时）：
  //   -Pabi=x86_64      只出 x86_64 单包（模拟器用这个）
  //   -Pabi=arm64-v8a   只出 arm64 单包（真机用这个）
  //   -Parm64Only       等价于 -Pabi=arm64-v8a（保留旧用法，向后兼容）
  // 不带任何参数时，构建行为与原来完全一致（4 个 ABI 拆包 + universal）。
  val singleAbi: String? =
    (project.findProperty("abi") as String?)?.takeIf { it.isNotBlank() }
      ?: if (project.hasProperty("arm64Only")) "arm64-v8a" else null

  defaultConfig {
    // 应用标识（安装包名）：不再沿用上游的 app.marlboroadvance.mpvex，
    // 改为项目自身的 app.cineisle.player。namespace 保持不动 ——
    // 它只决定 R / BuildConfig 的生成包名，改名会牵动全量源码，收益为零。
    applicationId = "app.cineisle.player"
    minSdk = 26
    targetSdk = 36
    // versionCode 决定能否覆盖安装：每发一版都要涨（APK 里的最终值 = versionCode * 10 + ABI 码）
    // versionCode 62（versionName 仍为 1.5.4，功能轮但不涨名）：网络浏览合并照片库能力 ——
    //   ① SMB/WebDAV/FTP 目录按「文件夹 / 图片 / 视频 / 其他」四分法混合展示，
    //      照片不再被 mimeType 过滤掉（此前只能扫到视频）；
    //   ② 统一网格卡 + 右上角类型小角标，视图切换与本地文件夹浏览共用 FolderViewMode；
    //   ③ 收藏目录（Room network_favorites，DB v15 + MIGRATION_14_15）：
    //      浏览页星形收藏、网络主界面「收藏的目录」横排快捷入口（可删除）；
    //   ④ 照片查看器（缩放 4× 橡皮筋 / 下拉关闭 / 幻灯片淡入淡出 + 倒计时 /
    //      保存到照片保存位置 / 前后预加载 / 沉浸模式），点击即看、无详情页；
    //   ⑤ 视频点击即播 mpv 队列（network_file_paths 同序表修连播进度串片）；
    //   ⑥ 随机播放视频 / 随机播放图片（洗牌 + 同一数量设置，空类型给 Toast 提示）；
    //   ⑦ 网络照片走 Coil 3 自定义 Fetcher（流式拉全图 + 采样解码 + 128MB 磁盘缓存），
    //      落盘逻辑抽成 PhotoStorage 与 Emby 照片保存器共用（保存位置不分叉）。
    // versionCode 61（versionName 仍为 1.5.4，修复轮不涨名）：超大媒体库「一直加载中 / 无响应」修复 ——
    //   ① 媒体库页普通分页 StartIndex 改「服务端实际返回条数」游标（consumedCount），
    //      不再用被客户端过滤/去重削过的 items.size（fresh=0 时冻结 ⇒ 同一页无限重拉）；
    //   ② 续页加并发闸门 loadingMore（触底回调每滚动帧都评估，没闸门会并发重拉同一页）；
    //   ③ 某页「全新条目为 0」/ 空页即把 totalCount 对齐已消耗，续页条件自然失效；
    //   ④ items.none{} O(n²) 去重改 HashSet；visibleItems 五遍 O(n) 过滤链 remember 化
    //      （此前每次重组全量重算，大库翻深后主线程全耗在这，界面发涩像卡死）；
    //   ⑤ 随机播放 PhotoRandomQueue 加两层上限（单 parent 2000 条 / 最多 4 个 parent），
    //      防百万张相册把进程内缓存撑爆（OOM）。
    // versionName 涨到 1.5.4：照片浏览器交互补齐 ——
    //   ① 下拉关闭大图（未放大时竖向拖拽，跟手位移 + 缩小变暗，过阈值松手退出）；
    //   ② Telephoto ZoomSpec 显式开橡皮筋回弹、最大倍率 2×→4×；
    //   ③ 记住上次浏览位置（按相册 Id 记页码，网格页重新进入时定位回去）；
    //   ④ 长按弹底部操作面板（保存原图 / 另存 JPEG / 收藏 / 旋转 / 信息），
    //      旧版「长按直接弹保存对话框」收编进面板第一组，长按只剩一个出口；
    //   ⑤ 底部缩略图胶片条（设置开关，默认关）；
    //   ⑥ 幻灯片转场由硬切改「淡出→换页→淡入」（手动滑动仍是跟手滑动）；
    //   ⑦ 「照片保存位置」下线系统 SAF 选择器，改弹 App 自研的 FolderPickerDialog。
    // versionCode 63：网络浏览（SMB/WebDAV/FTP）一轮体验补齐 ——
    //   ① 文件夹封面：目录内第一张图片作封面，懒加载 + 两级缓存
    //      （进程内 LRU → Room 持久表，含负缓存 / 下拉刷新失效 / 30 天 TTL），
    //      设置页可关；
    //   ② 排序多维度（名称 / 时间 / 大小 / 类型 / 随机）+ 升降序箭头，
    //      内容区控制条，切排序纯本地重排不发请求；
    //   ③ 类型筛选 chips（显示文件夹 / 图片 / 媒体 / 显示全部，复选框观感）；
    //   ④ 本地搜索（对已拉到的目录内容按名称过滤，零请求）；
    //   ⑤ 顶栏标题改显当前文件夹名（原显连接名）；
    //   ⑥ 收藏 / 取消收藏弹 toast；网格标题行数可设（一行 / 两行 / 全显）。
    // versionCode 63 同号补充（未发布，合并进 63）：
    //   ⑦ 【严重】CryptoUtils 加解密全程加锁：Keystore 的 Cipher 并发使用会互相
    //      prune（Invalid operation handle → IllegalBlockSizeException），网络浏览
    //      一屏十几个封面并发触发 getConnectionById → withDecryptedPassword，
    //      输的线程密码被兜底成空串 ⇒ 服务器 401 ⇒ 「只有一部分文件夹图片能
    //      加载 / 下载失败」。表现为随机部分失败、与文件名无关；
    //   ⑧ 筛选 chips 四联收成单个「筛选」按钮 + 小窗 Checkbox 多选（对齐 Emby
    //      媒体库筛选范式，多选不关窗，有筛选生效时按钮高亮）；
    //   ⑨ 排序控件返工：方向箭头包进类型 chip；菜单选中项 append ↑/↓ + 主色
    //      高亮、去掉勾、再点已选项只翻方向（对齐 Emby SortMenu 范式）；
    //   ⑩ 网格/列表卡片副标题日期格式「12月29」→「MM/dd」（Locale.US，纯数字）。
    // versionName 涨到 1.5.3：照片浏览器换 Coil 3 渲染（按显示尺寸采样 + 双层缓存），
    // 预加载张数可在设置页配（1~3）；加载中给骨架屏 / 进度条，失败给占位图 + 重试；
    // 点图片任意处进沉浸全屏（顶栏也有入口）；修幻灯片只翻一半、右下角加倒计时；
    // 照片网格工具行改为占高度的「安全区」，上滑不再与卡片叠在一起；
    // 全项目错误态上方加 Oops 动态指示牌动画。
    // 1.5.2：照片网格页两个真机问题（工具行压住第一排卡片 / 相册态返回键被拦）。
    // 1.5.1：混合库改「内容即所见」+ 子文件夹无限加载修复 + 照片卡统一等比。
    // 64：新增 **AList 原生协议**（不是 WebDAV）—— 一个请求拿整个目录（白送每条
    //     sign 与 thumb）、token 换一次用一整场、`/d/...?sign=` 直链可播（播放不用
    //     过本地代理）。契约实证来自 D:\project\AlistClientN。
    //     顺带修掉 WebDAV「前 30 个文件夹正常、后面全挂」的根因：取流原来每次
    //     `OkHttpSardine()` 新建（自带独立连接池 ⇒ 每张封面一条新 TCP 连接、
    //     keep-alive 完全不复用），叠加错误路径未关的响应体，连接与 fd 堆到耗尽。
    //     现在改成复用长活的 Sardine；AList 侧则用进程内共享的 OkHttpClient，
    //     且所有出口都保证 response body 被关闭。
    //     顶栏瘦身：收藏 / 随机播放 / 视图切换 三个图标收进竖三点「更多」菜单，
    //     顶栏常驻图标 5 → 3（更多 / 搜索 / 设置），宽度还给文件夹标题。
    // 65：【严重】AList 任何图片都加载不出来（封面 + 图片文件全挂，但目录能列）。
    //     根因（AList 服务端源码实证）：下载路由 `GET /d/*path` 挂的是
    //     `middlewares.Down(sign.Verify)`，**没有 Auth**；服务端开启「签名所有」/
    //     存储级签名 / 目录密码时 (needSign) 只认 `?sign=`，缺了直接 401 Abort，
    //     请求里的 `Authorization` 头**根本不被读取**。而列目录走 `/api/fs/list`
    //     （middlewares.Auth）只认 Authorization ⇒ 症状就是「目录能列、图片全挂」。
    //     修复：取流三级取值 —— ① 调用方给的签名（fs/list 条目自带）→ ② 进程内
    //     签名缓存（每次列目录顺手记）→ ③ 失败时 fs/get 现换新鲜签名 / raw_url 兜底；
    //     并把 `sign` 从卡片/查看器/保存一路贯穿到客户端。顺带把 `text/html` 响应
    //     判为失败（AList 静态兜底会把没匹配的路径返回 200 + index.html，放过去
    //     只会在解码阶段静默失败）。
    //     长按菜单改回 Emby 媒体库范式：锚定手指位置的 DropdownMenu 气泡菜单
    //     （原来做成了居中大 AlertDialog —— 自由发挥错了，Alist 库与 Emby 媒体库
    //     除接口外结构一致，交互观感该是同一套）；重命名 / 删除确认仍走小对话框。
    // 66：【严重】Emby 媒体库里「点进文件夹只有子目录、里面的视频全不见」。
    //     根因：库类型（CollectionType）被当成「文件夹里装了什么」的约束 ——
    //     点进一个真实文件夹后，子页仍套 `IncludeItemTypes=Movie/Series`
    //     + `MediaTypes=Video` + `IsFolder=false`，于是这一层里没被 Emby 识别成
    //     Movie/Series 的内容（`Type=Video` 的视频、普通目录）被服务端**整层滤空**。
    //     对照 Yamby（com.hush.yamby_2.1.0.11 反汇编实证）：它浏览时永远
    //     `Recursive=true`、不传 `IsFolder`/`MediaTypes`，且点进 Folder 走
    //     `RouteFolder` **原样继承父页过滤档、从不按库类型重新收窄**。
    //     修复：新增 `isFolderDive` —— 从 `Type=Folder` 下钻的页面改用「内容原样」
    //     口径（不限类型 / 不限媒体形态 / 不限容器），并把 Series / Season 也算容器；
    //     该口径下不再排掉 Season（Season 也是文件夹里真实存在的子目录）。
    //     库根（CollectionFolder / UserView）与剧集层级（Series→Season→Episode）口径不变。
    // 66b：网络浏览「网格视图里排序没反应」。根因：NetworkBrowserScreen 的 gridItems
    //     写死了 `(photos + videos).sortedBy { name }`，把用户选的排序键又覆盖回名称序；
    //     列表视图走 files 分节（尊重排序）所以正常，纯目录的那一层整层都是文件夹、
    //     没被重排，看起来也正常 —— 于是症状表现为「只有照片/视频目录里排序失效」。
    //     修复：gridItems 直接沿用 files 的顺序，只滤掉 OTHER（字幕 / nfo 等）。
    // 67：网络浏览加「路径导航」——多层级目录的快速出口（用户需求）：
    //     ① 顶栏「回到首页」图标：进到文件夹里之后一键回首页（MainScreen 的网络模块首页），
    //        不必连按好几次「上一级」；在连接根目录不显示（那一层没几级可退）。
    //     ② 点顶栏标题 → 「跳转到」底部弹窗：列出 根目录 → 当前目录 的**全部层级**，
    //        点任意一层直达（当前层打勾，点了只关窗）。根目录不接管点击、不显示下拉箭头。
    //     范式参考 AlistClientN 的路径导航弹窗（场景同上），并修掉它几处边界问题：
    //      · 列表顺序按 root→当前自然排（它是 reversed().skip(1)，最近的上级却排在最前）；
    //      · 保留「当前层」并打勾（它 skip 掉当前层，看不出自己站哪）；
    //      · 目标层不在栈里时**只 push、绝不先弹栈**（它的 _navigateToPath 会先 Get.until
    //        把栈弹空再判断，路径没匹配上就把整条导航栈销毁了）；
    //      · 统一 trim('/') 归一化路径，避免尾斜杠拼出 `/a/b/` 匹配不上。
    // 68：网络浏览顶栏两处按用户反馈收一收：
    //     ① 顶栏标题**小两档**（24sp → 20sp，`BrowserTopBar.compactTitle`；lineHeight 一起
    //        从 32sp 收到 28sp）。标题常年是长文件夹名、右侧又挂着几个图标，24sp 太挤。
    //        只作用于网络浏览这一页，Emby 库 / 本地文件夹等其他页面维持 24sp 不变。
    //     ② 「回到首页」从**顶栏图标收进「更多」菜单**（顶栏常驻图标回到 更多 / 搜索 / 设置
    //        三个，横向空间全留给标题）。语义不变：`while (size > 1) removeLastOrNull()`。
    // 69：网络模块卡片重设计（用户反馈「卡片太多太大太丑」）+ 置顶能力：
    //     ① 连接卡由「全宽 + 4~5 段堆叠、单卡近 200dp」改为**单行紧凑卡（约 60dp）**：
    //        左侧协议徽标（40dp 圆角块 + SMB/FTP/DAV/AL 字母代号 + 主题色阶着色）、
    //        中间「名称 / 协议•host:port」两行、右侧状态点 + ⋮ 溢出菜单；
    //        起始路径 / 账号 / 匿名等细节全部收进「编辑」表单，不再占列表空间。
    //     ② **点击整张卡 = 主操作**（已连接→浏览，未连接→连接，连接中→无动作）——
    //        这是卡片能压到 60dp 的关键：唯一高频动作变成「点整张卡」，
    //        而不是塞一个撑高卡片的大按钮。次级操作（浏览 / 断开 / 启动时自动连接 /
    //        编辑 / 删除 / 置顶）全部收进 ⋮ 菜单。
    //     ③ **置顶 / 取消置顶**：NetworkConnection 加 `pinned` 列（DB v17 + MIGRATION_16_17，
    //        `ALTER TABLE ... ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0`），
    //        DAO 改为 `ORDER BY pinned DESC, id ASC`；置顶卡换 secondaryContainer 底色 +
    //        状态点左侧图钉。置顶走专用 `updatePinned`（只翻一列），**不复用 updateConnection** ——
    //        后者会重写密码密文并断开活跃连接，置顶不该把用户正在浏览的会话踢掉。
    //     ④ 「收藏的目录」按同一套设计语言重做：通用文件夹图标 → 所属连接的协议徽标
    //        （与连接卡视觉串联）、卡片 148→156dp、删除钮降级为右上角淡 ✕（低频 + 破坏性，
    //        不与「点开目录」抢注意力）、连接已删除时整卡去色 + 副标题说明。
    //     ⑤ 网络页三个段落标题（直链 / 收藏的目录 / 局域网）统一走 SectionHeader 组件，
    //        不再三处各写一份 titleLarge+Bold+primary 的样式。
    //     ⑥ 【Emby】文件夹宫格封面「有的四宫格、有的一整张缩略图」修复。
    //        根因：宫格判定里有一条 `!hasBorrowedPrimaryImage()` 豁免 —— 服务端会给
    //        **视频文件夹**也「借」一张图（PrimaryImageItemId 指向它内部第一条媒体），
    //        被借图的文件夹于是整条跳过拼图、直接显示那**一张**（就是它第一个视频的一帧）。
    //        更关键的是这条豁免本意是给**相册**省子项查询，而相册根本不在 FOLDER_TYPES 里、
    //        走不到该判定 ⇒ 它从未按设计意图生效，只是在误伤视频文件夹。
    //        修复：删掉该豁免，并把两处重复的内联判定抽成 `needsFolderMosaic()` 单一实现
    //        （批量预取与卡片必须逐字一致，否则会出现半套行为）。
    // 70（修复轮，versionName 仍为 1.5.5）：照片浏览器信息呈现两处打磨（用户反馈）：
    //     ① 【顶栏标题】长标题被**硬切**成半截（如「exxx xxx [1728P/」）—— 根因是
    //        `Text` 默认 `overflow = Clip`，两处照片查看器（网络版 / Emby 版）都漏了
    //        显式 `TextOverflow.Ellipsis`（BrowserTopBar 一直是给全的）。补上 Ellipsis
    //        （截断处显示「…」）+ 标题右侧留 8dp，与「3 / 120」计数器不再贴在一起。
    //     ② 【底部信息栏】原名 + 大小 + 序号挤一行、文件名无右间距 ⇒ 文件名尾部数字与
    //        大小连读（`...kobayashi1027` 接 `719 KB` 被读成「1027719」）。改**两行**：
    //        文件名独占一行（补 Ellipsis），第二行「大小 · 日期」+ 序号靠右。二者物理
    //        隔开，误读消失；悬浮控件让位高度 CONTROLS_BOTTOM 64→84dp。
    // 71（修复轮，versionName 仍为 1.5.5）：三处交互补齐（用户反馈）：
    //     ① 【全局卡片按压反馈】所有卡片单击时给一点「按下去」的轻微缩放 ——
    //        新增 `ui/utils/PressFeedback.kt` 里的 `pressDownScale()` 自包含修饰符
    //        （pointerInput 记按下 → Animatable 缩放 → graphicsLayer 只重绘不重组；
    //        超过 touchSlop 即视为滑动、立刻弹回，避免整列卡片随滚动一起缩）。
    //        挂在各类卡片修饰符链**链尾**：缩放不参与布局、也不影响长按菜单要用的
    //        detectTapGestures 本地坐标。覆盖本地/网络/Emby 全部卡片。
    //     ② 【继续观看剩余时间角标】Emby 媒体库「继续播放」分类的卡片左下角给「剩余
    //        xx分xx秒」。进度与文案抽成单一来源 `EmbyItemProgress.kt`（首页与媒体库页
    //        共用，替掉两处重复实现），复用卡片既有的左下角角标（演员条目仍显示「作品数」）。
    //     ③ 【顶栏 Emby 图标长按 → 媒体库显示 / 隐藏】长按顶栏 Emby 图标弹出小菜单：
    //        列出全部媒体库，每行左侧复选框（勾=首页显示 / 不勾=隐藏）+ 「全部勾选」
    //        「全部取消」。菜单**复用长按媒体库卡片那套 DropdownMenu 版式**（同一个
    //        `EmbyItemActionsDialog` 文件、同一骨架），保证两个长按菜单是一套观感。
    //        隐藏是纯显示层过滤（按服务器存 `emby_hidden_libraries_$serverId`），
    //        库仍在服务器上、「调整顺序号」弹窗里照旧可见可排。单击图标语义不变（进维护）。
    // 72（修复轮，versionName 仍为 1.5.5）：v71 五项真机反馈返工：
    //     ① 【角标范围】「剩余 xx分xx秒」只在「继续播放」分类里显示（v71 是全部条目都显示，
    //        用户反馈在「全部 / 合集 / 收藏」里是噪音）。`EmbyLibraryMediaCell` 新增
    //        `showRemaining` 入参，两个调用点都传 `category == EmbyCategory.RESUMABLE`；
    //        演员的「N 部」角标不受影响。
    //     ② 【菜单定位】长按顶栏 Emby 图标的「媒体库显示」菜单原来被**钳在屏幕最右侧**
    //        （M3 DropdownMenu 在 LTR 下把菜单左边缘对齐锚点左边缘、向右展开，此处右边放不下
    //        ⇒ 被钳到 `窗口宽 − 菜单宽`），与手指长按的图标脱开。改：固定菜单宽 240dp +
    //        负的水平 offset（48 − 240dp），把菜单**右边缘**对到图标右边缘、向左展开。
    //     ③ 【按压幅度】`pressDownScale()` 默认 0.96 → **0.94**（用户反馈「有点轻」）。
    //     ④ 【详情页标签】`EmbyItem` 新增 `TagItems`（+ `EmbyNameIdPair` 类型）：部分服务端
    //        （用户环境）只写 `TagItems` 而 `Tags` 为空/不返回 ⇒ 原来只读 `Tags` 一条都显示不出来。
    //        详情页改「优先 TagItems、为空退回 Tags」。`TagItems` **不**加进请求 Fields
    //        （不在官方 ItemFields 白名单里，怕 400；单条目查询默认就带）。
    //     ⑤ 【详情页外部链接 + 宣传语/导演】新增两行：
    //        「外部链接」= ProviderIds 每项按 `服务器地址 + ?redirect=<值>` 拼 URL，
    //        点 chip 交系统浏览器（如 MetaTube）；「宣传语」= Taglines 原文一行，
    //        其下紧跟一行「导演：<名字>」（People 里 Type=Director）。getItem 的 Fields
    //        补上 `Taglines` / `ProviderIds`（两个都是合法值）。
    // 73（修复轮，versionName 仍为 1.5.5）：v72 两处返工（真机反馈）：
    //     ① 【媒体库显示菜单回到「吸在屏幕右侧」】v72 把用户第 2 条反馈（「长按的媒体库
    //        显示的弹窗吸在最右侧」）**误读成了 bug**，给菜单加了个负的水平 offset 想把
    //        它挪到「右边缘贴图标右边缘」⇒ 菜单飘到顶栏中段，用户打回
    //        （「我不是让你把小菜单吸在屏幕右侧吗」）。现在删掉那个 offset，回到 M3 的
    //        自然行为：锚点（顶栏 Emby 图标）右边只剩约 96dp、放不下固定的 240dp 菜单
    //        ⇒ 必然被钳到窗口最右侧 = 用户要的「吸在屏幕右侧」。KDoc 里写死了
    //        「别再当成 bug 修」和它的两个前提（右边空间 < 菜单宽、宽度必须固定）。
    //     ② 【详情页外部链接跳错页（跳到 Emby 首页）】v72 只按
    //        `"$baseUrl?redirect=$value"` 现拼（少了根路径的 `/`，参数还是裸 Id），
    //        真机跳到了 Emby 首页，而 Yamby 跳的是
    //        `http://192.168.2.124:8080/?redirect=JavBus:ACZD-218`。改：
    //        a. **首选服务端 `ExternalUrls`**（`EmbyItem` 新增该字段 + 新类型
    //           `EmbyExternalUrl(Name/Url)`）：`Url` 是插件拼好的完整地址，直接用就与
    //           Emby Web / Yamby 一致。getItem 的 Fields 加上 `ExternalUrls`，
    //           **并在失败时退回不带它的清单重试**（它不在官方 Fields 描述清单里，
    //           万一某版服务端 400，不能把整个详情页带下水）；
    //        b. 退回分支改拼 `<服务器根>/?redirect=<Provider>:<Id>`（补 `/` + 补
    //           `Provider:` 前缀；值本身已带前缀的不重复补），抽成 `externalLinkUrl()`。
    // 74（修复轮，versionName 仍为 1.5.5）：详情页「滚动就重复刷新推荐」的根因修复：",
    //     ① 现象：详情页从上滑到底再滑回来，两块推荐（「推荐」按演员/导演、「同类型」）",
    //        都会重新发网络请求刷新。用户预期只有「重新进详情页」或「下拉刷新」才刷。",
    //     ② 根因：两个推荐区是 `DetailBody` 里 LazyColumn 的 `item {}`。LazyColumn 对",
    //        **滚出视口的 item 会销毁其组合**、滚回来时**重新组合** —— 请求原先挂在推荐区",
    //        内部的 `LaunchedEffect` 上，键（item.Id / server）虽然没变，但**组合重建本身**",
    //        就会让 LaunchedEffect 重跑 ⇒ 每次滚回来都重新请求一轮。",
    //     ③ 改法（数据提升 / state hoist）：把两块推荐的**状态 + 加载逻辑**从推荐区内部",
    //        提到 `EmbyDetailScreen` 这一层（随页面存活、不随列表滚动被回收），",
    //        `RecommendationSection` / `GenreRecommendationSection` 退化成**纯渲染**",
    //        （数据由参数传入，自己不再发请求）。加载只由两个键决定：",
    //        a. `item.Id` 变化 ⇒ 重新进 / 切到另一部片的详情页；",
    //        b. `recommendReloadKey` +1 ⇒ 下拉刷新（`PullRefreshBox` 的 onRefresh 里",
    //           `load()` 之后跟上 `recommendReloadKey++`，于是下拉也会刷新推荐）。",
    //        滚动不在键里 ⇒ 怎么滚都不会再触发。两块推荐并发取（`coroutineScope`），",
    //        并把「随机取样 / 随机挑类型」保留在每次重跑时执行，语义仍是「每次进页面或",
    //        下拉刷新都换一批」。原先内联在 `GenreRecommendationSection` 里的同类型查询",
    //        抽成 `loadGenreRecommendations()`；`DetailBody` 不再需要 `viewModel` 参数。",
    // 75（修复轮，versionName 仍为 1.5.5）：详情页「点进下一层再返回、推荐被换掉」的补齐：",
    //     ① 现象：在详情页点推荐卡（或演职员头像 / 类型 chip）进下一层，返回时两块推荐会",
    //        重新取一批。根因：navigation3 的 NavDisplay 只组合当前 entry，被压住的 entry",
    //        其**组合会被销毁**，返回时重新组合 ⇒ 详情页里那些 `remember` 状态（v74 刚把",
    //        推荐数据提到这一层）也一起从零开始，于是重新请求 + 重新随机。",
    //     ② 但**不能无脑缓存**：既定语义是「重新进详情页要换一批」（推荐取样与同类型",
    //        的类型选择都是刻意随机的）。所以必须区分「返回」与「重新进入」—— 两者在",
    //        组合层面长得一模一样，于是**由压栈方留标记**：新增 `EmbyRecommendCache`",
    //        （进程内、LRU 封顶 24 条、`hasChild` 标记带 10 分钟有效期兜边角）。",
    //        a. 详情页压栈子页面之前 → `markChildPushed()`（新增本地 `pushChild()` 统一",
    //           三个压栈点：演职员 / 类型 chip / 推荐卡，别再直接 `backStack.add`）；",
    //        b. 返回后重新组合 → effect 先 `takeForRestore()`，命中就复用并**消费掉标记**；",
    //        c. 从列表 / 首页重新进 → 无标记 ⇒ 正常加载，「换一批」照旧；",
    //        d. 下拉刷新 ⇒ `recommendReloadKey++` 走正常加载并**回写缓存**（含「空结果」，",
    //           否则查不到推荐的条目返回时还会再请求一轮）。",
    //     ③ 【网络模块三条真机反馈】",
    //        A. 局域网连接卡「错误被一行省略截断」：错误不再挤在主行里当第三行文字",
    //           （紧凑行是 1 行省略版式，而失败原文动辄几十上百字符，等于把排错线索丢掉）",
    //           ⇒ 卡片改成 Column = 主行 + 可选「错误块」：满宽、`errorContainer` 底、",
    //           ⚠ 图标、最多 2 行，整块可点开 `ConnectionErrorDialog` 看完整原文并可复制；",
    //           正常（无错）卡片高度不变。",
    //        B. 「添加连接」FAB「只有滚到顶部才显示」：根因是 `LazyListState()` 每重组新建",
    //           （「上次滚到哪」恒为初始值 ⇒ 显隐判据失效），且显隐逻辑把赋值写在",
    //           `derivedStateOf` 里（反模式）⇒ 改用 `rememberLazyListState()` 并把显隐整段",
    //           删掉、FAB 常驻；列表底部补 `FAB_RESERVED_HEIGHT`(88dp) 免被 FAB 压住。",
    //        C. 连接表单「长 + 输账号密码时抖动」：`AlertDialog` 内容垂直居中，键盘弹出压缩",
    //           窗口 ⇒ 居中位置逐帧变化 + 内部 `verticalScroll` 可变高度 = 整张表单抖；",
    //           且 `widthIn(min = 400.dp)` 会把小屏撑出屏幕。⇒ 新增/编辑连接表单改为",
    //           **底部抽屉**（`ModalBottomSheet` + `skipPartiallyExpanded = true`），",
    //           与 `PlayLinkSheet` 同一套范式；两表单字段权重也统一回 0.50/0.50。",
    // 76（修复轮，versionName 仍为 1.5.5）：三处收口：
    //     ① 「合成随机封面图」支持配置**重新合成策略**：新增 `FolderCoverRefreshPolicy`
    //        （每次进入都重新合成 / 满 X 小时 / 满 X 天）+ 两个 X + 落盘的
    //        `emby_folder_cover_last_synth_at`。判定抽成纯函数 `shouldResynthesizeCover()`
    //        —— `Always`、从没合成过、**时钟回拨**三种情况一律判「要换」（不挡时钟回拨的话
    //        差值恒为负、阈值永远达不到，封面会永久冻结在旧图上）。触发点两个：
    //        a. 进库时判一次（超期 ⇒ `bumpGeneration()` + 记时间戳；只换代不清缓存，
    //           旧图继续显示、新图回来同键覆盖）；
    //        b. 下拉刷新**无条件**换代（手动意图优先），并**同时记时间戳** —— 只换代不记
    //           时间的话，退出再进来会被「满 X 小时」判成超期，刚刷完又白换一批。
    //        ⚠️ 时间戳必须落盘且用**墙钟**：`elapsedRealtime` 开机清零，跨重启会把
    //        差值判成负数 / 极小值，两种都错。关掉随机合成时策略整体跳过（固定取样结果确定）。
    //     ② 网络模块「局域网」→「网络位置」：用户完全可能在**公网服务器**上跑 SMB /
    //        WebDAV / AList，写死「局域网」既不准确也劝退（`i18n_local_network` →
    //        `i18n_network_locations`，zh/en 两处同步）。
    //     ③ 网络文件夹封面「加载失败后点重载没反应」的两个根因：
    //        a. `ensureFolderCover` 用 `listFiles(...).getOrNull()` 把**失败吞成 null**，
    //           再 `putFolderCover(..., null)` 落盘 ⇒ 「这次没列成」被记成「这个文件夹
    //           没有图片」，整个 30 天 TTL 内都不再加载（而用户点进去明明有图）。
    //           改为区分 Result：失败**不写**负缓存、不写本页 null，自动重试一次
    //           （单次 2 试 × 本页 2 轮，计数封顶 —— 目录真被删时来回滑不会一直发请求）。
    //        b. 缩略图重试只调了 `painter.restart()`（重走同一个请求），而失败常常已在
    //           磁盘缓存里留下半截数据 / 签名已过期 ⇒ 每次都撞同一堵墙。
    //           新增 `NetworkPhotoImageLoader.evict()`：重试先清掉这一张的缓存再请求。
    //           c. 附带：失败后自动重试一次（600ms），且整个错误区域都可点重试
    //           （原来只有右下角 32dp 的小图标，很容易点偏）。
    // 77（崩溃 + 回退修复，versionName 仍为 1.5.5）：两件事：
    //     〔A〕修「网络模块挂载 AList 服务器，进图片文件夹直接崩溃」。
    //     堆栈是 `java.lang.IllegalStateException: directory == null`，
    //     抛自 `coil3.disk.DiskCache$Builder.build()`。
    //     根因：两处自建 ImageLoader 都写成
    //       `DiskCache.Builder().maxSizeBytes(DISK_LIMIT_BYTES).build()`
    //     —— **漏了 `.directory(...)`**。已 javap 核验 coil-core 3.6.3：`Builder.<init>()`
    //     只给 fileSystem / maxSizePercent / minimumMaxSizeBytes / maxSizeBytes 赋默认值，
    //     **directory 从头到尾没被赋值**；而 `build()` 第一行就是
    //     `checkNotNull(directory) { "directory == null" }` ⇒ 只要不给目录，必抛。
    //     （Coil 自己 `singletonDiskCache` 里是显式传
    //      `SYSTEM_TEMPORARY_DIRECTORY.resolve("coil3_disk_cache")` 的，我们抄漏了这一句。）
    //     ⭐ 为什么 v76 之前「只是加载不出来」、v76 之后「直接崩」：
    //        ImageLoader 是 `lazy` 单例，异常发生在**图片请求协程**里 —— v75 及以前这条路上
    //        没有人主动去碰 ImageLoader，异常被 Coil 自己兜成 `ErrorResult`，
    //        表现为「封面加载失败」（就是 ③ 里那个「点了没反应」的真凶之一）；
    //        v76 新增的 `evict()` 在**普通协程**里调 `get()`，不在 Coil 的 try/catch 之内，
    //        同一个异常就冒到崩溃上来了。
    //     修法（两处一起）：补 `.directory(FileSystem.SYSTEM_TEMPORARY_DIRECTORY.resolve(...))`，
    //     网络照片用 `network_photo_cache`、Emby 照片用 `emby_photo_cache`（后者是**潜伏**
    //     的同一个雷，Emby 照片缩略图重载一旦走到 evict 也会崩，先一起拆掉）。
    //     外加一道保险：`evict()` 整段包 `runCatching` —— 清缓存是纯 UI 触发的旁路，
    //     失败最多「这次没清干净」，不该让界面崩。
    //     ⚠️ 教训：第三方 Builder 的「默认值」不能靠猜。`maxSizeBytes` 没给时 Coil 会自动
    //        算百分比，**不代表** `directory` 也有兜底 —— 用前 javap 看 `<init>` 才知道。
    //     〔B〕修「进一个已经合成好四宫图的文件夹，滑一下 → 返回上一级 → 再进来，
    //         有些文件夹又重新生成了，但不是全部、还挺随机」—— 两个独立成因：
    //        B1（主因，v76 引入的回退）：`FolderCoverRefreshPolicy` 的默认值写成了
    //           `Always`，而 v76 之前**只有下拉刷新**会换代；`Always` 让「每一次进入
    //           任意一层」都整屏重新取样 ⇒ 四宫格当场洗牌换脸。
    //           ⇒ 新增 `Manual`（「仅下拉刷新时重新合成」）并**改为默认**，回到 v76 之前
    //             的行为；`Always` 仍保留成可选项（想要每次都新鲜的用户自己选）。
    //           （看着像「只有一部分在变」，是因为子项 ≤4 个的文件夹怎么抽都是同一批图，
    //             子项多的那些每次都不一样 —— 于是显得随机。这条判断当时写错了，
    //             KDoc 里曾声称 `Always` 「与旧版本行为一致」，实为不一致，已更正。）
    //        B2（一直存在）：批量取封面那个 effect 的 key 里带着 `mosaicFolderIds`
    //           （这一屏所有需要宫格的文件夹 Id 拼成的串），而无限加载会不断往里加新的
    //           ⇒ 签名一变，effect 就被**取消重跑**，连已经拼好的那批一起重新取样。
    //           ⇒ 改成**只取这一代里还没定下来的**（新增 `EmbyFolderCoverCache.isResolved`）：
    //             翻页 / 返回 / 重组都不再动已经合成好的封面；换代（下拉刷新 / Always）
    //             时代数变化 ⇒ pending 仍是全部，换脸行为不变。
    //        B3（顺手）：批量 effect 的 `finally` 原来无条件写 `batchCoveredSignature`。
    //           签名变化会先取消老协程再起新的，老协程的 finally 可能排在新协程**之后**，
    //           写进去的是**旧签名** ⇒ `folderCoverBatchReady` 恒 false，所有卡片永远卡在
    //           「等批量」，整屏封面不加载。⇒ 加 `isActive` 守卫，被取消的协程不写。
    //        B4（顺手）：宫格封面缓存上限 200 → 800（一条只是 4 个地址串，开销可忽略）。
    //           定小了会被 LRU 淘汰，淘汰掉的文件夹下次进来要重新取样，同样表现为
    //           「有些封面又重新生成了一遍」。
    // 78（手势交互修复，versionName 仍为 1.5.5）：网络浏览「封面没加载出来 → 文件夹点不进去 →
    //     就算进去了也滑不动」—— 用户报的是三个现象，实为**两个根因串成一条链**：
    //     ① **封面加载失败 ⇒ 整个文件夹点不进去**（v76 我自己引入的）：
    //        `NetworkPhotoThumbnail` 的错误态整块 `fillMaxSize().clickable(onClick = 重试)`。
    //        网格卡里封面是 1:1 大图、几乎占满卡面 ⇒ 这一块变成巨大的「重试」热区，
    //        把外层卡片的 onClick（进入文件夹）和 onLongClick（长按菜单）**全部吃掉**。
    //        ⚠️ 我当时还在注释里写「顺手挡掉外层卡片的点击，用户想重试不是想进去」——
    //        这个判断是错的：**封面加载失败和「能不能进这个文件夹」毫无关系**，
    //        用户点卡片绝大多数时候就是想进去，重试只是偶尔的次要意图。
    //        ⇒ 整块的 `clickable` 去掉（Compose 里没有 clickable 的 Box 不拦截手势，
    //          点击会正常冒泡到外层卡片），重试只保留右下角一个 48dp 的按钮
    //          （Material 无障碍最小触控尺寸，比 Emby 侧同款的 32dp 更好点）。
    //        （Emby 侧 `EmbyPhotoThumbnail` 本来就是「只给一个角上的圆钮、不占整块」，
    //          网络侧当初照抄时跑偏了 —— 这次对齐回正确写法。）
    //     ② **列表视图每次加载都滚回顶部、根本滑不动**（一直存在，列表视图特有）：
    //        `NetworkBrowserList` 里写的是 `val networkListState = LazyListState()`
    //        —— **不是** `rememberLazyListState()`。裸构造每次重组都 new 一个 state，
    //        滚动位置随之归零。放大它的正是封面懒加载：文件夹越多，`folderCovers`
    //        更新越频繁 ⇒ 重组越频繁 ⇒ 越滚不下去（滚回顶部又重新组合顶部卡片 →
    //        又触发封面加载 → 又重组 ……）。这正是用户说的「里面有很多图库文件夹」。
    //     ③ **「手势冲突」是 ② 的副作用，不是独立问题**：`PullRefreshBox` 的启用判据是
    //        `listState.firstVisibleItemIndex == 0 && scrollOffset == 0`，而一个刚 new
    //        出来的 state **永远满足**它 ⇒ 下拉刷新在任何滚动位置都 enabled ⇒
    //        在列表中段往下拉被判定成「下拉刷新」而不是滚动，两个手势直接打架。
    //        网格视图用的是 `rememberLazyGridState()`，所以只有列表视图有这毛病 ——
    //        与用户「我用列表视图进去的」完全吻合。
    //     ④ 顺手修同类隐患：`PlaylistScreen` 里同样的裸 `LazyListState()` / `LazyGridState()`
    //        （那行注释还写着「用 CompositionLocal 里共享的那个」，代码却自己在 new）。
    //        ⚠️ 全局只剩这两处裸构造，其余要么是 `remember { ... }` 要么是 `rememberXxxState()`。
    // 79（取流链路修复，versionName 仍为 1.5.5）：用户报「偶尔有几个没刷出封面图，
    //     然后**重载也刷不出来**，但正屏下拉刷新能刷出来」，并提醒「我是 alist 协议的，
    //     刷新应该要走 alist 的 api」。根因不在 UI、不在缓存，在 `AlistClient.getFileStream`
    //     的取值顺序上，是一整条链：
    //     ① **过期的签名会在第 ① 级无限复活**。`/d/?sign=` 的签名有时效，过期即 401；
    //        而调用方（Coil Fetcher）手里攥的是**列目录那一刻**的旧签名，它在第 ① 级
    //        优先级最高。`fs/get` 换来的新签名被 `rememberSign` 写进了 `signCache`，
    //        却永远排不上号 —— 于是每次取流都先撞一次旧签名，再走 `fs/get`。
    //     ② **`fs/get` 对同一个文件返回同一个结果**。如果它给的 `raw_url` 本身取不到
    //        （过期 / 指向服务端内网地址），那「重载」只不过把同一串字节再请求一遍：
    //        状态 Error → Error，界面就是「点了没反应」。
    //     ③ **以前只试 `raw_url`，漏了新签名那条**。`fs/get` 同时给 `raw_url` 和 `sign`，
    //        旧代码写成 `raw_url ?: directUrl(sign)` —— `raw_url` 非空就**永远不会**
    //        去试 `/d/?sign=<新签名>`，raw_url 一坏整条链就断死，重载也救不回来。
    //     三条合起来正好解释全部现象：「偶尔有几个」= 那几个的签名过期了；
    //     「重载刷不出来」= ①②；「下拉刷新能刷出来」= 重新 `fs/list` 拿到全新签名，
    //     第 ① 级直接成功。**差别不在缓存，在签名新不新。**
    //     修法（两半，缺一不可，均落在取流层、对所有调用方生效）：
    //       A. 新增 `failedSigns`（path → 已证伪的签名）：失败过的签名记下来，
    //          下一次**直接跳过**，不再复活；`rememberSign` 收到新签名 /
    //          `fs/list` 刷新 / `disconnect` 时作废该记录 —— 链条因此是**自愈**的：
    //          失败 → 跳过旧签名 → fs/get 换新签名 → 成功 → 记录作废 → 回到零额外请求的快路。
    //       B. 第 ② 级把 `raw_url` 和 `/d/?sign=<新签名>` **都试一遍**（buildList + distinct），
    //          不再让 `raw_url` 一票否决。
    //     ⚠️ 顺手记录一条 Coil 3.6.3 的核验结论（javap，别再踩）：
    //        `ImageRequest` 是 final class 且**重写了 equals**（25 个构造参数逐个比），
    //        字段相同的新实例与旧实例**相等**；`AsyncImagePainter$Input.equals` 又走
    //        `modelEqualityDelegate.equals(request, other)` ⇒ 想靠「换一个全新的
    //        ImageRequest」来强制重发是**无效功**（v79 试过，`set_input` 判等通过、不 restart）。
    //        强制重发只能用 `painter.restart()`（已核验：`restart()` → `launchJob()` →
    //        `imageLoader.execute(input.request)`，唯一守卫是 `isRemembered`）。
    //        同理，「下拉刷新之所以有效」正是因为 `fs/list` 给了**新 sign** ——
    //        `NetworkPhotoRequest` 是 data class，sign 一变 request 才真的不等。
    //        这两个事实都写进了 `NetworkPhotoThumbnail` 的注释，防止后来又去改 UI。
    // 80（自然排序，versionName 仍为 1.5.5）：用户报「网络模块里挂载的网络位置排序不生效，
    //     比如按名称排序是 e1018 e1019 e102 e1020 e1021，希望自然排序」。
    //     **根因**：`NetworkBrowserViewModel.networkFileComparator` 的名称键写的是
    //     `compareBy { it.name.lowercase() }` —— 纯字典序把数字段**按字符**比
    //     （'1' 后的 '0' < '2'）⇒ `e1018 < e1019 < e102 < e1020 < e1021`。
    //     这类 `e0xx` / `Ep 2 vs Ep 10` 命名在媒体库极常见，而**本地文件夹、本地视频、
    //     文件选择器三处早就用 `SortUtils.NaturalOrderComparator`**（`utils/sort/SortUtils.kt`，
    //     连续数字段按数值比），网络模块当初漏接了这一层。
    //     改动（全部对齐既有 DEFAULT 实例，不新造轮子）：
    //       ① `networkFileComparator` 的名称键 + 同键名称兜底都改自然序
    //          （兜底不跟着改的话，同日期/同大小的项之间仍会退回字典序，自相矛盾）；
    //       ② `_rawFiles` 的基准序同样改自然序（最终顺序由比较器决定，但基准序是兜底链）；
    //       ③ 文件夹封面的「第一张图片」从 `minByOrNull { it.name.lowercase() }` 改成
    //          `minWithOrNull(NaturalOrderComparator)` —— 否则 `img9/img10` 这种命名下
    //          封面会取到第 10 张，而网格里排第一的是第 9 张，封面与列表对不上。
    //     ⚠️ 网格视图无需改：v66b 起 `gridItems` 已直接沿用 `files` 的顺序（不再自己排一遍），
    //        改比较器即同时生效于列表与网格。
    // 81（顶栏路径名修复，versionName 仍为 1.5.5）：用户报「挂载了个 alist 服务器叫 ABC，
    //     访问 ABC 顶栏显示 ABC 没错；进 ABC 里的 volume1 挂载路径，顶栏**还是显示 ABC**
    //     （应显示 volume1）；再从 volume1 进『存储』就正常了」。
    //     **根因**（Kotlin 标准库语义坑，不在网络模块逻辑里）：`substringAfterLast` 的签名是
    //     `substringAfterLast(delimiter, missingDelimiterValue = this)` —— 第二个参数是
    //     **「整个串里找不到分隔符时的返回值」**，默认 `this`。旧代码显式传了 `""`：
    //       currentPath.trimEnd('/').substringAfterLast('/', "").ifBlank { connectionName }
    //     单段路径（`volume1`，整串没有 '/'）于是拿到 `""`，被 `.ifBlank` 退化成连接名；
    //     而多段路径（`volume1/存储`）能取到最后一段所以正常；根目录 trim 完本就是空串、
    //     本来就该退化 ⇒ **这个 bug 只在「第一层子路径」露出来**，极易漏。
    //     改动：新增 `NetworkPathDisplayName.kt` 的 `networkPathDisplayName(path, fallback)`
    //     （`trim('/')` + `substringAfterLast('/')` 不传第二参），顶栏标题
    //     （`NetworkBrowserScreen.dirTitle`）与收藏目录名（`NetworkBrowserViewModel
    //     .toggleFavoriteCurrent`）两处共用这一份口径。
    // 82（侧边滚动条进 Emby + 全局开关，versionName 仍为 1.5.5）：两件事（用户反馈）：
    //     ①「网络模块那个能拖动调位置的侧边导航条很好，Emby 媒体库也搞上去」——
    //        把 nanihadesuka 滚动条移植进 `EmbyLibraryScreen`：三个视图模式（演员网格 /
    //        紧凑列表 / 网格+年份 stickyHeader 时间轴）共用同一个 gridState，各自套壳。
    //     ②「加个开关，放外观里，app 内所有用这滚动条的地方都听它的」——
    //        新增 `ui/utils/SideScrollbar.kt` 统一外壳（LazyGridSideScrollbar /
    //        LazyListSideScrollbar），读 `BrowserPreferences.sideScrollbarEnabled`；
    //        开关落在「设置 → 外观 → 文件浏览 → 侧边滚动条」；同时把「外观定制」入口
    //        从设置主页挪进外观页（用户明确要求）。
    //     ⚠️ 关掉开关时外壳是**不套壳**直接渲染内容，不是把 thumb 透明度归零 ——
    //        透明 thumb 仍占触摸拖动区，会留下摸得到却看不见的死区。
    //     ⚠️ 外壳里两个出现判据（isAtTop / hasEnoughItems）必须走 `derivedStateOf`：
    //        裸读 firstVisibleItemIndex 会让每帧滚动都重组（原网络模块就是这么写的）。
    //     ⚠️ javap 核验：`LazyVerticalGridScrollbar` 的 content 是普通
    //        `@Composable () -> Unit`（无 BoxScope / LazyGridScope 接收者）。
    // 83（「媒体库显示」菜单吸右侧 + 服务器维护页美化，versionName 仍为 1.5.5）：
    //     ① 用户报「长按首页 Emby 图标的『媒体库显示』菜单，我之前让你把它吸在屏幕
    //        右侧，现在还是弹在手指触摸的位置」。
    //        **根因**（material3 1.5.0-alpha15 定位算法，javap 实证，类在
    //        `androidx.compose.material3.internal.DropdownMenuPositionProvider`，
    //        编译自 MenuPosition.kt）：横向有三个候选**按序试、第一个「放得下」的胜出**
    //        （放得下 = `x ≥ 8dp && x + 菜单宽 ≤ 窗口宽 − 8dp`），顺序是
    //        `[startToAnchorStart, endToAnchorEnd, 中心判定(left/rightToWindow)]`，
    //        全放不下才用最后一个。v73 起删掉 offset「靠 M3 钳到窗口最右」的前提
    //        「240dp 在锚点右侧放不下」**是错的**：`MenuHorizontalMargin` 实证只有
    //        **8dp**（不是想当然的 48dp；48dp 是垂直边距），锚点右侧约 96dp 里放
    //        240dp 菜单完全放得下 ⇒ `endToAnchorEnd`（右边缘贴锚点右边缘）**永远胜出**
    //        ⇒ 菜单右边缘一直贴在图标（= 手指位置），从来没能吸到屏幕右侧。
    //        改动：`EmbyLibraryVisibilityMenu` 显式传 `offset.x = 屏宽`，候选 1、2
    //        必然被「放不下」否掉 ⇒ 确定性地落到 `rightToWindowRight`
    //        （右缘贴 `窗口宽 − 8dp`），不依赖锚点位置与屏宽；仅 LTR 下强制。
    //        ⚠️ 三不：不删这个 offset（删了退回 endToAnchorEnd）、不改负偏移
    //        （v72 老路，只会把菜单推到锚点左侧）、不动其他菜单（用户明确要求）。
    //     ②「美化一下 emby 服务器维护页的 UI」：`EmbyServerManageScreen` 三处 ——
    //        ServerCard 加 40dp 圆形 tonal 状态徽章 + 名字旁「当前」小胶囊 +
    //        普通卡 outlineVariant 细边 / 当前卡 primary 实边 + 三个动作按钮
    //        从信息行拆到独立的右下角一行（原来和名字挤一行，名字列被 144dp
    //        按钮区压剩一百多 dp）；顶栏标题加「共 N 台」副标题；登录失败信息
    //        从一行红字改成满宽 errorContainer 块（与网络连接卡片同一约定）。
    // 84（网络位置卡片「启动应用时自动连接」菜单项左侧空图标，versionName 仍为 1.5.5）：
    //     用户报「网络模块 网络位置的卡片 启动应用时自动连接如果没启动 他左边是
    //     没图标的 你看看怎么优化下 现在只有开启了会显示个勾」。
    //     定位：autoConnect 的唯一开关/展示入口就是卡片 ⋮ 菜单里的这一项
    //     （新增/编辑弹窗均无该控件），旧实现是「开态 ✓ / 关态 24dp 空白占位」
    //     —— 同一列其他项（置顶/连接/编辑/删除）全有图标，唯独它时有时无，
    //     看着像没画完。改法（`NetworkConnectionCard.kt`）：leadingIcon **恒显示**
    //     `Icons.Filled.Bolt`（「自动」语义；用 Bolt 不用 PowerSettingsNew 是为了
    //     和菜单里 Link/LinkOff 的连接语义图标拉开形状差距），开关态交给颜色 ——
    //     开 = primary（与卡片「已连接」状态点同色，App 内"激活"色），
    //     关 = onSurfaceVariant（与 ⋮ 同色，"待机"灰）。
    //     ⚠️ 两不：不改回「关态留空」（空占位即修复对象）；不做成两种不同图标
    //     （同一项图标形状必须恒定、只变颜色，否则开关切换时图标会跳）。
    // 85（启动页动画 + UI 审计，versionName 仍为 1.5.5）：用户要「炫酷的启动动画」
    //     + 顺手排查可优化的 UI。启动页（`MainActivity.AppSplashScreen`）从静态
    //     logo 重写为品牌化「揭幕」三段式动画：① 进入——adaptive-icon 以弹性曲线
    //     弹入（scale 0.6→1 + alpha 0→1），背后 tertiary 光晕无限脉冲（radial
    //     gradient glow，无需 blur，规避 BOM 差异）；② 停留；③ 揭幕——整体放大
    //     1.2× 并淡出，露出背后已布局好的 Navigation3 主界面（覆盖层方案，不白屏）。
    //     名称错峰上移淡入。三段时间见 `MainActivity` 顶部 SPLASH_*_MS 常量
    //     （ENTER 850 / HOLD 650 / EXIT 420）。
    //     ⚠️ 红线：启动页是覆盖层、动画结束才 onFinished 卸掉自己；不要改成「替换
    //     内容」，否则会白屏一闪。颜色全部走 colorScheme（primary/tertiary/surface），
    //     不在播放器控制条外硬编码颜色。
    // 86（启动页修透 + 快捷 UI 打磨，versionName 仍为 1.5.5）：用户复盘 v85 启动页发现
    //     主界面从动画中央透出来——根因是根背景径向渐变的**中心停靠色半透明**（primary 0.14）
    //     ⇒ 整层不透明失效。改法（`MainActivity.AppSplashScreen`）：根 `Box` 背景改为**不透明**
    //     `surface`，品牌辉光另起一层 `primary.copy(0.18)→Transparent` 叠在 surface 之上
    //     （不透明底色 + 炫光层，既盖住主界面又保留炫酷 glow）。顺手两处 S 级快捷打磨：
    //     ① 搜索「无结果」从一行裸 `Text` 升级为图标 + 标题 + 提示的居中列（EmbyHomeScreen）；
    //     ② 「更多」面板 `QuickActionItem` / `PlaybackToggleRow` 加 `pressDownScale()` 按压反馈，
    //     与全局卡片手势一致（MoreSheet）。M/L 级（空态统一、下拉刷新指示器、「换一批」crossfade、
    //     主题圆形揭幕、列表→详情 hero 转场）留作下一轮，逐个验证不回退再发。
    // 87（卡片长按轻度震动反馈，versionName 升至 1.5.6）：用户要「卡片长按除了原来的事件外
    //     再加上轻度震动反馈」。落点：① 共享 modifier `tapAndLongPress`（EmbyMediaCard 私有 +
    //     NetworkMediaCard 内部，承载 Emby 媒体/文件夹卡 + 网络媒体/视频/文件夹卡）的 onLongPress
    //     里先 `performHapticFeedback(HapticFeedbackType.LongPress)` 再派发；② 直接走
    //     `combinedClickable` 的本地卡 FolderCard / VideoCard / M3UVideoCard 用新建的
    //     `longClickWithHaptic()`（`ui/utils/LongPressCopy.kt`）包一层同样的长按震动。
    //     与播放器 `hapticFeedbackEnabled` 开关无关——那是播放手势专属，浏览卡片长按反馈用户明确要、
    //     全局常开。PlaylistCard 透传到 FolderCard、故自动带上。
    // 88（网络浏览排序后回到顶部，修复轮 versionName 仍为 1.5.6）：用户要「改了排序之后视图
    //     自动停在第一个项目（顶端）」，原来排序只重排 items、滚动 state 保留在原位置，
    //     可能停在中段或底部。落点 NetworkBrowserScreen：内容区/网格/列表补 sortType+sortOrder，
    //     两个子组件各 `LaunchedEffect(sortType, sortOrder) { state.scrollToItem(0) }`。
    //     ⚠️ 键只放排序两项，别带 items（下拉刷新/封面懒加载会抢滚动位置）。
    // 89（Emby 文件夹卡片左下角文件夹图标，versionName 仍为 1.5.6）：进入文件夹后子文件夹
    //     与媒体文件视觉上无区别。EmbyMediaCard 新增 isFolder；左下角原角标重构为
    //     Row[文件夹图标 chip + 角标 chip]（图标永远最左 ⇒ 结构上不互遮），
    //     padding(bottom=8) 让开 3dp 进度条；图标不受 showBadges 控制（始终可见）。
    //     判定复用 isFolderLike(item)（Folder/CollectionFolder/UserView/BoxSet），
    //     与宫格封面/点击语义同口径；紧凑行 EmbyCompactRow 同步补 10dp 图标。
    // 90（纯子文件夹目录工具行 + 随机入口手势分工，versionName 仍为 1.5.6）：
    //     ① 【按钮消失】用户报「进入的文件夹只有子文件夹（没有直接媒体文件）时，随机播放 /
    //        随机播放收藏 / 视界流 / 筛选 / 视图 这几个按钮会消失，可随机播放本来就该支持
    //        下钻子目录」。根因是 `showVideoActions = pagePlayableCount > 0 || items.isEmpty()`：
    //        纯目录页 `pagePlayableCount = 0` 且列表非空 ⇒ 整组被收掉。补 `pageFolderCount > 0`
    //        —— 有子文件夹就说明「下钻随机」是有效入口（筛选 / 视图本来就与条目类型无关）。
    //     ② 【手势分工】三个随机入口改成 `ToolbarIconAction`（自铺 48dp 圆形触控区 +
    //        combinedClickable，尺寸对齐 M3 IconButton）：单击 = 下钻（老行为）、长按 = 只播
    //        当前目录。`loadRandomForView` / `startRandomPlayback` / `startFeedPlayback` 统一加
    //        `drillDown` 参数（传给 `recursive`）。⚠️ 提示必须弹在**下钻真正生效**的分支里，
    //        且文案里的手势名跟着设置项走，否则用户把分工调反后提示就成了错话。
    //     ③ 【Toast】下钻随机播放 / 视界流在进播放器（或竖屏流页）**之前**弹一句
    //        「<入口>：含子文件夹 · 长按只播当前目录」；只播当前目录且取不到内容时改弹
    //        「当前目录没有可直接播放的内容 · 单击可含子文件夹」，避免纯目录页上的死胡同。
    //     ④ 【设置项】新增 `embyRandomDrillDownOnTap`（默认 true）可把手势调反：
    //        设置 → 界面与外观 → 随机播放默认下钻。开关文案随状态给出当前分工。
    //     ⚠️ Kotlin 坑：字符串模板里 `$gesture只播…` 会被当成一个含中文的标识符 ⇒
    //        必须写 `${gesture}`（本次真实编译错误 Unresolved reference）。
    // 91（随机入口提示两种手势都给 + 提示可关，versionName 仍为 1.5.6）：用户反馈
    //     「现在只有非长按播放会有 toast，长按没有 toast」+「设置里加个开关 toast 可开关，
    //     反转后 toast 也要跟着反转」。落点：
    //     ① `showDrillDownHint` → `showGestureHint(label, drillDown)`，**两种手势都弹**，
    //        且**只说本次行为**：`"<入口>（含子文件夹）"` / `"<入口>（仅当前目录）"`。
    //        ⚠️ 不要在 toast 里提「另一半手势」：初版写成「… · 长按只播当前目录」，
    //        用户单击后看到「长按」二字，第一反应是「提示写反了／我是不是按错了」——
    //        那句提示只负责确认取片范围，不是教手势；手势说明留在设置项副标题里。
    //     ② 新增偏好 `embyRandomGestureToast`（默认 true）：「随机播放」卡里第三行
    //        「显示手势提示」。⚠️ 只关「动作范围说明」，**不关**「没有可播放内容」的失败提示
    //        —— 那是唯一的失败反馈，关掉就退化成「点了没反应」。
    // 92（照片浏览器底部缩略图扩到网络位置，versionName 仍为 1.5.6）：用户报
    //     「设置里的照片浏览器底部缩略图目前只应用于 emby 媒体库，请扩宽支持到网络模块」。
    //     ① `NetworkPhotoViewerScreen` 读同一个偏好 `photoFilmstrip`，新增
    //        `NetworkPhotoFilmstrip`（44dp 格 / 白框标当前 / 55% 淡化其余 / 当前页自动滚入可见），
    //        与 Emby 版同一套视觉语言；胶片条 + 信息栏放进同一个底部 `Column` 自下而上堆，
    //        不手算信息栏高度。
    //     ② `NetworkPhotoThumbnail` 新增 `showRetry`（默认 true）——胶片条传 **false**：
    //        44dp 格子里塞 48dp 重试钮会盖满整块，把「点一下跳到那张」吃掉。
    //     ③ 悬浮控件（翻页 / 幻灯片）在胶片条开着时抬到 `CONTROLS_BOTTOM_WITH_STRIP`(148dp)。
    //     ⚠️ 一个开关管两个照片浏览器，不按入口分两套偏好。
    // 93（两个照片浏览器合并成共享外壳，versionName 仍为 1.5.6）：用户提「Emby 与网络位置
    //     的照片浏览器是两个独立组件，很容易那边改了这边没改，能不能合并复用」。
    //     ① 新增 `ui/browser/photo/SharedPhotoViewer.kt`：**整套外壳只有一份** ——
    //        横向分页、沉浸模式（点画面 / 顶栏钮 / 返回键先退沉浸）、下拉关闭（未放大时
    //        跟手位移 + 缩小变暗）、幻灯片（计时协程不带 currentPage、淡出→换页→淡入、
    //        倒计时圆环、播完自停、keepScreenOn）、底部胶片条、上一张/下一张、顶栏、信息栏。
    //     ② 两个屏幕退化成**适配层**，差异全走插槽：`renderPage`（取图方式）、
    //        `renderThumbnail`（胶片条缩略图）、`topBarActions`（保存 / 旋转 / 更多）。
    //        数据模型不同（EmbyItem vs NetworkFile）→ 用最小载体 `PhotoViewerEntry`
    //        （key / title / meta）给外壳，外壳不碰任何协议细节。
    //     ③ 死代码清理：两边各自的 PhotoFilmstrip / SlideshowButton / PhotoNavButton /
    //        PhotoInfoBar 与相关常量、import 全部删掉（留在原地就是下一次分叉的种子）。
    //     ⚠️ 胶片条开关 `photoFilmstrip` 仍然只有一个，两个入口共用。
    //     ⚠️ 缩略图格 44dp 里不能塞重试钮（48dp 触控区会盖满整格、吃掉点击），网络版
    //        `NetworkPhotoThumbnail(showRetry = false)`。
    // 94（合并后的残留分叉收口，versionName 仍为 1.5.6）：用户看得很准 ——「网络位置的照片
    //     浏览器缩略图下方还会显示文件名等信息（底部信息栏）啊，emby 那边就没有；然后网络位置
    //     的照片浏览器就不能实现全屏、旋转、更多菜单了吗」。
    //     ⇒ 这不是两个独立 bug，是 v93 合并时把「哪边有、哪边没有」原样搬进了共享外壳：
    //     ① 信息栏不再有开关（删 `showInfoBar` 参数），**两个入口都显示**；Emby 侧补
    //        `PhotoViewerEntry.meta = 大小 · DateCreated(前 10 位)`，否则信息栏第二行空着。
    //     ② **全屏 / 旋转**从 Emby 适配层的 `topBarActions` 收进外壳：以前这两个按钮写在
    //        Emby 屏幕里，网络侧自然没有 —— 这是「谁先写的谁有」的典型结果。
    //        旋转角度改由 `PhotoRotationState`（按 key 存）统一持有，适配层的长按面板
    //        「旋转 90 度」与「另存为 JPEG」导出角度读**同一份**，不会出现「顶栏转过了导出还是正的」。
    //        新增 `formatPhotoFileSize` 到外壳共用（两边各写一份必然出现 1.2 MB / 1.20 MB 差异）。
    //     ③ 网络侧顶栏对齐 Emby：去掉单独的下载图标，改成**更多菜单**（图片信息 / 保存原图），
    //        `NetworkPhotoPageImage` 新增 `rotationDegrees`（`.rotate` 放在 `.zoomable` 之前，
    //        与 Emby 同序）。
    //     ⚠️ 沉浸态整条顶栏是淡出的 ⇒ 外壳**不画**「退出全屏」图标（永远看不见 = 死代码），
    //        退出靠点画面 / 返回键。
    //     ⚠️ 顶栏的「3 / 120」计数器**删掉**：信息栏右下角已有同一序号，重复只把标题挤窄
    //        （网络版顶栏 3 个钮 + 返回已占 192dp）；信息栏与顶栏同隐同现，没有死角。
    //     ⚠️ `photoControlsBottom` 只剩「有无胶片条」一个变量（信息栏恒有）：148dp / 84dp。
    // 95（UI 全局体检整改 + AList 大目录只加载一半，versionName 升至 1.5.7）：两批。
    //     〔A〕四项 UI 整改（用户点名的四条）：
    //     ① 【英文文案混进中文界面】约 70 条用户可见英文全部中文化：删除/重命名确认、
    //        刷新与复制 Toast、导入导出、权限说明长文（整段英译中）、播放器轨/字幕/截图
    //        提示、媒体信息页标题与错误、FileSystem 搜索态漏网的 "Searching..."。
    //     ② 【卡片圆角只生效一半】新增 `ui/theme/CardAppearance.kt` 的 `LocalCardCorner`
    //        （主题层与 `EmbyAppearance` 用**同一个** `embyCardCorner` 下发），本地/网络
    //        7 个卡片文件 11 处写死的 `RoundedCornerShape(12.dp)` 改读它 ⇒「卡片圆角」
    //        设置现在真的全 App 生效（此前只有 Emby 卡片跟着动）。
    //     ③ 【网络根页半成品】把被注释掉的搜索接回来：`NetworkSearchField` 从浏览页抽到
    //        `ui/browser/components/` 两页共用；根页按名称/地址/协议/用户名过滤连接，
    //        有关键词时收起直链与收藏段，无命中给「没有匹配的连接」提示，返回键先退搜索。
    //        顶栏那排写死的 `onXxx = null` 删掉（根页没有勾选态，本就不该传）。
    //     ④ 【骨架屏只有 Emby 有】新增 `ui/browser/states/BrowserSkeleton.kt`：复用
    //        EmbySkeleton 的扫光原语（同一份动画实例策略），圆角读 `LocalCardCorner`；
    //        网络浏览（网格 3 列 1:1 / 列表 16:9 行）、本地目录浏览、本地搜索、
    //        最近播放（按「网格 / 列表」设置与列数选版式）四处替换居中转圈。
    //     〔B〕AList 大目录只加载一部分（用户报「有些目录会只加载一部分」）：
    //     根因不在 UI —— AList 后端对 `per_page` 做归一化：`<= 0` ⇒ **默认 200 条**，
    //     `> 500` ⇒ 截断 500（官方 API 文档 `fs/list`）。所以流传已久的「per_page: 0
    //     一次拿全」实际只拿前 200 条，200+ 条的目录在界面上就是缺内容且无任何提示。
    //     ① CineIsle `AlistClient.listInternal`：改「每页 500 + 自动翻页」——判据优先级
    //        `has_more`(v3.58+) → `filtered_total`/`total` → 满页启发式；按文件名去重；
    //        50 页（25000 条）保护上限 + 本页无新增即停（防服务端忽略 page 死循环）；
    //        `listPage` 单页解析，签名仍逐页写入 `signCache`。
    //     ② AlistClientN（Flutter）：新增 `lib/net/alist_fs.dart` 的 `AlistFs.requestAll`
    //        （与 `requestNetwork` 同形，便于逐点替换；首页失败才回调 onError），12 处
    //        `per_page: 0` 的全量场景全部改走它：目录浏览 / 子目录预加载 / 空目录清理 /
    //        收藏与最近播放的缩略图 / 复制移动选目录 / 详情页「N 个项目」与递归体积 /
    //        整理器的目标目录重名缓存 / 歌词目录；目录级 TikTok 播放也一并拉全。
    // versionName 涨到 1.5.8：崩溃收口 + 网络照片内存缓存分桶 ——
    //     ① CrashActivity 的「重启」按钮不再直接拉起 MainActivity：用户换成非默认桌面图标后
    //        AppIconManager 会把 MainActivity 置为 DISABLED、只留 activity-alias 启用，
    //        旧写法必抛 ActivityNotFoundException，形成「崩 → 点重启 → 再崩」死循环。
    //        改用 getLaunchIntentForPackage（只会返回**当前启用**的 LAUNCHER 入口），
    //        并先确认拉起来再 finish，失败只 Toast 不再二次崩溃。
    //     ② MainActivity.onSaveInstanceState 加体积闸门：实测 saved state 冲到 2.2MB
    //        （Compose 两个 rememberSaveable 子项各约 1.1MB），stop 时 Binder 回传必抛
    //        TransactionTooLargeException。现按 Parcel 实测字节数判断，>512KB 才丢弃
    //        Compose 那一块，正常体积原样保留（旋转恢复不受影响）。
    //     ③ 网络照片内存缓存按**显示尺寸分桶**（thumb / film / full）：原先网格 360px、
    //        列表 64dp、查看器 Size.ORIGINAL 共用同一个 memoryCacheKey，点开一次大图
    //        就把该 key 覆盖成几十 MB 的原图，一张即触发 LRU 淘汰掉周围所有缩略图 ⇒
    //        「滚回来缩略图全部重新加载」。磁盘 key 仍不带尺寸（存的是原始字节，一份即可）。
    //     ④ 缩略图 Empty 首帧并入骨架屏判断：item 被 LazyGrid 回收重建时 painter 初始为
    //        Empty（不是 Loading），此前那一帧什么都不画，露出卡片底色像「图没了」。
    // versionName 涨到 1.5.9：网络照片「滚多了缩略图就丢」的真凶 ——
    //     ① 磁盘缓存 128MB → 512MB。这条缓存存的是**原始字节**（网络照片没有服务端
    //        缩放，单张 3–8MB），128MB 只够 20–40 张，滚过这一段之后前面看过的全被
    //        LRU 挤掉 ⇒ 滚回来只能重新走网络。
    //     ② 内存缓存 25% → 35%，并夹到 64MB~256MB。原先只给了百分比、没有下限，
    //        低堆设备上算出来的值小到「滚两屏就淘汰」。
    //     ③ 新增 loadedKeys（进程内 LRU，4096 条）：成功显示过的图，滚回来时即使
    //        内存缓存已被淘汰，也只走磁盘解码（几十毫秒），不再闪骨架屏 ——
    //        骨架屏原先只查内存缓存，磁盘命中那一刻也会闪，观感像「图丢了又重下」。
    //     ④ 磁盘缓存目录改用 context.cacheDir（原 FileSystem.SYSTEM_TEMPORARY_DIRECTORY
    //        即 java.io.tmpdir，部分 ROM 指向非应用私有且会被清空的目录）。
    // 98（修复轮，versionName 仍为 1.5.9）：一轮 UI 收口，五项：
    //     ① GsyPlayerActivity 代码区残留的 U+FFFD 乱码全部还原（3 个 Toast、
    //        joinToString 分隔符、网速前缀、4 个颜色注释）。文件里另有 465 行
    //        **注释**乱码，不影响运行，逐行还原成本高于收益，暂不动。
    //     ② Emby 收藏 / 演员页的网格列数从写死 3 列改为跟随「每行个数」设置
    //        （与媒体库同一个 embyLibraryGridColumns），加载骨架屏同步列数 ——
    //        此前用户把媒体库调到 5 列后进收藏页会突变回 3 列。
    //     ③ 底部留白统一：首页 / 收藏 / 历史共 5 处 `96.dp` 改读
    //        LocalNavigationBarHeight（+16 呼吸，与原值等值，底栏高度若变则跟随）。
    //        ⚠️ 媒体库 / 详情 / 演员 / 播放列表等 9 处仍是 96dp —— 它们是 NavDisplay
    //        推入的全屏页、底下没有导航栏，那是内容留白而不是给底栏让位；
    //        换成 LocalNavigationBarHeight 会取到默认 0.dp，底部直接贴边。
    //     ④ 列表条目加 Modifier.animateItem()：Emby 媒体库 4 处、收藏 3 处、
    //        演员 1 处、网络目录（网格 + 列表）4 处 —— 切排序 / 增删条目时平滑重排，
    //        不再整屏硬切。只加在 items 带稳定 key 的列表上。
    //     ⑤ 卡片「新视频」角标的硬编码红 Color(0xFFD32F2F) 改走 colorScheme.error，
    //        文字同步换 onError（深色主题下 error 是浅红，白字会糊）。
    // 99（修复轮，versionName 仍为 1.5.9）：网络图片「进查看器再返回、滚动位置丢失」加固。
    //     用户实测两个目录：一个返回后停在中间（框架 saveable 恢复了串键的旧值），
    //     一个直接回顶端。根因两条：① nav3 的 NavDisplay 只组合栈顶 entry，被查看器
    //     盖住时浏览页组合即被销毁，rememberLazyGridState 的保存恢复链不稳；
    //     ② LaunchedEffect(sortChangeTick) 每次全新组合都会启动一次，返回时立刻
    //     scrollToItem(0)。修法：滚动 state 提升到页面层，组合销毁时按「是否还在
    //     返回栈」记位置（被 pop 不记），返回后等条目落位显式 scrollToItem 恢复；
    //     排序回顶加「已消费 tick」比对，只有真的动过排序才回顶。
    // 100（功能轮，versionName 涨到 1.5.10）：「聚合库」——把同一个服务器下多个
    //     同类型媒体库合并成一个本地视图（首页出卡片，点进去是一个归并网格）。
    //     形态调研结论：Emby 服务端只有「建带多路径的新物理库」（写服务器目录结构、
    //     需管理员、单 CollectionType），没有「合并库」概念 ⇒ 做成本 App 内的本地
    //     聚合：Room 存定义（按 serverId 分桶，多服务器不串），AggregateItemPager
    //     给每个成员库开一条泳道（独立游标 + 缓冲），按 SortBy 语义比较取队头接上，
    //     Id 做 tiebreak ⇒ 深翻页不重不漏；随机模式固定种子各库混排 = 换一批。
    //     配置入口在设置里；管理页按当前服务器分桶并显示在管哪台。
    // 101（修复轮，versionName 仍为 1.5.10）：设置页图标补齐 —— 用户看到聚合库
    //     入口有图标、其他条目没有，要求统一。me.zhanghai.compose.preference 2.2.0
    //     的 Preference/SwitchPreference/ListPreference/SliderPreference/
    //     TextFieldPreference/TwoTargetIconButtonPreference 都支持 icon 槽位
    //     （composable lambda，RadioButtonPreference/BasicPreference 不支持、
    //     项目也没用）。做法：全量扫描 11 个设置页的偏好组件，凡无 icon 的一律补
    //     Icons.Outlined.X（tint = colorScheme.primary，与既有条目同风格），图标名
    //     逐一对照 material-icons-extended/core 1.7.8 AAR 验证存在性后注入，共
    //     152 条；注入前先确认无位置参数调用（icon 是命名参数）。
    // 102（修复轮，versionName 仍为 1.5.10）：设置页标题单行化 + 补充图标 + 文案修正。
    //     ① 加图标后长标题（"下载完成后清除服务端播放进度" 13 字、"进入照片浏览器
    //     自动播放幻灯片" 13 字）因可用宽度变窄而折行 ⇒ 给全部 11 个设置页的偏好行
    //     title Text 统一加 `maxLines = 1, overflow = TextOverflow.Ellipsis`（Android
    //     标准单行列表项写法；正常字号下完整显示，超大字号才省略，绝不折行）。
    //     ② 「推荐算法」此前是自定义 Column（非库组件），漏加图标 ⇒ 补 AutoAwesome
    //     （primary 着色，与其它条目一致）。
    //     ③ 「间隔小时数」改名为「合成封面图间隔小时数」（偏好项与输入框标题同步，
    //     该项是随机封面图的重新合成间隔，原命名指向不明）。
    // 103（重构轮，versionName 仍为 1.5.10）：设置页按功能模块重排 ——
    //     ① 原来「Emby 媒体库」是一个 800+ 行、塞 28 项的巨型分区（库组织 / 推荐 /
    //        播放同步 / 照片浏览 / 照片保存 / 卡片外观 / 封面合成 / 元数据 / 随机播放
    //        全混在一起）；拆成 14 个模块分组，每组「1 个分区标题 + 1 张 PreferenceCard」。
    //     ② 跨模块项按真实归属挪位：播放界面布局 → 播放与控件；多版本优先选择 →
    //        Emby 播放与数据同步；卡片快捷收藏 → Emby 卡片与封面；演职员合并 →
    //        Emby 媒体库与元数据；应用锁 → 独立「安全与应用锁」。
    //     ③ 依赖子项（开了主功能才显示）补视觉层级：包进 Column(padding(start=24.dp))
    //        逐级缩进，两条链 = 照片保存位置→恢复默认保存位置、
    //        合成随机封面图→重新合成策略→(合成封面图间隔小时数｜间隔天数)。
    //     ⚠️ 只动组织方式与信息层级：45 项设置的偏好键与功能语义一律未改。
    // 104（返工轮，versionName 仍为 1.5.10）：v103 的「主→子→孙」缩进层级用户反馈违和，
    //     改为**不缩进、靠分组与条件出现表达依赖**：
    //     ① 封面合成三项（合成随机封面图 + 重新合成策略 + 间隔小时数/天数）独立成组
    //        「Emby 封面合成」，组内扁平并列；后两项仅在开关打开 / 策略命中时出现。
    //     ②「Emby 卡片与封面」改名「Emby 卡片外观」（封面已挪走，只剩 4 项）。
    //     ③「恢复默认保存位置」的缩进也去掉 —— 全页不再有任何缩进层级。
    //     ④「下载完成后清除服务端播放进度」13 字加图标后被截断 ⇒ 缩短为
    //        「下载后清除播放进度」（9 字），「下载完 / 服务端」细节留给 summary。
    //     ⚠️ 偏好键与功能语义均未改。
    // 105（修复轮，versionName 仍为 1.5.10）：弹幕 + 分集 + 大文件卡顿 三批（用户反馈）：
    //  ① 弹幕搜索恒空：端点参数名 `anime` → `keyword`（服务端回 200+success:false，原先被静默吞掉）；
    //     并显式消费 success / errorMessage，失败给可读提示而不是"没搜到"。
    //  ② 带分集的电视剧：详情页新增分集区（默认收起，展开为横向卡片列表，多季出季 chip）；
    //     点集 = 整季入队从该集起播（可连播）、长按 = 进该集详情。
    //  ③ 点分集必崩：根因是 `Series`/`Season`/文件夹本身无媒体文件，却拿它的 Id 去请求
    //     `/Videos/{id}/stream`，播放器一路走到 mpv 初始化后崩。play() 增加容器路由
    //     （Series 自动挑"有进度→首个未看→首集"，其余容器直接返回），详情页按钮文案同步。
    //  ④ 弹幕集号错集：传入的是**队列下标**而非真实集号 ⇒ 从第 5 集点播时取到第 1 集弹幕。
    //     新增 `emby_episode_numbers`（与 itemIds 同序，编码 season*1000+episode），
    //     播放页 `currentEpisodeIndex()` 解码；队列换位/删除同步维护该平行数组。
    //  ⑤ 70GB 大文件卡成幻灯片（三个独立原因）：
    //     · `MpvDiskCache.trimIfNeeded` 在 handleFileLoaded（主线程、首帧要上屏那一刻）
    //       里 `deleteRecursively()` 几百 MB~2GB 缓存 ⇒ 挪到 IO 线程异步清理；
    //     · `cache-secs`/`demuxer-readahead-secs` 原为 30 秒，高码率下远超 64MB 字节闸门
    //       ⇒ readahead 反复停等；收到 8 秒与字节上限匹配；
    //     · `time-pos` / 网速采样在主线程每 42ms/1s 抢 mpv 播放线程锁（JNI 同步调用），
    //       码率越高持锁越久 ⇒ 挪到 Dispatchers.Default。
    //  ⑥ 解码通用提速：`vd-lavc-dr=yes` 原被误写在 applyAnime4KShaders 里（不开着色器就
    //     没有这层优化）⇒ 挪到 initOptions 无条件生效；`vd-lavc-film-grain` cpu → gpu。
    // 106（修复轮，versionName 仍为 1.5.10）：弹幕时间轴偏移改为**按剧记忆**（用户反馈）：
    //  ① 原先全局偏移对所有片生效，换片必须先手动清零。新增 `danmaku_series_offsets`
    //     偏好（"seriesKey=ms;..." 紧凑串），key = Emby SeriesId，无 SeriesId 时退回全局。
    //  ② `DanmakuPreferences.timeOffsetFor(seriesKey)` / `setSeriesOffset` / `hasSeriesOffset`；
    //     `setTimeOffset` 写「本剧覆盖」，新增 `clearTimeOffset` 删覆盖回落到全局。
    //  ③ 换剧（seriesKey 变化）时同时清 `manualAnime` —— 上一部的弹幕源选择不该带到下一部；
    //     `rememberSelection` 关掉不影响「按剧偏移」（两者独立）。
    //  ④ 弹幕面板在偏移滑杆下显示「已按本剧记住」+「跟随全局」撤销按钮。
    // 106 追加（同号未发布）：四项对标 Yamby 的播放链路能力（用户要求「考虑全面、注意联动」）：
    //  ⑦ 弹幕时间轴按剧记忆（见上 ①-④）。
    //  ⑧ 片尾「下一集」悬停卡（对标 Yamby `next_up_sec`）：片尾前 N 秒（默认 30）右下角出卡片，
    //     带下一集标题、点即切；与原有「连播倒计时胶囊」分工不同（那个是最后几秒催切，
    //     这个是提前问要不要接着看），两者可同时出现、上下错开摆放。
    //     偏好 `show_next_up_card` / `next_up_show_seconds`；关闭 = 完全回到旧行为。
    //  ⑨ 下一集衔接预热：片尾前 N 秒（默认 45）对下一集流地址发一次 64KB Range 请求，
    //     只为把 DNS/TCP/TLS 与服务端 prepare 焐热 ⇒ 切集少黑一下。
    //     ⚠️ 刻意不用 mpv `prefetch-playlist`：那会让两路同时拉流，70GB 片源上会把当前集拉卡
    //     （v105 刚修完大文件卡顿，不能再引入这个副作用）。偏好 `prefetch_next_episode(_seconds)`。
    //  ⑩ 分集批量下载：分集区展开后新增「下载本季 N 集」（只挑没下过/不在队列里的集），
    //     分集卡右上角新增单集下载小钮（三态：可下载 / 已交出去 / 已下好）。
    //     状态复用详情页已有的 downloadTasks Flow，不额外发请求。
    // 107（修复轮，versionName 仍为 1.5.10）：三件事（用户指定「低成本项 + 新 UI 结构」）：
    //  ① 弹幕开关「点不动」根因修复：原先 `setEnabled` 只写偏好 + 刷渲染参数，
    //     **没有任何拉取触发**；而拉取的唯一入口 `onEpisodeChanged` 只在切集时调用 ⇒
    //     开播时关着、后来打开就永远没弹幕。现在 `pendingTitle`/`pendingEpisodeIndex`
    //     无条件记录（开关关着也记），打开时按「已有弹幕 / 记住的手动选番 / 自动匹配」补拉；
    //     `setAutoMatch`、`setWithRelated` 两个开关同样补拉。抽屉里补加载态指示器。
    //  ② 防重叠（对标 `prevent_danmaku_overlapping`）：`DanmakuContext.preventOverlapping`
    //     接线 + 面板开关，默认开。⚠️ 必须逐个弹幕类型给值，Map 缺的 key 视作 false。
    //  ③ 按剧记亮度（对标 `resume_brightness`）：`PlayerPreferences.brightnessFor` /
    //     `setSeriesBrightness`，与全局 `rememberBrightness` **叠加**；切内核经
    //     `PlayerHandoff.brightness` 透传（GSY 是另一个 window，不传就弹回系统值）。
    //     ⚠️ 读 extra 必须判 `hasExtra` —— 默认 0f 是合法亮度（全黑）。
    //  ④ 分集三分区（对标 `siblingEpisodes` / `showingEpisodes` / `personEpisodes`）：
    //     `RelatedEpisodesSection` = 同季 / 特别篇 / 演员相关，只在**单集详情页**出现
    //     （那里原本没有任何切兄弟集的入口）。同季优先用 `SiblingIds`（随详情零额外往返），
    //     老服务端不返回时退回按 SeriesId 拉全剧再筛同季。演员相关只取首位 Actor。
    //  ⑤ 弹幕跨内核集号透传：`PlayerHandoff.episodeNumbers` + `episodeIndexAt()`，
    //     修掉 GSY 侧把队列下标当集号导致的错集。
    // 108（修复轮，versionName 仍为 1.5.10）：弹幕「抽屉里写着已匹配 N 条、画面上一条没有」，
    //   用户反馈「开关按了没反应」。根因在**渲染层**，不是拉取层（v107 修的是拉取）：
    //   ① `DanmakuOverlay` 灌数据的 `LaunchedEffect` 原来只以 `episodeKey` 为 key。
    //      切集瞬间 `onEpisodeChanged` 先把 comments 清空、联网回来才填满，而 mpv 侧
    //      episodeKey 在清空的同一刻就已经变了 ⇒ effect 拿着**空列表**跑了一遍走 `stop()`，
    //      之后 comments 从空变非空而 key 不变 ⇒ 永远不再 `prepare()` ⇒ 零渲染。
    //      改为三段 key `(danmakuView, episodeKey, comments.isEmpty())`：布尔只在
    //      「空 ↔ 非空」翻转时多跑一次，既保证「有数据必灌一次」，又不会因为列表内容
    //      变化（屏蔽词、偏移）重建引擎（那会新建 HandlerThread、弹幕叠两遍）。
    //   ② `setEnabled` 去掉「值没变直接 return」：它不是幂等 setter，而是「打开它」的意图，
    //      连点两下时第二次必须仍然补拉，否则观感就是彻底点不动。关闭时顺带清掉旧错误提示。
    //   ③ `pendingTitle` 为空时不再静默 return，给一句可读提示。
    //   ④ 排查用日志：`DanmakuSheet` 记点击回执（手势有没有落到开关上）、
    //      `PlayerDanmakuState` 记 setEnabled 的上下文、`DanmakuOverlay` 记灌数据条数/布局状态。
    //   ⑤ 顺带把 DFM 的一个误区写进注释：`start()` 在没布局好时**不会丢**，
    //      `DrawHandler.handleMessage(START)` 内部每 100ms 重投一次直到 `isViewReady()`，
    //      不需要我们额外兜「等布局完成再 start」。
    // 109（修复轮，versionName 仍为 1.5.10）：v108 实测日志 mpvex_logs(6) 定位到**三层**问题：
    //   ① 「开关点不动」的真根因：面板 `PlayerSheets.kt` 读的是 `danmakuState.sheet` 这个 flow，
    //      而 `_sheet` 初值 `DanmakuSheetState()` 的 `enabled` 是 **false**，全项目
    //      **一次都没调过** `readSheetState()` ⇒ 面板永远读 false，点了立刻弹回。
    //      日志铁证：连续 8 次点击全是「弹幕总开关点击：false → true」。
    //      修法：新增 `refreshSheet()` = `_sheet.value = readSheetState()`，
    //      `setEnabled` 落库后**立刻**调；同时把 host/appId/appSecret/autoMatch/withRelated/
    //      rememberSelection/fontScale/speedScale/alpha/area/density/blockWords*/timeOffset
    //      全部 setter 统一收口到它（原先各自 `.copy()` 漏字段是同类 bug 的温床）。
    //      * 顺带补 `readSheetState()` 漏掉 `withRelated` 字段（面板上那个开关永远是 false）。
    //   ② 首次起播**从不通知弹幕状态机**：`onCreate` 走 `player.playFile(uri)` 直通，
    //      不经 `loadPlaylistItemInternal` ⇒ `pendingTitle` 恒为空。
    //      日志铁证：`setEnabled(true)：pending=""`、`弹幕灌数据：… key=`。
    //      ⇒ 自动匹配永远拿不到片名（只能手动搜番），打开开关时的补拉也永远死在
    //      「还没拿到片名」分支。修法：`handleFileLoaded` 里补调一次
    //      `notifyDanmakuEpisodeChanged()`（封装：切集与首播共用同一套参数口径）。
    //      并且 `onEpisodeChanged` 在「片名空 + 集号 0」时直接跳过，不再把 pending 覆成空串。
    //   ③ `episodeKey` 退化成空串：改为「片名/集号都缺就留空」，
    //      并由 `syncEpisodeKey()` 在**拉到数据后**用 dandanplay 的 `番名#episodeId`
    //      覆盖成稳定身份（本地播放没有 Emby SeriesId 时也能区分换片）。
    //   附：`setBlockWords` 原来在**已过滤**的列表上再滤 ⇒ 删掉屏蔽词后条目回不来；
    //      改为在 `lastRawComments` 上重滤（与 `setTimeOffset` 同口径）。
    // 110（修复轮，versionName 仍为 1.5.10）：弹幕「开关能开、条数也有、画面上一条都没有」。
    //     用户一眼点到关键：「不是让你反编译 yamby 了吗，弹幕的整个流程链参考他的呀」。
    //     ⇒ 先把 Yamby 2.1.0.11 反编译取证（dexdump 全量 + ELF 符号表），结论：
    //       **Yamby 一行 DanmakuFlameMaster 运行时类都没引用**（DanmakuView /
    //       DanmakuContext / DanmakuParser / master/flame 命中数全 0，
    //       `DanmakuFlameMaster` 只作为 LICENSE 字符串出现）。它的
    //       `YambyPlayerControllerView` 有一整套 **NATIVE** 弹幕 API
    //       （getDanmakuCache / setDanmakuCache / getDanmakuTimeOffset / …），
    //       渲染入口是 `ۥۚۥۘۧ۠ۨ(List, Z)V`（NATIVE），调用点在
    //       `if (duration >= 10s) { native.render(getDanmakuCache(), true); setDanmakuCache(null) }`
    //       —— 一次性把弹幕推给 native，推完就清空 Java 侧缓存。实现落在
    //       `libnmmp.so`（1.1MB，导出 vmInterpret/gVm/cacheInitial + JNI_OnLoad = 加密 VM），
    //       `libmpv.so` 里 **0 处 danmaku 字样** ⇒ 也**不是**转 ASS 交给 mpv。
    //       连 `onPlayPause` / `onPlaybackSeek` 都是 NATIVE ⇒ 整个播放控制层在 native。
    //       ⇒ 「照抄 Yamby」= 自写 native 渲染器，工程量极大且不解决眼前问题。
    //       真正该抄的是**它的时序纪律**：不在 View 尚未就绪时驱动渲染。
    //     我们这边的真凶（DFM 源码级确认，v109 及以前一直在犯）：
    //     ① `prepare(parser, ctx)` → 同一帧 `start(0L)`。而 `DanmakuView.start(long)` 是
    //        `handler.removeCallbacksAndMessages(null)`（handler 非空时），
    //        把 prepare() 刚投出的 PREPARE 消息**连同它 100ms 自投的重试链一起清空**；
    //        而 `AndroidView` 是先组合、后布局 ⇒ 那一刻 `onLayout` 还没跑、
    //        `isViewReady()`(=isSurfaceCreated) 还是 false ⇒ PREPARE 本来就该重试。
    //        结果：再没人投 PREPARE ⇒ `mReady` 永远 false ⇒ `drawTask` 永远 null
    //        ⇒ `onDraw` 里 `handler.draw(canvas)` 直接返回 ⇒ 画布永远空白。
    //        `resume()` 救不了：它是 `if (prepared) post(...) else if (handler == null) restart()`
    //        —— 「handler 非空但未 prepared」这个**第三态什么都不做**（库的漏洞）。
    //     ② 空列表时调 `danmakuView.stop()`。`stop()` 不可逆（handler=null、线程 quit+join），
    //        之后 `resume()` 走 `restart()` → `start()` → handler==null → 调**无参** `prepare()`
    //        （只建线程、不 setParser）⇒ PREPARE 分支 `mParser == null` 恒成立 ⇒ 100ms 死循环。
    //     修法：① 只 `prepare()`，**不 start**；注册 `DrawHandler.Callback`，
    //        在 `prepared()` 回调里才 `start(当前播放位置)`（DFM 官方用法）；
    //        并按**当前**播放状态决定 resume 还是 pause（start 一定会把计时器跑到播放态）。
    //     ② 空列表只 `clear()`，绝不 `stop()`。
    //     ③ `DanmakuPositionSync` 增补「播放状态对账」：另一处 `DisposableEffect(playing)`
    //        是在引擎未 prepared 时下发的，DFM 第三态会静默吞掉 ⇒ 每 250ms 补一次。
    // 111（修复轮，versionName 仍为 1.5.10）：v110 出包后用户确认 `prepared()` **已经触发**
    //     （日志 13:18:18.354「DFM prepared，从 938437ms 开始绘制」）、2528 条已灌、
    //     size=2340x1080，但画面仍然一条都不动。⇒ 第二层根因，全部在 **parser 产出物**
    //     而不是在时序上（`DanmakuListParser.parse()` 缺了官方 `FakeDanmakuView$CustomParser`
    //     每次都写的三行赋值，DFM 源码逐行核对）：
    //     ① 缺 `item.setTimer(timer)`。`DrawTask.loadDanmakus()` 只做 `parser.setTimer(mTimer)`，
    //        把计时器存在 **parser 字段**上，**不会替你分发给每条 item**。缺了它：
    //          · `BaseDanmaku.isTimeOut()` = `mTimer == null || …` ⇒ **恒 true**
    //            ⇒ `DanmakuRenderer.Consumer.accept` 第一句就 `disp.recycle(drawItem);
    //               return ACTION_CONTINUE` ⇒ 2528 条全部绕过绘制。
    //          · `isLate()` 同理恒 true ⇒ 第二道保险 `ACTION_BREAK` 直接终止整轮 forEach。
    //          · `R2LDanmaku/FTDanmaku/L2RDanmaku.layout()` 是
    //            `if (mTimer != null) { … setVisibility(true) … } setVisibility(false);`
    //            ⇒ 走 else 分支永不置 VISIBLE。
    //     ② 缺 `item.flags = mGlobalFlagValues`。`BaseDanmaku.flags` 默认 null，而
    //        `isShown()/isMeasured()/isPrepared()/setVisibility(true)` 全都要读
    //        `flags.XXX_RESET_FLAG` ⇒ NPE 或判等失败。`DrawHandler.addDanmaku()` 里就有这行。
    //     ③ 缺 `item.setVisibility(true)`（须排在 ② 之后）。`visibility` 默认 0 = INVISIBLE。
    //     另修两个「同样让人误以为没渲染」的坑：
    //     ④ **`index` 恒为 0**：走 `parse()` 批量灌数据时没人赋 index（正常入口是
    //        `DrawTask.addDanmaku()` 里 `item.index = danmakuList.size()`）。而 `Danmakus`
    //        默认 `TreeSet(TimeComparator)`，落到 `DanmakuUtils.compare()` 的**最后一行是
    //        库自己的 bug**（`obj1.hashCode() - obj1.hashCode()` 恒 0）⇒ time 与 index 都
    //        相等时比较器返 0 ⇒ `TreeSet.add` 返回 false ⇒ 同毫秒的弹幕**静默被丢**。
    //     ⑤ **字号没换算**：dandanplay 第 3 列是「档位」(25=标准) 而 `paint.setTextSize()`
    //        吃的是 **px**；25px 在 1080p 横屏上小到看不见。按库自己的密度约定
    //        `(density - 0.6f)` 补齐（与 `updateViewportState` 折算滚动时长同一基准），下限 1f。
    //     顺带把 `prepared()` 里的 `start(at)` 改成 `seekTo(at)`：`start()` 会
    //     `removeCallbacksAndMessages(null)` 并把 `mInSeekingAction` 置 true，与 250ms 的
    //     进度同步撞车时 `syncTimer()` 一直返 0 ⇒ 计时器卡死在起点。
    //     `DanmakuPositionSync` 也不再绑 `playing`（暂停时退出 ⇒ 恢复时强制硬 seek），
    //     首轮不做 seek（交给 prepared 回调），播放状态对账拆成常驻 effect。
    // 112（修复轮，versionName 仍为 1.5.10）：两件事。
    //   〔A〕**弹幕自动匹配拿错名字**（用户反馈「这个自动匹配的逻辑你参考看看 yamby 的，
    //       不应该用单集标题去搜索电视剧名」）。根因：`PlayerActivity.notifyDanmakuEpisodeChanged`
    //       传的是 `fileName`，而 Emby 发起方写的是 `putExtra("filename", first.Name)` ——
    //       Episode 的 `Name` 是**分集名**（「都市传说」），拿它去查 dandanplay 当然搜不到番，
    //       要搜的是**剧名**（「某科学的超电磁炮」）。
    //       ⇒ 新增与 `playlistSeriesKeys` 平行的剧名数组（`EXTRA_SERIES_NAMES` /
    //       `EXTRA_SERIES_NAME`，源自 `EmbyItem.SeriesName`），由 `EmbyViewModel.play` 写出；
    //       播放器侧新增 `danmakuMatchTitle(index)`：有剧名用剧名，**没有就退回 fileName**
    //       （电影 / 本地文件 / 网络串流都没有 SeriesName，行为保持不变）。
    //       ⚠️ 并行数组必须在 `movePlaylistItem` / `removePlaylistItem` 里同步移动删除，
    //       且 intent 二次解析处（跨内核重建走的那条路）也要整份替换，否则队伍换错 ±1 位。
    //   〔B〕**滚动弹幕存活时间过短**（用户反馈「滚动一秒左右就消失了」「滚动速度能接受，
    //       就是消失太快」，剧集单集约 24 分钟）。`DanmakuFactory` 的
    //       `REAL_DANMAKU_DURATION` 被夹在 [MIN=4000, MAX=9000] 之间，而且所有滚动弹幕
    //       共用同一个 `Duration` 实例、事后还要被「滚动速度」偏好再乘一遍 ⇒ 实际值是黑箱，
    //       在横屏宽设备上会退化到三四秒。
    //       ⇒ ① 修正 `createDanmaku` 的重载误用：原先调的
    //          `createDanmaku(type, displayer, 1f, 1f)` 把 viewportScale **当作**
    //          viewportSizeFactor 传下去，等于把 `setDisplayer()` 刚设好的密度因子覆成 1.0；
    //          改用 `createDanmaku(type, danmakuContext)`，它用的是正确的
    //          `CURRENT_DISP_SIZE_FACTOR`。
    //        ② parse 结束后按「跑完一屏要多久」这个直观物理量重写时长（滚动 10s / 固定 5s），
    //          并抬高 `MAX_DANMAKU_DURATION` 渲染窗口 —— 窗口比时长小会让弹幕提前被
    //          `sub(begin,end)` 裁掉。
    //        ③ 新增运行时测量：`DFM 状态` 里带「时钟比」（timer 增量 / 真实时间增量）。
    //          一次就能区分「时长短」与「计时器跑太快」这两种完全不同的病因。
    //    ⚠️ 事后回归：自动匹配已确认正常（v112 的剧名数组生效），但用户实测滚动弹幕
    //       「还是两秒左右就消失」—— 即 112〔B〕只解决了一半。
    // 113（修复轮）：曾把时长重写下沉到 prepared() + 250ms 对账兜底「sizeChanged 覆写」。
    //   事后仍被用户抓到「有的消失快有的慢」—— 用户日志实锤两个叠加因：
    //     ① `弹幕时长重写(parse)：scroll=9441→16023ms`：用户速度偏好 1.6 经
    //        `setScrollSpeedFactor` 乘在 duration 上（DFM 里 factor 越大越慢，
    //        与我们 UI 文案「>1 更快」相反）⇒ 10 秒被乘成 16 秒；
    //     ② 滚动 16s vs 固定 5s 同屏 ⇒ 观感「有的慢有的快」。
    // 114（本轮，对照桌面 `Sample` 官方 demo 逐条清理）：**停止覆写框架内部时长**。
    //   · 删 `DanmakuFactory.MAX_Duration_*.setValue(...)` / `updateMaxDanmakuDuration()`
    //     全部外挂写入（parse / prepared / 250ms 对账三处），时长回归框架自己的
    //     `REAL = 3800 × viewportSizeFactor × 屏宽/682`（[4000,9000] 夹住；
    //     2340px 实测约 5.9s = 「从右出现到完全移出左边缘」）。
    //   · 用户可控项保留：`setScrollSpeedFactor` 改为 `1f / speedScale`（官方 demo
    //     自己也 setScrollSpeedFactor，只是它用固定常量）—— 默认 1.0 = 框架默认行为，
    //     调到 2.0 ⇒ factor 0.5 ⇒ duration 减半 ⇒ 更快，UI 文案「>1 更快」终于对得上。
    //   · 保留的被迫适配（与官方 demo 的差异，均非自作主张）：
    //     自写 parser（AAR 裁了 BiliDanmukuParser，字段赋值照抄 jar 内官方示例
    //     `FakeDanmakuView$CustomParser`）；`enableDanmakuDrawingCache(false)`
    //     （规避 CacheManagingDrawTask 的 NPE，崩在库自己的线程上 catch 不住）；
    //     `prepared()` 里 `seekTo(at)` 而非 demo 的 `start()`（播放位置由 mpv 驱动，
    //     demo 注释也写明 "sync to the video time in your practice"）。
    // 115（本轮，用户要求「从源码修并内置」）：DanmakuFlameMaster 从 AAR 改为**源码内置**
    //   （app/src/main/java/master/flame/danmaku/ + tv/cjump/jni/，AAR 依赖已删，
    //   proguard 补 keep），从引擎层修掉「寿命短」的三个真凶：
    //     ① **速度与寿命解耦**：新增 `Duration.getLifetime()`（= mInitialDuration，
    //        不吃速度因子）作寿命判据（isTimeOut/isOutside/layout/getAccurateLeft），
    //        滚动速度仍读 value（吃 factor）⇒ 调速不再改寿命。
    //     ② **计时器不再超前真实时间**：原库 syncTimer 每帧至少推进硬编码 16ms，
    //        90/120Hz 屏上 timer 持续超前（时钟比>1）⇒ 寿命被等比例烧短
    //        （120Hz 上 5.9s 只活约 2.9s 真实时间 —— 用户反馈「大概 2 秒就消失」）。
    //        改为按屏幕真实刷新率取帧间隔 + 超前时只按真实帧间隔推进。
    //     ③ 修两个库 bug：`DanmakuUtils.compare` 的 `obj1.hashCode() - obj1.hashCode()`
    //        笔误（同毫秒+同 index 弹幕被 TreeSet 静默丢弃）、`Duration.setFactor`
    //        的 `if (factor != f)` 守卫（先调速后 setValue 时 value 不重算）。
    //   · 新增引擎内诊断 `DFM-Diag`（2s 一条：timer/时钟比/取窗/scrollVal/scrollLife）。
    //   · ⚠️ v116 事后修正：115② 的「计时器超前」**不是**「2 秒就没」的主凶 ——
    //     用户切 60/120Hz 复测无效已证明；①③ 作为正确修复保留。
    // 116（本轮，v115 出包后用户实测「还是一样，60/120Hz 都只活 2 秒，长弹幕探个头就消失」）：
    //   真凶是 **DanmakuPositionSync 每 ~1.75 秒假 seek 一次**，与引擎无关：
    //   · 旧逻辑用「上次 seek 的位置 lastSeekSec」当对齐基准，而它**只在 seek 时更新**。
    //     正常播放时 now 每 250ms 前进 0.25s ⇒ 每约 1.75s 就超过 1.5s 阈值 ⇒ 硬 seekTo。
    //   · 而 DFM 的 seek 是「跳转」语义：`DrawTask.seek(pos)` 会把
    //     `mStartRenderTime = pos`，渲染器 `getActualTime() < startRenderTime` 的弹幕
    //     **永久跳过不画** ⇒ 每次假 seek 后所有在飞舞幕全部中途消失。
    //     每条弹幕最多活 ~1.75s（用户看到的「2 秒」）；长弹幕位移慢，1.75s 内只从
    //     右缘露出个头 ⇒ 「探了个头就消失」；与刷新率/速度设置全都无关。
    //   · 修法：对齐基准改为**引擎自己的计时器**（danmakuView.currentTime）——
    //     正常播放 drift≈0 永不 seek；只有真实跳变（拖动/卡顿/引擎计时器冻结）才纠正。
    //   · 教训：v112~v115 在 duration/lifetime/计时器上打转全砸，根因在集成层
    //     （seek 语义 + 错误的对账基准），不在引擎参数。详见 DanmakuOverlay.kt
    //     DanmakuPositionSync 文档与 2026-10-19.md v116 段。
    // 117（versionName 涨到 1.6.0；v116 经用户确认「弹幕正常了」后的一轮打磨）：
    //   〔A〕**竖屏播放器弹幕全挤在最上方**：mpv/GSY 竖屏下窗口铺满全屏、画面居中一条，
    //     而弹幕叠层跟着窗口铺满 ⇒ `AlignTopRetainer` 从**窗口顶部**往下 packing
    //     （topPos = lastItem.getBottom() + margin，isOutVerticalEdge 按 disp.getHeight()
    //     判溢出）⇒ 弹幕全落在画面上方的黑边/状态栏区域。
    //     ⇒ DanmakuOverlay 新增 `videoAspectProvider`：按视频宽高比算出居中画面矩形，
    //     把 DanmakuView 约束到它里面（offset+size，px 重载）；retainer 改为在画面
    //     条带内 packing，REAL 时长也改按画面宽度算。无黑边时矩形≈全屏自动回退。
    //     两个调用点：PlayerActivity 传 `player.getVideoOutAspect()`，
    //     GsyPlayerActivity 传 `activePlayer.currentVideoWidth/Height`。
    //   〔B〕**设置项文案截断**：「显示控件时同时显示系统状态栏」（14 字，加图标后
    //     maxLines=1 被省略号截断）⇒ 缩短为「显示控件时显示状态栏」，与相邻的
    //     「显示控件时显示导航栏」同长同构。
    //   〔C〕**关于-致谢补弹幕引擎**：DFM 自 v115 起源码内置、不再是 gradle 依赖，
    //     AboutLibraries 清单里不会出现 ⇒ 手动加一条 DanmakuFlameMaster 致谢
    //     （中英文 summary 各一条：i18n_ack_danmaku_summary）。
    //   〔D〕**弹幕面板开关错乱 / 「防止弹幕重叠」关了就打不开**（v117 出包前用户实测）：
    //     根因是 DanmakuSheetState 快照与偏好脱钩，两处：
    //       1. `setPreventOverlapping` 是全类唯一不调 `refreshSheet()` 的 setter
    //          ⇒ 点它偏好已改、面板 UI 停旧值（"关了再也打不开"）；之后碰任何一个
    //          会刷面板的控件（自动匹配/密度/滑杆…）旧值一次性追平，另一个开关
    //          跟着翻面（"开这个同时那个就会关掉"）。
    //       2. 面板打开时从不刷新 ⇒ 「设置-弹幕」页直接写偏好开了总开关+自动匹配，
    //          播放时弹幕正常加载，面板总开关却显示灭的（构造时默认快照 enabled=false）。
    //     ⇒ setPreventOverlapping 补 refreshSheet()；PlayerSheets 的 Sheets.Danmaku
    //       分支加 LaunchedEffect 打开即刷；refreshSheet() 转 public。
    //     另：关掉防重叠后弹幕允许互相覆盖是**设计行为**（换密度上限），叠在顶端
    //     是竖屏 packing 问题，由本条〔A〕修复。
    //   〔E〕**详情页分集卡片高度参差 + 「下载本季」不像按钮**（用户反馈）：
    //     ① EpisodeCard 标题 maxLines=2 ⇒ 一行标题的卡比两行矮一截，横向列表参差不齐。
    //        修法：标题按 bodySmall.lineHeight×2 固定占两行高（sp→dp 乘 fontScale，
    //        随系统字号缩放；lineHeight 缺省按 1.2×字号兜底），一行也占住位置。
    //     ② 「下载本季 X 集」原是一段带 clip 的文本，看着像正文链接 ⇒ 改成胶囊按钮
    //        （secondaryContainer 底 + 圆角 50% + Download 图标 + labelMedium）。
    //     另修 v117 编译回归：DanmakuOverlay 竖屏适配块缺 fillMaxSize import、
    //     offset/size 的 Int 参数不匹配 Dp 重载 ⇒ 改 Modifier.layout 做 px 精确定位。
    //
    // ────────────────────────────────────────────────────────────────────────
    // v118（1.6.1）—— 播放器点击回归 + 分集卡片显示 + 构建提速
    // -------------------------------------------------------------------------
    // 〔A〕⚠️⚠️ **弹幕层吞掉整屏触摸，点屏幕唤不出控制栏**（v117 竖屏适配引入的 P0 回归）。
    //     现象（用户实测，这条是定位的关键）：
    //       **弹幕还没渲染出来时点屏幕完全正常，弹幕一出来就怎么点都点不动了**。
    //     根因：弹幕层是 `binding.controls` 那棵 Compose 树里**最靠后（= 最上层）的
    //     全屏 `AndroidView`**。Compose 命中测试里兄弟节点按 z 序**上面那个先收事件**；
    //     而 `AndroidView` 的 LayoutNode 必挂 `pointerInteropFilter`（全屏尺寸的
    //     PointerInputModifier），DOWN 一到它就先接管 ⇒ 排在它后面的 `GestureHandler`
    //     收不到事件 ⇒ 单击永远走不到「显/隐控件」那条分支。
    //     ⚠️ v117 之前同样挂在最上层却没事，是因为那时自动匹配是坏的、弹幕平时根本
    //     进不了组合；v117 修好自动加载后它常驻，问题才暴露 —— 别再据此排除它。
    //     修法（**改分层，不赌事件传递**）：
    //       ① 弹幕层挪出控件树，独立成 `binding.danmaku` 这一 View 层，
    //          且在 XML 里声明在 `controls` **之前** ⇒ 在原生 View 体系的 z 序里
    //          它就**在控件下面**，触摸必然先给上层的 controls。
    //       ② 顺手把叠放修正成注释里一直写的「弹幕在画面之上、控制条之下」。
    //       ③ DanmakuView 外加 `InertTouchFrameLayout`，触摸在容器层就短路成 false
    //          ⇒ `pointerInteropFilter` 必然拿到 false。与 GSY 页的挂法统一。
    // 〔B〕**分集卡片把标题截断成一行**（用户对 v117 〔E〕①的反馈）：
    //     `height(两行)` 写死高度，算出来的高度比文字真正要的两行少一两个像素时
    //     第二行就被裁掉。改用 `heightIn(min=两行)`：一行标题照样占位、卡片等高，
    //     两行标题要多少给多少，两行都完整显示。
    // 〔C〕「下载本季 X 集」按钮按用户要求从右对齐改为**左对齐**（与上下行的 16dp
    //     起始边距对齐）。
    // 〔D〕**构建提速**（用户反馈「编译越来越慢」）：
    //     ① `org.gradle.workers.max=6`（物理核数）—— 之前命令行一直传
    //        `--max-workers=2`，把 6 核机器当 2 核用，这是慢的主因之一；
    //        ⚠️ 构建命令一律不要再传 --max-workers（会覆盖配置）。
    //     ② 配置缓存遇到不兼容时降级为 warn 而不是整构建失败
    //        （`org.gradle.unsafe.configuration-cache-problems=warn`）。
    //     ③ 复核 kapt→KSP：仓库里已无任何 kapt（只剩 `ksp(libs.room.compiler)`）。
    //     ④ 6G 堆 / 并行 GC / 构建缓存 / 配置缓存 / 并行 / VFS watch 早已开启。
    // 〔E〕去掉 v117 引入的 `BoxWithConstraints`：弹幕层容器尺寸改由 `onSizeChanged`
    //     拿（少一层 SubcomposeLayout，命中路径也更干净），几何计算一行没变。
    // ────────────────────────────────────────────────────────────────────────
    // v119（versionCode 119）—— **分集卡片真正等高**（用户对 v118〔B〕的反馈「还是有的高有的矮」）。
    //     卡高其实有**三个**变量，v118 只治了第一个，剩下两个漏了 ⇒ 照旧参差不齐：
    //       ① 标题 1 行 vs 2 行      → v118 的 `heightIn(min = 两行)` 已治；
    //       ② 时长行 `runTimeLabel()` 在 `RunTimeTicks` 缺失时返回 **null**
    //          ⇒ 整行塌掉，卡片矮一截（±20dp，这是最大的一个变量）；
    //       ③ 进度条只在「看过一部分」时才渲染 ⇒ 又是 ±9dp。
    //     ⚠️ 根因不是尺寸算错，是**卡高由「有没有内容」决定**：
    //        两个 `if (xxx != null)` 各自包一块，内容一缺高度就变。
    //     修法：②③ 合并进**同一行**并给它**固定高度**（缺内容渲染空串占位，位置不塌），
    //        进度条挪到时长右边做成 32dp（卡宽 150dp 塞不下一整行）。
    //        自此三处全部恒定，卡片张张等高，标题仍是两行完整显示不截断。
    // ────────────────────────────────────────────────────────────────────────
    // v120（versionCode 120）—— **「不喜欢视频管理」页删除确认改为按压保持式（press-and-hold）**。
    //     原二次确认要求手输「删除」二字；但删除入口来自侧滑手势（swipe-to-reveal）露出的按钮，
    //     属高误触路径，一击即过仍有风险。改为：在红色删除按钮上**持续按住**，进度条自左向右
    //     填充，达到 100%（按压时长阈值 2000ms，即持续按住 2 秒）才发起对 Emby 服务器端源文件的**物理删除
    //     （不可逆）**；任意时刻松手即中止并自动回退至 0%。以「按压时长阈值」替代字符输入，
    //     在保留二次确认防线的同时进一步压低不可逆数据损失概率。删除后仍以 Toast 汇总结果。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v121（versionCode 121，修复轮不涨名，versionName 仍为 1.6.1）—— **演员作品页收藏红心**。
    //     现象：演员作品页右上角红心永远置灰、状态读不到；导演作品页却正常。
    //     根因（用户服务端实测）：`/Persons?Ids=` 不被支持（恒返回空），
    //     `/Users/{uid}/Items/{personId}` 对部分人员卡满 30s 后回 HTTP 500 ⇒
    //     getPersonById 三条路径全败返回 null ⇒ 演员页 `?: return@LaunchedEffect` 直接退出，
    //     唯一可靠的「收藏列表法」压根没被执行；导演恰好走通单条读，所以看着正常。
    //     修法：① getPersonFavoriteState 把实测 54ms 且真值新鲜的
    //     `/Persons?IsFavorite=true` 列表法提到第一步，单条读降级为兜底；
    //     ② 演员页不再把「读收藏状态」挂在 loadPersonById 的非空返回值后面，并把它排在拉作品之前。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v122（versionCode 122，versionName 仍为 1.6.1）—— **演员 / 导演作品页：排序 + 页内搜索**。
    //     高产演员能有几百部作品，只能靠这两样在海里捞片。两者都是**纯本地、不发请求**：
    //     本页作品是进页面时一次性拉全的（loadPersonItems 翻页循环），所以本地过滤 / 重排零成本，
    //     而且「搜不到」不会因为分页漏页 —— 与收藏页那种「只搜到已翻到的页」不同。
    //     · 排序：名称 / 年份 / 评分 / 最新添加（与收藏页 FavoriteSort 同口径，
    //       名称走 SortName 而不是 Name，避免与服务端顺序打架）；选择落盘 embyPersonSort。
    //     · 搜索：匹配片名 + 原名（原名用于「用英文原名搜中文标题」），输入框清空键 + 空态回显搜索词。
    //     版式复用收藏页的 FavoriteSearchSortRow（左搜索框 + 右「当前排序」触发器 + 下拉带方向副标题）。
    //
    // v123（versionCode 123，versionName 仍为 1.6.1）—— **作品页排序改版 + 随机排序 + 修搜索闪封面**。
    //     · 排序改成**媒体库 / 首页那一套**：菜单里选中的那一项直接标出当前方向（↑ 升 / ↓ 降），
    //       再点一次已选中的项就反转方向，不再单列「升序 / 降序」两个选项（菜单短一半）；
    //       触发器上也带 ↑ / ↓，不看菜单就知道现在排的是什么方向。方向落盘 embyPersonSortAsc。
    //     · 新增**随机排序**：再点一次「随机」换一批。用固定种子洗牌（randomSeed），
    //       否则每次重组（敲一个搜索字都会重组）都重洗，列表会在手指底下乱跳。
    //     · 修「搜索时搜索框下面的封面闪一下」：① 空态提示改成叠在网格**上层**而不是替换网格，
    //       网格不再因「筛出 0 条」被整体卸载重建；② EmbyImage 首帧同步查一次内存缓存
    //       （EmbyImageLoader.peek），命中就直接上图，不再先闪一帧占位图标。
    // ────────────────────────────────────────────────────────────────────────
    //
    // v124（versionCode 124，versionName 仍为 1.6.1）—— 收藏页同款排序 + 回顶 + 排序键字段 + 再修闪封面。
    //     · 收藏页排序改成与作品页 / 媒体库同一套（↑↓ 箭头、再点反转方向、随机排序、方向落盘
    //       embyFavoritesSortAsc），空态提示同样改成叠在网格上层而不是替换网格。
    //     · 排序 / 随机切换后**滚动回第一条**（两页都加）：翻到第一百部再切排序，
    //       视口停在原处看到的完全是另一批内容，会让人以为「排序没生效」。
    //     · ⭐ 修「只有名称排序和随机排序有效」：年份 / 评分 / 添加时间这几个字段 Emby **默认
    //       不回传**（实测不带 Fields 时全是 null），而 ITEM_FIELDS 里也没有它们 ⇒ 本地排序的
    //       键值全是 null、稳定排序退化成原顺序。新增 ITEM_FIELDS_WITH_SORT_KEYS 供
    //       「要本地排序」的列表（收藏、作品页）索取这些字段。
    //       排序键为 null 的条目改为**沉底**（不再当 0 处理，否则升序时全顶在最前面）。
    //     · 再修「搜索时封面一闪而过」：produceState 的 state 不随 key 重建 ⇒ Lazy 列表槽位
    //       被复用给另一个条目时，会先画出**上一个条目的封面**再换（真正的“一闪而过”）。
    //       key 变化时立刻把值换成新 url 的缓存快照；占位图标再给 100ms 宽限期，
    //       缓存 / 磁盘命中时一次都不闪。
    // ────────────────────────────────────────────────────────────────────────
    // v125（versionCode 125，versionName 仍为 1.6.1）—— 修「一进收藏页就弹 没有匹配「」的收藏」。
    //     现象：冷启动进收藏页（上次停在演员 / 类型 / 工作室 tab）提示**空搜索词**的「没有匹配」，
    //     网格也是空的。不是「tab 没恢复」—— 恰恰是恢复到非「影片」tab 才暴露出来。
    //     根因：`remember(items, searchQuery)` 拿 items 当 key，而这三份列表是
    //     mutableStateListOf —— **对象实例永远不变**，内容从空变成有数据时 key 没变 ⇒
    //     缓存死在首次算出的空列表。影片 tab 的 PagedList.items 每次都是新 List 实例，
    //     所以同一个 bug 表现成「只有某个 tab 坏」。
    //     修法：三份列表改成 mutableStateOf<List<...>>（整体替换，与 PagedList / 作品页统一）；
    //     空态提示再加一道 `searchQuery.isNotBlank()` 闸门，杜绝「空词说没匹配」。
    // ────────────────────────────────────────────────────────────────────────
    // v126（versionCode 126，versionName 仍为 1.6.1）—— 注释瘦身（无功能改动）。
    //     · 清理源码里冗长 / AI 味浓烈的注释（版本考古、过程叙事、复述代码、⚠️ 小作文），
    //       保留工程化内容（真坑警告、TODO/FIXME、许可证头、公开 API 文档）。
    //     · 另修 EmbySkeleton.kt 的混合编码缺陷（KDoc 里混了一段 GBK 字节）。
    //     · 已核验：58 个文件剥离注释后与改动前逐字节一致，代码零差异。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v127（versionCode 127，versionName 仍为 1.6.1）—— 三项用户反馈。
    //     · 媒体库「随机排序 + 下拉刷新后停在列表中间」：`scrollToItem(0)` 会把归位落在
    //       **旧数据**上执行完，新数据落位时 LazyGrid 又按 `lastKnownFirstItemKey` 把原来
    //       那屏的条目重新定位到它在新顺序里的位置（随机排序整副牌重洗，甩到中段）。
    //       4 处改用 `requestScrollToItem(0)`（挂到下一次 measure + 丢弃旧锚点 key）。
    //     · 媒体库「文件夹里的『全部』不穿透」：`isFolderDive + ALL` 原本走「内容原样」
    //       不递归，只铺这一层的 4 个目录。改为递归（Emby `Recursive=true` 一次请求返回
    //       整棵子树），同时用 `ExcludeItemTypes` + 本地过滤排掉容器本身，避免
    //       「4 个文件夹 + 它们下面几百个视频」混排。
    //     · 播放器「Emby 网络播放直接闪退」：403 / 404 死链交给 libmpv 会在 **native 层**
    //       崩掉（整个 App 消失，崩溃页都出不来）。改为进播放页先探测一次地址
    //       （`EmbyClient.probeStreamUrl`，Range 探针 2.5s 超时），明确不可播就**不调
    //       playFile**、改弹错误卡片；超时 / 网络异常仍照旧播放。加载层同时补了文字提示。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v128（versionCode 128，versionName 仍为 1.6.1）—— 播放前探测「零额外请求」返工。
    //     用户指出：v127 在播放页起播前多打了一次 `Range: bytes=0-0`，网盘 / CDN 有风控，
    //     这条请求等于每次起播都多一次连接。返工原则是**一次都不新增**。
    //     · 判定合并进已有的预解析请求：`EmbyClient.resolveStreamUrl` 本来就会发同样一发
    //       （跟 302 拿直链），以前只丢掉了 `resp.code`。现在改成返回 `StreamProbe`
    //       （Ok / Denied / Unknown），401·403·404·410 判死并**立即返回不重试**
    //       （重试注定还是 4xx，只会多打一次 CDN）。
    //     · 顺带修掉一处原本就存在的浪费：单片播放路径以前**不管容器是不是原盘**都会为
    //       「ISO 探测」发一次 302 解析（请求在 `prepareRemoteIso` 的容器预筛之前）。
    //       现在先按容器名筛（`mayBeIsoContainer`），普通 mkv / mp4 起播**零请求**，
    //       只有 iso / strm / 容器未知时才发 —— 而 strm 恰好是最需要判死链的一类。
    //     · 播放页起播不再探测（`startPlayback` 直接 playFile）；判定结果由 Emby 侧经
    //       `play_error` extra 带进播放页显示成错误卡片。探测能力只保留给「重试」
    //       （`retryPlayback`，用户主动触发最多 1 次）。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v129（versionCode 129，versionName 仍为 1.6.1）—— Cine 界面 M2 + M3（媒体页）。
    //     M1 只重做了首页，其余四个 tab 全回落 Classic。这一版把「媒体」相关的页面
    //     全部换成 Cine：「首页 → 媒体库 → 详情 → 播放」主流程全程新界面。
    //     · 新增 `CineRoutes.kt`：在 `MainActivity` 的 `entryProvider` 里做渲染分流，
    //       **只登记已重做的路由**，其余原样 `route.Content()` 回落 —— 这是分期发版的根。
    //     · 媒体库（`ui/cine/library`）：分类 Chip（全部 / 类型 / 收藏）+ 统计与排序行 +
    //       2 列海报流 / 列表模式 + 分页 + 文件夹下钻 + 长按操作单。
    //     · 详情（`ui/cine/detail`）：Backdrop（屏高 45%）+ 上滑信息面板（压 18dp、
    //       上沿 26dp）→ 标题 / 元信息 / 角标 / 评分（tertiary）/ 播放与续播 /
    //       收藏 / 简介 / 演职员 / 按季分集 / 相似推荐。
    //     · 收藏 / 历史（`ui/cine/list`）：影片与演员两栏收藏、历史海报墙带进度。
    //     · token 补 `secondaryBarHeight`、`pageBarTitle`、`detailScrim`、`ratingAccent`。
    //     · 本地 / 网络仍回落 Classic：它们是文件系统页面（连接表单、协议浏览），
    //       重画收益低于风险，按方案第 12 类处理。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v130（versionCode 130，versionName 仍为 1.6.1）—— v129 详情页崩溃修复。
    //     现象：Cine 模式下点开任何条目，详情页第一帧就闪退。
    //     堆栈：`IllegalStateException: CineColors 未提供：Cine 组件必须包在 CineTheme { } 内`，
    //     帧上依次是 `CineRoute → CineDetailScreen`。
    //     真因：`CineTheme` 在 `MainScreen` 里**只包住了底部 tab 的 `CineRoot`**；
    //     详情页 / 媒体库页是独立导航 entry，由 `NavDisplay` 直接渲染，不在 `CineRoot` 子树内，
    //     所以拿不到 `LocalCineColors` / `LocalCineTypography` / `LocalCineSpacing`。
    //     修法：把 `CineTheme` 收进 `CineRoute` 的每个 Cine 分支（路由表是唯一渲染入口，
    //     以后新增 Cine 页也自动带上主题）；Classic 回落分支**不包**主题，保持原字阶。
    //     · 媒体库页同一个坑（同样走 `CineRoute`），一并修好。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v131（versionCode 131，versionName 仍为 1.6.1）—— 单击进详情 + 玻璃长按菜单。
    //     用户要求：保留 Cine 的玻璃质感，把老 UI 的长按弹窗以玻璃形式移植过来；
    //     单击改为进详情页，不再直接播放。**老 UI 一个文件都不动**（只新增 cine 文件与文案）。
    //     · 新增 `ui/cine/actions/CineActionSheet.kt`：玻璃底 ModalBottomSheet
    //       （containerColor = glassSurface + 顶角 26dp + 自绘拖拽条），头部是
    //       「缩略图 + 标题 + 元信息」，动作按「播放 / 收藏与状态 / 相关 / 维护 / 危险」分组；
    //       二级表单（刮削 / 刷新 / 编辑元数据 / 编辑图片）直接复用 Classic 的四个公开对话框，
    //       删除保留居中确认框（不可逆操作需要阻断式确认）。
    //     · 状态与渲染分离：`CineActionSheetState`（页面 remember 一份）+ `CineActionSheetHost`。
    //     · 接线：首页「最新加入 / 随便看看」、媒体库（网格 + 列表）、收藏、历史 ——
    //       单击一律进详情，长按弹菜单；文件夹单击仍是下钻。
    //     · 继续观看（16:9 卡）例外：单击=续播（这一行的意义就是接着看），详情走长按菜单。
    //     · `CineMediaListRow` 之前把 `onLongClick` 收下了却没用（只挂了 clickable），
    //       这版改 combinedClickable，列表模式长按才真的出菜单。
    //     · 写服务器的动作统一挂 `viewModel.viewModelScope`（菜单关掉界面作用域就没了，
    //       用 rememberCoroutineScope 会把「服务端已生效」误报成失败）。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v132（versionCode 132，versionName 仍为 1.6.1）—— Cine 观感对齐设计稿。
    //     用户反馈：真机上「跟设计稿感觉差很大」，点名「配色和氛围不对」+「排版密度和字号」。
    //     逐条比对 docs/design/ui-2.0-mockup.html 的 CSS 后发现三处**实打实的缺失**：
    //     1) 玻璃没有模糊。设计稿 `.dock{backdrop-filter:blur(22px) saturate(1.5)}`，
    //        全稿共 13 处 backdrop-filter；v126~v131 只做了半透明色 + 1dp 描边，
    //        Compose 没有 backdrop-filter 等价物，于是「玻璃」退化成一条色带。
    //        → 引入 `dev.chrisbanes.haze:haze:1.7.3`（**只被 ui/cine 使用**），
    //          新增 `ui/cine/components/CineGlass.kt`：`Modifier.cineGlass(shape, elevation, blur, tint)`
    //          = Haze 真模糊 + 投影 + 顶边渐隐高光 + 1dp 描边，一处实现、全局复用。
    //          ⚠️ 2.x 把 API 重写成 HazeEffectFactory/HazeInput，调用方要实现渲染器，故停在 1.7.3。
    //     2) 没有投影。设计稿 Dock 是 `0 14px 34px rgba(0,0,0,.42)` + `0 1px 0 rgba(255,255,255,.05) inset`，
    //        折叠顶栏 `0 8px 26px`，主按钮 `0 8px 22px`。v131 的 Dock / Rail / 顶栏 / 搜索胶囊
    //        **一个 elevation 都没有**，所以浮层是「贴」在内容上的。
    //     3) 配色被动态取色污染。Cine 之前完全从 colorScheme 派生，动态取色会把 surface
    //        染成壁纸色、且把 surface 与 surfaceContainer 的明度差压平 ——
    //        设计稿「近黑底 + 四档容器」的质感直接消失。现在 `CineTheme` 局部提供
    //        `cineColorScheme()`：中性阶梯取设计稿定值（#0D1014 / #12161C / #171D25 / #1E252F…），
    //        **primary / tertiary / error 仍跟随用户主题**。回落 Classic 的分支不包主题，
    //        老 UI 一个像素不变。
    //     · 排版密度按设计稿逐项校正：搜索胶囊 40→44dp、Dock 选中文字 12.5→13sp、
    //       Rail 间距 4→6dp 且项高 62dp、Hero 主按钮补 8dp 投影。
    //     · 折叠顶栏从「满宽贴边栏」改成设计稿的**浮起 18dp 圆角条**（左右 14dp、`0 8 26` 投影）。
    //
    //  ── v133 ──────────────────────────────────────────────────────────────
    //     · 侧边抽屉（CineDrawer）：老 UI AppBar 里的下载 / 离线 / 直播 / 播放列表 /
    //       猜你喜欢 / 合集 / Emby 维护 / 设置全部收进玻璃抽屉，首页顶栏左上角菜单图标弹出。
    //       下载项带活跃任务角标（与 Classic 顶栏同一份任务队列）。顶栏只留「菜单 + 搜索」。
    //
    //  ── v134 ──────────────────────────────────────────────────────────────
    //     · 详情页版式重做（CineDetailHero / CineEpisodeRail）：剧照底部渐隐融入底色、
    //       去掉 26dp 圆角纸片；标题（ClearLogo 优先 / 退文字）、评分+分级、技术规格、
    //       类型行全部居中；主按钮改「反相实心全宽胶囊」（onSurface 底 + 内高光 + 投影）；
    //       已看/收藏降为两个居中玻璃描边圆钮；简介 3 行。
    //     · 技术规格行新增数据源：MediaSources 的帧率 / 文件大小 / SDR 兜底，PremiereDate 格式化。
    //     · 分集区重做：季下拉 + 正/倒序切换 + 集号胶囊条（自动滚到续播集）+
    //       横滑 16:9 大卡（描边 / 进度条 / 已看角标）。替代原竖向长列表（376 集滑不动）。
    //     · 详情页「更多」补齐 Classic 全部功能：下载（含状态/暂停/继续）、标记为不喜欢、
    //       外部播放器，复用 CineActionSheetHost（fromDetail 隐藏「详情」项）。
    //     · 投屏搬到详情页：Hero 第三颗玻璃圆钮（Cast），抽屉是新写的 CineCastSheet
    //       （半透明玻璃面板 + 压暗 scrim），状态与动作共用 DlnaCastManager 单例。
    //
    //  ── v135（versionCode 135，versionName 涨到 1.6.3）────────────────────
    //     · 详情页「更多」菜单**文字颜色不齐**：收藏 / 标记为不喜欢 在未激活时
    //       把 `onSurfaceVariant` 当 tint 传下去，而 tint 是「文字 + 图标」共用的一档色，
    //       于是这两行的字比别的行灰一档。改成未激活传 null（文字回到 onSurface，
    //       只有图标自己降一档）。
    //     · 本地 / 网络 两个 tab 上浮起的 Dock **没有模糊**：这两个 tab 仍是 Classic
    //       整页实现，不会把自己标成 Haze 模糊源，玻璃层取不到底就退化成半透明平涂。
    //       在 CineRoot 里用 CineHazeBacked 给回落页补一层 cineHazeSource，老页面零改动。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v136（versionCode 136，versionName 涨到 1.6.4）：Cine 第三阶段，六个页面全部迁完 ──
    //     · 演员 / 导演作品页 → `CinePersonScreen`：玻璃顶栏 + 头像圆章 + 类型/身份两行
    //       Chip + 排序抽屉（名称/年份/评分/最新/随机，再点反转）；收藏红心仍走
    //       `loadPersonFavoriteState` 的三层兜底，数据口径零改动。
    //     · 直播电视 → `CineLiveTvScreen` + `CineLiveTvGuideScreen`：频道瓦片（16:9 台标 +
    //       频道号 + 右上角节目单圆钮）、24 小时节目单按「今天/明天」分组、正在播出
    //       带主色底与细进度条，「现在」每 30 秒自走一步。
    //     · 下载管理 → `CineDownloadScreen`：玻璃任务卡 + 自绘进度条（未知总量走来回扫），
    //       暂停/继续/置顶/取消/清除已完成与 Classic 同一套 `EmbyDownloadViewModel`。
    //     · 服务器管理 → `CineServerManageScreen`：玻璃卡 + 三态状态徽章 + 玻璃上划表单，
    //       保留「添加时先登录成功才落库」与「加用户锁地址」两道闸门。
    //     · 本地 → `CineLocalScreen`：相册视图改 Cine 文件夹瓦片/行（新增计数角标、搜索、
    //       排序抽屉、网格/列表切换、长按隐藏文件夹）；树形文件管理器模式整页沿用 Classic
    //       （另一套导航范式），外套一层模糊源。Classic FAB 的「打开文件/最近播放/打开链接」
    //       收进顶栏「更多」抽屉。
    //     · 网络 → `CineNetworkScreen`：直链面板 + 收藏目录横排卡 + 连接卡（协议徽标/状态/
    //       连接·断开·置顶·编辑·删除）；目录浏览仍走 `NetworkBrowserScreen`（协议栈不动）。
    //     · `CineRoutes` 现在登记 7 条路由：详情 / 媒体库 / 演员作品 / 直播列表 / 节目单 /
    //       下载 / 服务器管理。回落只剩合集、播放列表、发现、离线、照片、网络目录浏览。
    //     · 新增共享组件 `components/CineFileTiles.kt`（玻璃面板 / 图下标题瓦片 / 横排行 /
    //       胶囊搜索框 / Dock 占位），四个非 Emby 页面共用，不再各写一套。
    //     ⚠️ 坑记录：`ui/cine/**` 这种写法在 KDoc 里会**再开一层块注释**（Kotlin 块注释可
    //        嵌套）⇒ 报「Syntax error: Unclosed comment」在文件末尾，连带该文件所有符号
    //        Unresolved。注释里不要出现 `/**`。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v137（versionCode 137，versionName 涨到 1.6.5）：网络位置随机排序回顶 ─────────
    //     · 用户：「网络位置随机排序下拉又出现那个 item(0) 的问题了」。v127 的
    //       `requestScrollToItem(0)` 只补了 `EmbyLibraryScreen`，网络目录浏览页
    //       （`NetworkBrowserScreen`）还留着 `scrollToItem(0)` ⇒ 切随机 / 换一批
    //       之后画面停在列表中间（同一类 LazyGrid 按 key 重锚定）。
    //     · 随机排序下**下拉刷新**从来没有回顶：`loadFiles` 只换了随机种子（重洗
    //       整副牌），滚动位置原样保留。现在新列表落地之后给排序计数 +1，UI 用
    //       `requestScrollToItem(0)` 回顶（信号必须在数据落地之后发，否则定位请求
    //       落在旧列表上、随后又被 key 锚回中段）。
    //     · 顺手修 Cine 演员作品页同款：`CinePersonScreen` 的排序 effect 也是
    //       `scrollToItem(0)`，切随机同样停在中段。
    // ────────────────────────────────────────────────────────────────────────
    // v138 / 1.6.6
    // 网络位置 → 视界流播放（两个 UI 都有入口）
    //   · 新增 `NetworkFeedLauncher`：递归抽片 + 地址解析，与主播放器队列共用
    //     `NetworkVideoUriBuilder`（原 `playVideos` 内联的三分支提取出来，不留两份）。
    //   · 经典：连接卡 ⋮ 菜单加「视界流播放」；目录浏览页 ⋮ 菜单加「视界流播放」。
    //     新 UI：Cine 连接卡动作行加一枚视界流图标（Cine 卡没有 ⋮ 菜单）。
    //   · ⋮ 菜单加勾选项「穿透子文件夹」（`networkRandomDrillDown`，默认关）——
    //     同时作用于「随机播放视频」与「视界流播放」，只影响网络模块。
    //   · 数量沿用统一的 `randomPlayCount`，不新增配置项。
    //   · 网盘视界流不绑 Emby 条目（libraryId = null）⇒ 收藏 / 不喜欢按钮不显示
    //     （`FeedViewModel.embyBound`），点了必然失败的按钮不该摆着。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v141（versionCode 141，versionName 涨到 1.6.8）──────────────────────
    //     视界流（仿抖音竖屏连播，ExoPlayer 多实例版）解码能力增强 ——
    //     用户报「有些视频无法播放，或者黑屏但有声音」。两类失败分开治：
    //     · 黑屏有声（硬解建得起来但一帧都不吐：AVI 里的 Xvid/DivX、部分 10bit
    //       HEVC）**不会报错**，旧版只能永远转圈。新增判据
    //       `ExoPlayerPool.detectNoVideoStall`：`STATE_READY` + 位置已过 4 秒 +
    //       零帧上屏 ⇒ 判定视频轨出不了画面（判据不含 BUFFERING，网络慢不误伤）。
    //     · 无法播放（`DECODER_INIT_FAILED` 等）根因是 media3 的
    //       `enableDecoderFallback` **默认 false** —— 首选解码器（通常硬解）建不起来
    //       就直接抛错，列表里后面的候选（含软解）从没被试过。
    //     · 三级兜底链：① 打开解码器回退，逐候选试；② 仍失败就
    //       `SoftwareOnlyCodecSelector` 只准软解重建一次（`beginSoftwareRetry`，
    //       同一 index 只放行一次，避免无限重建把画面刷成闪屏）；③ 软解也不行，
    //       或容器本就不认识（wmv/asf/rmvb —— ExoPlayer 自带解复用器就那几个），
    //       换 mpv 内核续播（`VerticalFeedActivity.switchToMpv`）。
    //     · mpv 兜底**不跳出视界流**（用户明确要求：不要用播放页那套 UI）。做法是在
    //       当前条上叠一层 mpv 的画面（`FeedMpvEngine` + `view_feed_mpv.xml`），控件
    //       仍由 FeedScreen 画 —— 界面与走 ExoPlayer 时一模一样。三条硬约束：
    //       ① 画面层排在 Pager 之后、FeedScreen 之前（画面盖 Pager、控件盖画面）；
    //       ② 根容器 `InertTouchFrameLayout` 短路触摸（全屏 AndroidView 会吃掉 DOWN，
    //          翻页/音量亮度/单击唤控件全废）；③ `playFile` 必须等 Surface 有效
    //          （`pump()` 在心跳里轮询），否则 vo 建不起来 ⇒ 有声音黑屏。
    //       mpv 是进程级单例 ⇒ 只服务当前这一条：滑走 `stop()`、滑回重新 `play` 并
    //       seek 回原位，其余条目照旧走 ExoPlayer；该条在池里被标记 skipped 并释放实例。
    //     · 错误卡片补第二颗按钮「用 mpv 播放」（`FeedPlayerController.playInMpv`）：
    //       自动兜底只覆盖解码类失败，网络类失败仍由用户自己决定换不换内核。
    //     · 错误文案按失败原因分开：容器不认识 / 没有该编码解码器 / 规格超能力 /
    //       网络连不上 / 服务器拒绝，不再一律「无法播放：错误码」。
    //     · 随机播放入口同样卡（用户反馈）：那 5 个入口原先完全不探直链，播放器拿着
    //       原始地址直接撞服务端 probe。新增 `launchRandomPlayback`，起播前只探**首条**、
    //       一次、2 秒硬预算（`RANDOM_PREWARM_BUDGET_MS`），超时按原地址起播。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v142（versionCode 142，versionName 涨到 1.6.9）—— 三项真机反馈 ────────
    //     ① 视界流快滑时「视频已经在放、加载圈还没消失」：
    //        撤圈判据原先按 `viewModel.index` 读帧账本，而快滑时它落后于 Pager 当前页
    //        （要等 settledPage 回填）⇒ 读到相邻页的 false。改成读
    //        `ExoPlayerPool.activeFrameVisible()`（= Pager 当前页），并每 250ms 重算
    //        一次（不再「一旦置真就不回头」），任何一处把 buffered 写错下一拍自愈。
    //        翻页瞬间给 400ms 宽限（`LOADING_GRACE_MS`），避免圈闪一下。
    //     ② 随机播放的请求量（用户担心网盘 CDN 风控：Emby 只存 .strm，真实文件在网盘）：
    //        口径定死为「**客户端不跟 302**」—— 凡是跟随 302 的请求都等于往 CDN 打一次。
    //        起播前只预热首条、只发一次、2 秒硬预算，走新增的 `EmbyClient.warmStream`
    //        （`followRedirects=false`，请求只到自家 Emby 服务器），因此随机入口
    //        客户端对 CDN 的请求数 = **0**；真正的 CDN 请求只有播放那一次。
    //        也不再用它产出 `directUrls`（预解析会变成「解析一次 + 播放一次」两次 CDN 命中）。
    //     ③ 播放页「切到下一个视频还是卡住」：卡的是服务端还没 probe 过那条 strm。
    //        新增 `EmbyPlaybackReporter.warmNextItem`：当前这条放起来 6 秒后，把
    //        **下一条**预热掉（切集被轮询识别到时同理预热再下一条）。三条硬约束 ——
    //        只预热下一条、单槽串行（上一个没回来不起新的）、不跟 302（不碰 CDN）。
    //        它不增加 CDN 总量，只是把「切过去才发生的那次服务端 probe」提前到当前这条
    //        还在播的时候；请求数因此恒等于「条目数 × 1」，不存在并发风暴。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v140（versionCode 140，修复轮不涨名，versionName 仍为 1.6.7）──────────
    //     strm + wmv「第一次点播放一直卡在加载中，退出重进详情页才好」。
    //     · 根因：属**服务端首次 probe**。条目还没有媒体信息时（详情页什么都不显示），
    //       `play()` 会为容器 `strm`（或容器未知）先发一次 302 预解析
    //       （`EmbyClient.resolveStreamUrl`），而这次请求会让 Emby 当场去读远端
    //       wmv、把大小/时长写库 —— 一次能挂到分钟级。播放器要等它返回才被拉起，
    //       于是「一直卡在加载中」；返回重进时服务端 probe 已完成、媒体信息补上，
    //       请求秒回 ⇒「立马就能播」。用户实测印证：第一次播完，详情页信息就更新了。
    //     · 修法：起播路径上的两道网各加硬预算 —— 302 预解析单次 2 秒
    //       （`STREAM_PROBE_CALL_TIMEOUT_MS`，且只发一次不重试：慢路径重试只会
    //       把等待翻倍）；远程 ISO 探测总计 2.5 秒（`ISO_PROBE_BUDGET_MS`）。
    //       超时一律按「探不出来」放行，地址原样交给 mpv，让它自己跟 302。
    //       4xx 死链仍在百毫秒内判定，判死能力不受影响。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v143（versionCode 143，versionName 涨到 1.6.10）—— 视界流 mpv 兜底黑屏 ──
    //     用户报「视界流切到 mpv 兜底也是黑屏加载中」。反汇编 AAR 定位到根因：
    //     `BaseMPVView.playFile()` 的实现只有 `this.filePath = path` 一句，真正的
    //     `command("loadfile", …)` 写在 `surfaceCreated()` 里，且读一次就清空 ——
    //     即**只有在 Surface 还没创建时调用才有效**。我们的画面层切到 mpv 时早 attach
    //     过了（滑回来、重载都是同一层）⇒ 走的是「只存路径、永远不加载」的死分支，
    //     mpv 侧没有 path / 没有 duration / 没有画面 = 黑屏 + 一直加载。
    //     修法：一律改用 `MPVLib.command(arrayOf("loadfile", url, "replace"))`，
    //     由 `FeedMpvEngine.pump()` 在 `holder.surface.isValid` 后执行。
    //     同批修掉的第二个坑：`surfaceDestroyed()` 会把 `vo` 置成 `null`，而只有
    //     「没有待加载文件」时 `surfaceCreated()` 才会恢复它 —— 我们总带着待加载文件，
    //     于是重挂载后 `vo=null`（有声音、黑屏）。现在建层时记下 `initOptions` 选的
    //     vo，每次 `pump()` 前核对并 `setVo()` 恢复。
    //     另：Toast / 错误文案统一改成书面语（「内置内核解不了」「吐不出帧」这类去掉）。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    //  ── v144（versionCode 144，修复轮不涨名，versionName 仍为 1.6.10）—— 关于页卡片文字看不清 ──
    //     用户报「关于页面 app 名称那张卡片好看是好看，就是有时候字体会看不清」
    //     （要求保留流动渐变效果，只让字更清晰）。根因在配色口径上：
    //     卡片底色原先是 `primaryContainer → tertiaryContainer` 的**等权径向渐变**，
    //     文字却统一用 `onPrimaryContainer` —— 而「on 色」只保证在**自己的**容器色上
    //     有对比度，光斑荡到文字区时底色跑进 tertiaryContainer 的色域，对比度就掉下来。
    //     浅色主题 + 动态取色（壁纸取色）下两个容器色的明度差更大 ⇒ 「有时清楚有时糊」。
    //     另有一个与密度相关的隐性因素：`radius = 800f` 是**固定像素**，不随屏宽/密度走，
    //     同一套色在不同机器上的分布完全不同（低密度屏接近纯色、高密度屏只剩一小块亮斑）。
    //     改法（`AboutScreen`）：底色钉死在 `primaryContainer`，tertiary 只按 42% 混进
    //     中心光斑（`lerp`），且渐变到 55% 处已回落基色；半径改成 `size.maxDimension * 0.9f`。
    //     文字仍是 `onPrimaryContainer`，但底色每一处都在它的对比度保证范围内；顺带把
    //     副标题 / 版本行 / 设备信息的 alpha 提了一档（0.9→0.95、0.85→0.92 / 0.9）。
    // ────────────────────────────────────────────────────────────────────────
    //     （用户明确「小改动不要升版本号」⇒ 本轮只涨 versionCode，versionName 不动）。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v145（versionCode 145，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     两件事。
    //     〔A〕关于页卡片「字清晰了但显廉价」的返工：v144 把光斑压成基色、55% 就回落，
    //        整卡接近纯色 —— 可读性有了，层次没了。这一版把颜色还回去（光斑中心直接用
    //        `tertiaryContainer`，半径 1.05×maxDimension），可读性改由三层来保证：
    //        ① 文字区一层基色径向柔光（`AboutCardScrim`，alpha 0.62）；
    //        ② 顶部柔光（白 16% → 透明，到 55% 高度）—— 玻璃质感靠这一层，纯渐变只是色块；
    //        ③ 1dp 上亮下暗的内描边（白 20% → 2%），把卡片从背景里托起来。
    //        文字层级重新拉开：标题 100% / 英文名 88% / 版本 82% / 设备信息 85%。
    //     〔B〕Emby 主 / 备服务器自动接管（`EmbyFailoverController`）：
    //        · 每台服务器可指定一台备用（A→B→C 天然成链，最多 3 跳）；
    //        · 全局开关 + 状态行（Classic 与 Cine 两个管理页都有）；
    //        · 判据 = 「一条真实 API 请求重试用尽仍失败」+「一次轻量探活也失败」，
    //          两者都成立才切换 —— 单次超时、图片/拉流失败都不算（图片与 Videos/Audio
    //          路径在 EmbyHttp 里被显式排除，那些失败多半是网盘 CDN 的事）；
    //        · 降级后每 20 秒探一次原主，恢复即切回；
    //        · **不影响手动切换**：自动切换只改内存里的当前服务器、不写
    //          `emby_session/current_server_id`（重启仍回用户选的那台），
    //          用户手动点选会立刻清掉降级态并停掉自动切回；
    //        · 落盘全在独立的 `emby_failover` 偏好里，不动 Room 表 ⇒ 零迁移。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v146（versionCode 146，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     Emby 服务器管理页「右下角 FAB 压住最后一张卡片的按钮」。
    //     根因：Scaffold 的 FAB 是浮在内容之上的（**不占** innerPadding），
    //     而列表 contentPadding 只给了 16dp ⇒ 滚到底时最后一张卡片右侧的
    //     「备用 / 更多」按钮正好躺在 FAB 底下，且已经到底、滚不开 ⇒ 死区。
    //     修法：底部留白提到 96dp（FAB 56 + Scaffold 底边距 16 + 卡片间距 12 + 余量），
    //     与「聚合库管理」页既有口径一致。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v147（versionCode 147，功能轮不涨名，versionName 仍为 1.6.10）──────
    //     「同一台 Emby 配两个入口」（家里内网 + 外面 frp 公网），自动择优。
    //     · 数据：第二地址落独立偏好 `emby_endpoints`（不动 Room 表 ——
    //       该库末端挂 fallbackToDestructiveMigration，迁移写错就是整库重建）；
    //     · 判据：**不用读 WiFi 名字**（API 29+ 要定位权限、还限流，且「连着家里
    //       WiFi」不等于内网那台可达），改成网络一变就**并发探活两个地址、谁先通走谁**；
    //     · 时机：只在网络变化 / 切服务器 / 请求失败时重估，请求路径上零开销；
    //     · 收口：EmbyClient 里 11 处 hostUrl 统一走 EmbyEndpoints.hostUrl()，
    //       API / 图片 / 视频流 / 字幕 / 下载全部跟着生效地址走；
    //     · 分层（关键）：地址切换 ≠ 换服务器。有第二地址时先让地址层自救，
    //       两个入口都不通才算这台有问题、才交给 v145 的主备接管；
    //       失败上报的 host 比对也改成「命中任一入口」，否则走第二地址时主备静默失效。
    //     · UI：Classic / Cine 两套服务器卡片各加一个入口按钮 + 「当前入口」一行。
    //       两个图标语义分开：「换到另一台服务器」vs「同一台的另一条线路」；
    //       服务器不足两台时备用那套（按钮 + 「未设置备用服务器」提示）整块隐藏，
    //       否则单机用户点开会看到一个没有任何候选的空面板。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v148（versionCode 148，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     视界流「切下一条时画面缩一下」。
    //     根因：相邻页是「prepared 但没有解码器」的状态（池子刻意如此，省 MediaCodec），
    //     而**没有解码器就没有 onVideoSizeChanged** ⇒ 这一页拿不到宽高比，
    //     applyVideoLayout 无从下手，TextureView 一直停在 XML 的 match_parent 满屏。
    //     用户滑过半、playWhenReady 打开后才创建解码器，宽高比这时才到，
    //     于是「满屏 → 等比 contain」的矩形改写正好落在滑动过程中。
    //     修法：每页画面加一层黑遮罩 feedVeil，等 frameOnScreen 记账
    //     （帧真的画到 TextureView 上）才淡出 —— 几何重算全程在遮罩背后发生。
    //     ⚠️ 遮罩必须是独立的普通 View，不能用 TextureView 的 alpha/visibility：
    //        那样它不再走绘制流程，onSurfaceTextureUpdated 不回调，
    //        「画面好了」的判据会永远等不到，加载圈直接锁死。
    //     复查点：releaseSlot / SurfaceTexture 重建都会 veilUp 重新盖上，
    //     因为那之后画面要重新出帧，期间同样会有一次几何重算。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v149（versionCode 149，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     关于页卡片「中间嵌了一块方矩形」（用户反馈：v145 改完更丑了）。
    //     根因在 PreferenceCard 的内部结构：`Card { Column(padding(vertical = 8.dp)) }`
    //     —— 它给内容额外套了 8dp 的上下内边距。v145 把渐变画在内容里的 Box 上，
    //     那个 Box 于是比卡片上下各小 8dp、左右却等宽；而 drawRoundRect(28.dp)
    //     画的圆角矩形与卡片圆角错开 8dp ⇒ 卡片上下各露一条 surfaceContainer 灰带、
    //     左右是月牙形灰边。观感 = 「一张灰卡里嵌了一块上下有边的方矩形」。
    //     修法：这张卡不再借用 PreferenceCard，自己的裁切 / 底色 / 渐变 / 内边距
    //     绑在同一节点上（fillMaxWidth → padding(h16,v8) → clip(28dp) →
    //     background → drawWithCache → padding(16)），边和角天然重合。
    //     顺带：文字护罩 AboutCardScrim 从独立子 Box 合并进同一个 drawWithCache ——
    //     原来它匹配的是内容区（比卡片四周各小 16dp），护罩中心与半径都跟着偏。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v150（versionCode 150，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     「不喜欢」标记退 App 重进就没了（用户反馈）。
    //     数据本来就落 Room（disliked_media，复合主键 serverId+itemId），
    //     但写路径有两个洞，都会让库里的记录反过来被抹掉：
    //     ① 写入是 `deleteAll() + upsertAll(全量快照)`，前提是「内存 == 全库」。
    //        而启动时的读库是异步的（App.onCreate 的 applicationScope.launch），
    //        在读回来之前标一条、触发一次全量覆盖，库里原有记录被连带删除
    //        ⇒ 用户看到的就是「以前标的全没了」。改成增量 diff（DislikeDao.applyDiff，
    //        只 upsert 变了的行、只删消失的行），内存有多少都不影响其它行。
    //     ② 落盘走去抖（400ms）。「标完一部就随手清后台」一点也不极端，
    //        那个窗口里进程被杀，这批变更永远进不了库。改成「变更即排队」，
    //        写一条是微秒级事务，不值得拿丢失风险换这点 IO。
    //     配套：DislikeStore.mergeLoaded —— 读库回来时与内存合并（冲突时内存优先），
    //     否则读库结果会把「读库期间新标的」整体冲掉（界面上一闪又变回未标记）。
    //     DislikeRepository 记一份 persistedBaseline（库里当前状态）作为差量基准，
    //     只在写成功后推进；flushNow 改成「等排队中的写完」，不再逼全量覆写。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v151（versionCode 151，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     网络浏览页「更多」菜单的入口文案：`上传文件…` → `上传到远程`。
    //     这条入口只在 supportsWrite（= AList，有 fs/put）时出现，
    //     文案点明「传到远程」，与同菜单里「新建文件夹」「删除」区分开
    //     —— 原来那个省略号让人以为是打开文件选择器之后的下一步。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v152（versionCode 152，功能轮不涨名，versionName 仍为 1.6.10）──────
    //     网络浏览页「更多 → 整理工具箱」：底部抽屉里的批量整理能力，
    //     从 AlistClientN（`file_list_screen.dart` 的 `_organizeByType` /
    //     `_doExtractAndOrganize` / `_deleteEmptyFolders`）搬过来并改成三段式：
    //     **选工具 → 只读扫描出清单 → 确认 → 执行（进度）→ 结果**。
    //       · 按类型归类：当前层文件移进 图片 / 视频 / 音频 / 文档 四个子文件夹；
    //       · 提取并整理：子文件夹里的文件全部提到当前层按类型归档（含「其他」），
    //         搬完再扫一遍空目录顺手删掉（扫描那一刻判不出来，只能收尾再扫）；
    //       · 清理空目录：递归删空文件夹，含「只装着空子目录」的父目录；
    //       · 新增「清理空文件」：0 字节文件多是断点残留，跳过隐藏文件；
    //       · 新增「按月份归档」：按修改时间移进 `2026-10` 这类月份文件夹。
    //     三条工程纪律（`toolbox/NetworkToolboxPlanner` + `NetworkToolboxExecutor`）：
    //       ① 扫描与执行彻底分离，扫描纯只读（`fs/list`）；
    //       ② 一步失败不中断整轮，最后汇总「成功 N / 失败 M」；
    //       ③ 移动撞名先 `fs/rename` 成 `名字(1).ext` 再 `fs/move`（底层驱动撞名
    //          行为不统一：有的覆盖有的报错），与 AlistClientN 同一规则。
    //     进度状态挂在 ViewModel（`toolProgress`）而不是抽屉的 `remember` ——
    //     抽屉关掉任务继续跑，重开还能接着看；`AlistClient` 补上缺失的 `fs/move`。
    //     ⚠️ 入口与「上传到远程 / 新建文件夹」同一条 `supportsWrite` 门禁：
    //        SMB / FTP / WebDAV 三个客户端没有写接口，给了入口也只会在点击后报错。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    //  ── v153（versionCode 153，功能轮不涨名，versionName 仍为 1.6.10）──────
    //     整理工具箱补第 6 个工具：**清理垃圾文件**（递归扫，当前目录及其子目录）。
    //       · 垃圾文件：Thumbs.db / ehthumbs*.db / desktop.ini（Windows 缩略图与
    //         文件夹属性）、.DS_Store / .localized / .apdisk / .VolumeIcon.icns /
    //         `._*` 资源叉（macOS 标记）、.fuse_hidden*（FUSE 卸载残留）；
    //       · 垃圾目录：@eaDir（Synology）、.@__thumb（QNAP）、.AppleDouble、
    //         .Spotlight-V100、.fseventsd、.TemporaryItems —— 整棵删，不下钻
    //         （里面几百个小文件逐条扫既慢又没意义）；
    //       · 新增 `ToolAction.DeleteTree`：与 DeleteDir 同一个 `fs/remove`，
    //         单列一个类型只为在清单/进度里说清「这里面是有东西的」。
    //     ⚠️ **刻意不收** `.part` / `.crdownload` / `.aria2` / `.!ut`（断点续传现场，
    //        删了等于废掉「还能接着下」的那一半），也不收 `#recycle` / `.Trashes`
    //        （回收站本身，里面是用户以为还能恢复的东西）。确认清单里明写这两条。
    //     清单按来源分组报数（Windows 缓存 / macOS 标记 / 临时残留）+ 文件合计大小。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    //  ── v154（versionCode 154，功能轮不涨名，versionName 仍为 1.6.10）──────
    //     整理工具箱补第 7 个工具：**大文件排行**（只读，第一个 `readOnly` 工具）。
    //       · 范围：**只从当前目录往下递归**，不碰 AList 根、不碰其他挂载点
    //         （复用同一套 walk，护栏仍是 12 层 / 800 目录 / 3 万文件）；
    //       · 报告：文件总数与合计大小、≥ 100 MB 的个数、最大的 40 个
    //         （序号 · 大小 · 相对路径，长路径一行内看全）；
    //       · 不产生任何 ToolAction ⇒ 面板给它单独一条路径：扫完直接摊开报告，
    //         不弹「确认执行」（对一份什么都不改的清单点确认是纯噪声）。
    //     `NetworkTool` 因此新增 `readOnly` 字段；`ToolPlan.actions` 可以为空。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    //  ── v155（versionCode 155，功能轮不涨名，versionName 仍为 1.6.10）──────
    //     网络浏览四项「文件管理器」能力补齐：
    //       ① **属性面板**（右侧抽屉，`properties/`）：基本信息 / 位置（含复制路径）/
    //          目录统计三组，各自可折叠；**所有协议**都能用（只读）。
    //       ② **下载到本地**（`download/NetworkDownloadCenter`）：单文件直存、
    //          目录打包成 zip，落 `Download/CineIsle`（MediaStore + IS_PENDING 占位）；
    //          进度条挂 `Scaffold.bottomBar`（占位不遮挡内容），支持取消 / 失败重试。
    //       ③ **目录大小统计**：递归 + 进程级 LRU/TTL 缓存（`NetworkDirSizeStore`），
    //          带三层护栏；写操作后整体失效。已按用户要求**合并进属性面板**。
    //       ④ **双栏（平板）**：≥720dp 且不在根目录时启用，左栏 = 上一级的文件夹
    //          （另发一次列表请求，带加载 / 空态），窄屏自动回落单栏。
    //     入口：长按菜单对所有协议开放（属性 / 下载为只读两项，重命名 / 删除仍只在
    //     AList 出现）+ ⋮ 菜单新增「当前目录属性」与宽屏专属的「双栏浏览」开关。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    //  ── v156（versionCode 156，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     两项真机反馈：
    //       · 长按弹窗被长标题撑开 —— `DropdownMenu` 的内容列按 `IntrinsicSize.Max`
    //         量宽，单行 Text 不设上限就会以整串文字的固有宽度撑开整个菜单
    //         （`maxLines=1`/`Ellipsis` 要「被约束」才生效）。抽 `MenuHeaderTitle`
    //         固定 208dp 上限；Emby 媒体库长按菜单与 ⋮ 的「收藏「xxx」」同样加限。
    //       · 属性面板太矮 —— 它原本在 Scaffold 内容层里，只能从顶栏下沿开始。
    //         改为排在 Scaffold **之后**（同一个 Box，后画的在上），盖住顶栏、
    //         只让开状态栏 / 导航栏；返回键优先关面板。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v157（versionCode 157，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     下载完成提示自己消失：成功态只有「已保存到 xxx」一句话、没有任何要用户
    //     决定的东西，却一直占着 bottomBar 一条高度。改为 5 秒倒计时后自动收起
    //     （末尾几秒在正文下多一行小字「N 秒后自动关闭」，也可随时点关闭提前收起）。
    //     · **失败 / 取消不自动收**：那两态上有「重试」，收掉等于把唯一的补救入口藏了。
    //     · ⚠️ 倒计时协程的键只能用 `state`：进度每 200ms 推一次，拿整份 progress
    //       当键会让倒计时每秒从头开始、永远收不掉（`remember(progress)` 同罪）。
    //       换任务 / 手动关闭都会换键 ⇒ 协程自动取消，不会「复活」收掉下一条。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v158（versionCode 158，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     演员 / 导演作品页的头部「可折叠」：头像行 + 两组筛选 + 搜索排序原先钉在
    //     网格上方（固定占掉小半屏，海报只剩半屏），现在整块作为网格的第一个条目
    //     （跨满整行）跟着海报一起滚走 —— 与详情页 Hero「往上滚就让位」同一手感。
    //     · 两套界面都改：`CinePersonScreen`（`CinePosterGrid(header = …)`）与
    //       `EmbyPersonScreen`（`item(span = { GridItemSpan(maxLineSpan) })`）。
    //     · ⚠️ 横向内边距改由 `hPad` 传入：网格自己已有 contentPadding（12dp /
    //       screenH），头部内部再垫一次就会比海报多缩进一截。
    //     · 加载 / 出错 / 空态没有网格可挂，头部照旧贴顶（`hPad` 用原值）。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v159（versionCode 159，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     作品页「折叠态紧凑条」：滚过头像行后，顶栏下方浮出一条只有**头像 + 名字**
    //     的 46dp 条（玻璃底 / 经典界面为 surfaceContainer + 浅阴影）。
    //     · 触发阈值 = 头像行的**实测高度**（`onGloballyPositioned`），语义是
    //       「大头像刚滚出视野」；用 `derivedStateOf` 包住 ⇒ 只在跨阈值那一刻重组。
    //     · ⚠️ 紧凑条**压在内容上、不占布局**：占位会让网格视口缩 46dp，
    //       滚到一半的位置跳一下。加载 / 空态没有网格，`gridActive` 要一起闸住，
    //       否则 gridState 里上次的滚动位置会让它凭空出现。
    //     · ⚠️ 紧凑条出现时顶栏标题让位（`CineGlassTopBar(title = null)` /
    //       `TopAppBar` 空 title）：同一屏里两个名字上下叠着最难看。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v160（versionCode 160，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     第二地址切换后的两件事（用户真机报的）：
    //       · **首页不跟着换地址**：服务器管理页已经显示「已切到第二地址」，
    //         首页却还在往第一地址发请求，卡满 15s 超时才失败，点重试才走新地址。
    //         根因 = `EmbyEndpointResolver.switched` 这个事件**全场没有一个人收**
    //         （`failover.autoSwitched` 有人收，地址层这条漏了）。现补上订阅。
    //       · 光补订阅还不够：旧请求的 socket 不会因为协程被取消而立刻断开，
    //         所以 `refreshHome()` 现在**先取消上一次**，并用 `homeGeneration`
    //         作代数闸住所有状态写入（旧代拿回的超时结果不许冲掉新代的数据）。
    //       · 切地址时给一句 Toast（放在 `EmbyRepository`：事件可能发生在任何
    //         页面，只有仓库随 App 存活；⚠️ Toast 必须 `withContext(Main)`）。
    //     作品页紧凑条两处收尾（同一轮真机反馈）：
    //       · 顶栏标题**恢复**：v159 在紧凑条出现时把标题置空，真机上「顶栏只剩
    //         三个图标飘着」更难看 ⇒ 改回一直显示（`CineGlassTopBar` 的可空标题
    //         一并撤回，不留无人使用的死分支）。
    //       · 紧凑条右侧加「回到顶部」：走 `ScrollToTop.kt` 新增的
    //         `LazyGridState.animateToTop()`（用户主动点，列表没换序 ⇒ 可以用动画；
    //         换序后的回顶仍只准 `scrollToTop`）。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v161（versionCode 161，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     作品页顶栏标题补「 - 作品」（用户：演员 / 导演页顶栏只有一个名字，
    //     看不出这是作品列表）：
    //       · ⚠️ **不能**直接把 `"名字 - 作品"` 拼成一个字符串交给单个 `Text` ——
    //         `TextOverflow.Ellipsis` 是整串一起省略的，名字一长尾巴就被吃掉。
    //         做法 = 两段文字分开量：尾巴（`" - 作品"`）不带 `weight`，先量、拿到
    //         自己该有的宽度；名字 `weight(1f, fill = false)` 只吃剩下的 ⇒ 名字
    //         缩成 `…`，尾巴永远完整。
    //       · `CineGlassTopBar` 新增可选 `titleSuffix`（排在 `actions` 之前，
    //         保住尾随 lambda 写法；全部调用点本来都用命名实参）。
    //       · 两套界面同步：`CinePersonScreen` + `EmbyPersonScreen`。
    // ────────────────────────────────────────────────────────────────────────
    //  ── v162（versionCode 162，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     网络位置的 `.mts` 播到一半自己停 / 进度条不准（用户真机报的）：
    //     症状 = 「画面真的停了，或自动跳了下一集」+ 总时长明显不对；
    //     来源 = 网络位置（走本地代理的那条链路），不是 Emby 条目。
    //     根因在 `NetworkStreamingProxy`，四处：
    //       · **读失败被当成「文件正常结束」**：老代码 `read` 一异常就 `return -1`，
    //         而响应头里 `Content-Length` 是写死的 ⇒ ffmpeg 认为「片子就这么长」，
    //         **不会重连**（`stream-lavf-o` 的 reconnect 只管 http 协议层，管不到
    //         我们这层自建代理）。SMB/WebDAV 中途抖一下 = 画面停 + 进度条卡住 +
    //         自动跳下一集。新增 `ResumableStream`：在当前偏移重开上游流接着读
    //         （最多 3 次），并写诊断日志。
    //       · **`bytes=-N` 被当成 `bytes=0-N`**：后缀区间是「最后 N 字节」，
    //         老代码解析失败回落 0。ffmpeg 探 MPEG-TS 时长会往尾部 seek，拿回来的
    //         却是文件头 ⇒ 时长退化成按码率估算 ⇒ 进度条不准。与「画面停」同源。
    //       · **`end` 没夹到 `fileSize-1`**（`bytes=0-999999999` 原样回非法头）、
    //         **越界没回 416**、**大小未知时编造 `bytes 0--2/-1`** ⇒ 一并改成
    //         合法响应（未知长度走 chunked，宁可拖不动也要能播完）。
    //       · 本地代理的 socket 读超时从默认 5s 改为 0（同 `IsoRangeProxy`）：
    //         mpv 缓冲一满就停读，5 秒后这条长连接就废了。
    //     另加两处诊断（只在「详细日志」开着时落盘）：
    //       `file-loaded` 记 format / duration / size / seekable —— 一眼分清是
    //       「取流层拿不到真实时长」还是「进度条算错」；`eof` 记 pos / duration ——
    //       pos 明显小于 duration 就是**被提前掐断**，不是真播完。
    // ────────────────────────────────────────────────────────────────────────
    // ── v163（versionCode 163，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     mpv 对 `.mts` 只能拿到 **00:00** 的时长，GSY 正常（用户 v162 实测回报：
    //     「还是一样 表现为 mpv 对于 mts 格式媒体只能拿到 00:00 的时长 gsy 正常」）。
    //     ⚠️ 这条证据把 v162 的假设推翻了一半：不是「时长被估小了」，而是**恰好为 0**；
    //        且同一个地址交给 GSY（ExoPlayer / Android MediaExtractor）就是对的。
    //     根因（两条路各治一半）：
    //       · MPEG-TS **没有内嵌索引**，ffmpeg 的时长只能靠「seek 到文件尾读最后一个
    //         PTS」。它开连前会自己发一次 Range 试探来判断能不能随机读；一旦判成
    //         「streamed」，时长一步都算不出来 ⇒ `duration` 恒为 0 ⇒ 进度条 00:00、
    //         拖不动、续播位置与「已看」判定（都读 duration）一起失效。
    //         修法 A：本地代理（`127.0.0.1`）在 `stream-lavf-o` 里显式加 `seekable=1`
    //         —— 它支不支持 Range 是我们自己实现的（v162 已补 `Accept-Ranges` /
    //         206 / 正确 `Content-Range`），不需要 ffmpeg 再猜。**只对本地代理生效**，
    //         网盘直链/CDN 仍走自动探测（乱断言会让 ffmpeg 发一堆换不回来的 seek）。
    //       · 修法 B（兜底，与引擎无关）：mpv 仍报 0 时，晚 3 秒用
    //         `MediaMetadataRetriever` 探一次时长 —— 它与 GSY 同源（「文件长度 ÷
    //         平均码率」估算，不需要 seek 到尾部），GSY 显示多少这里就探到多少，
    //         写进 `PlayerViewModel.probedDuration`，与 mpv 真值合成 `preciseDuration`
    //         （mpv > 0 且不离谱时永远以 mpv 为准）。探到 0（真直播）就什么都不写，
    //         绝不编一个假时长。
    //       · 顺带：`getVideoDurationFromUri` 补 http/https 分支（`setDataSource(Context,
    //         Uri)` 只认 content:// 与 file://，网络地址会直接抛异常）；播完存进度时
    //         的 `currentDuration` 也接上兜底值，否则 .mts 永远标不成「已看」。
    //       · `MPVView` 的网络流选项抽成 `LAVF_STREAM_OPTS` 常量，两处共用 ——
    //         `stream-lavf-o` 是**整体覆盖**的，谁在别处硬编码一份，换片就会把
    //         「断流重连」弄丢。
    // ────────────────────────────────────────────────────────────────────────
    // ── v164（versionCode 164，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     `.mts` 能播了，但**总时长一直不准**（用户：「比如已经放到 15 秒了
    //     总时长可能还是 8 秒」）。⚠️ 这是 v163 探针的**覆盖面**问题，不是新病灶：
    //     v163 只在「mpv 报 0」时才探，而 TS 的另一种坏法是**报一个很小的值**，
    //     于是 8 秒 > 0 直接让探针短路，进度条一开就顶到 100%。
    //     改法：
    //       · `scheduleDurationProbe`（一次性、只认 0）改成 `startDurationWatchdog`
    //         （每秒采样）：判据换成**物理事实** —— 「已播位置 > 声称总时长 - 1s
    //         且未 EOF」⇒ 这个时长一定是错的。位置跑出总时长是任何估算都解释不了的矛盾。
    //       · 探针加第二条来源：`file-size × 8 ÷ (video-bitrate + audio-bitrate)`
    //         （mpv 自己报的码率反推）。VBR 有偏差但量级对，比「播到 15 秒总时长 8 秒」强。
    //         两条来源都要求结果 **大于已播位置**，否则等于把同一个错再犯一次；
    //         最多 3 轮（多播几秒码率估得更准），探不到就什么都不写，绝不编假时长。
    //       · `PlayerViewModel` 加 `durationUntrusted` 标记：一旦证伪就**彻底不采信**
    //         mpv 的值（原来 `applyProbedDuration` 里 `_preciseDuration > 0` 的守卫
    //         会把修复挡在门外），合成规则见 `preciseDuration` 的注释。
    //       · `PlayerControls` 兜最后一道：总时长 < 当前位置时抬到「位置 + 1 秒」，
    //         探到真值之前也不让进度条出现「已播 15 秒 / 总长 8 秒」这种倒挂。
    //       · 诊断升级：`duration-probe` 逐条记 `src=mmr|bitrate`、`floor`（要求大于的值）、
    //         `applied` / `failed` —— 下次再不准，一眼能看出是原生探不到还是码率反推偏了。
    // ────────────────────────────────────────────────────────────────────────
    // ── v165（versionCode 165，功能轮涨名，versionName 仍为 1.6.10）──────
    //     网络位置（AList 协议）：图片 / 视频**有服务端封面就直接拉接口给的 `thumb`**，
    //     不再一律客户端生成缩略图。背景：AList `fs/list` 每条自带 `thumb`
    //     （图片 = 图片本身、视频 = 海报帧，都是服务端缩放好的小图），拉它比客户端
    //     「流式拉原图 + 解码采样」省流量、出图更快。
    //     改法：
    //       · `NetworkFile` 加 `thumb`（绝对 URL，AList 才填，其余协议恒 null）。
    //         `AlistClient.resolveThumb()` 把相对路径（`/d/...`）拼成绝对 URL，
    //         已是 `http(s)://` 就原样留。
    //       · 新增 `NetworkApiThumbnail`：接口 `thumb` 优先；
    //         **回退只对图片生效**——图片没给 / 拉不到退回 `NetworkPhotoThumbnail`
    //         客户端生成；视频**不本地生成**（拉帧不划算），没海报就退回播放图标占位。
    //         `thumb` 带的 sign 过期 ⇒ 拉不到 ⇒ 正好触发回退。
    //       · ⚠️⭐ 接口封面**不能**用 Coil 默认单例：本工程刻意没引
    //         `coil-network-okhttp`，默认 ImageLoader 里**没有 http/https 的 Fetcher**
    //         （实测 coil-core 3.6.3 只有 AssetUri/Bitmap/ByteArray/ByteBuffer/
    //         ContentUri/DataUri/Drawable/FileUri/JarFile/ResourceUri 十个），
    //         直接 `rememberAsyncImagePainter(model = url)` 会立刻 Error ⇒
    //         界面只看到兜底、功能等于没做。所以新增 `ApiThumbRequest` +
    //         `ApiThumbFetcher`（注册进 `NetworkPhotoImageLoader` 的那份 ImageLoader），
    //         字节用 `AlistClient.http()` 取 —— thumb 与 AList API 同源同 host，
    //         共用连接池才符合「不要每请求新建客户端」的红线。
    //         缓存 key = `api-thumb:` + 去掉 query 的 URL（sign 每次都变，带上必然 miss）。
    //       · 网格卡（NetworkMediaCard）、列表图片行（NetworkPhotoRow）、列表视频卡
    //         （NetworkVideoCard）、照片查看器胶片条（renderThumbnail）四处都接上；
    //         WebDAV / SMB / FTP 服务端不返 `thumb`，恒走回退，不多打一个 HTTP。
    // ────────────────────────────────────────────────────────────────────────
    // ── v166（versionCode 166，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     视频卡「播放图标压海报」的视觉修正：有接口海报时不再叠加中间的播放图标。
    //     理由：① 右上角 NetworkTypeBadge 对视频已经是 Movie 图标（20dp 半透明黑底），
    //     语义已经明确，中间再放一个圆底三角属于重复；② 图标直接盖在封面上，海报主体
    //     （人脸 / 场景）被挡；列表卡 48dp 压在 64dp 上更明显。
    //     改法：把图标从「常驻叠加」移进 NetworkApiThumbnail 的 fallback ——
    //     有海报就整块给海报，没海报 / 拉不到才显示图标占位（不本地生成缩略图这一点不变）。
    //     ⚠️ fallback 里必须自己 Box(fillMaxSize, Center)：本组件「无 URL」早退时 fallback
    //     落在父 Box 里（居中），「加载失败」时落在组件自己的 Box 里（默认 TopStart），
    //     两处对齐不同，靠外层 contentAlignment 兜不住。
    // ────────────────────────────────────────────────────────────────────────
    // ── v167（versionCode 167，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     网络浏览「日期缺年份」修正：列表原本只有 `09/07`，跨年目录分不清哪年是哪年。
    //     列表（NetworkPhotoRow / NetworkVideoCard / NetworkOtherFileRow）：
    //       日期改成**定长前缀并进标题**（`2026-09-07  名字`，dim 色），
    //       同时删掉原来的日期 chip / 副标题里的日期（不再重复）。
    //       选前缀不选后缀：标题是 maxLines + Ellipsis，后缀的日期会**先被截掉**；
    //       前缀保证任何长度下日期都在。定长还顺带形成隐式日期列，省掉一列宽度。
    //     网格（NetworkMediaCard）：日期**独立一行**放在名字上方（dim、labelSmall）。
    //       ⚠️ 不能内联进标题：3 列单元仅 ~120dp，「2026-09-07」+ 两空格占掉一行
    //       大半，而默认标题只有一行（GridTitleLines.One）⇒ 文件名会被挤成
    //       「2026-09-07  Movi…」。独立成行零宽度代价，名字仍可占满整行。
    //     文件夹依旧不显示日期（沿既有约定：目录项的 mtime 是「建/挪目录」时间）。
    //     `networkFileSubtitle` 拆成 `networkFileSizeText`（只留大小）+ 上面两处日期。
    // ────────────────────────────────────────────────────────────────────────
    // ── v168（versionCode 168，功能轮涨名，versionName 仍为 1.6.10）──────
    //     网络浏览「按年份 / 年月分组」：分组与排序**正交**，不互相覆盖。
    //     分层优先级（外→内）：文件夹区（导航，恒最前）> 类型区（图片/视频/其他，
    //     列表固有）> 时间桶（年 / 年月）> 组内排序键 > 名称自然序兜底。
    //       · 新增 `NetworkGroupMode { None, Year, YearMonth }` + 偏好
    //         `network_group_mode`（`getEnum` 按 enum.name 存，常量名不可改）。
    //       · 分组逻辑是纯函数 `groupNetworkFilesByPeriod`（O(n)）：
    //         桶默认**新→旧**，仅「时间升序」时翻转；`lastModified<=0` 归「未知时间」
    //         且恒排最后；只有一个桶时不画表头；时区走 ZoneId（minSdk 26，java.time 原生）。
    //       · 选分组时自动切「时间降序」（分组却按名字排几乎不是用户想要的）；
    //         随机排序与分组**互斥**：切随机顺手关分组，菜单里分组项置灰。
    //       · 列表在类型段内插桶头（`NetworkPeriodHeader`，比段头轻一级）；
    //         网格把文件夹平铺、媒体按桶切段，桶头用 `GridItemSpan(maxLineSpan)` 占满整行。
    //       · 有表头时行内日期省年份（`NetworkFileNameText(showYear=false)` → `MM-dd`）。
    //     ⚠️ `NetworkGridCell` 的 `modifier` 必须由调用点传 `Modifier.animateItem()`：
    //     它是 `LazyGridItemScope` 的扩展，只有 `items { }` 的 lambda 里有接收者。
    // ────────────────────────────────────────────────────────────────────────
    // ── v169（versionCode 169，功能轮不涨名，versionName 仍为 1.6.10）──────
    //     网络浏览新增「按文件类型强制分组」（可开关，默认关；仅网络位置模块）。
    //     之前的段序是写死的：网格里照片与视频**混排**、列表恒为 图片→视频→其他。
    //     · 开关 `network_type_grouping`（默认 false）+ VM `typeGrouping` / `setTypeGrouping`。
    //       只改**切分口径**，不动排序维度与方向 —— 用户设好的排序开关前后完全保留；
    //       因为整页顺序会变，切开关时 +1 sortChangeTick 让页面回顶。
    //     · 段序单一来源 `NETWORK_TYPE_GROUP_ORDER`（文件夹 → 视频 → 图片 → 其他文件）
    //       + 取词函数 `networkTypeGroupLabel`，段序改了文案跟着改。
    //       ⚠️ 与「按类型排序」维度 (`NetworkSortType.Type.typeRank`) 是两套顺序，别合并。
    //     · 切段仍是纯 partition（`groupNetworkFilesByType`，groupBy 保序）⇒
    //       「每类内部各自按当前排序、互不影响」天然成立，也不必为三类各排一遍。
    //       **与随机排序不冲突**（均匀洗牌按类型切段 = 每类各自洗牌），不像时间分组要置灰。
    //     · 两条分组正交，叠起来是 **类型在外、时间桶在内**；
    //       段内是否省年份改成按段自算（各段桶数不同，全局口径会丢年份）。
    //     · 列表改成「先算 sections 再统一发射」，四种行只写一份渲染；
    //       网格类型段头占满整行（`GridItemSpan(maxLineSpan)`），单段时不画段头。
    //       网格本来就不渲染其他类型（字幕/nfo），所以网格只有 文件夹/视频/图片 三段。
    //     · 排序 chip 带上口径（`名称 ↑ · 分类型 · 按年份`），菜单分隔线以下加勾选项。
    // ────────────────────────────────────────────────────────────────────────
    // ── v170（versionCode 170，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     网络位置「点条目后没有加载反馈」：这类空窗原来完全没提示，用户表现为
    //     「点了没反应 / 是不是没点中」。
    //     · 整页居中加载层（`opening` + `AppLoadingIndicator(size = 96.dp)`），
    //       范式照抄 Emby 详情页的「正在打开播放器」层：同一个全局入口，
    //       「外观 → 加载动画」（含大小缩放）在这里一样生效。
    //       覆盖三条链路：文件夹（列目录）/ 图片（拉原图）/ 视频（建播放队列 + 拉起播放器）。
    //     · 该层吞点击（`clickable` + null indication，无涟漪）：空窗期连点两下会
    //       拉起两个播放器 / 压两层同名目录。只吞输入，不留视觉痕迹。
    //     · 兜底 3 秒自动摘除：文件夹 / 图片换页时本页组合被销毁、remember 自然归零，
    //       但**播放器是另一个 Activity**，本页组合不销毁 ⇒ 不兜底会留下永远转的圈。
    //     · `NetworkBrowserViewModel._isLoading` 初值 false → true：首帧原本落在
    //       「没在加载 + 没条目」这一档，会先闪一下「空文件夹」空态再跳骨架屏。
    //       初值 true 后首帧直接进骨架屏，数据到了再切内容，全程不跳档。
    // ────────────────────────────────────────────────────────────────────────
    // ── v171（versionCode 171，修复轮不涨名，versionName 仍为 1.6.10）──────
    //     「加载动画都消失很久了才弹出播放器」——v170 首版只治了症状。
    //     根因：连播队列是**整个目录逐条算播放地址**，而 AList 的 `getFileUri`
    //     每条都要一次 `fs/get`（≥1 次网络往返）⇒ 目录里 N 条视频就是 N 次串行往返，
    //     真机上十几秒起步；v170 的 3 秒兜底早早就把加载层摘了，于是「动画没了、
    //     播放器还没来」，中间一段死寂。
    //     · 新增 `NetworkClient.directUriOrNull`（默认 null）：AList 覆写成**零请求**
    //       的签名直链 —— `fs/list` 早就把每条的 `sign` 带回来了（`NetworkFile.sign`
    //       + 进程内 `signCache`），本地拼 `/d/...?sign=` 即可，支持 Range 能拖动。
    //       ⚠️ 已被 `failedSigns` 证伪的签名必须跳过（否则明知 401 还去撞一次）。
    //       `NetworkVideoUriBuilder` 先走它，拿不到才回落 `fs/get`（原行为）。
    //       视界流共用同一个 builder，一并受益。
    //     · `playVideos` 增加 `onFinished` 回调（成功 / 失败 / 提前返回三路都给），
    //       加载层改由它摘除；`beginOpening` 的超时从 3s 提到 10s，只当最后一道网。
    // ────────────────────────────────────────────────────────────────────────
    // ── v172（versionCode 172，功能轮不涨名，versionName 仍为 1.6.10）──────
    //     两件事（用户反馈）：
    //     ① Emby 媒体库四个随机入口（随机播放 / 随机播放收藏 / 视界流 / 随机播放图片）
    //        取数期间没有任何反馈。根因：`loadRandomForView` / `loadPhotos` 是纯挂起
    //        网络请求，递归下钻时能慢到几秒，而这段空窗期界面完全静止。
    //        · 新增 `randomLaunching` 状态 + 内容容器最后子节点的整页
    //          `AppLoadingIndicator(size = 96.dp)`（与网络位置、详情页同一个全局入口，
    //          「外观 → 加载动画」的样式/缩放一并生效）。
    //        · 三个入口统一 `try { … } finally { randomLaunching = false }`：
    //          `launchRandomPlayback`（起播探测）也在 try 内 ⇒ 动画消失 = 播放器起跳，
    //          中间不再留空窗期（v171 的教训）。
    //        · 该层 `clickable(interactionSource, indication = null)` **吞点击**：
    //          取数期间连点两下会拉起两个播放器 / 压两层视界流。
    //     ② 设置页搜索「很多配置项搜不出来」。根因：索引是**手写**的，每张设置页只登记了
    //        「首页那个入口」，而 `PreferencesScreen.kt` 里内联着 Emby 推荐 / 封面合成 /
    //        随机播放 / 网络浏览 / 数据缓存 / 应用锁 上百个配置项，标题用的是**中文字面量**
    //        而不是 string 资源 —— 两边都对不上。手写清单 80 项，实际配置项 200+。
    //        · 新增 `tools/gen_pref_index.py` 从各设置页源码抽 `title =` / `summary =`，
    //          生成 `SearchablePreferenceIndex.kt`（214 项，`screenKeywords` 挂页面别名）。
    //        · `SearchablePreferences.allPreferences` = 手写（带英文关键词）+ 自动抽取，
    //          按 titleRes / 字面量去重，手写优先。
    //        · 检索重写：按空白/中英文逗号/顿号切词后 **AND** 匹配，命中位置分权重
    //          （标题 6 / 英文关键词 4 / 副标题 3 / 分类 2 / 页面别名 1）并按权重排序。
    // ────────────────────────────────────────────────────────────────────────
    // ── v173（versionCode 173，功能轮不涨名，versionName 仍为 1.6.10）──────
    //     用户：搜索命中的配置项点进去只落在页顶，「用户都不知道在哪，还是得找」——
    //     要「直接到那个位置，然后闪烁一下」。
    //     · 新增 `ui/preferences/SettingsSpotlight.kt`：
    //       - `SettingsSpotlight.request(screen, anchor)` 记下「跳到哪一行」；
    //       - 目标页 `SettingsSpotlightReveal(listState, screen)` 负责滚过去：
    //         离屏行 LazyColumn 不组合，所以从顶部按 **0.6 屏**步长下扫，直到那一行
    //         自己登记的锚点出现，再交给 `BringIntoViewRequester` 精确露出。
    //         ⚠️ 刻意不用「第几个 item」的下标表 —— 那种表一次插项就会错位。
    //       - 行上 `Modifier.settingsAnchor("<锚点>")`：`drawBehind` 画呼吸背景 ×3
    //         （约 1.6s）后自己撤销请求，下次进页面不会重复闪。
    //     · `tools/gen_pref_index.py` 扩成「索引 + 行锚点」双职责：给每张设置页的
    //       `title =` 行插 `modifier = Modifier.settingsAnchor(...)`（幂等），
    //       并在页面的 LazyColumn 上接 `listState` + `SettingsSpotlightReveal`。
    //       索引 205 条里 **186 条带锚点**（其余是页面级入口，点进页顶即正确）。
    //     · 顺手清掉索引里的弹窗标题噪音（「导出完成」「关闭播放器按钮？」之类）。
    //     · `ToggleRow` / `PreferenceCategoryWithEditButton` 补 `modifier` 形参（默认值，
    //       不传时视觉零变化），这样这两类自定义行也能被定位。
    // ────────────────────────────────────────────────────────────────────────
    // ── v174（versionCode 174，修复轮，versionName 仍为 1.6.10）─────────────
    //     用户：「有的搜索能定位到有的不行」。
    //     病根在 v173 的设计：锚点是**脚本另起的一套标识**（资源名 / 中文字面量），
    //     索引里存一份、行上挂一份 —— 而手写索引的条目根本没有 `anchor` 字段，
    //     合并去重时把带锚点的那条吃掉，锚点就静默丢了。凡是「手写清单里也有」的
    //     配置项（约 90 条，多为独立专页里的项）全都退化成「只到页顶」。
    //     · 锚点改成**那一行显示的文字本身**：资源标题喂 `R.string.x`（运行时解析），
    //       字面量喂字面量；索引侧只记 `titleRes` / `title`，两侧同一表达式派生，
    //       于是「索引选中哪一条」与「能不能定位」彻底解耦。
    //     · `settingsAnchor` 改 vararg：`title = if (flag) A else B` 这种按状态换文案的
    //       行，把每种文案都登记上，显示哪句都能对上（「双击中间区域」那条）。
    //     · 索引改为**只收录能定位的行**（抽不到锚点的不收）：搜得到却点过去没反应，
    //       比搜不到更让人困惑。弹窗标题、页面级栏头、模板串（`"第$n集"`）都排除。
    //     · `gen_pref_index.py` 加自检：把手写索引 84 条逐条核「目标页有没有这一行」，
    //       结果从 22 条对不上降到 10 条 —— 剩下 10 条全是页面级入口（标题就是页名），
    //       停在页顶即正确。据此修了两处：`显示控件时显示导航栏` 改用字面量对齐
    //       （资源文案差一个「同时」），字体目录那行是手写的 Box，锚点手挂。
    //     · 标题表达式改用括号配对切范围（原来「往后看 4 行里第一个资源名」，
    //       标题写成变量时会误抓下面 summary 的资源，索引里就多一条永远对不上的项）。
    //     · `AboutScreen` / `FoldersPreferencesScreen` 没有主 LazyColumn，
    //       `SettingsSpotlightReveal(owner)` 加了不传 listState 的重载（只 bringIntoView）。
    // ────────────────────────────────────────────────────────────────────────
    // ── v175（versionCode 175，修复轮，versionName 仍为 1.6.10）─────────────
    //     用户：「定位只能定到那个配置项顶部的位置，应该要往下再偏移一些」——
    //     v174 用裸 `bringIntoView()`，语义是「滚最少距离让它完整露出」，而下扫是
    //     **0.6 屏一步**，扫到它时它往往已经贴着顶端，看着像「定位到顶就没下文了」。
    //     · `revealRow()`：请求一个**往行上方扩出留白**的空矩形
    //       （`Rect(top = -offset)`，offset = 视口 1/5）。容器为了让这块也可见只能继续滚，
    //       于是行顶被压到留白以下 —— 比「先滚再算差多少」稳（后者要拿实时坐标和视口比，
    //       跨嵌套滚动 / 卡片内滚动容易算偏）。
    //     · 行尺寸由行自己 `onSizeChanged` 报给 `SettingsSpotlight`（局部坐标系的 rect 得知道
    //       行多高）；留白 + 行高不超过 85% 视口，否则顶放对了底部被切。
    //     · 只往上推、不强行归位：行本就在屏幕中间时扩出的矩形已完整可见 ⇒ no-op，
    //       不会把画面硬拽一下。
    // ────────────────────────────────────────────────────────────────────────
    // ── v176（versionCode 176，修复轮，versionName 仍为 1.6.10）─────────────
    //     用户：「Emby 媒体库文件夹视图进入子文件夹，类型默认会变成所有；想进子文件夹的
    //     子文件夹又要点一次文件夹，看看能不能优化，但要保留记忆功能」。
    //     病根：分类档位按 `libraryId`（= 当前目录 Id）分别记忆，而每个子目录第一次进去
    //     必然没有记忆 ⇒ 永远回落「全部」；更糟的是一个下钻页上的「全部」等于
    //     **递归铺平整个子树并排掉容器**（folderDiveRecursive），于是子目录卡片消失。
    //     · `EmbyLibraryScreen` 新增 `inheritCategory`：三层优先级
    //       「本目录记忆 > 父页当前档位 > 全部」——**记忆仍然优先**，原有能力不变。
    //       只由「点进真实 Folder」这条路径带下来，合集（BoxSet）等容器不带
    //       （盒子里装影片，继承「合集」会滤成空页）。
    //     · `categoryInherited`：继承来的「全部」不触发穿透递归 —— 用户**主动**选「全部」
    //       才展开子树。否则「点进文件夹」本身就等于把子树摊平，等于换个地方再撞同一个墙。
    //       这个标记也进 `cacheKey`（同档位不同口径，不能共用缓存桶）。
    // ────────────────────────────────────────────────────────────────────────
    // ── v177（versionCode 177，修复轮，versionName 仍为 1.6.10）─────────────
    //     用户：「那如果下面没有文件夹了能不能回到全部呢」。
    //     承接 v176 的档位继承：子目录里一个子目录都没有时，「文件夹」那一档什么也不显示，
    //     用户还得自己切一次「全部」才知道里面有片子。现在**自动落回「全部」**。
    //     · 触发条件（缺一不可）：档位是**继承**来的（`categoryInherited`，用户亲手选过 /
    //       本目录有记忆的一律不动）＋ 没开筛选、没在搜索 ＋ 首屏 reset 返回 0 条 ＋
    //       每页只落一次（`autoFellBackToAll`）。
    //     · 落回时**保持** `categoryInherited = true`：本页的「全部」仍是「这一层装什么铺什么」，
    //       不触发穿透递归 —— 这一层既然没有子目录，递归本来也无意义。
    //     · 收尾先 `loadGeneration++` 再换档：否则 `isLoading = false` 会让「没有内容」
    //       闪一帧，再被下一次骨架屏接上（看起来像空页闪了一下）。
    // ────────────────────────────────────────────────────────────────────────
    // ── v178（versionCode 178，修复轮，versionName 仍为 1.6.10）─────────────
    //     用户：「emby媒体库右侧的一个滚动条，如果滑的比较慢，画面就会很抖。
    //            你排查下 看看这个滚动条应用的地方其他有没有这个问题」。
    //     根因（javap 核验 LazyColumnScrollbar 2.2.0）：拖动每个 delta 起一个协程，
    //     协程里**连做两次** `scrollToItem` —— 先 `(行首, 0)` 只为量行高、再落到
    //     `(行首, 行内偏移)`。①就是最多一整行的瞬间回跳，且多个协程会交错覆盖，
    //     慢拖时每帧只走几像素却夹一次整行回跳 ⇒ 画面来回抽搐；快拖一帧跨几行反而看不见。
    //     这是库的缺陷，**所有套它的页面（Emby 三个视图 / 聚合库 / 网络浏览 / 本地文件 /
    //     播放列表 / 最近播放）都有**。
    //     · `SideScrollbar.kt` 改成**自绘**：拖动只算目标位置 → CONFLATED Channel 单消费者
    //       执行 `scrollToItem`（旧目标被新目标顶掉，不存在协程交错）；滑块位置与目标共用
    //       同一份 `ThumbGeometry`，拖动中**只听手指**、绝不拿滚动结果反推滑块 ⇒ 无反馈环；
    //       网格按「行」、列表按「条目」为单位并做单位内像素插值 ⇒ 慢拖是连续移动。
    //     · 视觉沿用库默认值：粗 6dp、距边 8dp、最短占轨道 10%、圆角胶囊、未选中 40% 透明。
    //     · 六个仍在直接调库的旧页面（VideoList / FolderList / FileSystem / Playlist /
    //       PlaylistDetail / RecentlyPlayed）全部改走统一外壳，顺手去掉各自重复的
    //       `scrollbarAlpha` 计算；依赖 `LazyColumnScrollbar` 从 build.gradle 里删掉。
    //     · 触摸只认滑块（上下 12dp 容差），落在别处**不消费**事件 —— 旧库把整条轨道当热区，
    //       右边缘那一竖条「摸得到却点不到卡片」。
    // ────────────────────────────────────────────────────────────────────────
    // ── v179（versionCode 179，修复轮，versionName 仍为 1.6.10）─────────────
    //     用户：「mpv 播放器拖进度条或者快进进度条，播放的视频会变成暂停状态；
    //            还有的视频刚开始能拿到正常的总时长数据，放着放着总时长变成几百小时，
    //            有的视频又不会出现」。
    //
    //     〔A〕拖/快进后变暂停 —— 两个缺陷叠加：
    //       ① `pause()` / `unpause()` 各自 `viewModelScope.launch(Dispatchers.IO)` 写
    //          `pause` 属性，**落地顺序无保证**。松手 unpause 与下一轮拖动首帧 pause
    //          并发时，「暂停」可能最后落地。
    //       ② 调用点用 `wasPlayerAlreadyPaused = paused ?: false` 决定收尾要不要恢复，
    //          而 `paused` 是 `propBoolean` 的 StateFlow **异步快照**：上一次的恢复
    //          还没落地时它仍是 true ⇒ 这次被判成「本来就在暂停」⇒ 收尾不再恢复。
    //       修法：把暂停写入收成**单槽 StateFlow + 单消费者**（最后一次意图胜出、
    //       串行落地，`init` 里那条协程）；新增 `beginSeekPause` / `endSeekPause`
    //       **自己记账**（`seekPauseApplied`）—— 只有「seek 期间我们自己打上的暂停」
    //       才由我们撤销，用户自己按的暂停永远不动；幂等，三条手势路径重复进来也安全。
    //       另加 6s 安全阀（手势被掐断、`onValueChangeFinished` 不触发时兜底恢复）。
    //       横滑快进的**多指中断分支**原来把 `hasStartedSeeking` 置 false 后直接 break，
    //       末尾的恢复整段跳过 ⇒ 漏恢复，一并补上。
    //
    //     〔B〕时长变几百小时 —— 写入端没有「偏大」防护，而合成规则只拦「偏小」：
    //       `if (dur > 0) _preciseDuration.value = dur` 无条件覆盖，`preciseDuration`
    //       的 `mpv < probed * 0.5` 只兜偏小；巨值写进去后看守的 overflow 判据
    //       （`pos > duration`）永远不成立 ⇒ 永远不被推翻。
    //       修法：抽出 `acceptMpvDuration`，两道闸（对探针值 ×4、对同片上一版 ×4）
    //       拒绝离谱值并置 `_durationUntrusted`；看守新增 **oversize** 判据
    //       （`claimed > file-size×8÷码率 × 8`，物理容量上限，专治巨值）；
    //       换片时 `resetProbedDuration` 连 `_preciseDuration` 一起清（否则新片会被
    //       旧片的值当基准误判），靠看守每秒把 mpv 当前值喂回来补上。
    // ────────────────────────────────────────────────────────────────────────
    // ── v180（versionCode 180，versionName 涨到 1.6.11：功能轮）──────────────
    //     用户：「请对网络位置模块（alist 协议）的上传到远程功能做以下优化：
    //            ① 上传时按单条目显示当前已上传容量与总容量；
    //            ② 修复视频预览：底部暂停/播放控件在时长很长时显示不全、过小；
    //            ③ 补全 alist 的复制、移动操作，支持单文件和单目录；
    //            ④ 设计并补全 alist 的批量操作（复制、移动、删除），明确进入多选的
    //               方式，确保与现有操作不冲突」。
    //
    //     〔①〕上传面板 `TaskRow` 的进度条下面补一行「已上传 x / 共 y」
    //       （`MediaFormatUtils.formatFileSize`）；总量未知（sizeBytes<=0）时只报已传量，
    //       不编一个「共 0 B」。进度条保留 —— 它是「大概到哪」的快速视觉，
    //       文字回答「还差多少 MB」，两者互补。
    //     〔②〕预览里的 `MediaController` 换成自绘控件条，根因见
    //       `NetworkUploadSheet.VideoPreview` 的 KDoc：MediaController 的尺寸由系统主题
    //       与锚点窗口决定，锚在 16:9 画面框里本就矮；时长变成 `12:34:56` 后两侧文本
    //       把中间进度条挤没 ⇒ 就是「控件过小/不全」。现在固定 56dp 高控件栏
    //       （44dp 播放键 + 最小宽度时间 + 吃剩余宽度的 Slider），与时长无关。
    //       控件放在画面**下方**而非浮层：VideoView 是 SurfaceView，同层 Compose 盖不住。
    //     〔③〕`AlistClient.copy`（POST fs/copy，与 fs/move 请求体同构）+
    //       `ops/NetworkFileOps`：移动走「撞名先在本目录改名再移」（复用工具箱
    //       `toolboxUniqueName`）；复制**不能改源名**，撞名改走「目标临时目录 →
    //       复制 → 改名 → 移出 → 删临时目录」，绝不覆盖。自身嵌套先拦掉。
    //       入口：长按菜单「复制到…/移动到…」→ `NetworkFolderPickerSheet` 选目标目录。
    //     〔④〕多选态 `selectionMode` 是**显式开关**（不是「选中集非空」的派生态：
    //       ⋮ 菜单「批量选择」要能从零开始挑）。入口两个：⋮「批量选择」、长按菜单
    //       「选择」（勾上该条）。选中态复用 `SelectionState` + `BrowserTopBar` 的
    //       `SelectionTopBar`（新开 `onCopyClick`/`onMoveClick` 两槽位）⇒ 与 Emby /
    //       本地浏览同一套观感。卡片勾选外壳 `NetworkSelectableFrame` 包住四种卡，
    //       点击由 `onItemClickOverride` 统一接管；长按在多选态改为切换勾选。
    //       批量删除二次确认、写操作期间 `NetworkOpProgressDialog` 显示 x/y。
    //     与本轮无关的旧文件一律不动；写操作仍只对 AList（supportsWrite）开放。
    // ────────────────────────────────────────────────────────────────────────
    // ── v181（versionCode 181，versionName 涨到 1.6.12：功能轮）──────────────
    //     用户：「能不能那个文件选择器做一个搜索的功能，搜索文件和文件夹，然后你看
    //            看还有没有能提高用户体验的地方」＋「现在最多 6000 项目，如果我想
    //            找到 6000 之外的项目怎么办」。
    //
    //     〔①〕【文件选择器搜索】「文件 / 文件夹」两档的路径条右侧加放大镜，
    //       走 `collectFileHits()`（BFS 按名字匹配，`contains(ignoreCase)`，
    //       **不做空格分词** —— 文件名本身常带空格）。要点：
    //       - 起点是**当前卷的根**而不是当前目录（在 `Download/某剧/S01` 里搜，
    //         要找的东西多半在隔壁目录；按当前目录搜会「越往里越搜不到」）；
    //       - 边扫边出：每 120ms 或每攒 24 条刷新一次，首屏几百毫秒就有东西；
    //       - 三条护栏：500 条 / 800 个目录 / 8 层深，撞上任一条都置 `truncated`
    //         并由状态行明确说「结果可能不全」——悄悄少给几条比搜不到更糟；
    //       - 跳过 `.` 开头的隐藏项；每次 listFiles 都 `withContext(IO)`。
    //       命中行标出**父目录**（跨目录时同名文件才分得清）；点目录 = 跳进去并
    //       退出搜索，点文件 = 直接进选中集（可跨目录累积）。
    //
    //     〔②〕【6000 条之外】相册模式原先 `MAX_ITEMS=6000` 是硬顶，更早的照片等于
    //       不存在。两条出口：
    //       - **按文件名搜索**（`AlbumMediaSource.searchByName`）：`_display_name LIKE`
    //         直查 MediaStore，**完全不受 6000 约束**；
    //       - **加载更早的内容**：`loadMore()` 按 `date_added` 键集分页（不是 OFFSET：
    //         图片/视频是两张表，offset 对不上统一的「第 6000 条」），一次 2000 条；
    //         相册条「全部」的计数改显示 `6000+`，明示还有没读的。
    //
    //     〔③〕【进度页】总进度下方加「速度 · 剩余约 x 分 y 秒」。速度在 UI 侧 1 秒
    //       采样 + 指数平滑（单次采样会被缓冲冲刷放大到几十 MB/s，原样显示就是乱跳），
    //       不进 `UploadBatch` —— 它只是展示量，每秒推进状态流会让整张任务列表重组。
    //       `formatEta()` 只说量级（「3 分 20 秒」而非 199 秒），精确到秒是假精确。
    //
    //     〔④〕【记住上次的档位】`NetworkUploadCenter.lastMode`：老从「相册」起步，
    //       对天天传文件夹的人是每天多两次点击。
    //
    //     ⚠️ 相册搜索与文件搜索是两套：前者走 MediaStore 的名字索引，后者走文件系统
    //       名字匹配，根不同、上限不同，状态不共用。
    //
    //     〔⑤〕相册搜索框的 placeholder 是「搜索文件名…」——**不写「不受 6000 条上限
    //       限制」**。上限是实现细节，摆在输入框里既像免责声明、又用「6000」这个用户
    //       从没见过的数字制造困惑；能搜到就够了。真撞上 `SEARCH_LIMIT` 时下方仍会
    //       照实说「只显示前 N 条结果，换个更精确的关键词」，该交代的一句不少。
    //
    //     〔⑥〕相册轨道重做（用户：「全部视图下那个滚动的文件夹选择能不能重新设计
    //       一下，设计个好看的好用一点的方案」）：
    //       - 每个相册 chip 前面加 **24dp 封面小头像**（该相册最新一张）—— 纯文字 chip
    //         只能靠读名字找，十几个相册全长得一样，眼睛没有落点；
    //       - 「全部」的头像是**最新四张的四宫格拼贴**，不是第一张（否则和最新那个
    //         相册长得一模一样，两个挨着的 chip 会互相冒充）；
    //       - 「全部」**钉在轨道外**，不参与横向滚动：它是最高频目标，相册一多就会被
    //         挤到视野之外，那时只能一路滑回最左；
    //       - 右缘 24dp **渐隐**（`derivedStateOf { railState.canScrollForward }`，
    //         滑到头就消失）—— 最后一张被切一半不足以暗示「还能滑」；
    //       - 选中 = 主色薄底 + 主色描边 + 名字变主色（单靠一层谁都可能漏）；
    //       - 选中项被挤出视野时自动带回（只在**已经看不见**时滚，否则每点一下
    //         轨道都会莫名跳一下）；
    //       - 为什么不用「封面在上、名字在下」的竖向大卡片：宽 64dp 会把「微信图片」
    //         截成两个字，还比 chip 高 50dp —— 从网格里硬抠掉近一行缩略图。
    // ────────────────────────────────────────────────────────────────────────
    // ── v182（versionCode 182，打磨轮不涨名，versionName 仍为 1.6.12）──────────
    //     用户反馈：「ui 重构下吧 相册视图的区域太小了 现在东西塞的给人感觉很杂乱
    //     很挤 一点都不优雅」。病根是**纵向预算全被界面外壳吃掉**：标题行 60 + 模式 chips
    //     40 + 相册顶栏 40 + 面板标题 40 + 常驻搜索框 48 + 「全部照片」两行 60 + 底部条 110
    //     ≈ 400dp，留给缩略图只剩三百多。这一轮只做「把地方腾出来 + 去掉重复信息」：
    //     ① 【面板独占内容区】`albumPickerOpen` 时整个顶栏让位 —— 相册按钮此刻毫无意义
    //        （同一件事说两遍）。面板自带 48dp 窄头：返回箭头 + 「相册」+ 放大镜。
    //     ② 【搜索框改为按需】相册面板的搜索框不再常驻，点放大镜才出现（48dp 只在要搜时占）；
    //        此时 autoFocus 恢复 true —— 用户主动点的放大镜，就是要打字。
    //     ③ 【「全部照片」两行 → 一行】34dp 拼贴 + 名称 + 「N 项」+ 勾，高度 60 → 48。
    //     ④ 【面板网格呼吸】左右 padding 12 → 16、封面圆角统一 `CellCorner` 12dp、
    //        选中态加角标勾（仅描边在暗色封面上看不清）。
    //     ⑤ 【外壳瘦身】标题行 top 18 → 14、ModeChip 竖向 7 → 5、相册顶栏内边距 6 → 2/4、
    //        底部条四周 20 → 横 16 / 竖 10 且间隔 10 → 8（约省 20dp）。
    //     净效果：缩略图区与相册面板各多出 ~100dp，且面板里不再有三层标题叠罗汉。
    // ────────────────────────────────────────────────────────────────────────
    // ── v183（versionCode 183，功能轮不涨名，versionName 仍为 1.6.12）──────────
    //     用户需求：「相册里面可以排序吗比如创建时间修改时间名称大小随机 可以第一次升序
    //     第二次降序第三次升序这样循环 然后有一个升降序指示箭头」+「排序和筛选放一起吧」。
    //     ① `AlbumItem` 新增 `dateModified`（MediaStore `date_modified`）：原来只读
    //        `date_added` = 加进媒体库的时间，而「创建时间」在用户心里往往是文件的
    //        修改时间（从电脑拷进来的老照片两者能差几年）。个别 ROM 不回这一列 ⇒
    //        退回 `date_added`，不让整列塌成 0。
    //     ② `AlbumSort` 五项：创建时间 / 修改时间 / 名称 / 大小 / 随机，各带
    //        `defaultAscending`（时间与大小默认降序 —— 没人想先看十年前的照片；名称默认 A→Z）。
    //     ③ 再点当前字段 = 反向（连点即升/降循环）；换字段 = 用它默认方向；
    //        「随机」没有方向，再点一次换种子重洗。状态存 `AlbumSortMemory`
    //        （object + mutableStateOf）：面板每次打开都是新组合，`remember` 会丢。
    //     ④ 名称用**自然序**（`IMG_2` 在 `IMG_10` 前），纯字典序会让整库 IMG_xxxx 失去意义。
    //     ⑤ 排序与筛选合进 `SortFilterMenu`：一个 Tune 图标 + 常驻 11dp ↑/↓，
    //        菜单内分「排序」「类型」两段。分成两个图标要多吃 40dp 顶栏宽度，
    //        相册名一长右边就开始互相挤。
    //     ⑥ 排序永远在筛选之后（先决定看哪些，再决定怎么排）。
    // ────────────────────────────────────────────────────────────────────────
    // ── v184（versionCode 184，修复轮不涨名，versionName 仍为 1.6.12）──────────
    //     用户反馈：「点击进度条某个地方 他直接跳到很远的地方 不是每次都这样
    //     比如我点击 30%的地方 他直接跳到 80%」。
    //     根因是两处叠加，都在 SeekbarRow：
    //     ① 【旧时长】`pointerInput(Unit)` 的 block **只在 key 变化时重启**，
    //        闭包抓到的 `duration` 是第一次组合那一刻的值。换集、时长看守探回真值
    //        （.mts 先报 0/偏小）、`safeDuration` 被抬高之后它都是错的 ——
    //        点 30% 会按「旧时长 ÷ 新时长」放大，正好是「跳到很远」的形状。
    //        改：`rememberUpdatedState(duration)`，手势里读 State 不读参数。
    //     ② 【双重映射】外层同时挂了 `detectTapGestures` 和 `detectDragGestures`，
    //        里面还压着一个真的 `Slider`。一次轻点常常既满足 tap、又满足「位移过
    //        slop 的 drag」，三个入口用两套映射（全宽 vs Slider 的内缩）各算一遍，
    //        谁最后落地取决于手指抖了几像素 —— 这就是「不是每次都这样」。
    //        改：Standard/Thick 交给 Slider 自己处理（它本来就支持点轨道跳），
    //        波浪样式（自己画、不处理手势）由**一个** `awaitEachGesture` 循环接管：
    //        按下即到位，过 slop 后连续跟随，收尾只有一条路。
    //     ③ 顺带修掉「64dp 大触摸区」的假注释：外面那层 `padding(vertical=8.dp)`
    //        早把它压成了 32dp；现在触摸区真占满 48dp。
    // ────────────────────────────────────────────────────────────────────────
    // ── v185（versionCode 185，修复轮不涨名，versionName 仍为 1.6.12）──────────
    //     用户反馈：「收藏页里面的排序好像不太对劲，排序的方式可能是按媒体的添加
    //     时间排序的，而不是收藏时间」。
    //     排查结论三条：
    //     ① 标签在撒谎：「最新添加」排的是 `DateCreated`（媒体入库时间），与收藏无关。
    //        改：更名「入库时间」，菜单里明写「不是收藏时间」。
    //     ② Emby/Jellyfin **没有**收藏时间字段（UserItemDataDto 无该属性、ItemSortBy
    //        无 DateFavorited、官方功能请求 #4193 仍开放）⇒ 服务端排不了。
    //        改：新增本地账本表 `favorite_marks`（Room v19→v20），在收藏两个入口
    //        （toggleFavorite / setFavoriteBatch）落时间戳，新增「收藏时间」排序；
    //        没记过的老收藏退回入库时间兜底，保证「刚收藏的一定排最前」。
    //     ③ 真凶：分页按 `SortBy=SortName` 切、排序在本地做 ⇒ 选「入库时间↓」实际是
    //        「名字最靠前那 100 条里最晚入库的」，真正最新的根本没被拉下来。
    //        改：名称/年份/评分/入库时间四档**下推服务端排序**（分页与排序同口径），
    //        换排序即按新口径重拉首页，并把排序口径并进页内缓存 key；
    //        「收藏时间」服务端排不了 ⇒ 先自动补拉至多 10 页再本地排。
    // ────────────────────────────────────────────────────────────────────────
    // ── v186（versionCode 186，功能轮不涨名，versionName 仍为 1.6.12）──────────
    //     用户需求：「把系统相册分享的功能落盘」——相册/文件管理器里选好素材，
    //     直接「分享」到本应用，落进 AList 的某个目录（不用先开 App 再翻目录选文件）。
    //     ① 新增 `ShareUploadActivity` + SEND / SEND_MULTIPLE filter（image/video/audio）：
    //        `SharedUploadIntent.parse` 收 EXTRA_STREAM（单/多）+ ClipData 三路来源，
    //        按批去重、清洗文件名、缺扩展名时按 MIME 补。
    //     ② ⚠️ content:// 的读权限绑在接收它的 Activity 上 ⇒ 解析在 `onCreate` 当场做，
    //        上传期间返回键改成 `moveTaskToBack`（不 finish、权限不释放），
    //        否则多文件串行传到第 5 个时前 4 个成功、后面全 SecurityException。
    //     ③ 目标位置（连接 + 目录）落偏好（`share_upload_connection_id` / `share_upload_dir`）：
    //        分享是冷启动入口，每次都重选等于没有这个功能；换连接时目录自动作废。
    //     ④ 进度直接复用 `TransferPane`（`onBack` 改成可空 ⇒ 分享这批没有「选择器」可回，
    //        不再显示「继续选择」），并补上「重试失败项」只重传失败的那几条。
    // ────────────────────────────────────────────────────────────────────────
    // ── v187（versionCode 187，修复轮不涨名，versionName 仍为 1.6.12）──────────
    //     用户反馈：「上传到网络位置」看不到标题、音频只有一个图标也不能预览；
    //     以及进度页上点音频的预览按钮会报 `Failed to create image decoder`。
    //     ① 预览器抽成 `upload/preview/MediaPreview.kt`，**按类型分流**：
    //        图片 → Coil 解码；视频 → `VideoView` + 自绘控件条；音频 → `MediaPlayer`
    //        （异步 prepare、`seekTo`、内嵌封面 `MediaMetadataRetriever`）+ 同一套控件条。
    //        判别唯一入口 `previewKindOf(name, mime)`：扩展名优先、MIME 兜底，
    //        返回 null（pdf / txt / 字幕 / 压缩包…）⇒ **不提供预览入口**。
    //        这修掉了「不是视频就当图片」——那正是音频/PDF 撞上图片解码器的原因。
    //     ② 分享页的缩略图横条改成**竖列表**：每行 = 封面 + 文件名（两行）+ 类型/大小
    //        + 眼睛按钮，整行可点开预览（deck 只含能预览的项，翻页不会停在空屏上）。
    //     ③ 进度页的预览缩略图只给能预览的格式；音频格子画音符而不是走 Coil。
    // ────────────────────────────────────────────────────────────────────────
    // ── v188（versionCode 188，修复轮不涨名，versionName 仍为 1.6.12）──────────
    //     用户反馈：300MB 的文件、上传速度都 7MB/s 了，预计时间一开始却报「2 小时」，
    //     而且不会自己修正过来。
    //     ① **单位错了一千倍**：`formatEta(remaining * 1000 / speedBps)` ——
    //        `字节 ÷ (字节/秒)` 本来就是秒，多乘的 1000 让它按毫秒当秒读。
    //        300MB 剩 52MB、7MB/s 时真值 7 秒，界面算出来 7084 秒 = 「1 小时 58 分」。
    //     ② 速度估算换成 `UploadSpeedometer`：6 秒滑动窗口的平均，替代「1 秒瞬时 +
    //        (旧×2+新)/3 低通」。后者会被起播那两秒的突发（TCP 慢启动 + 内核发送缓冲
    //        一次吞掉好几 MB，`sentBytes` 数的是本地读出来的量）灌成几十 MB/s，
    //        再要十几秒才洗掉；窗口法既抗单点抖动，真变速也能在 6 秒内收敛。
    //        ≥4 秒历史后，窗口值高于整批平均 2.5 倍时按整批平均算（那是缓冲在灌）。
    //     ③ 跨度不足 2 秒就不出结论（`etaSeconds = null`），界面上只显示速度 ——
    //        起播阶段给一个必然被自己打脸的数，比晚两秒给更糟。
    //     ④ 「还要传多少」改看 `UploadBatch.remainingBytes`：只算待传/在传的任务，
    //        失败和取消的字节不再挂在剩余里（否则剩余时间永远收不到 0）。
    // ────────────────────────────────────────────────────────────────────────
    // ── v189（versionCode 189，功能轮不涨名，versionName 仍为 1.6.12）──────────
    //     用户点名的一批「上传体验 + 便携性」补齐（11 项一次做完）：
    //     ① 上传补**前台服务 + 通知进度**：`UploadForegroundService`（dataSync 类型，
    //        每秒刷一条含速度/剩余/百分比的进度通知，运行中带「取消上传」动作）；
    //        进程被切到后台、息屏也不再被系统掐掉。
    //     ② 失败重试与「跳过这个文件」：任务行右侧加单条「跳过」（在传的也能掐）与
    //        「重试」；底部「重试 N 项」只重跑失败/跳过的（同批内原地重跑，不换批次号）。
    //        `UploadTask.skipped` 与「整批取消」分开结算，文案与下一步都不同。
    //     ③ 队列落盘：`UploadQueueStore` 只存**未完成项**的可重开数据源（相对路径 + uri
    //        + 大小），面板重开时给「上次有 N 个文件没传完 / 继续 / 忽略」，7 天过期。
    //     ④ 预览左右滑动翻页（56dp 阈值，只认水平方向，滑块照旧能拖）。
    //     ⑤ 网格自适应列数：相册照片与相册封面两处 `GridCells.Fixed(3)` → `Adaptive`
    //        （108dp / 104dp），平板、折叠屏展开、横屏不再被拉成三格巨图。
    //     ⑥ 大字体不截断：任务行文件名、失败原因、选择器行标题放宽到两行（原来单行
    //        省略，1.5 倍字体下只剩「IMG_20…」）。
    //     ⑦ 进度页可最小化：底栏出现「上传中 N%」胶囊，点一下回到进度页。
    //     ⑧ 分享传完**自动回原 App**（偏好 `share_upload_auto_back`，默认开）：
    //        有失败/跳过时不自动退 —— 那一刻正是用户要看结果的时刻。
    //     ⑨ 目标目录选择器支持**新建文件夹**（`fs/mkdir`）：建完直接进新目录；
    //        非 AList 协议不显示入口。
    //     ⑩ 预览里视频/音频播完自动跳下一条（界面开关 + 偏好 `preview_auto_advance`）；
    //        **混排**（视频/照片/音频同叠）下照片按 3 秒停留接力，连播不会卡在图上。
    //     ⑪ 相册「最近使用」3 → 6 个，并**落盘时间戳做衰减**（超过 30 天自动出场）。
    //     ⑫ 速度/剩余时间的采样收成 `NetworkUploadCenter.stats` 一处，
    //        面板与通知读同一份（各算一份会出现两个不一样的数字）。
    // ────────────────────────────────────────────────────────────────────────
    // ── v190（versionCode 190，修复轮不涨名，versionName 仍为 1.6.12）──────────
    //     用户点名两件事（上传 ×1、播放器崩溃 ×1）：
    //     ① 上传**可以暂停 / 继续**，并且通知栏能直接按：`UploadBatch.paused` 与
    //        `CancelToken.paused`；通知动作 `ACTION_PAUSE / ACTION_RESUME / ACTION_CANCEL`。
    //        ⚠️ AList 的 put 没有断点续传 ⇒ 暂停 = 立刻中断当前文件、退回 Pending，
    //        恢复时**整份重传**（界面上写清楚）；已传完的不动。
    //        ⚠️ 暂停中的批次 **不能**当「已结束」：`settle()` 保留 Pending、不 emit
    //        completed、不清落盘队列，通知停在「上传已暂停」并给「继续上传」。
    //     ② 分享上传「传完自动回原 App」遇到**手动暂停**时不退（`mine.paused` 拦一道）：
    //        那一刻用户明确在操作它，退出去等于把人赶走。
    //     ③ mpv 播**损坏的视频**不再闪退：
    //        · `PlayerObserver` 每条回调都进 `runCatching` —— 这些回调从 libmpv 的
    //          native 线程经 JNI 进来，抛出去就是**未捕获异常 = 进程直接死**；
    //          损坏文件的属性值（缺字段 / 空串 / NaN / 0）本来就不保证合法。
    //        · `MPV_EVENT_END_FILE(reason=error)` 且这一条**一帧都没出过** ⇒ 翻成
    //          `PlaybackErrorCard`（原来是黑屏 + 转圈转到天荒地老）。
    //        · 错误卡底部那句改成对「死链」和「坏文件」都成立的说法。
    // ────────────────────────────────────────────────────────────────────────
    // ── v191（versionCode 191，修复轮不涨名，versionName 仍为 1.6.12）──────────
    //     用户两句话：「没完整上传会在 alist 留一个残缺文件，把它删掉」「既然无法断点
    //     续传，取消要警告、用户同意了才取消，别叫暂停，单条也能取消」。
    //     ① **残缺文件清理**（`AlistClient.upload`）：`fs/put` 是「服务端从头写一条
    //        完整流」，中断（失败 / 取消 / 单条取消 / 网络断）时目标路径上会留半截文件。
    //        ⇒ 失败收尾时 `fs/remove` 删掉，但**只删这一次才出现的文件**：
    //        起传前先 `fs/get` 问一次（查到 ⇒ 原本就有，不动；明确 not found ⇒ 我们造的，
    //        删；查不到 ⇒ 保守不删）。同名覆盖时删掉等于把用户已有数据弄丢，比留个
    //        坏文件严重得多。清理用 `NonCancellable` 包住（否则整批取消时协程已 cancel，
    //        清理静默变成空操作）。
    //     ② **告诉用户发生了什么**：失败行显示「上传失败：<原因>」，清掉了残留就再补一句
    //        「已清理服务器上的残留文件「<完整路径>」」；结果横幅也直接摆第一条失败原因
    //        （任务列表几十行，让用户自己找那条红的太不厚道）。
    //     ③ **取消前必须确认**：整批「取消这批上传任务」与单条「取消」都先弹确认框，
    //        正文写清代价 —— 已传部分作废、服务端残留会被删、下次只能从头再传；
    //        已经传完的文件不受影响。已经传完/已传一半的条数按现场算。
    //     ④ **删掉「暂停 / 继续」**：AList 没有断点续传 ⇒ 暂停是假动作，恢复必然整份
    //        重传，叫「暂停」只会让人以为回头能接着传。`UploadBatch.paused`、
    //        `CancelToken.paused`、`pause()/resume()` 全部移除；通知栏不再有动作按钮
    //        （取消不可逆，必须回到界面确认），只留进度 + 点开回到 App。
    //     ⑤ 单条语义改名为「取消」：`skipTask` → `cancelTask`，`UploadTask.skipped` →
    //        `cancelledByUser`（仍然是「只是这一条，回头能重试」，与整批取消区分开）；
    //        分享页「传完自动回原 App」相应改为只看失败 / 取消。
    // ────────────────────────────────────────────────────────────────────────
    // ── v192（versionCode 192，功能轮涨名，versionName 到 1.6.13）：上传后回收手机空间 ──
    //     用户的方案：一个「上传后自动删本机文件」的开关 + 一个手动挑选删除的入口；
    //     并追问「手动删为什么要判断哪些文件传过 —— 一批传完我想删第 1、3 个留第 2 个」。
    //     ⇒ 手动清理**不需要跨会话台账**：`UploadBatch.tasks` 就是那一批的名单。
    //     ① **服务端回查是前提**：`AlistClient.upload` 从 `Result<Unit>` 改成
    //        `Result<UploadVerify>` —— `fs/put` 返回 200 只代表驱动收下了，不代表落盘的
    //        字节数对得上（本地盘 / SMB / FTP 都是流式写）。传完再 `fs/get` 比一次：
    //        一致 ⇒ Confirmed；不一致 ⇒ 判失败并清掉残缺；**查不到 ⇒ Unverified**
    //        （照常算成功，但不许删本地）。「问不出来」既不能当失败，也不能当可删。
    //     ② **自动删除开关**（默认关）：面板底栏上方一行，只在已选 ≥ 1 项时出现，
    //        副标题给「可释放 X GB」。首次打开先弹一次代价（云盘就此成为唯一副本），
    //        之后不再拦。它是**落盘偏好**（`upload_settings`），不是一次性选择。
    //     ③ **结束态手动清理**：结果横幅里「清理本机副本 · X GB」（自动删除开着时不给，
    //        那时已经删光了）⇒ `TransferPane` 进多选态：标题换「选择要删除的本机文件」、
    //        横幅换成一句说明、行右端把状态文字换成 Checkbox、底栏换成 [取消][删除 N 个]。
    //        可选集 = `UploadTask.canDeleteLocal`（成功 + 服务端确认过 + 本地还在）；
    //        失败 / 取消的行**永远不给删** —— 本地是唯一副本，重试还要靠它重新 open()。
    //     ④ **删除实现**（`LocalCopyCleaner`）：相册来源走 `ContentResolver.delete`
    //        （按路径删会在媒体库留一条点不开的记录），文件来源走 `File.delete()`。
    //        失败是正常业务分支而非异常（外置卡只读 / 被占用 / 权限被收回），逐条写回状态。
    //     ⑤ 删成功后 `previewUri` 置 null（`deckOfTasks` 本来就按它过滤，预览入口自动消失），
    //        行副标题补「已从本机删除 · 释放 X」/「本机文件没删掉：<原因>」。
    // ────────────────────────────────────────────────────────────────────────
    // ── v193（versionCode 193，修复轮不涨名，versionName 仍为 1.6.13）──────────
    //     ① 多选清理页补「全选 / 取消全选」（用户要求）。全选只圈 `canDeleteLocal` 的条目
    //        —— 失败 / 取消的行本来就没有勾选框，把它们塞进集合会让底栏数字比屏幕上
    //        看得见的勾多。底栏仍是两个控件（全选 + 删除），退出多选交给头部 ×。
    //     ② 提示文案统一改为工程化表述（用户要求「一些提示文本换成工程化的表述」）：
    //        术语固定成「本机文件」对「远程副本」（不再混用「原文件」「云盘上的那一份」）；
    //        数量单位统一用「项」；确认框从叙事改成结论式（「以下 N 项在 X 已有大小校验
    //        通过的远程副本」）；按钮回到标准「启用 / 取消 / 删除」。
    //        `LocalCopyCleaner` 的失败原因也改陈述句（「无删除权限，权限可能已被收回」
    //        「存储为只读，无写入权限」），`服务器` 统一为 `服务端`。
    // ────────────────────────────────────────────────────────────────────────
    // ── v194（versionCode 194，修复轮不涨名，versionName 仍为 1.6.13）──────────
    //     4K 高帧率片源「像 PPT」的排查与修复（用户反馈：2160×3840@60、H.264 Main、
    //     27.7 Mbps 卡到不可看，切硬件解码无改善；同机其他播放器流畅 ⇒ 设备能吃下这个规格）。
    //     ① 新增「直出模式」（`DecoderPreferences.directOutput`，默认关）：
    //        `vo=mediacodec_embed` + `hwdec=mediacodec` 的零拷贝路径。默认的 gpu / gpu-next
    //        下 mpv 永远选不到零拷贝那一档，只能走 `mediacodec-copy` ——
    //        4K 每帧 12.4 MB 回拷 + 12.4 MB 纹理上传，2160×3840@60 ≈ 1.5 GB/s，中端 SoC 吃满。
    //        代价：mpv 侧字幕 / OSD / 着色器 / 截图失效，故默认关且文案写明。
    //     ② `hwdec` 去掉永远选不上的第一档 `mediacodec`，改 `mediacodec-copy,no`
    //        （原来那个写法会让人误判「已经在零拷贝硬解」）。
    //     ③ `vf=format=yuv420p` 收窄到软解路径：硬解下强转是每帧一次全帧 swscale，
    //        还让 `vd-lavc-dr` 失效。
    //     ④ 直出模式下不挂 deband / Anime4K：`mediacodec_embed` 没有滤镜链与 GL 渲染器，
    //        硬挂会让 mpv 判定「该 vo 不支持滤镜」而推翻整条播放链。
    //     ⑤ 诊断埋点 `steadyStateProbe()`：首帧后 3 秒落盘 `hwdec-current` /
    //        `estimated-vf-fps` / 解码器与 vo 各自的丢帧计数（详细日志开启时才写）。
    // ────────────────────────────────────────────────────────────────────────
    // ── v195（versionCode 195，修复轮不涨名，versionName 仍为 1.6.13）──────────
    //     v194 的真机反馈：开了直出模式、也弹了「直出未生效」，画面依旧均匀地慢；
    //     同机 media3（GSY/ExoPlayer 内核）流畅 ⇒ 设备能吃下，问题在 mpv 这条链。
    //     ① 把读数搬到明面上：直出模式下首帧 3 秒弹一次 Toast，内容就是
    //        `hwdec=… vo=… WxH src/out fps disp fps decDrop/voDrop`。
    //        「直出没生效」到底是 vo 没切过去、还是 hwdec 掉回软解，一行字就能分清 ——
    //        这两种原因的修法完全相反，再猜就是浪费用户时间。
    //     ② `PlayerDiagLog.forceLog()`：这条路绕过「详细日志」开关。开着详细日志会给
    //        mpv 加 `msg-level=all=v` + `log-file`，本身就可能拖慢播放，拿它测「还卡不卡」
    //        是自欺；关键结论必须能在关着日志时落盘。一次播放只写一两行。
    //     ③ `opengl-pbo=yes` + `opengl-early-flush=no` 提到通用段：纹理上传改走 PBO，
    //        削掉 copyback 路径上同步上传带来的周期性停顿。原先只写在
    //        `applyAnime4KShaders()` 里 ⇒ 不开 Anime4K 就等于没有这层优化。
    // ────────────────────────────────────────────────────────────────────────
    // ── v196（versionCode 196，修复轮不涨名，versionName 仍为 1.6.13）──────────
    //     v195 真机回报：Toast 显示「直出已生效」，但症状变成「放两三秒就卡住」。
    //     直出生效 ⇒ 解码与输出路径已与 media3 对齐（同为 MediaCodec 零拷贝），
    //     且「卡住」是 rebuffer 形态而非丢帧形态 ⇒ 剩下的差异只剩**缓冲深度**：
    //     ExoPlayer 默认 50 秒纯内存池，这边 64MB / 8 秒，27.7Mbps 下 8 秒池子
    //     一次网络抖动就抽干。对齐措施：
    //     ① demuxer-max-bytes 64→192MB（isLowRamDevice 维持 64），back 固定 64MB；
    //     ② cache-secs / demuxer-readahead-secs 8→45（低内存设备维持 8）；
    //     ③ cache-pause-initial=yes + wait=4：起播前先攒 4 秒，别贴地起飞
    //        （与被注释掉的 `cache-pause` 死局不同：这只是起播门槛）；
    //     ④ 落盘缓存默认开→关（PlayerPreferences.diskCacheEnabled）：写穿模式让
    //        每个字节都过一次「写+读」IO，还跟后台上传抢盘，media3 纯内存对照组
    //        流畅 ⇒ 实时性优先，跨会话复用降级为手动开关。
    // ────────────────────────────────────────────────────────────────────────
    // ── v197（versionCode 197，versionName 涨到 1.6.14：功能轮）──────────────
    //     Emby 媒体库「随机抽卡」：顶栏搜索键左侧新增入口，从**当前视图**范围随机抽一条
    //     视频，用卡牌手游式的开卡动画揭晓，揭晓后可立即播放 / 重抽 / 取消。
    //     ① 取数复用 `loadRandomForView`（分类档位、筛选、搜索词全部照旧生效），新增
    //        `limitOverride` —— 池子取 20 条、卡面只展示 1 条；跟着「随机播放数量」取 1 条
    //        的话重抽几乎必然抽回同一部。抽中的条目再补一次 `loadItemDetail`
    //        （列表接口不保证带 Overview，而卡面要展示简介），失败就用列表里的版本。
    //     ② 动画在 `EmbyGachaDrawDialog`（独立全屏 Dialog，天然盖住顶栏 / 网格，返回键
    //        直达 onDismiss）：召唤法阵（三圈旋转环 + 60 格刻度 + 30 粒内聚光尘 + 中心核）
    //        → 白光爆发 + 20 道放射线 + 3 层冲击波 → 卡牌自 -82° 翻转展开（cameraDistance
    //        透视）→ 文字淡入。取数期间只播法阵、不揭晓；关闭键全程可用。
    //     ③ 稀有度：评分 ≥ 8 直接 SSR；其余按条目 Id 哈希分配（SSR 18% / SR 27% / R 55%）——
    //        同一部片子每次抽到的档位固定（重抽不会莫名其妙「降级」），全库没评分也照样出 SSR。
    //     ④ 播放走 `launchRandomPlayback`（起播前只给首条探一次直链、整场从头播），与
    //        「随机播放」同一条路径；重抽会尽量避开上一张（池子里只有它时仍返回它）。
    //     ⑤ 抽卡层恒为暗底（不跟随亮 / 暗主题）：亮卡压在暗底上才有被光打亮的感觉。
    //        配色集中在 `GachaInk` / `EmbyGachaRarity`，是「控制条外禁硬编码颜色」的
    //        唯一例外，KDoc 里写明了理由。
    // ────────────────────────────────────────────────────────────────────────
    // ── v198（versionCode 198，修复轮不涨名，versionName 仍为 1.6.14）──────────
    //     四项，全部来自 v197 真机反馈：
    //     ① 抽卡「准备卡池 → 祈愿中」动画被重置：等待期法阵进度由 idle（无穷循环）
    //        驱动 p = idle×0.4，切到蓄能相位后改用 charge（从 0 起）⇒ p 跳到 0，
    //        刻度环 / 卡背摆动 / 中心核一起「闪一下重来」。改为先记下 idle 当前值
    //        作 spinBase，之后 p = spinBase + charge×(1-spinBase)：起点连续、终点仍是 1。
    //     ② 播放器「两个 loading」：mpv 网络流起播时 `paused-for-cache` 几乎必然为 yes，
    //        用户一点屏幕让控件显示，控件层缓冲圈与控件层之外的 `PlayerFirstFrameLoading`
    //        同时成立，两个圈差半个文字高度并排出现。控件层那一支加 `firstFrameRendered`
    //        前置条件（首帧没出时由带「正在加载…」的首帧层独占表示）。
    //     ③ 同一播放器里「起播白色小恐龙、中途缓冲绿色小恐龙」：缓冲圈没传 tint，
    //        播的是 Lottie 原色；与首帧层统一成同一个白色 0.85。
    //     ④ 抽卡支持多抽（设置项「抽卡数量」1/3/5/10，默认 1）：多张按网格错峰翻牌，
    //        点某一张看详情（详情在点开时才补，10 条 /Items 不在揭晓前打）。
    // ────────────────────────────────────────────────────────────────────────
    // ── v199（versionCode 199，修复轮不涨名，versionName 仍为 1.6.14）──────────
    //     多抽网格两项（v198 真机反馈）：
    //     ① 列数改为**按可用空间反推**：原来 `count>=5 -> 5`，400dp 宽的机器上每张只剩
    //        68dp，屏幕上下还空一大半。现在 2..6 列逐档试算（按宽、按高各算一次取小值），
    //        挑能给出最大卡片的那一档 —— 10 张落在 3 列（111dp/张）、6 张 2 列（147dp）。
    //     ② 卡下方显示**番号**：从标题最前面抠（`ABP-123` / `FC2-PPV-1234567` /
    //        `SSIS-001-C`，含全角与 `[ABP-123]` `【中文字幕】ABP-123` 两种前缀），
    //        强制要求分隔符（否则 `Blade2049` 也会被当番号）。只要这一批里有一张认得出，
    //        每张都留一行高度，保证网格行高齐平。
    //     顺带：点开某张卡的详情不再「跳一下」—— 简介区固定 3 行高（异步补到后换字不换框），
    //     且元信息 / 海报 / 稀有度一律用列表里那条，不被详情里多出来的字段撑高。
    // ────────────────────────────────────────────────────────────────────────
    // ── v200（versionCode 200，修复轮不涨名，versionName 仍为 1.6.14）──────────
    //     抽卡四项（v199 真机反馈）：
    //     ① 长按卡片**直接播放**（`combinedClickable`，带长按震动）—— 点仍是看详情。
    //     ② 顶部安全区：Dialog 是 edge-to-edge，10 张时网格会顶到状态栏、压住「本次抽到
    //        N 张」那行。网格 / 单抽卡 / 详情卡统一 `statusBarsPadding()` + 顶部 44dp 预留。
    //     ③ 详情层抬 `zIndex(1f)` + 遮罩加深到 0.82：真机上出现过详情卡被网格盖住。
    //     ④ 起播等待：`launchRandomPlaybackAwait`（挂起版，返回即播放页已 startActivity），
    //        抽卡层据此一直挂着「正在打开」遮罩 —— 原先关掉卡片后是光秃秃的媒体库，
    //        要等 2 秒 prewarm 完播放页才弹出来。
    //     ⑤ 尾排「孤零零一张」：候选同时记 best（最大卡）与 tidy（尾排不只剩一张），
    //        tidy 不小于 best 的 78% 就用它 —— 5 张 2+2+1 → 3+2、10 张 3+3+3+1 → 4+4+2。
    // ────────────────────────────────────────────────────────────────────────
    // ── v201（versionCode 201，功能轮不涨名，versionName 仍为 1.6.14）──────────
    //     多抽底部操作区补齐（用户提的三条）：
    //     ① 「随机一张」：从这一批里随机挑一张直接起播 —— 抽到一堆不想挨个翻的时候，
    //        不用先点开详情、也不用整批入队。走 `onPlay(cards.random())`，与点卡同一条路径。
    //     ② 「全部入队」：整批按揭晓顺序丢进播放队列（第 1 张起播，其余排队）——
    //        刻意**不打乱**：顺序就是刚才一张张看过的顺序，打乱反而失去「刚抽到的这批」的意义。
    //        走 `onPlay(cards)` → `launchRandomPlaybackAwait(多条目)`，与「随机播放 N 条」
    //        同一套列表起播逻辑（只给首条探一次直链）。
    //     ③ 「关闭」加包裹：原来是一行裸字（TextButton），挨着三个有边框的按钮像没做完。
    //        统一改成 `OutlinedButton` + 同一个圆角 / 内边距，颜色降到 `TextSecondary`，
    //        层级仍然是四个里最弱的。
    //     四个键在 360dp 宽的竖屏上挤不开（带图标一个就 100dp 上下）⇒ 竖屏拆两行
    //     （随机一张 + 全部入队 / 再抽 + 关闭），`screenHeightDp < 420` 的横屏仍排一行；
    //     网格的底部预留同步提到 120dp。
    // ────────────────────────────────────────────────────────────────────────
    // ── v202（versionCode 202，功能轮不涨名，versionName 仍为 1.6.14）──────────
    //     抽卡一轮「优化 + 微炫」：
    //     ① 文案「全部入队」→「**队列播放**」：`launchPlaylist` 起的是**新**播放列表，
    //        原队列会被整批替换。「入队」会让人以为在旧队列后面接着排，名不副实。
    //        图标同时换成 `AutoMirrored.Filled.PlaylistPlay`（顺手清掉 PlaylistAdd 的废弃告警）。
    //     ② 「上一批」入口：抽完关掉后这批卡再也找不回来。顶栏抽卡键右侧新增一个
    //        History 键（只在有上一批且不在取数时出现），点开重看那一批。状态成对存
    //        `gachaPrevCards + gachaPrevRollId` —— rollId 必须跟着走，否则 LaunchedEffect
    //        的 key 没变，动画不会重播。
    //     ③ 抽卡海报 480px → **320px**（服务端 `maxWidth` 就是缩放宽度）：网格小卡
    //        111~180dp、详情缩略图 96dp，480 是纯浪费；10 张一次下载省约四成流量。
    //     ④ 动画加两段、都不夸张：蓄满后先「**共鸣**」回缩 160ms（法阵半径 ×0.80、
    //        刻度线缩短、中心核压到 0.70）再炸开；炸开后多一道慢一倍、细一半的
    //        「**回声**」冲击波。顶部文案在共鸣期间切到「共鸣 · 即将揭晓」。
    //     ⑤ 蓄能的缓动从 Linear 换成 FastOutSlowIn：原来匀速转到底，最后一下没有
    //        「拉满」的感觉。
    //     ⚠️ 抽卡 `drillDown = true` 是**有意固定**的，不跟「随机播放手势」设置：
    //        只扫当前层的话，「每部片一个文件夹」的库会抽出空。KDoc 里写明了，
    //        改之前先想清楚这个反例。
    // ────────────────────────────────────────────────────────────────────────
    // ── v204（versionCode 204，功能轮不涨名，versionName 仍为 1.6.14）──────────
    //    ① 杜比视界 Profile 5 偏色修正 + HDR 真正生效：旧开关只写
    //       `target-colorspace-hint`（gpu-next 提示），在默认 OpenGL 后端下等于没开；
    //       改为 `Window.setColorMode(COLOR_MODE_HDR)`。DV P5 开片临时软解读 RPU，
    //       其余片源仍按用户配置硬解，`defaultHwdec()` 是恢复硬解的唯一口径。
    //       判定时机：file-loaded（判 DV profile/properties）、playback-restart
    //       （video-params 稳定）、onDestroy（复位），策略对状态幂等。
    //    ② 【已回滚】共享元素转场 + 三档转场动效：观感不佳，整组撤销，恢复原来
    //       统一的 220ms 横向滑动 + fade。
    //    ③ AList 批量重命名：参考 flut-renamer 的 7 种有序规则链 + 规则记忆，
    //       工具箱抽屉内规则页（不另弹窗口），只改当前目录一层、不递归，
    //       先出对照清单再确认执行；预览与清单共用 `computeRenameBatch`。
    //       追加：{RandomString:N} 确定性伪随机（种子可记忆）、清晰进度 +
    //       失败明细 + 只重放失败项的重试。
    //    ④ 整理工具箱 UI 重做：工具列表改 LazyVerticalGrid 网格卡片（窄屏 2 列 /
    //       平板 3 列，只组合可见项）；批量重命名拆成「设置规则 → 对照预览」两步
    //       多页面，整页不滚、primary 主按钮常驻底部；规则卡改两行（名称独占第一行）、
    //       预览改「修改前 → 修改后」双栏对照，插入随机串改圆角按钮。
    //       目录名单与 computeRenameBatch 结果都 remember 化，消除滚动掉帧。
    // ────────────────────────────────────────────────────────────────────────
    // ── v205（versionCode 205，功能轮不涨名，versionName 仍为 1.6.14）──────────
    //    工具箱网格布局 + 批量重命名「设置规则 → 对照预览」两步页收口；
    //    抽屉滚动性能（名单与预览结果 remember 化）；注释与文案统一用词。
    // ────────────────────────────────────────────────────────────────────────
    // ── v206（versionCode 206，修复轮不涨名，versionName 仍为 1.6.14）──────────
    //     真机反馈四处：
    //     ① 整理工具箱网格卡片的说明被截断：卡片高度从写死 150dp 改 heightIn(min)，
    //        8 条描述统一压到 15 字内（2 列最多两行），maxLines 只当护栏；
    //        顶部说明改为「确认之后才会向服务器发送请求」。
    //     ② 批量重命名「添加规则 → 取消」仍留下一条空规则：新增改成 pendingNewType
    //        单槽，点确定才入链，取消整个丢弃。
    //     ③ 确认清单里「修改前 / 修改后」改上下两行：标签定宽 42dp 对齐，
    //        文件名拿整行宽度、允许换到第 2 行（原来左右双栏各占半行必截断）。
    //     ④ 「对照预览 / 生成预览清单」命名重复：第 2 步改「确认清单」、页内标
    //        「样例 · 前 8 项」、主按钮「扫描全目录生成清单」，扫完仍走结果页。
    // ────────────────────────────────────────────────────────────────────────
    // ── v207（versionCode 207，修复轮不涨名，versionName 仍为 1.6.14）──────────
    //     整理工具箱文案定稿：8 条描述改成工程化表述（扩展名 / 体积 / 写操作 / 规则链），
    //     长度 19~23 字（2 列 3 行，填满卡片且不截断）；会递归遍历子目录的 5 个工具
    //     在表述末尾标「（递归）」—— 标记由枚举的 recursive 字段渲染，与规划器走
    //     planWithWalk 的那批一一对应，不在文案里手写。
    // ────────────────────────────────────────────────────────────────────────
    // ── v208（versionCode 208，修复轮不涨名，versionName 仍为 1.6.14）──────────
    //     视界流「有声无画面 / 无法播放」的兼容性一轮（根因经反编译 AAR 确证）：
    //     ① 容器类失败（PARSING_CONTAINER_*）不再只弹错误卡片，直接交接 mpv——
    //        NextLib 只补解码器、不补解复用器（AAR 内无 libavformat），换解码器必然没用。
    //     ② 视频轨「没有任何渲染器支持」（isSupported=false）单独成判据，阈值 1.5s，
    //        不再等满 4 秒；这是「有声、零报错、无画面」最主要的成因。
    //     ③ 首帧账本拆成两份：frameOnScreen 只认真上屏（故障判据），兜底定时器改写
    //        revealNotified（界面判据）—— 原来兜底会把 stall 判据永久掩盖。
    //     ④ 软解重试改就地切（DecoderManager.selectVideoDecoder(FFMPEG)），不再
    //        release+rebuild；切之前先过 FfmpegLibrary.supportsFormat(mime)，
    //        表外编码切过去等于主动制造「有声无画面」。FFMPEG 模式下 media3 走
    //        「禁用平台渲染器 + 重选轨道」，AUTO 与旧 ON 行为等价，硬解不退化。
    //     ⑤ 起播前预判（FeedStartPlan）：rm/rmvb/wmv/asf/ogm/ogv 与
    //        wmv1/2/3、vc1、rv30/40、vp6、msmpeg4v2/v3、h263 直接交给 mpv，不弹提示；
    //        元数据取自已请求的 MediaSources，零额外网络开销；mpv 起不来则退回内置内核。
    //     仍存的天花板：容器能拆到的范围 = media3 的 Extractor 清单，编码能解到的
    //     范围 = NextLib 那张 25 条 mime 表；要扩容只能 fork 该 AAR。
    // ────────────────────────────────────────────────────────────────────────
    // ── v209（versionCode 209，修复轮不涨名，versionName 仍为 1.6.14）──────────
    //     v208 的判据回归（真机反馈「播得好好的却被判无法播放、还换了内核」）：
    //     ① 根因：`detectNoVideoStall` 拿**位置绝对值**当「在推进」，且 v208 把兜底
    //        定时器从 `frameOnScreen` 里摘了出去 —— 暂停 / 拖动进度停住 / 旋转后暂停
    //        这三种情况首帧账本是空的、位置又大于阈值，于是被判成「解码器不吐帧」，
    //        随即盖遮罩 + 切渲染器 + 换 mpv。旧代码里 1.2s 兜底顺手写 frameOnScreen，
    //        恰好把这类误判全挡住了；拆开后暴露出判据本身不成立。
    //     ② 改成四道闸：出过帧的证据（firstFrameRendered / frameOnScreen）→ 真的在播
    //        （READY + playWhenReady）→ 位置**持续增加**且不是 seek 跳跃（>3s 视为 seek）
    //        → 连续推进够时长（正常 3s、视频轨没人认 1.2s）才判。暂停与 seek 一律不判。
    //     ③ Surface 重建/销毁不再抹掉 `firstFrameRendered`（那是实例级事实）：
    //        否则旋转后继续播会被判死（onRenderedFirstFrame 未必再回调一次）。
    //     ④ 容器类失败增加否决：这一条**已经出过画面**就不换内核（偶发的解析失败
    //        换内核救不了，还会把能放的片子推给旁路），只报错让用户点重试。
    //     ⑤ 预判收窄：多版本条目（MediaSources.size > 1）一律不预判 —— 播放地址不带
    //        MediaSourceId，服务器给的默认版本未必是 MediaSources[0]；编码名单去掉
    //        wmv1/wmv2/msmpeg4v2/h263（个别机型能兼容，误判代价远大于省一轮）。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // ── v210（versionCode 210，功能轮不涨名，versionName 仍为 1.6.14）──────────
    //     视界流亮度记忆（用户反馈「调完退出再进来又变回去了」）：
    //     ① 现状是**从没记过**，不是记了没生效：亮度只是 Activity 的成员变量，
    //        onCreate 每次重新读系统亮度，setBrightness 只写 window.attributes。
    //     ② 接主播放器已有的全局那一路（remember_brightness + default_brightness），
    //        与主线播放器**共用同一份记忆**；按剧那一路有意不接 —— 滑片场景里
    //        滑过去的那条下次基本不会滑回来，按剧记在这里没有意义。
    //     ③ 拖动期只改窗口不落盘（每帧一次 SharedPreferences.edit() 会连做几百次
    //        内存 map 复制），松手时 commitBrightness 记一次。
    //     ④ 命中记忆时必须在 onCreate 连窗口一起压下去：只改指示条起点的话屏幕
    //        还是系统亮度，用户看到的仍然是「没记住」。
    //     ⑤ default_brightness 默认 -1f，读取要做 0.01f..1f 范围校验 —— 把 -1
    //        灌进 screenBrightness 在部分机型上等于最暗，比不接管更糟。
    //     开关默认关，所以行为对没开「记住亮度」的用户完全不变。
    // ────────────────────────────────────────────────────────────────────────
    // ── v211（versionCode 211，功能轮不涨名，versionName 仍为 1.6.14）──────────
    //     体验打磨轮：Cine 两项 + Classic 六项 + 两个搜索缺陷。
    //     ① Cine 详情页随海报变色：取色沿用 Classic 已有的 rememberDominantColor()
    //        （48px 小图 → 24×24 量化 → EmbyColorCache 去重缓存），派生规则**全部**
    //        落在 cineColorsForPoster() 这一个纯函数里，组件一律只读 token。
    //        三条不变量：surface/onSurface/onSurfaceVariant 绝不染（染了就是整页发灰）；
    //        detailScrim 最后一档必须还是 base.surface（剧照与底色才能无缝）；
    //        取不到色原样返回 base —— 半页变色比整页不变更难看。
    //        另：Classic 的 soften 输出是「浅色」，直接铺到 Cine 近黑底会发灰，
    //        故先 saturatePosterColor（相对灰度拉开 1.9 倍）再 toneAtPeak 定峰值亮度。
    //     ② Cine 首页 Hero 静置 6 秒自动轮播：四道开关（生命周期 RESUMED / 首屏可见
    //        firstVisibleItemIndex==0 / 手指按住 / 列表>1 条），且**四个状态全进
    //        LaunchedEffect 的 key** —— 只靠闭包读的话会读僵值，按一下手松开后计时
    //        不重置。按住监听走 PointerEventPass.Initial + requireUnconsumed=false
    //        且绝不 consume，与视界流手势层同一口径（只观察不拦截）。
    //     ③ Classic 六项：海报卡标题改两行且去掉跑马灯（跑马灯让一列标题永远在动，
    //        扫读时比截断更烦）；小操作钮 TextButton → 圆角描边按钮；分区标题与
    //        操作钮文案进 strings.xml（原先硬编码中文，英文环境漏译）；搜索两层
    //        chip 用形状区分（下排 10dp 小方块，语义仍是「问服务端要什么 / 结果切片」，
    //        刻意不合并）；危险确认框的硬编码红改 MaterialTheme.colorScheme.error；
    //        三个底部弹层/对话框内层 heightIn 限高自滚（原先与 sheet 抢手势会卡）。
    //     ④ 搜索数量行口径错配：数量读服务端 totalCount、网格读本地 visibleItems，
    //        本地一过滤就出现「网格是空的、左上角写着 1 项」。改为搜索态按
    //        visibleItems.size 报，0 条直接不显示。
    //     ⑤ 文件夹视图搜不到文件夹：搜索来自全库，Folder 类型被 effectiveTypes
    //        白名单与 effectiveExclude 连剔两道。沿用 isPersonHit 的既有先例加
    //        isFolderHit，**只在搜索态放行**（浏览态零副作用）；另在文件夹视图/
    //        文件夹分类下补一层本地兜底（已加载的那一层里按名字匹配），
    //        distinctBy(Id ?: Name) 去重。已知局限：未翻到的分页不保证搜到。
    //     ⑥ 搜索框旁加「仅本目录」开关（默认关 = 全库，零回归）：打开时给搜索加
    //        ParentId = 当前目录 + Recursive = false，只在这一层的直接子项里按名字找。
    //        两处口径都要接：直连搜索（EmbyClient.searchItems）与全量扫描
    //        （EmbyScanQuery.parentId/recursive）—— 只改一处会让「中文字幕 / 类型标签
    //        筛选下开开关」静默失效。中文字幕+搜词是纯本地二次筛选（不联网），
    //        那条路的范围改用 `item.ParentId == 当前目录` 判，等价且不必重扫。
    //        开关并进「类型筛选」那一排的最前面、用竖线隔开（范围单选 / 类型多选，
    //        两种维度混一排必须有视觉断点）；不新增行、不挤输入框。
    //        只在「真有本目录」的页面出现（文件夹下钻页 / 文件夹分类）：
    //        库根页 Recursive=false 基本搜不到东西，摆一个「一开就空」的开关更糟；
    //        藏起来时状态必须收回 false，否则界面不显示、请求仍偷偷带 ParentId。
    //        cacheKey 只在**搜索态**拼 scope，浏览态的桶与改造前逐字节一致
    //        （否则升级后旧缓存全失效，每个库白重拉一遍）。
    //     ⑦ 文件夹搜索的真实根因（v211 第一版没修好）：本地兜底读的是 `items`，而它是
    //        `remember(cacheKey)` —— cacheKey 含搜索词，敲第一个字就把它重置成空，
    //        于是「按名字把眼前这层目录补进来」拿到的一直是空列表。改成独立的
    //        `layerItems`（按 libraryId 记住、只在浏览态更新），兜底才真的生效。
    //        Emby 的 SearchTerm 本身就不索引容器，这条本地兜底是必要路径而非补丁。
    // ────────────────────────────────────────────────────────────────────────
    // ── v212（versionCode 212，修复轮不涨名，versionName 仍为 1.6.14）──────────
    //     ① 文件夹搜索仍然搜不到（v211 的真 bug）：本地兜底读的是 `items`，而它是
    //        `remember(cacheKey)`；cacheKey 含搜索词，敲第一个字就把它重置成空列表，
    //        于是「把眼前这层的目录按名字补进来」一直补的是空集合。改成独立的
    //        `layerItems`（按 libraryId 记住，只在浏览态更新），兜底才真正生效。
    //        Emby 的 SearchTerm 不索引容器 ⇒ 这条本地兜底是必要路径，不是补丁。
    //     ② 「仅本目录」并进类型筛选那一排的最前面、用竖线隔开：搜索框恢复整行满宽。
    //        范围是单选、类型是多选，混在一排必须有视觉断点，否则会被读成「再勾一个类型」。
    //        组件新增 `localOnly: Boolean?` 参数，null = 整项不出现（首页全库搜索、
    //        库根页没有「本目录」概念），默认值保证另一处调用零改动。
    // ────────────────────────────────────────────────────────────────────────
    // ── v213（versionCode 213，修复轮不涨名，versionName 仍为 1.6.14）──────────
    //     ① 首页「换一批 / 更多」重做：原先只是给 `TextButton` 包了个 12dp 圆角描边，
    //        在分区标题右侧读起来像「一个带框的输入框」，细边线还和海报卡边线打架。
    //        改成胶囊 + 主题色 12% 底 + 主题色文字（`SectionActionPill`），
    //        两个钮之间补 8dp 间距（原先直接贴在一起）。弹窗的「移除 / 取消」改回
    //        `TextButton`（平台惯例），错误态的「重试」改实心 `Button` —— 一个组件
    //        同时伺候分区操作和弹窗按钮，才是上一版别扭的根源。
    //     ② 「仅本目录」旁的竖线没对齐：`LazyRow` 默认 Top 对齐，补
    //        `verticalAlignment = CenterVertically`。
    //     ③ 所有筛选 chip 勾选时宽跳：`leadingIcon = if (checked) 对勾 else null`
    //        会在选中瞬间塞进 16dp 图标，chip 变宽、整排跟着抖（用户原话
    //        「开启了之后多个√ 尺寸会变化」）。统一去掉对勾，选中只靠底色表达 ——
    //        涉及搜索类型筛选、仅本目录、视图弹窗的排布方式 / 卡片样式、只看未看。
    // ────────────────────────────────────────────────────────────────────────
    // ── v214（versionCode 214，功能轮不涨名，versionName 仍为 1.6.14）──────────
    //     ① 【抽卡动画可选】设置 →「抽卡动画」新增 `EmbyGachaStyle`：
    //        CLASSIC（经典翻牌，默认，与旧版完全一致）/ SLOT（滚动揭晓）。
    //        只在**单抽（1 张）**生效：多抽的乐趣在「一张张翻开」，塞进一条轮盘
    //        既看不清也丢掉批量感，所以多抽一律仍走经典翻牌。
    //     ② 【滚动揭晓】横向卡带自右向左滚动，速度曲线是三段 keyframes
    //        （慢启动 → 匀速冲刺 → 长减速），交界处速度对齐，不会「顿一下」；
    //        快段叠一层 `Modifier.blur`（API<31 是空实现，不做假特效）。
    //        中奖区改成**中央方框 + 一条贯穿上下的竖线**（原先的上下小三角读起来
    //        像播放控件的快进键）；停稳给三件事：框缩放咬合 + 描边发亮、框内一道
    //        高光自左向右扫过、外圈光晕推开，外加一次触感反馈。
    //     ③ 【交接不能是 snapTo】原来停稳后 `flip.snapTo(1f)` ⇒ 结果卡**瞬间出现**，
    //        观感是「轮盘被一张大卡砸掉」，白瞎前面 3.6 秒。改为轮盘淡出（260ms）
    //        与结果卡翻正（420ms）**并发**跑，轮盘同时放大 10% 做纵深。
    //     ④ 【重组红线】轮盘上四个会动的量（位置 / 落点 / 扫光 / 淡出）一律以
    //        `() -> Float` 传入，只在 `graphicsLayer` 与 `Canvas` 绘制块里读；
    //        在调用处读 `.value` 等于组合期订阅，16 张海报每帧重组一次。
    //     ⑤ 【空封面】轮盘开转前必须把陪跑卡封面全部取进内存：蓄能那 1.25 秒里
    //        并发预取（`withTimeoutOrNull(3s)` 兜底，某张挂了宁可空一格也不卡住），
    //        取完才 `join()` 放行 —— 否则转起来是一排空框。
    //        陪跑卡只是「多拿一份数据」，不多打一次网络：调用方本来就按 20 条取池子。
    // ────────────────────────────────────────────────────────────────────────
    // ── v215（versionCode 215，修复轮不涨名，versionName 仍为 1.6.14）──────────
    //     【棘爪回弹】停稳那一下不再是「刚好卡在格子上」：滚动曲线带惯性冲过齿位，
    //     再被棘爪顶回落点。中奖卡落点同时改为**随机格位** + 尾部留 3 张陪跑卡
    //     （原先固定末位 ⇒ 停稳后右侧一片空白，用户报「他总是抽最后一张」）。
    //     指示器同期改为**四角取景框 + 准星**（原「方框 + 贯穿竖线」太笨重），
    //     停稳后加常驻呼吸动效（`pulse` 接 idle，2.8s），否则静止那几秒很呆；
    //     交接改为**串行**：轮盘淡出 200ms → 结果卡翻正 380ms。
    //     ⚠️ v214 注释里的「方框+竖线」「淡出 260 / 翻正 420 并发」均已被本版取代。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v216（1.6.14）滚动揭晓 · 回弹改柔和
    //  · 真机反馈「超过之后瞬间弹回去，太僵硬」。两个原因一起改：
    //    ① 位移与时长：0.32 格 / 180ms（≈222dp/s 的突变）→ 0.36 格 / 320ms（≈145dp/s 的滑回）。
    //    ② **合成一条 keyframes**：原来「animateTo(notch) 停住 → animateTo(rest) 拉回」，
    //       两个 animateTo 之间会空一拍（前段收尾帧 dt=0、后段重新计时），手读作
    //       「僵一下 → 瞬间弹回」。现在减速段尾巴直接接回拉段起手（slotSpinSpec）。
    //  · 归位段用 FastOutSlowIn（缓起缓收），不再用起手全速的 LinearOutSlowIn。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v217（1.6.14）拖进度条卡顿：seek 风暴治理
    //  · 症状（真机）：mpv 拖一下进度条「卡好久」，视界流 mpv 同样；yamby 几乎秒播。
    //  · 根因 ①（主播放器）：进度条 onValueChange **每帧**直发 `PlayerLib.command("seek")`，
    //    一次拖动 = 60~120 条命令；网络流上每条都要「丢缓存 → Range 重连 → 重定位 →
    //    关键帧解码」，新命令还掐掉没跑完的旧命令 ⇒ 反复推倒重来，松手后再等最后一条。
    //    视界流 previewSeek 早有 120ms 节流，主播放器没抄这份作业。
    //  · 根因 ②（隐藏 bug）：onValueChangeFinished 不发 seek，最终落点全靠
    //    「最后一条 onValueChange 恰好没被吞」—— 并发下乱序，会停错位置。
    //  · 根因 ③（视界流 mpv）：mpv 进程级单例，PlayerViewModel 按时长动态改写全局
    //    `hr-seek`（<2min 切精确 seek），视界流短 clip 全中招；`absolute` 跟着全局走。
    //  · 根因 ④：`demuxer-seekable-cache` 未显式开启，回退缓冲里的数据不可寻址，
    //    往回拖也要走网络重连。
    //  · 修法：`scrubTo()`（150ms 节流 + 单飞 Job）+ `commitScrubSeek()`（松手强制
    //    落最终位，进度条 / 横滑手势两路都接）；FeedMpvEngine 写死 `absolute+keyframes`；
    //    `demuxer-seekable-cache=yes`。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v218（1.6.14）设置 → 解码器：「默认解码器」三选一
    //  · 原来只有一个「尝试硬件解码」开关（mediacodec-copy,no / no 两档）。
    //    换成 `DefaultDecoder`：硬解优先（回退软解）/ 仅硬解（不回退）/ 仅软解。
    //    「仅硬解」是排查花屏最快的手段 —— 旧开关没有这个入口。
    //  · `defaultHwdec()` 仍以直出模式优先（`mediacodec,no`），直出打开时列表置灰
    //    并显示「此项暂不生效」，避免「选了软解却还在硬解」的误解。
    //  · 迁移：新键 `mpv_decoder_mode` 不存在时按旧布尔 `try_hw_dec` 映射
    //    （false → 仅软解），老用户不会因为删了旧开关而突然变回硬解。
    //  · 同步更新搜索索引（两处 index）与 en / zh 文案，旧字符串已删。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v219（1.6.14）默认解码器补上零拷贝档，并把「直出模式」开关收进同一处
    //  · v218 的三档漏了唯一能走零拷贝的那一档（`hwdec=mediacodec`），而它恰恰是
    //    「4K60 卡顿」的解法 —— 当时只能去翻另一个「直出模式」开关。
    //  · 根因：vo 与 hwdec 是**同一个决定**。零拷贝只在 `vo=mediacodec_embed` 下成立，
    //    vo 是 gpu / gpu-next 时 mpv 静默跳过这一档、退回 copyback，不报任何错。
    //    拆成两个开关就必然出现「档位说零拷贝、vo 还是 gpu」的组合。
    //  · 修法：`DefaultDecoder` 加 `HardwarePlus`（`mediacodec,no` + directOutput 标志），
    //    四档的 vo 与 hwdec 同源派生；删除独立的「直出模式」开关与 `direct_output` 偏好，
    //    改 `isDirectOutput()` 由档位判断。选中该档时在设置项摘要里用 error 色
    //    明写代价（不显示字幕 / 着色器与截图不可用）。
    //  · 迁移：`direct_output=true` → `HardwarePlus`（优先于 `try_hw_dec` 的判断）。
    //  · 顺带修正杜比视界 P5 与诊断 Toast 的文案口径（「关闭直出模式」→「不用零拷贝档」）。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v220（1.6.14）默认解码器补两档「自动检测」＋ 外观可隐藏导航栏标题
    //  · 解码器五档：自动检测（硬件解码优先）/ 自动检测（硬件解码+优先）/ 硬件解码 /
    //    硬件解码+ / 软件解码。前两档由 `DecoderCapability` 探测设备硬件解码器决定落点 ——
    //    没有硬解器的机器上 `mediacodec` + `vo=mediacodec_embed` 会**直接黑屏**，
    //    所以零拷贝那档必须由探测兜住，不能像强制档那样无条件上。
    //  · 探测走 `MediaCodecList(REGULAR_CODECS)` 数 `isHardwareAccelerated` 的视频解码器，
    //    几十毫秒，App.onCreate 丢后台预热；未就绪时消费方按「有硬解」处理（＝旧版行为）。
    //  · `DefaultDecoder` 的 `hwdec` / `directOutput` 两个常量收成 `resolve(capability)`，
    //    由 `DecoderPreferences.resolvedDecoder()` 统一出口，避免多处各写一遍 when。
    //  · 枚举 name 是持久化键：只新增 `AutoHardwarePlus`，Auto / Hardware / HardwarePlus /
    //    Software 沿用旧名，老用户的选择不会失效。
    //  · 设置页摘要按优先级说三件事：零拷贝的代价 ＞ 自动检测的结果（已检测到 N 个 /
    //    未检测到）＞ 档位名。
    //  · 外观设置新增「隐藏导航栏标题」：经典 NavigationBar 走 `label = null`，
    //    Cine 的 Dock 不再展开选中项文字、Rail 只留图标并居中。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v221（1.6.14）网速指示器重设计：从顶栏操作簇移到控制条状态行
    //  · 原来的位置是个结构错误：`NetworkSpeedIndicator` 被写在
    //    `PlayerButton.EMBY_FAVORITE` 分支里当收藏键的兄弟 ⇒ 网速跟着**按钮布局**走，
    //    收藏键换簇它跟着换，收藏键关掉它直接消失。一条读数被绑在一条操作上。
    //  · 外观同样是错的：玻璃胶囊 + 云下载图标是「按钮」的视觉语言，而它只是条读数；
    //    横屏顶栏本就是「返回 + 标题 + 5 个按钮」，再塞一个胶囊就把标题压成省略号。
    //  · 新落点：并入 `PlayerStatusIndicators`（时钟 / 电量那条），锚在底部按钮簇上方的
    //    留白带、右对齐，随控制条显隐 ⇒ 不遮挡画面，也不与操作抢宽度。
    //  · 形态改纯文字（`↓ 1.24 MB/s`，等宽、与时钟电量同档透明度），
    //    间距改**分组**（设备状态 6dp / 段间 12dp），读作「时间电量 │ 网速」两块。
    //  · 新增开关 `show_player_net_speed`（默认开；时钟 / 电量默认关，所以常态只有网速一项）。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v222（1.6.14）AList 视界流抽片重做 + 收藏菜单截断 + 胶片条占位
    //  · 抽不满的根因是两道**都比 want 小**的上限：`poolCap = min(want×4, 300)`、
    //    `maxDirs = 40`（与 want 无关）。用户开 500 时池子只有 300、目录只探 40 个
    //    ⇒ 抽到 30 / 41 条，且每次不同（兄弟目录是随机入队的）。
    //    现在：池子 = want×2（上限 1200，必须 ≥ want）、目录预算 = want×3（40~600）。
    //  · 新增 6 秒**墙钟预算**（`SCAN_TIME_BUDGET_MS`）：光按目录数封顶，遇上慢盘
    //    600 个目录能等一分钟。超预算就用手上已有的开播，绝不为了凑数让用户干等。
    //  · 下钻改**按层推进**：同层全部列完才下潜（公平，不会让排在前的目录吃掉预算）；
    //    AList / WebDAV 并发 4 路列目录（OkHttp + ConcurrentHashMap 签名缓存），
    //    FTP / SMB 保持串行 —— FTP 全连接共用一个 `FTPClient`，并发会串协议流。
    //  · 抽不满必须说出来：`collectVideos` 改回 `FeedPool`（视频 + 扫描目录数 +
    //    是否被时间预算掐停），提示「抽取完成：视频 N/目标，扫描目录 M 个（已达时间上限）」。
    //  · 收藏菜单：目录名改为**主动测量截断**、闭合的「」永远保留（原来靠
    //    `Ellipsis`，省略号会把」一起吃掉）；按实际动词（收藏 / 取消收藏）各量一次。
    //  · 长按菜单新增「收藏 / 取消收藏」：只对目录出现，写本地表、不受 supportsWrite 限制，
    //    状态来自 `NetworkBrowserViewModel.favoritePaths`（一条 SQL 拿全集）。
    //  · 图片查看器底部胶片条：垫一层默认占位（浅色块 + 图片图标），加载中 / 无封面 /
    //    失败三种情况都不再是纯黑格（原来加载态什么都不画）。
    //  · 提示文案统一工程化表述（事实 + 数量），不用口语化措辞。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v223（1.6.14，修复轮不涨名）Emby 进度上报：302 直链下认错条目 + session 兜底
    //  · 现象：随机播放 / 连播之后，首页「继续观看」不更新（Emby 网页端同期也没有）。
    //  · 根因一（主）：`EmbyPlaybackReporter.readCurrentItemId()` 只从 mpv 的 `path` 里
    //    正则抠 `/Videos/{id}/stream`。开了「预解析直链（302）」后 `path` 是网盘 CDN 的
    //    真实地址，正则恒不命中 ⇒ 恒 null ⇒ 退回 `currentItemId`（永远是起播那一条）
    //    ⇒ 连播时检测不到切集：上一集不报 Stopped、新一集不报 Start、PlaySessionId
    //    不刷新，后面几集的时间全被写到第一条的 itemId 上。
    //    修法：新增 `idProvider` 回调，播放页把已经处理好「302 直链 / ISO 本地代理」
    //    两条路的 `currentEmbyItemId()` 借给它，不在上报器里再复制一份兜底。
    //  · 根因二：`start()` 里那次 Start 是异步发的，失败 / 回包缺 `PlaySessionId` 时
    //    字段留在空串，此后每条 Progress 都带着空串出去（服务端既匹配不上会话、也不走
    //    「按 ItemId 找会话」的兜底）。现在 `reportPlaybackProgress/Stopped` 在
    //    `PlaySessionId` 为空时**不发这个字段**，并新增 `ensureSession()`：空串时补一次
    //    Start（20 秒宽限、同一条目只补一次，避免变成每 10 秒一条 Start 的请求风暴）。
    //  · 根因三：Start 带 `MediaSourceId`、Progress 不带 ⇒ 多版本条目上进度被记到默认
    //    版本。现在三个接口都带（可空），按 `itemIds` / `mediaSourceIds` 同序取。
    //  · 顺带两处会**污染**服务端状态的地方：
    //    ① 切集时 Start 抛异常，`playSessionId` 会保持上一集的值 ⇒ 改成先清空再赋值；
    //    ② `readPositionTicks()` 读不到时曾当 0 上报 —— 那等于告诉服务端「从头开始」，
    //       会把续播点清零。现在读不到返回 null，本轮整轮跳过；Stopped 退回
    //       `lastReportedTicks`。
    //  · GSY 内核仍然**完全没有**进度上报（`GsyPlayerActivity` 零个 `/Sessions/Playing*`，
    //    且 `PlayerLib` 的非 mpv 分支读不到 `time-pos`），本轮不动，单独排期。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v224（1.6.14，功能轮不涨名）GSY 内核接入进度上报 + 首页续播 onResume 刷新
    //  · GSY 内核此前**完全没有**上报：`GsyPlayerActivity` 里一个 `/Sessions/Playing*`
    //    都没有，而且上报器默认读 `PlayerLib`（`canTouchNative = isMpv && coreReady`）
    //    ⇒ 非 mpv 下 `time-pos` / `pause` 读到的是 null。
    //  · 修法不是给 GSY 再写一套上报，而是把上报器缺的三个读数做成可注入的点：
    //    `idProvider`（v223 已有）/ `positionProvider` / `pausedProvider`。
    //    mpv 侧不设，行为不变；GSY 侧喂 `embyItemIds[currentIndex]`、
    //    `curPlayerManager.currentPosition`、`!GSYVideoManager.isPlaying`。
    //  · 位置读数**不能走 `currentPositionMs()`**：它把「manager 为 null」折成 0，
    //    而上报器把 0 当成「真的在 0 秒」⇒ 起播那一瞬会把服务端续播点覆盖掉。
    //  · 新增会话令牌（`EmbyPlaybackLifecycleObserver.token`）：切内核时 GSY 的
    //    `onCreate` 先于 mpv 的 `onDestroy`，两个观察者指向同一单例 —— 没有令牌的话
    //    旧页面退场会拿新页面刚写进去的条目发 Stopped。现在旧页面的 stop 被拒，
    //    由新页面的 `start()` 先用 `settlePreviousSession()` 把上一场结算干净。
    //  · `PlayerHandoff` 补搬 `emby_media_source_id`：切内核后进度仍记在原版本上。
    //  · 首页「继续观看」加 ON_RESUME 刷新（延迟 800ms 与详情页同口径，等播放器退出时
    //    那次 Stopped 落库）：播放器是另一个 Activity，首页 Composable 不销毁，
    //    `LaunchedEffect` 不重跑 ⇒ 以前退回来看到的还是进去之前那条旧进度。
    //    只重拉续播这一块（`refreshResumeQuietly`），不重发 /Views 与 /Items/Latest，
    //    带 1.5 秒去抖，失败静默（不把整页标成加载失败）。
    //  · 崩溃加固（用户报「切下一集偶发闪退，想复现又复现不了」）：
    //    ① 上报轮询是 IO 协程的根（`SupervisorJob` + 无 `CoroutineExceptionHandler`）
    //       ⇒ 漏兜一条异常就是进程直接死。整轮 `runCatching`，三个 provider 调用各自兜；
    //       切集时 `playSessionId` 提前到 `onItemChanged` 之前作废，中途抛也不会拿
    //       上一集的会话记新一集的位置。
    //    ② 更关键：`idProvider` 改为**先取平行数组**，不再先读 mpv 的 `path`。轮询
    //       恰好会在切集那一瞬从 IO 线程读 mpv 属性（core 正在重建），native 层在这种
    //       时刻可能 SIGSEGV，而 native 崩溃**不走** UncaughtExceptionHandler（无崩溃页、
    //       无 last_crash.txt、手机侧 logcat 也抓不到）—— 正是「偶发闪退、复现不了」。
    //       `playlistItemIds` 加 `@Volatile` 保证 IO 线程能看见主线程刚写的新值。
    //    ③ 切集诊断埋点：`PlayerDiagLog.log("switch", "load index=…")`，配合已有的
    //       `end-file` / `file-loaded`，崩溃后看最后一条就知道停在「发 loadfile 之前 /
    //       之后 / 首帧之前」哪一段（设置里开「详细日志」才落盘）。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v225（1.6.14，修复轮不涨名）剧集起播慢：整表 302 预解析改成只探首条
    //  · 现象：点剧集的播放按钮，有时要等 20 秒才出画面；同一部片第二次点又很快，
    //    电影 / 单集则一直很快（用户报「感觉起播变慢了，strm 有时要等 20 秒」）。
    //  · 根因：`play()` 里连播列表走的是
    //      `playlist.mapNotNull { resolveIfEnabled(...) }`
    //    —— **逐条串行**发 302 预解析，而 `resolveDirectUrl` 单次上限 2 秒
    //    （`STREAM_PROBE_CALL_TIMEOUT_MS`）⇒ 一季 12 集最坏 24 秒才 `startActivity`。
    //    只在「多集连播 + 开着预解析直链」时命中；电影 / 单集走 else 分支只解析一条，
    //    所以「有时候快」；第二次点播时服务端已把 strm 远端源 probe 完写库，也快。
    //  · 注释早就写着「剧集连播那条路也一样只探首条」（见 `launchRandomPlaybackAwait`），
    //    但这里一直没照着做 —— 属于实现与口径脱节，不是最近才引入的回归。
    //  · 修法：只对 `itemIdToPlay` 探一次（版本选择本来也只作用于这一条）。后面自动
    //    连播的集数交给 mpv 自己跟 302（多一次往返），预热留给播放器的
    //    `warmNextItem` 串行处理，不让用户对着加载层等。
    //  · 顺带：v224 的上报轮询整轮兜住、`idProvider` 改走平行数组也在这一版里，
    //    切集闪退的加固与起播优化是同一份产物。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v226（1.6.14，修复轮不涨名）播放进度恒 0%：会话 id 改由客户端生成
    //  · 现象：从 mpv 播放器退出后详情页显示「已观看 0%，剩余 2 小时 5 分，总时长
    //    2 小时 5 分」—— 不管放多久都是 0，等于这一场播放没被服务器记下来。
    //  · 根因（v223 引入）：`reportPlaybackStart` 只从**响应体**里读 `PlaySessionId`，
    //    而 Emby 的 `POST /Sessions/Playing` 正常返回 **204（空 body）或 `{}`**，
    //    里面根本没有这个字段 ⇒ 该值恒为空串。v223 的 `ensureSession` 又拿「空串」
    //    当「Start 失败」的判据 ⇒ 每场只补发一次、之后**整场一条 Progress 都不发**，
    //    Stopped 只能拿 `lastReportedTicks`（从没更新过 = 0）结账 ⇒ 服务端记成 0%。
    //  · 修法一：会话 id 改由**客户端生成**（32 位十六进制，与官方客户端同形态），
    //    Start / Progress / Stopped 三处共用，服务端据此把三次请求串成一条会话。
    //  · 修法二：`ensureSession` 的成败判据从「有没有拿到 id」改成「请求是否成功返回」
    //    （新增 `startAcknowledged`）。补发失败也不再拦截 Progress —— 带着会话 id 的
    //    Progress 服务端能按 ItemId + 会话对账，比整场静默好得多。
    //  · 修法三：删掉 `play()` 里那次独立的 `/Sessions/Playing`。它与播放页
    //    `EmbyPlaybackReporter.start()` 重复，且没有会话 id、永远不会有对应的
    //    Progress / Stopped ⇒ 服务端上总是多出一条「一直停在 0% 的正在播放」。
    //    `launchPlaylist` 本来就把续播秒数写进 intent 的 `position`，上报器不缺信息。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v227（1.6.14，修复轮不涨名）退出播放页的 Stopped 发不出去 / 位置不准
    //  · 现象一：用系统手势退出播放器，服务端那场播放像是没收尾（「继续观看」不更新、
    //    详情页进度对不上）。
    //  · 现象二：首页下拉刷新后，「继续观看」那一行不回到第一条 —— 内容换了、横向位置
    //    还停在原处。
    //  · 根因一：Stopped 只挂在 `onDestroy` 上。而 `PlayerActivity` 的 `super.onDestroy()`
    //    在最后一行 ⇒ 轮到这个观察者时 `cleanupMPV()` 已经跑完，`PlayerLib` 读不到
    //    `time-pos`；更关键的是 `onDestroy` 之后进程随时可能被回收，那条才 launch 出去的
    //    请求来不及发。`stop()` 内部还把「摘 provider」写在「读位置」前面，GSY 那条路
    //    必然拿不到实时位置（只能退回 `lastReportedTicks`，最多差 10 秒；播放不足 10 秒
    //    就退出时它还是 0，这正是「退出后 0%」的次要成因）。
    //  · 修法一：`EmbyPlaybackLifecycleObserver` 增加 `onStop` —— 只在 Activity 正在
    //    finish（返回手势 / 返回键 / 关闭按钮）时报 Stopped，此时内核还活着、位置最准，
    //    且比 `onDestroy` 早一个生命周期；按 Home / 进小窗 / 转屏时 `isFinishing` 为
    //    false，不报（否则会把「后台继续播放」那条会话掐掉）。`onDestroy` 保留作兜底，
    //    靠令牌去重，不会重复发。
    //  · 修法二：`stop()` 里先把位置读出来、再摘 provider。
    //  · 修法三：「继续观看」那一行改成自己持有 `LazyListState`，在「刷新结束」与
    //    「第一条换了」两个时机回到开头（原来用内部 state，偏移一直留着）。
    //  · 另：Start / Stopped 各写一条 `PlayerDiagLog`（开「详细日志」才落盘），
    //    下次再报「不上报」可以直接看发出去的位置是多少。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v228（1.6.14，修复轮不涨名）续播后立刻退出把续播点清成 0
    //  · 现象：播到 30 分钟退出，续播点大致正确；但**续播后又立刻退出**，进度直接变 0。
    //  · 根因：`start()` 里 `lastReportedTicks = 0L`。它是「读不到实时位置时的兜底值」，
    //    而续播起播后的头十几秒 mpv 还没落到 seek 位置（`time-pos` 先给 0），此时退出
    //    ⇒ Stopped 拿兜底值 0 结账 ⇒ 服务端续播点被清空。
    //  · 修法一：`lastReportedTicks` / 新增的 `sessionStartTicks` 都初始化为**续播位置**，
    //    切集时归 0（连播本来就从 0 起）。
    //  · 修法二：新增 `guardAgainstReset()` —— 起播 20 秒（两个上报周期）内，读数比本场
    //    起点还小就抬回起点（那不是用户拖回去的，是 seek 没落地）；过了窗口一律照发，
    //    尊重用户回拖。Progress 与 Stopped 两处都过这道闸。
    //  · 修法三：播放页是 `singleTask`，「播放器已经在跑」时再起播走 `onNewIntent` 而不是
    //    `onCreate`。原来只在 `onCreate` 挂观察者 ⇒ 复用页面换片时上报器还认着上一场的
    //    条目与会话，会把新条目当成「切集」发一条 `PositionTicks=0` 的 Start。现在抽成
    //    `startEmbyReporting(intent)`，两处都调；先 `stop()` 结算上一场再带新令牌重挂。
    //  · 对照物：Yamby v2.1.0.11（`/emby/Sessions/Playing{,/Progress,/Stopped}` 同一套
    //    REST）上报体 15 个字段，`PositionTicks = positionMs × 10000`，唯一闸是「片长
    //    ≤ 1000ms 整条不发」，**没有**任何位置回落保护；`PlaySessionId` 取自
    //    `POST /Items/{Id}/PlaybackInfo` 的响应（我们 v226 起自己生成 UUID）。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v229（1.6.14，修复轮不涨名）详情页播放的剧集不进「继续观看」
    //  · 现象：从详情页点某一集播放，进度上报了、详情页也显示进度，但首页「继续观看」
    //    里始终没有它（电影有、剧集没有 —— 「有些有有些没有」）。
    //  · 根因：`getResumeItems` 默认传 `IncludeItemTypes=Movie,Series`。单集的类型是
    //    `Episode`，被服务端直接从 Resume 结果里滤掉。当初写这个过滤的理由是「单集放在
    //    继续观看里显得零散」，但代价是**从详情页起播的剧集永远不会出现**。
    //  · 修法：按 Yamby v2.1.0.11 的口径 —— **不传 `IncludeItemTypes`**，只用
    //    `MediaTypes=Video` + `Recursive=true`，把类型判断交回服务端（Emby 官方客户端
    //    也是这个做法）。`IncludeItemTypes` 参数保留但默认 null，需要收窄时再显式传。
    //  · 顺带：桌面「继续观看」小组件走同一个 `repository.getResumeItems`，一并修好。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v230（1.6.14，修复轮不涨名）下拉刷新后「继续观看」回第一条要等 800ms
    //  · 现象：首页下拉刷新，内容已经换好了，横向的「继续观看」还停在原来的格子上，
    //    过一会儿才「咔」地跳回第一条（用户原话：item(0) 滚到 item(0) 有延迟）。
    //  · 根因：v227 的回位 effect 把 key 挂在 `isRefreshing == false` 上，而
    //    `PullRefreshCore.onRefresh` 在 `onRefresh()` 跑完之后还有一句
    //    `delay(delayAfterRefresh = 800ms)` 才置 false（那句是「别让转圈一闪就没」的
    //    观感补偿）⇒ 数据早就落地了，用户还要再看 800ms 的旧横向偏移。
    //  · 修法：拆成两条 effect —— 刷新**开始**（`true`）就 `scrollToItem(0)`，让新内容
    //    在 0 格上原地换掉；「第一条 Id 变了」那条留着兜静默刷新（从播放器返回 / onResume
    //    补拉，不经过 isRefreshing）。
    //  · 别改成 `animateScrollToItem`：横向甩回 0 的动画在「手指刚松开」这一刻看着像列表
    //    自己在动，反而更脏；瞬时定位才是「下拉完就在第一个」。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v231（1.6.14，修复轮不涨名）刚播完的片不进「继续观看」最前面
    //  · 现象：详情页有进度，首页「继续观看」里没有这一条（或它纹丝不动地待在原位）；
    //    而用 Yamby 播同一台服务器上的片，一退出就排到第一位。
    //  · 排查（直接打服务器验证，不是推测）：
    //    · `Items/Resume` **确实**按 `LastPlayedDate` 降序 —— 首页前 8 条时间戳依次
    //      11:54 / 11:53 / 11:45 / 11:42 / 09:57 / 08:40 / 前一天 10:27 / 10:26，严格递减；
    //      `SortBy=DatePlayed` 降序与不传结果完全相同（默认就是它），升序则是逆序。
    //    · ⚠️ `UserData.LastPlayedDate` 只在**单条** `GET /Items/{id}` 上返回，
    //      `Items/Resume` 与 `Items?Ids=` 两个批量接口都**不带**这个字段 —— 光看批量响应
    //      会误判成「服务端没有播放时间」。
    //    · 真正坏的是写入端：条目只有该次播放刷新了 `LastPlayedDate` 才会被顶到前面。
    //      实测有一条（进度 7%、时间戳停在两周前）正好卡在第 21 位，而首页只要 20 条 ——
    //      差一位就整条消失，这就是「有些片永远在、有些片永远不在」。
    //  · 修法一（治本）：上报改用**服务端签发的** `PlaySessionId`。v226 起我们自己造 UUID，
    //    服务端没有这条会话，「收尾时盖最后播放时间」那步被跳过 ⇒ 位置写了、时间没写。
    //    Yamby 是先 `POST /Items/{id}/PlaybackInfo`（`IsPlayback=true`）再上报，所以它播的会置顶。
    //    `PlaybackInfo` 失败自动回退自生成 UUID —— 宁可时间戳不刷新，也不能让上报断掉。
    //    代价：每次起播多一次请求；只打自己的 Emby，不碰网盘 CDN、不跟 302。
    //  · 修法二（兜底）：本地「最近播放」账本（`EmbyRecentPlays`，按服务器分开存）。
    //    起播记一笔，首页取数时把「账本里有、服务端那 20 条里没有」的用**一次** `Ids=` 批量
    //    请求补回来并排到最前。服务端什么时候盖时间戳不是我们能保证的，这一层保证刚播的
    //    那条一定在第一屏。补之前过一道闸：位置为 0 或已标记已看的不补（否则看完的会赖着）。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v232（1.6.14，功能轮不涨名）AList 文件夹封面：视频海报优先 + 纯结构目录穿透
    //  · 需求（用户原话四条）：①文件夹里同时有视频和图片时，视频**有封面**就用视频封面，
    //    否则回退图片；②仅含视频的文件夹同样要拿到封面；③仅含图片的文件夹沿用老逻辑
    //    （第一张图片）；④只有子文件夹时穿透子文件夹取封面，要说明递归与终止条件。
    //  · 现实约束：封面**全部由 AList 后端提供**，客户端不截帧、不合成。所以「视频有封面」
    //    的唯一判据是 `fs/list` 条目上的 `thumb` 非空（服务端/驱动已给出海报帧），
    //    `thumb` 为空时退回图片，一张图都没有就是灰图标（不为了封面去下载整个视频文件）。
    //  · 口径落在纯函数 `domain/network/FolderCoverSelector.kt`（`pickFolderCover` /
    //    `folderCoverChildDirs`），IO 与 BFS 留在 `NetworkBrowserViewModel.scanFolderCover`。
    //  · 封面引用（缓存列 `coverPath`）：`http(s)://` = 视频海报绝对 URL，其余 = 图片相对
    //    path。两者字符串天然不相交，**不加列、不加迁移**；判据只有 `isRemoteCoverRef` 一份。
    //  · 穿透：广度优先、命中即停；深度上限 3 层（库→类型→剧名→季刚好够到集海报），
    //    一次解析最多列 6 次目录。只有「本级挑不出封面」**且**「本级一个文件都没有」才往下
    //    钻 —— 装满无海报视频的电影目录不穿透，否则一张卡片要白列 5 次目录。
    //  · 结论不完整（预算用完 / 某个子目录没列成）**不落负缓存**，避免把「没查完」冻成
    //    30 天的「没有封面」；深度上限属于确定性策略，允许落负缓存。
    //  · 穿透与视频海报都只对 AList 生效：SMB/WebDAV/FTP 的列目录是重量级往返且没有服务端
    //    封面，保持「只看直接子级第一张图片」的老行为，不给它们叠加 N 次请求。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v233（1.6.14，修复轮不涨名）a/{视频, 图片} 里 a 拿到的是图片子目录的封面
    //  · 现象：a 下并列 视频 / 图片 两个子目录，a 的封面取的是图片那一支。
    //  · 根因：v232 的穿透是「先命中者胜」。`图`（U+56FE）在名称自然序里排在
    //    `视`（U+89C6）前面 ⇒ 先列图片子目录、命中图片封面就返回，视频子目录压根没被看过。
    //    也就是说「视频优先」当时只落实在**单个目录内部**，跨子目录没落实。
    //  · 修法：穿透改成**逐层比较**——同一层里只要有一个子目录能给出视频海报就取它；
    //    整层只有图片时才取自然序第一张（继续用之前找到的那张，不再下探）。
    //    代价明说：同层先命中图片时不能立刻返回，必须把这一层看完，单次解析的列目录
    //    次数最坏涨到「本层子目录数」，仍由 COVER_SCAN_MAX_LISTINGS = 6 兜底；
    //    先命中海报的路径依旧只花 1 次。
    //  · 顺带把穿透闸门从「全是文件夹」放宽成「没有**媒体**文件」：目录里躺个 .nfo /
    //    字幕 / .DS_Store 不该阻断穿透（那些文件本来也当不了封面）。
    //  · 缓存换口径：新增 FOLDER_COVER_CACHE_VERSION = 2，App 启动比对后把
    //    `folder_cover_cache` 整表清一次。不清的话旧封面要等 30 天 TTL 才失效，
    //    用户看到的就是「改了跟没改一样」。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v234（1.6.14，修复轮不涨名）AList 根目录不加载封面
    //  · 需求：AList 的根目录不用加载封面图。
    //  · 理由：AList 的 `/` 是**存储挂载点列表**（阿里云盘 / 夸克 / 本地存储 …），不是媒体目录。
    //    给每个挂载点算封面既没有语义（一张盘里随便一张图代表整个网盘？），代价还是全场最高
    //    （每个挂载点都要列一次目录，而挂载点底下往往几千条，穿透时更贵）。
    //  · 实现：`NetworkBrowserViewModel.atConnectionRoot`（`currentPath.trim('/').isEmpty()`，
    //    与顶栏 `atConnectionRoot` 同一口径）。根目录下 `ensureFolderCover` 直接返回、
    //    `preloadCovers` 整个跳过 —— 都**不写负缓存**（那是本页策略，不是「没有封面」的结论）。
    //  · 只对 ALIST 生效：SMB / WebDAV / FTP 的「根」通常就是共享目录本身，那里封面有意义。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v235（1.6.14，功能轮不涨名）「更多」菜单加「显示文件夹封面图」开关（只切显示，不清缓存）
    //  · 需求：把封面开关放到浏览页的「更多」菜单里；关掉只把封面换成默认图标，
    //    **不要清空**已加载的封面，切回来就不再发请求。
    //  · 实现：与「设置 → 网络浏览 → 文件夹封面」**同一个偏好**（`folderCoverEnabled`），
    //    两处状态天然一致；菜单项用 trailingIcon = Switch（纯指示，整行点击生效，
    //    避免「开关 + 整行」双触发）。
    //  · 关键：关闭时只把传给卡片的 Map 换成空（`shownCovers`），VM 的 `folderCovers`
    //    原样保留 ⇒ 再次打开时同一批封面立刻回来、零请求。**绝不**在这里调研签失效 /
    //    清表接口 —— 那会把「切回来不重复请求」这个收益直接毁掉。
    //  · `coverTrigger` 仍按开关给 null（关闭期间不产生新解析），与「只做显示开关」不冲突：
    //    已解析的留着重用，未解析的等打开再说。
    //  · 同轮把封面缓存的有效期改成 **12 小时**（原 30 天），并加一条「目录变过就重算」判据：
    //    父目录列表里该文件夹的 `lastModified` 比缓存时间新 ⇒ 期间加删过东西，
    //    旧封面可能已经不是最合适的，重解析。两条都用绝对时间戳比较，所以留 1 分钟
    //    时钟容差（服务器比手机快几十秒时，无容差会「永远判成刚改过」⇒ 每次进目录都重列）。
    //    Repository.getFolderCover 直接从 L1/L2 判新鲜度，过期返回 null 让上层重算，
    //    **不需要给缓存表加列**（`updatedAt` 本身就是解析时刻）。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v236（1.6.14，修复轮不涨名）菜单项文案改为「显示文件夹封面图」
    //  · 原来叫「显示封面图」，容易被理解成「全局图片开关」；它实际只管**文件夹卡**的封面
    //    （图片 / 视频自己的缩略图另一条链路，不受它约束）。
    // ────────────────────────────────────────────────────────────────────────
    // v237（1.6.14）网络目录内的搜索词按「连接 + 目录」记忆，点放大镜直接带出
    //  · 需求：进某个网络位置后，在里面搜过什么，下次点放大镜搜索框里就是上次那个词
    //    （灰字显示，像输入法的「上次搜索」），不用重打。
    //  · **key = connectionId + 目录路径**（`BrowserPreferences.networkDirSearchQuery`）：
    //    不同文件夹页面**不共享** —— 在 `影片/2024` 搜的词不会出现在 `剧集` 的搜索框里。
    //    路径 `trim('/')` 归一化，`/a/b` 与 `/a/b/` 是同一个键。
    //  · 与网络位置列表页的搜索词（`networkConnectionSearchQuery`）是两份独立记忆，别混用。
    //  · 「灰字」只是观感（`NetworkSearchField.queryIsHint`），过滤照常生效：点放大镜本来
    //    就是接着上次的词搜；用户一敲键盘就转正常文字色。
    //  · 写入时机 = 输入即落盘（含清空写空串）；关搜索 / 返回键只收输入框，**不清记忆**。
    // ────────────────────────────────────────────────────────────────────────
    // ────────────────────────────────────────────────────────────────────────
    // v238（1.6.14）桌面图标新增四套：樱 / 森 / 霓虹 / 素纸（共 9 套可选）
    //  · 沿用 v2xx 的 activity-alias 机制（AppIconManager），每套 = 颜色 + 前景矢量
    //    + mipmap-anydpi-v26 的 adaptive icon + 文案（values 与 values-zh-rCN）
    //    + 清单 alias + Style 枚举项，**六处齐全**才生效；少一处就是「点了没反应」。
    //  · 岛形整体重画：原来是对称拱带（读起来像拱门），改成有起伏的岛屿剪影
    //    （左小峰 → 垭口 → 右主峰），水面用三段波纹代替直线，四套共用这一骨架。
    //  · 差异靠手法而不是只换色号：樱 = 圆角三角柔光；森 = 远山分层；霓虹 = 线描
    //    （唯一非实心）；素纸 = 墨 + 朱红 + 右下角方印。
    // ────────────────────────────────────────────────────────────────────────
    // v239（1.6.14）播放器上下集按钮：换成「弧边语言」+ 按下滑入动画
    //  · 中央播放/暂停键原本就有「三角 ↔ 双竖条 + 旋转」的 morph，上下集只是两个
    //    静态 Material 图标，手感不统一。这版给它们补同族动画，但**保留中央键原动画**
    //    （`anim_play_to_pause.xml` 只把端点坐标换成弧边，morph 结构与时长一律不动 ——
    //    AVD 的 pathData 插值要求各帧顶点数 / 指令序列严格一致，改形态就得重排顶点）。
    //  · 动画：竖条**不动**，三角从外侧滑入（-18 → 过冲 +3 → 0）+ 0.68 → 1.04 → 1.0
    //    缩放 + 透明度 0.2 → 1；520ms，72% 处过冲。镜像是**逐坐标镜像**（x → 64-x），
    //    曲线控制点一起翻，否则反向那侧的弧度会朝里凹。
    //  · ⚠️ 不用 AnimatedVectorDrawable：它的 `atEnd` 只在 true/false 间切换时播，
    //    切回去是**倒放**（三角从原位滑出），方向正好反了，做不了「每次点都重放」。
    //    改用 `Animatable` + `pressTick` 计数（布尔第二次点击没变化，LaunchedEffect 不重跑）。
    //  · 两处入口都要改：主控制条（PlayerControls）+ 可自定义控制条
    //    （PlayerControlsShared 的 PREVIOUS/NEXT）。后者走 `ControlsButton.iconContent`
    //    （新增参数，尺寸/内边距与 Icon 分支一致，同排图标才不会被撑得不齐）。
    //  · 顺带补上涟漪：这两个键原先只写了 `clickable(enabled, onClick)`，没传 indication
    //    ⇒ 按下**没有涟漪**（中央键有），手感本就不一致。
    // ────────────────────────────────────────────────────────────────────────
    // 240（功能轮，versionName 涨到 1.6.15）：启动动效重做 + 播放器三处易用性补齐。
    //  · 启动页：总时长 1.92s → 约 800ms；logo 严格居中（对齐系统启动窗口那层图标，
    //    消除衔接时的「往上跳」）；底色取当前桌面图标主题色（图标自带的方形底随之融进背景）；
    //    一次性斜向扫光替代呼吸光晕；退场改「logo 上移淡出 + 主界面 0.98→1 拉近」；
    //    跟随系统「动画时长缩放 = 0」降级；修掉「转屏重播启动动画」（remember → 进程级标记）。
    //  · 播放器：按钮长按浮出名称气泡（ControlsButton.onLongClick 改可空，null = 显示名称，
    //    名称经 LocalPlayerButtonLabel 由 RenderPlayerButton 统一下发）；
    //    首次进入的手势引导（遮罩 + 三格热区，偏好 has_seen_gesture_coach_mark）；
    //    锁屏态只读进度条（3dp 静态条，绝不带触摸命中区）。
    // 241（修复轮，versionName 仍为 1.6.15）：启动页节奏回修。
    //  · 240 把「开始退场」定在 520ms，而扫光 640ms 才收尾 ⇒ 画面一稳定就淡出，
    //    真机反馈是「消失太快」。改为 880ms 起退场，留出 240ms 静止停留，总长约 1.22s；
    //    退场 280 → 340ms；logo 叠一层 (1-exit) 让它与底色错峰淡出（不再是整块被切掉）。
    //  · 降级路径（系统动画关闭）同步从 320 → 460ms，纯淡入淡出也需要可读时间。
    // 242（功能轮，versionName 仍为 1.6.15）：视界流超短视频延迟切换。
    //  · 时长 ≤3 秒的片子播完后停留 3 秒再自动切下一条，悬浮胶囊倒计时，
    //    点胶囊或手动上滑立即切走（换页自动取消等待）；>3 秒的片子维持播完即切。
    // 243（修复轮，versionName 仍为 1.6.15）：滑回已播完的视频会瞬间被弹走。
    //  · ExoPlayer 那一页停在 STATE_ENDED、mpv 那条把片尾记成续播点，滑回来心跳
    //    下一拍就又判「播完」→ 再切走。现在重新成为当前页时，落在片尾一律拨回 0 重播。
    // 244（修复轮，versionName 仍为 1.6.15）：搜索结果返回落点修复。
    //  · 搜索 → 点进详情 → 返回，原来直接退回媒体库首页（词、结果、筛选、页签、
    //    滚动位置全丢，必须重搜）。现在回到搜索态页面并原样带回，且不重发搜索请求。
    //  · 覆盖三条入口：首页全库搜索 / 媒体库内搜索 / Cine 搜索层；
    //    「返回」与「重新进入」由 entry 级票据区分，从首页重新进仍是干净的新搜索。
    //  · 顺带修：搜索回放只恢复了 items 没恢复分页游标，返回后继续下滑会把第一页重拉一遍。
    // 245（修复轮，versionName 仍为 1.6.15）：搜索结果最后一排被底部导航栏压住。
    //  · 底栏是 Scaffold 的 bottomBar，浮在内容之上、不占内容的布局空间；首页搜索结果的
    //    网格只给了 8dp 底距（浏览列表给的是「底栏高度 + 16」），滚到底最后一排被整条压住。
    //    现改为与浏览列表同一口径；搜索历史面板同样让出底栏高度。
    // 246（修复轮，versionName 仍为 1.6.15）：字幕选择面板加本地筛选。
    //  · 轨道多的时候（多语种内嵌 + 一堆外挂）要滚很久才能找到要看的那条。现在面板顶部
    //    多一个输入框，只在**眼前这份轨道列表**里按标题 / 语言码 / 语言中文别名 / 外挂文件名
    //    过滤，空格分词、全词命中；不发任何请求，与「在线字幕」是两条路。
    //  · 无匹配时给一行提示（仍可「添加外挂字幕」）；筛选一变列表回到顶部。
    // 247（修复轮，versionName 仍为 1.6.15）：字幕目录按番号智能匹配。
    //  · 原来只认「目录名与媒体名精确相等」（CRC32 / 全名 / 净化名三种），字幕随手丢在
    //    字幕目录根上、或目录名与视频文件名不完全一致时就完全看不见。
    //  · 现在打开字幕面板会扫一遍字幕目录（深 3 层、上限 800 文件、2.5 秒墙钟预算），
    //    按「番号 > CRC32 > 标题词+集号」打分，把命中的排在最前面，点一下即挂载。
    //  · 只读名字，不解析字幕内容；不发任何请求。目录没配 / 认不出番号时面板与旧版逐行一致。
    // 248（修复轮，versionName 仍为 1.6.15）：GSY 内核的轨道对话框补筛选。
    //  · mpv 侧的字幕面板 246 起就有筛选框；GSY 侧（「字幕 → 内嵌字幕轨」/「音轨」）还是
    //    系统 AlertDialog 的定长列表，十几条轨道只能一页页翻。
    //  · 轨道数 > 6 时改用自拼的「输入框 + ListView」对话框：空格分词、全词命中（与 mpv 同口径），
    //    筛选只换 Adapter 数据，输入框焦点与光标不动；≤6 条仍是原来的单选列表。
    // 249（修复轮，versionName 仍为 1.6.15）：字幕目录匹配改成醒目的整块卡片。
    //  · 原来「匹配到的字幕」和普通轨道行同一个排版、分区标题也同色，看着像已经挂上去的轨。
    //  · 现在整块是一张 primaryContainer 圆角卡片：星标 + 标题 + 条数，行内文字改用容器前景色；
    //    合成**一个** LazyColumn item，底色才能连续（拆成多行就没法共用背景）。
    //  · 顺带：GSY 轨道对话框筛选后先 clearChoices，避免单选圆点留在别的行上。
    // 250（修复轮，versionName 仍为 1.6.15）：外挂字幕的**文件选择器**（FilePickerDialog）对齐口径。
    //  · 之前只在 SubtitlesSheet / GSY 轨道对话框里做了筛选与推荐，用户真正翻文件的这一层没有：
    //    只有「匹配的先排前面」，十几条文件名长得一模一样，等于没推荐。
    //  · 现在推荐区置顶成高亮行（primaryContainer + 星标 + 命中理由「番号一致 / 同 CRC / 同集」），
    //    并在标题行给出「可能匹配：<番号>」与条数；解析不出番号时整段不出现。
    //  · 顶部加筛选框（Search/Clear），与字幕面板同口径：小写 + 空格分词 + 每词命中；
    //    目录名也一起过滤，否则筛完只剩文件、一眼看不出还能往哪层走。
    //  · 列表高度 400dp → 320/260dp（多了一行筛选框），换目录或改词后滚回顶部。
    // 251（修复轮，versionName 仍为 1.6.15）：文件选择器的筛选框改成**伸缩式**，不再常驻。
    //  · 常驻输入框等于每次都少看两行，而 90% 的用法是翻两层目录点文件；现在平时只有一个放大镜按钮，
    //    点开才从 0 高度展开（expandVertically + fadeIn），展开即聚焦、按钮同时变成关闭态。
    //  · 列表高度随展开态 400dp ⇄ 320/260dp 用 animateDpAsState 补间，总高始终不超屏。
    //  · 坑：外层 Column 不能用 spacedBy —— 折叠的 AnimatedVisibility 高度为 0 但仍是子项，
    //    spacedBy 会白留两份间距（实测 32dp）；改成各段自带 padding(top = 16.dp)。
    // 252（修复轮，versionName 仍为 1.6.15）：字幕智能匹配重做判据（用户报「番号对上也不一定准」）。
    //  · 旧版 match 用 `compact.contains(key)` / `path.contains(token)`，没有词边界：
    //    SSIS-123 命中 SSIS-1234、carib 命中 caribbean —— 这才是「时准时不准」的根源。
    //  · 现在分五层（命中即止）：字干完全一致 100 → 字干前缀（差异不含数字）88 →
    //    番号 (字母段,数字段) 完全相等 92 → CRC 集合交集 88 → 标题词边界命中 + 集号 74/62。
    //  · 两条否决：候选自带番号却与查询无交集（另一部片子）、两边集号不等（同一系列的另一集）。
    //  · 番号变体归一：- _ . 空格四种分隔符、无分隔符连写、前导零、全角、FC2 无 PPV、紧贴中文。
    //  · 排序加分（不影响入选）：语言偏好（简中 12／繁中 10／日 5／英 3）、番号在目录名 +4、
    //    路径深浅、版本标记（UC/4K/CD1…）重合度；并把「上次选中过的那条」置顶（进程内记忆）。
    //  · **刻意不看视频时长**：片尾曲无字幕、字幕组广告、分段字幕、不同剪辑、帧率漂移都会让
    //    「末条 cue ≈ 视频长」不成立，拿它做否决会误杀正确字幕。判定 100% 基于文件名。
    // 253（修复轮，versionName 仍为 1.6.15）：单字母番号 + 站点前缀（用户报 n0907 被匹配到 n0861）。
    //  · 根因两条：① `n0907` 是 TokyoHot 的「单字母 + 4 位数字」，旧正则要求字母段 ≥ 2 位，
    //    于是这条片子一个番号都没解析出来，否决规则自然失效；② 视频与字幕都带 `www.98T.la@`
    //    前缀，`www` 与 `iris2` 同时出现在两侧，把「标题重合度」撑到 100% —— 错的那条因此登顶。
    //  · 修法：番号正则补 [A-Z][-_. ]?\d{4,6}（数字 ≥ 4 位，`x264`/`h265` 天然挡在外面）；
    //    新增站点前缀剥离 `www.xxx.com@` / `https://xxx.tv@`（只在行首生效），
    //    buildQuery 与 analyze 两侧都剥，片名解析也改用剥过的名字；`www/http/com/net` 进停用词。
    //  · 附：外挂字幕「手动绑定」持久化 —— 用户点选/选文件后记一条「片名 → 字幕 Uri」，
    //    进程被杀重进自动挂回（含扫描已 auto 加入时只选中不重复 sub-add）；删除该字幕轨道时同步解绑。
    //  · 顺手修 removeSubtitle 在 IO 线程读 mpv 属性的老隐患（native 崩溃无日志）。
    // 254（修复轮，versionName 仍为 1.6.15）：番号「谁说了算」改成文件名优先（用户报 n0861 推给 n0849）。
    //  · 253 仍把整条路径（含各级目录）的番号取并集求交集，于是「番号/」目录里混进别的片子、
    //    或区间/合集目录（一文件夹几百个番号）都能命中任意一部 —— 两个番号本身不相等，
    //    交集一定来自路径上别的位置。
    //  · 现在文件名番号是权威，不符即否决，目录番号只在文件名没有番号时才当退路；
    //    目录名里出现 >2 个番号按批量目录处理，整段目录证据作废（不复核也不加分）。
    //  · 分数改成档位分（420/390/360/330/300/270/240/210，间距 30 > 加分上限 26），
    //    保证「简中 + 路径浅 + 版本标记对上」永远跨不过一档 —— 排序不会出现目录证据反超文件名证据。
    //  · 番号提取补齐：数字在前的厂牌（`259LUXU-1234` / `300MIUM-123`）、`HEYZO_HD_1234`；
    //    无分隔符的 8 位十六进制（`ABCD1234`）不再当番号（那是发布组 CRC，有独立一档认它）。
    // 255（功能轮，versionName 涨到 1.6.16）：本地字幕匹配引擎整体重写（Smart Subtitle Matcher）。
    //  · 旧实现（LocalSubtitleMatch）判据是「两串名字像不像」，被用户反复报「番号对上也不准」；
    //    现在改成「先抽作品标识符、再多特征交叉验证」，模块在 ui/player/subtitle/smart/。
    //  · 编号拆三段（字母段 + 数字主体 + 字母后缀），判定分 EXACT / 格式变体 / 别名 / 前导零 /
    //    后缀变体 / 只对上尾号 / 冲突 七档；同厂牌不同数字、数字更长一律判冲突直接淘汰。
    //  · 权重 45/20/15/10/10（编号/标题/词/N-gram/辅助）动态归一化；缺项不扣分（null 表示「没有可比内容」）。
    //  · 与分数分离的「上限」机制：后缀变体 85、只对上尾号 74、无编号证据 80/84、弱编号 89，
    //    上限决定「能不能自动采用」，权重只决定排序。
    //  · 自动采用 = 分数 ≥90 且无否决性冲突 且 领先第二名 ≥8；同一部片的多个版本并列不算歧义。
    //  · 正文特征只看标题部分（编号由编号特征负责、年份已摘出），中日文标题不参与词级 Jaccard
    //    （没有词边界），改由字符 N-gram 判断 —— 这是「电影式标题只差空格」能到 100 的原因。
    //  · 一位数字番号（`IPX-1`）与去零写法（`IPX-001`）按前导零变体归一；`050418-002-CARIBPR-5`
    //    这类分段号不再被误认成「厂牌 CARIBPR 的第 5 部」。
    //  · 剧集集号冲突（`S05E16` / `S05E15`、`第3集`、`EP12`）是硬冲突，直接淘汰。
    //  · 番号别名表（只认用户确认，SYSTEM 推测不生效）+ 手动绑定，沿用 v253 的持久化口径。
    //  · 实测（本机字幕库 49 条 / 媒体 42 部）：Top1 30/30、Recall@5 30/30、错误自动采用 0/29、
    //    800 条候选 4~8ms/次；需求 13.2 的 10 条验收用例全部通过。
    // 256（修复轮，versionName 仍为 1.6.16）：搜索历史词条误删修复（用户报单字符历史极易误删）。
    //  · 根因：词条是 FlowRow 里的 InputChip，宽度跟着文字走 —— 一个字符（`7`、`a`）时整条只有
    //    约 48dp，16dp 的删除叉紧贴文字右侧、两者只隔 8dp，拇指想「点词组搜索」却落在叉上。
    //  · 改为自建词条（高 34dp / rx 8 / 1dp outlineVariant 描边，观感与 chip 一致），两段式布局：
    //    文本区 defaultMinSize(76.dp)（内容再短也不塌）+ 0.5dp 发丝分隔线 + 删除区固定 28dp 贴最右。
    //    单字符词条几何：48dp → 105dp，文字与删除区间距 8dp → 54dp，删除占比 1/3 → 约 1/4。
    //  · 不用 weight(1f) 撑文本区：FlowRow 的 item 最大约束就是整行宽，weight 会把每条撑满一行，
    //    流式密度丢掉；长词条用 widthIn(max = 180.dp) 截断省略，删除区因此永远停在词条自己右边缘。
    //  · 删除区刻意不缩到 16dp 以下：16dp 已低于可靠点击下限，再小就是「删不掉」，病灶是相邻而非过大。
    // 257（功能轮，versionName 涨到 1.6.17）：搜索页按设计稿重做（Classic + Cine 两套同时改）+「推荐」模块。
    //  · 顶部：返回 + 圆角输入框（左搜索图标 / 占位文案 / 右侧清除）+ 主色搜索按钮。键盘搜索键与按钮
    //    共用同一个 onSubmit（先收键盘再落一条历史），搜索本身仍走原有防抖 effect，不改搜索业务逻辑。
    //  · 搜索历史：胶囊 + 时钟图标，自动换行（FlowRow），点击即搜，长按删单条，清空走二次确认。
    //    持久化与去重全部沿用 SearchHistoryRepository（按服务器 + 用户隔离，重搜会顶到最前）。
    //  · 「热门搜索」整块换成「推荐」，数据**全部来自 Emby 服务端**（SearchRecommendViewModel）：
    //    收藏 / 最近添加 / 高评分 / 随机 四路按游标轮转混合、按 Id 去重，首屏 8 条，触底 12 条一页。
    //  · 推荐只收**有主图**的条目（ImageTags["Primary"] 或借用来的 PrimaryImageItemId），
    //    没刮削的库宁可不推荐也不摆一排空封面；卡片优先横版剧照，没有剧照才退回竖版主图。
    //  · 媒体库页的搜索同步改版：搜索态顶栏换成「返回 + 圆角输入框 + 搜索按钮」，
    //    空词态换成「历史 + 本库推荐」；工具行的数量 / 随机播放 / 收藏随机 / 视界流 /
    //    筛选 / 视图 / 排序与类型筛选条**原样保留**。库内推荐按 libraryId 取数（ParentId），
    //    不会串到别的库；缓存桶按「服务器 + 范围」分开存。
    //  · 取数缓存是**进程级**（SearchRecommendCache，TTL 10 分钟 + 服务器/范围独立成桶）：
    //    进搜索页 / 输入后删空 / 从详情页返回都不会重拉；下拉刷新才强制作废游标重取。
    //  · 推荐卡：Backdrop 16:9 + 自下而上的渐变遮罩（渐到页面底色而不是纯黑，浅色主题下才不会糊成一块黑斑），
    //    标题与元信息（年份 · 分类，缺项就退类型名，不写「未知」）压在最底部。
    //  · 历史胶囊：去掉每一条前面的小时钟（只有区块标题留一个），右侧给固定 36dp 的删除叉，
    //    文字区 minWidth 48dp + 1dp 发丝分隔线隔开 —— 单字符词（`7`）也不会点词点到叉上。
    //  · 不设「查看更多」入口：推荐就是顺手看几部，不是第二个媒体库；往下滚会自动续页。
    //  · 空词态把历史与推荐放进**同一个** LazyColumn：两块各自 verticalScroll 会互抢手势（滑不动）。
    //    点空白处收键盘挂在这一层容器的 clickable 上，而不是铺满全屏的兄弟节点 —— 后者会盖住列表，
    //    滚动与卡片点击全部失效（本轮踩到并修掉）。
    //  · 原搜索页的控件一律保留：类型筛选 chip、结果分类页签（纯客户端切片）、结果网格与截断提示。
    //    推荐卡点击进现有详情页；落地页滚到底自动续页（不设「查看更多」二级页）。
    //  · Cine 侧新页面落在 ui/cine/CineSearchScreen.kt，旧的 CineSearchOverlay 从 CineOverlays.kt 删除
    //    （同名函数会直接编译冲突）；CineMediaGrid 由 private 改 internal 供两处共用。
    //  · 受限于屏幕宽度，手机端推荐是两列（设计稿也是两列），宽屏（≥600dp）卡片按 16:9 自然变宽。
    // 258（同功能轮修复）：推荐总量封顶 + 搜索提交后交还焦点。
    //  · 推荐不再无限增长：SearchRecommendViewModel.MAX_ITEMS = 40（首屏 8 + 12×2 + 收尾 8）。
    //    额度用尽时 buildPage 直接把 endReached 置位，next 一次请求都不再发；
    //    落地页底部留一行「已显示全部 N 条推荐」，否则用户会以为还在加载而一直下拉。
    //  · 提交即交还焦点：EmbySearchTopBar / CineSearchTopBar 内部自己收键盘 + `clearFocus(force = true)`，
    //    键盘搜索键与右侧搜索按钮共用同一个 submitAndDismiss。只 hide 不摘焦点时，焦点还挂在
    //    BasicTextField 上，键盘会自己弹回来（用户可感为「搜完了关不掉输入法」）。
    //  · 同一条口径推广到其余入口：点历史词、点联想词、点结果卡、退出搜索、点空白处，
    //    一律「先 hide 再 clearFocus」；结果网格开始滚动也收键盘（注意力已经在列表上）。
    //  · 历史空态提示的图标由 History 换成 Search：「还没有搜索记录」配放大镜才贴切，
    //    与区块标题的小时钟上下叠着出现会像重复渲染了一遍标题。
    // 259（修复轮，versionName 仍为 1.6.17）：搜索页减负 + 播放进度 0% 第四次修复。
    //  · 搜索页按设计稿减负（用户报「太挤」）：上下布局定死为 搜索框 → 工具栏 → 历史 → 推荐横条。
    //  · 工具行整排从 48dp 收到 40dp 触达（图标 20dp），数量文字降到 labelSmall 作辅助信息 ——
    //    搜索态下顶栏要叠「工具行 + 联想 + 类型筛选」三条，7 个 48dp 按钮把数量挤到省略号。
    //  · 推荐区从两列网格改成一行横条（LazyRow，一屏约两张半），标题右侧加「换一批」
    //    （与下拉刷新同一回调）；触底自动续页与「已显示全部」文案随之移除（横条无「页」），
    //    loadMore 不再被 UI 触发，SearchRecommendViewModel 的封顶与去重逻辑不动。
    //  · Cine 版同口径：CineRecommendStrip + 换一批（cine_search_recommend_shuffle）。
    //  · 播放进度「频繁拖动 → 返回 → 详情页 0%」的确定性根因（前三次都没打中）：
    //    ① ticks/秒 单位错配 —— 上报器把 ticks 直接喂给按秒判定的 PlayerSeekTracker，
    //      容差 12 秒在 ticks 面前 = 0 ⇒ 每次 seek 后恒判「未落地」⇒ 目标秒数被当 ticks
    //      发出去（2400 秒 → 2400 ticks = 0.00024 秒）；换算收进纯函数 settleTicksPosition。
    //    ② 时长读不到被 `?: 0` 夹成 0 ⇒ 跳转目标记成 0 ⇒ 两道零闸门全部失效；改「只夹下界」。
    //    ③ 「距下发 8 秒」判据改成状态判定（读数没跑到目标附近就一直用目标，120s 兜底）。
    //    判定收进 PlayerSeekSettle.kt（纯 JVM），回归网 .verify/run_settle_tests.py（16 例全绿）。
    // 260（同功能轮 UI 修正，versionName 仍为 1.6.17）：搜索页回网格 + 排序面板右滑 + 库页历史收键盘。
    //  · 推荐区从横条改回两列网格：v259 横条只占一行、下面大片留白，实测比「挤」更难看；
    //    触底自动续页与「已显示全部 N 条推荐」恢复，「换一批」保留（与下拉刷新同回调）。
    //  · 库页搜索：点搜索历史词补上收键盘（releaseInputFocus）—— 首页入口一直有，
    //    库页漏了，表现为「从历史点进去键盘还挂着」。
    //  · 媒体库排序菜单从 DropdownMenu 改成从屏幕右缘滑出的侧挂面板：
    //    顶边压工具行下沿（onSizeChanged 量锚点高度喂 Popup offset，不写死）、
    //    右缘贴屏幕右缘、240dp 宽、62% 屏高封顶可滚；排序语义不变（点已选项 = 反向）。
    //    Cine 库页本来就是底部 CineSortSheet，不动。
    // 261（修复轮，versionName 仍为 1.6.17）：外挂字幕「记忆」链路失效（用户报重进 app 丢字幕）。
    //  · 主因是恢复期三条来源互相覆写，而「用户亲手绑定的字幕」排在**最先**被执行、
    //    没有任何优先级保护：存档 sid 只要读成 -1（保存时线程不对 / 旧数据残留），
    //    applyRestoredSubtitleSelection 的 else 分支就会把刚挂上的绑定字幕整个关掉。
    //    加 PlayerViewModel.boundSubtitleApplied，绑定成功接管后存档与剧集指纹一律让位。
    //  · 保存端漏记：内置 FilePickerDialog 与 Emby 在线下载都没写绑定（只有系统选择器写了），
    //    而字幕面板的「添加字幕」走的正是内置浏览器。收口成 addManualSubtitle（先记账再挂载）。
    //  · loadSubtitle 的「已跟踪就 return」会连同 select 一起丢掉 ⇒ 改为仍执行选中。
    //  · setMediaTitle 只清 _externalSubtitles 不清 mpvPathToUriMap ⇒ 过期 fd://N 映射可能
    //    让 findSubtitleTrackIdOf 反查到不相干的轨道；改走 resetExternalSubtitles（两张表一起清）。
    //  · restoreBoundSubtitle 的 8 秒轮询没有归属检查 ⇒ 切集后仍用上一集的绑定去挂字幕；补 currentMediaTitle 校验。
    //  · saveVideoPlaybackState 的 sid 读取加主线程判定 + 警告日志（非主线程记 -1），让「sid 为何为 -1」可诊断。
    // 264 / 1.6.20: preselect FFmpeg for legacy feed codecs, then try platform software
    // before mpv; log the chosen track/fallback. Also includes Classic tab restore,
    // compact detail media info, offline in-app playback and expanded FFmpeg mappings.
    // 265 / 1.6.21：Emby 字幕自动发现 / 选择 / 挂载。
    //  · 发现只走 POST /Items/{Id}/PlaybackInfo（DeliveryMethod/DeliveryUrl/IsTextSubtitleStream
    //    只有它才填），按当前 MediaSourceId 取该源的字幕；失败退 GET /Items/{Id}。
    //  · 新增 domain/emby/subtitle/**（语言归一 + 简繁区分 + 统一 SubtitleInfo + 纯函数选择器）
    //    与 EmbySubtitleDiscovery / EmbySubtitleFetcher / EmbySubtitleCache / EmbySubtitleController。
    //  · 外挂字幕落 cacheDir/emby_subtitles（不进用户字幕目录，避免被扫成重复外挂轨），
    //    键 = SHA-1(ItemId|MediaSourceId|StreamIndex|Format)，TTL 7 天 / 64MB / 500 条。
    //  · 自动挂载排在 applyRestoredSubtitleSelection 之后；闸门是「存档有没有具体字幕选择」
    //    而不是 hasState（否则只有第一次播才生效）。
    //  · 面板新增 Emby 服务端字幕卡（语言/格式/内外挂/默认/强制/听障 + 自动选择理由），
    //    设置新增「自动挂载 Emby 字幕 / 跟随 Emby 默认 / 还允许这些语言」。
    // 266 / 1.6.22：Emby 字幕「拉下来了却不挂 / 面板显示 md5」修复。
    //  · 面板显示 md5 的根因有二：①`sub-add` 的 title/lang 是位置参数，不给 title 时 mpv
    //    拿缓存文件名当轨道名 → loadSubtitle 增加 title/lang 并以位置参数顺序下发；
    //    ②getTrackTitle 对外挂轨无条件显示 externalFilename → 改为 title 可读时优先 title
    //    （用户自加字幕的 title 等于文件名，行为不变）。
    //  · 不自动加载：sub-add 之后轨道尚未建出来就去设 sid，mpv 当成不存在的轨道丢弃。
    //    改为 sub-add → awaitNewSubtitleTrack（路径/文件名/新增 id 三级判据）→ 显式设 sid
    //    并回读校验。修掉「三级兜底只等不返回」导致恒回 null 的老 bug。
    //  · 选择规则补齐「只剩一种可能」兜底：SINGLE_ONLY（只有一条可用）/ ONLY_LANGUAGE
    //    （多条但同属一种语言）；用户没配过任何语言偏好时按系统语言兜底（SYSTEM_LANGUAGE）。
    //    三者都受「跟随 Emby 默认」开关约束，关掉时仍保持关闭。
    // 267 / 1.6.23：视界流错误卡与 Emby 字幕挂载收尾。
    //  · 画面已上屏 / 已出过画面时清除陈旧错误卡：修复「视频正常播放、进度条可拖，
    //    却叠着『无法播放：这个容器格式内置内核不认识』」；容器错误在有画面证据时只记日志。
    //  · 内嵌字幕优先按 mpv `ff-index` == Emby `MediaStreams[].Index` 精确选中，
    //    同语言简繁多条时不再按语言瞎猜；语言/标题匹配退为兜底。
    //  · 同语言候选优先文本字幕而不是 PGS/DVD 图像字幕；内嵌图像字幕走原生轨道，
    //    不再误当外挂 `.sup` 下载。
    // 268 / 1.6.24：切集字幕串片修复（上一集外挂字幕被带到下一条）。
    //  · loadPlaylistItemInternal / onNewIntent 换媒体时，在 loadfile **之前**
    //    关闭 sid/secondary-sid、对 external 字幕轨下发 sub-remove，并清应用层
    //    外挂字幕账本与 Emby 自动挂载状态；下一条自己的字幕随后正常恢复。
    //  · 同时包含 1.6.23 的视界流错误卡清理、内嵌字幕 ff-index 精确匹配、
    //    文本优先于图像、内嵌 PGS 走原生轨道。
    // 269 / 1.6.25：详情页媒体信息卡改为固定展开的摘要卡。
    //  · 去掉收起 / 展开交互；只保留分辨率、视频编码、音频、容器、大小、总码率、
    //    文件路径与字幕概况，完整轨道信息仍在播放页「媒体信息」里。
    //  · 摘要组装抽到 domain/emby/EmbyMediaInfo.kt（buildEmbyMediaInfoSummary），
    //    UI 不再自己格式化；路径保留并可长按复制。
    // 270 / 1.6.26：手动外挂字幕跨重装恢复。
    //  · 根因：SubtitleBindings 存 SharedPreferences，卸载即清空；原 content:// 的
    //    持久读权限也随卸载失效。
    //  · 用户手动添加/选择字幕时，额外复制到公共 Download/CineIsle/Subtitles，
    //    文件名 = 归一化片名 + 片名哈希（稳定、可重算）；重装后按同一片名找回并重挂，
    //    找到后补写绑定，后续不再走磁盘查询。
    //  · Emby 自动选择遇到已恢复的手动字幕会主动让位；VobSub 的 idx+sub 成对文件不归档。
    // 271 / 1.6.27：补齐两项收尾。
    //  · 升级前就已存在的字幕绑定：首次播放时顺手补一份公共归档，用户不必为了
    //    「下次重装不丢」而重新选一遍字幕。
    //  · 增加了「所有文件访问」时直接写公共 Downloads（重装后不依赖 MediaStore 归属
    //    记录）；无该权限时仍回退 MediaStore。hasBoundSubtitle 同时认归档。
    // 272 / 1.6.28：视界流 mpv 兜底「第一条能放、后续全卡住」。
    //  · 根因 ①：mpv 画面层的 `mpvVisible` 只在 AndroidView.update（布局阶段）里读取，
    //    组合期不读 ⇒ 后续条目再交给 mpv 时不会重组，画面层一直 GONE / Surface 未恢复，
    //    pump() 永远等不到 surface.isValid。改为组合期读取并把可见性固化进 update。
    //  · 根因 ②：Surface 重建后只靠 250ms 心跳补 loadfile；现在在 SurfaceHolder
    //    surfaceCreated/Changed 里立刻 pump，起播时机与 Surface 生命周期对齐。
    //  · 自动续播动画经过中间页时，若 mpv 正在服务目标页则不再误停；落定后 sync 仍会自愈。
    // 273 / 1.6.29：Classic UI 重构 P0（纯内部结构，视觉不变）。
    //  · ClassicChromeState / LocalClassicChrome 取代 MainScreen 单例上的选择态、
    //    导航栏可见性与权限态；页面级读写，离开自动恢复，不再跨 Tab 泄漏。
    //  · ClassicPageScaffold 统一外壳与 SnackbarHost；已迁移最近播放 / 文件夹 / 视频列表。
    //  · EmbyDetailContentState / EmbyLibraryFilterUiState / EmbyLibraryContentState
    //    把详情与媒体库的数据/筛选状态从巨型 Composable 里收口；媒体库缓存 key
    //    与持久化 JSON 保持逐字节兼容，新增单测钉住。
    // 274 / 1.6.30：视界流 mpv 兜底「后续条目卡在第一条首帧」的真正根因。
    //  · BaseMPVView.initialize() 在 init 后硬编码 idle=once —— 单文件播放页语义。
    //    第一条结束 / stop 后 mpv 进入一次性 idle，后续 loadfile 看似下发但不再起播，
    //    画面停在第一条的帧上。FeedMpvEngine 在 initialize 后覆盖为 idle=yes。
    //  · 新增 surfaceAttached 门禁：不再在 GONE→VISIBLE 的瞬间、AAR attachSurface
    //    之前把 loadfile 发给未接好的输出面。
    //  · 切换到另一条 mpv 条目时先显式 stop，再 loadfile；4 秒无时长/画面自动重载一次。
    //  · 设置页导航入口收口到 SettingsRegistry（第一批，视觉不变）。
    // 275 / 1.6.31：Classic UI P1 第一批。
    //  · 首页三块数据（媒体库 / 继续观看 / 最新加入）各自保留错误，在原位置给重试，
    //    不再因为其中一块失败就静默消失；整页空态不再掩盖分区错误。
    //  · SettingsRegistry 合并进设置搜索索引：导航入口的页面、标题、摘要、关键词
    //    与设置页实际渲染同源，避免「页面有、搜索没有」。
    // 276 / 1.6.32：MediaBrowser 页面外壳统一（第一批）。
    //  · 本地文件浏览 / 网络浏览 / 网络首页 / 播放列表 / 播放列表详情迁到
    //    ClassicPageScaffold，统一 SnackbarHost 与页面外壳。
    //  · 为后续 BrowserSource / 共享条目操作模型提供统一落点。
    // 277 / 1.6.33：Smart Merge 实验性 MVP。
    //  · 扫描媒体库 → 番号/版本特征 → 候选/置信度/冲突 → 手动匹配。
    //  · 合并前快照 + POST /Videos/MergeVersions + 重新查询验证 + JSON 历史账本。
    //  · 拆分接口在阶段 0 验证前强制禁用（SMART_MERGE_SPLIT_VERIFIED=false）。
    // 278 / 1.6.34：Smart Merge UI v2 + 安全修复。
    //  · 概览/待处理/历史三页；扫描设置改为底部抽屉，媒体库用 FlowRow（不横向滚动），
    //    支持全选/反选/清空；智能规则可勾选 ProviderIds/标题/演员/时长/最低分。
    //  · 候选/预览带封面；支持非全屏 ExoPlayer 小窗预览，可随时关闭返回。
    //  · 已合并/已忽略候选从待处理列表移除，Manager 再校验原始 ItemId 与多版本状态，
    //    防止确认过的组合被重复合并。
    //  · 记录 Emby 实际返回的版本名；UI 显示完整番号 + 版本特征，并提示 Emby 会剥离
    //    文件名公共前缀（DGCEMD-229-4K → 229-4K）是服务端命名行为。
    // 279 / 1.6.35：Smart Merge 全屏详情与手动匹配。
    //  · 手动匹配改为全屏页式对话框：完整显示封面/番号/版本/分辨率/编码/时长/
    //    ProviderIds/路径/ItemId，底部固定创建候选。
    //  · 候选详情改为全屏：每条一张完整卡片；底部「忽略 / 预览合并 / 直接合并」，
    //    直接合并仍走独立确认弹窗。
    //  · 扫描支持暂停/继续；候选可移除单个条目；历史支持按番号/标题/ItemId 搜索。
    // 280 / 1.6.36：手动组合清单 + 版本名补全 + 长路径完整显示。
    //  · 手动匹配改为「待处理清单」：可以分多次搜索 A / B / C 逐个加入，
    //    清单跨搜索保留，最后一次性组合为候选；支持查看/移除/清空。
    //  · 手动组合增加护栏：番号不同、混入已多版本条目会标冲突并封顶 69 分；
    //    重复条目自动去重，已有完全相同的候选时不再重复生成。
    //  · Emby 详情页版本下拉显示完整规格（分辨率/编码/HDR/音频/容器/体积/码率），
    //    并支持铅笔手动补全版本名（只存本机，不写 Emby）。
    //  · Smart Merge 小窗预览：背景高斯模糊（Android 12+ 跨窗口模糊），
    //    顶部下拉框直接切换候选版本，不用关窗再点下一条。
    //  · 详情页媒体信息里的文件路径不再 2 行截断，.strm 长路径完整换行显示。
    // 281 / 1.6.37：修复小窗背景模糊不生效、手动组合点了没反应。
    //  · 模糊窗口改为沿 View 树找 DialogWindowProvider，窗口铺满全屏、
    //    attach 后再设 FLAG_BLUR_BEHIND + LayoutParams/setBackgroundBlurRadius；
    //    低版本用更浓的遮罩兜底。
    //  · 小窗版本切换从一排 chip 改成下拉框（与详情页一致，长名字也放得下）。
    //  · 「组合为候选」失败原因直接显示在弹窗内（全屏 Dialog 会盖住 Snackbar）；
    //    已有完全相同的候选时视为成功，清空清单并跳到待处理。
    // 282 / 1.6.38：自绘模糊遮罩 + 版本选择底部抽屉。
    //  · 系统跨窗口模糊在部分机型/系统版本不生效，改为打开小窗时截取当前画面，
    //    缩小到 1/12 后做两遍盒式模糊再放大铺满；任何系统版本都能看到模糊遮罩。
    //  · Emby 详情页与小窗的版本选择从下拉菜单改成底部抽屉：分辨率角标 +
    //    编码/HDR/音频/容器/体积/码率标签 + 本机名称 + 文件名，数据完整且不拥挤。
    // 283 / 1.6.39：媒体库长按「合并同番号」。
    //  · 长按媒体条目 → 操作菜单新增「合并同番号（N 个）…」；只用现有长按入口，
    //    不新增手势。同番号按 SmartMerge 的归一化主体识别（前导零/后缀变体）。
    //  · 选择抽屉复用版本卡片样式：勾选条目、选推荐主项目、显示冲突；确认后再走
    //    独立的直接合并确认弹窗。
    //  · 合并完成后不刷新整页：保留服务端结果条目（或所选主项目），移除其它被合并
    //    条目的卡片，并同步分页游标与媒体库缓存，返回列表不会复活旧卡片。
    // 284 / 1.6.40：Smart Merge 安全闭环 + 服务器测速 + 快速合并历史入口。
    //  · 合并增加同服务器 / 同媒体库校验；跨库候选标记冲突，合并直接拒绝。
    //  · 番号后缀变体（ABC-123 / ABC-123B）显式标冲突并封顶，不再静默同组。
    //  · 扫描与合并互斥；合并并发互斥；JSON 账本读写加锁。
    //  · Emby 服务器管理每台服务器新增测速按钮：预热后取平均/最低延迟。
    //  · 媒体库完成快速合并后，顶栏出现「智能合并历史」入口。
    // 285 / 1.6.41：解码卡死看门狗（HEVC Main10 等）。
    //  · 同时观察 time-pos 与 estimated-frame-number；4 秒无进展时自动降级：
    //    MediaCodec → 软件解码 + 关闭 vd-lavc-dr；仍卡则提示手动切软解。
    //  · 直出 vo=mediacodec_embed 下不依赖帧号，避免误判正常零拷贝播放。
    // 287 / 1.6.43：10-bit HEVC 卡死先尝试 mpv 零拷贝直出（与 GSY 同类的 Surface 输出），
    //  而不是直接降软解；video-pts 作为 estimated-frame-number 的兜底进度信号。
    // 288 / 1.6.44：VLC 第三内核（独立播放页 / 独立设置）。
    //  · libVLC 3.7.6（LGPL 2.1）独立 VlcPlayerActivity，不改 mpv/GSY 播放页；
    //    播放/暂停/拖动/倍速/音轨/字幕轨/外挂字幕/画面比例/画中画/播放列表自动下一集。
    //  · 详情页长按播放改为内核选择（MPV / GSY / VLC），不再只反选 GSY。
    //  · 设置新增「播放内核设置」三列入口（MPV / GSY / VLC），VLC 有自己的偏好页。
    // 289 / 1.6.45：VLC 播放页细节收口（PiP 不暂停、首帧后才上报、外挂字幕）。
    // 290 / 1.6.46：VLC 初始化失败回退 + 设置扩展。
    //  · LibVLC(options) 失败时回退默认 LibVLC()，避免个别选项导致整个内核初始化失败。
    //  · VLC 设置增加跳帧、后台播放、默认比例、字幕边距、额外命令行参数。
    // 291 / 1.6.47：VLC 外挂字幕改为先复制到 cache 再挂载（content:// 兼容），
    //  初始化错误显示完整 cause 链。
    // 292 / 1.6.48：Emby STRM 直链播放（opt-in，三内核共用）+ VLC 播放页对齐 mpv：
    //  · .strm 条目可从 PlaybackInfo 的 MediaSources[].Path 取远端直链，直接交给播放器；
    //  · VLC 控件改为 mpv 同款布局（玻璃按钮 / 标题胶囊 / 中央快退播放快进 / 底部快捷条）；
    //  · 控件显隐只做淡入淡出，不再往左上角收缩；字幕改为 mpv 同款选择面板；
    //  · 新增横竖屏切换、外挂音轨、字幕延迟面板。
    // 293 / 1.6.49：VLC 手势 + 标题 + 更多控件；STRM 直链可达性预检 + 一键关闭。
    // 294 / 1.6.50：多版本自动连播 + 剧集连播稳定排序（用户需求）。
    //  · 详情页播放单部影片时，把同一影片的其它版本也排进播放队列：当前版本固定在
    //    第一位，其后按设置里的规则衔接 —— 自然顺序（第2版在第十版前）/ 字母顺序 /
    //    文件名顺序 / 该影片的自定义顺序；关掉开关即回到「只播选中的那个版本」。
    //  · 队列用「排序后从当前项切环」而不是「其余版本追加到末尾」，避免当前项之后
    //    从 C 跳回 A 这类错位；版本信息缺失时按 MediaSourceId 与原顺序兜底，不丢项。
    //  · 剧集连播按「季号 → 集号 → 名称自然序 → Id」稳定排序后再切：服务端
    //    /Shows/{Id}/Episodes 不保证顺序（按名字排就是第10集 < 第2集），此前直接
    //    subList 会整段继承乱序，表现为「第1集 → 第8集 → 第2集」。
    //  · 同片多版本在队列里各有独立进度与上报：播放页按「条目 + 版本」记位置，
    //    进度上报 / 下一集预热 / 停止上报都按版本区分，不会串到第一个版本上。
    //  · 设置 → Emby 播放新增「多版本自动连播」开关与「多版本连播顺序」；
    //    版本抽屉底部新增「调整连播顺序」（在本机按服务器 + 条目保存）。
    // 295 / 1.6.51：演员列表排序 + 智能合并日志闭环 + 修复 Media3 播放页收藏红心无圆底。
    //  · 媒体库「演员」分类新增排序：名称（升 / 降，用 SortName）、作品数量（降 / 升，
    //    没统计出来的沉底）、随机（再点一次换一批）；与媒体库共用同一个右滑出排序面板。
    //  · 智能合并：历史页状态改中文；合并中途抛异常会落一条 FAILED（此前永远停在 RUNNING）；
    //    扫描 / 合并 / 拆分各阶段补 info 级诊断日志（TAG=SmartMergeDiag）。
    //  · Media3（GSY 内核）播放页的收藏键补回圆形玻璃底：之前 hideBackground=true，
    //    而布局里 gsy_btn_favorite 是裸 ComposeView（相邻按钮都有 gsy_ctrl_circle），
    //    红心孤零零浮在画面上。
    // 296 / 1.6.52：播放器电量数字移入电池轮廓。
    //  · 原来「电池图标 + 右侧 88%」并排，数字容易被读成进度 / 剩余时间；
    //    现在数字压在轮廓正中，图标从 22×12dp 放大到 28×15dp 容下 9sp 的「100」。
    //  · 内部填充压到 35% 透明（原来实心，数字落上去没有对比度）；≤15% 轮廓与数字一起转红。
    // 297 / 1.6.53：修 1.6.52 电池填充与轮廓之间的「缝隙」。
    //  · 填充原先四周内缩 2.4dp（比 1.2dp 的描边还宽）⇒ 外壳内圈多出一圈空隙，
    //    满电时右侧也还空着一条。现在填充只内缩描边的 0.6 倍，由**后画的描边盖住交界**，
    //    与轮廓共用一条边；填充圆角改成 1.5dp（贴着描边内圈），圆角处也不再漏。
    //  · 正极凸起起点左移半个描边宽，与电池身共边（原来两条边相切，抗锯齿会留一道白线）。
    // 298 / 1.6.54：详情页新增「打开所在文件夹」。
    //  · 媒体信息卡的「文件路径」行右侧新增胶囊按钮，点它压栈一层库页，直接进到该影片
    //    实际存储目录（文件夹视图 / 内容原样），不用再从库根一层层点下来。
    //  · 所有入口（收藏、媒体库、搜索、推荐）都显示，判据是服务端给了父目录 Id；
    //    老服务端不返回该字段时按钮整块不出现，而不是给一个点了没反应的灰键。
    //  · 目录名点击时向服务端取（不解析文件路径）：.strm 条目的路径是指向外部的网络地址，
    //    从里面截出来的是 CDN 路径末段，不是文件夹名。
    // 299 / 1.6.55：库页顶栏新增「跳转到」目录导航（文件夹类别）。
    //  · 点顶栏标题弹出底部抽屉，列出「库根 → 当前目录」逐级，点任意一层直接跳过去；
    //    深目录里不用再一层层按返回。当前层用勾号标出，点它只关窗。
    //  · 层级走 /Items/{Id}/Ancestors（一次给全）而不是解析路径：Emby 是 Id 树，
    //    页面只持有目录 Id，`.strm` 条目更是压根没有本地路径。
    //  · 只在文件夹档位 / 文件夹下钻页出现；其余档位铺的是跨目录聚合结果，层级对它没意义。
    // 300 / 1.6.56：修 1.6.55 目录导航的层级顺序与名字显示。
    //  · /Items/{Id}/Ancestors 返回的是「直接父 → … → 库根」（由近到远），
    //    上一版按「最外层在前」直接铺，导致整条路径上下颠倒（库根掉到最下面）。
    //    现在在 ViewModel 层统一倒序一次，界面直接铺，不再各处自行翻转。
    //  · 层级名字由单行省略号改为最多两行：相邻层级只差前缀时会被截成同一个名字，
    //    看起来就像层级丢失或错位。
    //  · 链末端的「顶层视图」保留并标为「首页」：点它回到 App 首页（媒体库入口），
    //    而不是按普通目录再压一层 —— 那样铺出来不是首页。
    //  · 「回首页」的实现是弹空栈顶之上的所有层，**必须保留栈底的 MainScreen**；
    //    同时用票据把它的 tab 切回 0，否则从收藏 / 历史 tab 进来的库会退回原 tab。
    // 301 / 1.6.57：「返回上一级」改为按**目录层级**退，不再弹历史栈。
    //  · 弹栈退的是「上一次看的是哪」，用目录导航跳层之后两者会分叉：从深目录跳回
    //    上层，再按返回又会弹回那个深目录。现在返回 = 去父目录，与文件管理器一致。
    //  · Emby 库页：路由新增 parentId，下钻 / 详情页跳转都会带上；祖先链已缓存时
    //    零请求，没缓存才现查一次。最上层目录按返回 = 回 App 首页（并切回首页 tab）。
    //  · 网络位置：父目录由路径直接推出，根目录按返回 = 回网络模块首页。
    //  · 层级推导抽成纯函数（EmbyDirectoryHierarchy），经典与 Cine 两套界面共用一份。
    // 302 / 1.6.58：修目录导航里库根名被裁短（「名字_编号_后缀」只剩「编号」）。
    //  · 刚进库时标题正确、进子目录后才错 ⇒ 数据源从本页标题切到了祖先链；
    //    祖先链不带 Fields 时返回精简对象，名字类字段缺失，Name 可能是目录名的一段。
    //  · 祖先链请求补上 Fields（SortName / OriginalTitle / ParentId / Path）。
    //  · 显示名统一走 levelDisplayName：名字带下划线分段而 Name 只剩其中一段时，
    //    改用 Path 末段（磁盘真名）—— 它不经过服务端的显示名处理。
    //  · 抽屉里点某层 / 返回上一级时，新页面的标题也走同一套取值，
    //    否则跳过去顶栏会跟着一起错，且那一页再无从纠正。
    // 303 / 1.6.59：库根名改为「进库那一刻记下、随路由一路继承」。
    //  · 上一版靠祖先链的 Path 末段反推真名，实测该端点并不保证回 Path，方案失效。
    //    现在不再指望回头问服务端「这一层叫什么」：进库时把标题（首页媒体库列表里的
    //    库名 / 详情页现拉到的父目录名）定成 rootTitle，下钻与跳层原样往下带。
    //  · rootTitle 口径是「这条链的根」，不是「本页的父目录」——带上就不再改写，
    //    中途改写等于又去信任祖先链。
    //  · 目录导航最外层那一行优先用 rootTitle，没有才回落到祖先链取名。
    // 304 / 1.6.60：库根名改为按 Id 绑定，修「导航里多出一层短名」。
    //  · 1.6.59 把库名贴在「最外层那一行」上，但那行其实是 Emby 的「媒体文件夹」
    //    顶层视图（回 App 首页），而真正的库根在它下面一层，仍露出被裁短的短名，
    //    于是导航里同一个库出现两行：短名 + 完整名。
    //  · 现在新增 rootId 与 rootTitle 配对：按 Id 认「哪一行是库根」，与链的形态无关
    //    （库根之上有没有顶层视图都不影响）。
    //  · 最外层固定显示「首页」；库根那一行显示继承下来的库名。
    //  · 详情页「打开所在文件夹」改为沿 ParentId 逐层上溯找真正的库根
    //    （CollectionFolder / UserView），而不是把直接父目录当成根。
    // 305 / 1.6.61：库根名改为「以媒体库名称为准」，与挂载的磁盘目录名彻底脱钩。
    //  · 澄清事实：库名是用户在 Emby 里手动设置的（如「Movies_HD」），
    //    /Items/{Id}/Ancestors 返回的是磁盘目录条目（Name=`HD`、或「张三」、
    //    或一长串无意义名字），两者本就不是一回事；之前误推成「库名=目录名」，
    //    并据此写的 Path 反推 / looksTruncated 判据实测从未命中，已纠正文档。
    //  · EmbyClient（进程级单例）新增媒体库权威名缓存：每次 getVirtualFolders
    //    成功后按 (server, libraryId) 登记 /Users/{uid}/Views 里的库名，
    //    任何页面按 Id 查，零网络请求、不依赖 ViewModel 共享（nav3 entry 各自持有）。
    //  · 目录导航库根那一行优先用权威库名，rootTitle / 本页标题只作缓存未热时的兜底；
    //    抽屉里传的是 Content() 算好的 chainRootTitle，不再传裸路由参数（1.6.60
    //    首页进库时它是 null ⇒ 库根那行退回服务端目录名，正是「显示 HD」的根因）。
    //  · 抽屉补一行说明「此处显示媒体库名称；服务器上的目录名为 XXX」；
    //    诊断日志增打 rootId / rootTitle / 权威名，便于区分是没查到还是没继承到。
    //  · 聚合库下钻 Folder 时 rootTitle 改用聚合库名（父页标题）优先，不再用目录名。
    // 306 / 1.6.62：修「详情页进入所在文件夹」后目录导航顶部指向错误 + 库根名回落成目录名。
    //  · 根因一：详情页上溯找库根时把 AggregateFolder 当成了库根 —— 那是 Emby 的
    //    服务器根（Id=1、Name="root"）。于是 rootId 变成 "1"，目录导航最外层那一行
    //    被认成库根：显示成「root」，点它跳到 Emby 的 root 目录页。
    //    现在判库根改为「Id 命中 /Users/{uid}/Views 里的媒体库」优先（这类库的库根
    //    在祖先链上 Type 显示成 Folder，只认 CollectionFolder 会一路走到服务器根），
    //    AggregateFolder 一律不当库根。
    //  · 根因二：抽屉里最外层那一行「先认库根、再认最外层」的判定，导致最外层既
    //    显示成库名/root 又当成可跳转目录。现在最外层**无条件**是「首页」：
    //    显示「首页」+ Home 图标 + 点它回 App 首页，与返回键在库根处的行为一致。
    //    库根那一行按 Id 认（且排除最外层），显示媒体库名称。
    //  · 返回键：当前页就是库根时直接回 App 首页，不再跳 Emby 的 root。
    //  · 抽屉顶部的说明行不再写出目录名（那正是用户要求统一改掉的地方）。
    //  · Cine 界面下钻时 rootTitle 也优先取媒体库权威名称。
    //  · 详情页新增「字幕」卡（只读预览）：播放区下方展示当前版本的字幕清单与
    //    「将自动使用哪一条」，明细进底部抽屉；数据走 PlaybackInfo（与播放器同源），
    //    选择结果复用 EmbySubtitleSelector（与播放器同一个纯函数）。
    //    同时移除底部「媒体信息」卡里那行条数（口径来自详情接口，两处会打架）。
    // 307 / 1.6.62：目录导航抽屉去掉「此处显示媒体库名称；服务器上的目录名为 XXX」那行提示
    //  · 库根那行已经直接显示媒体库名称，多一句解释只是噪音，也把「目录名」又摆回台面。
    // 308 / 1.6.62：目录导航里库根那一行真正显示媒体库名称（用户报「Movies_HD 显示成 HD」）
    //  · 根因：祖先链是**磁盘目录条目**，`Name` 天生是目录名；库名只在 `/Users/{uid}/Views`。
    //    之前只按「行 Id == 库根 Id」认库，而服务端常把库根标成普通 Folder、Id 对不上 ⇒ 一次都没命中。
    //  · 现在由 `resolveLibraryRowNames` 按四条凭据裁决（库根 Id / 行 Id 是库 / 行 ParentId 是库 /
    //    行 Path 末段命中库挂载目录），全不中才退到「库名分段」这一条启发式，且只认最浅一行。
    //    `/Views` 的缓存顺带存下 `Path` 末段，不额外发请求；对乱码挂载目录同样有效。
    //  · 渲染、抽屉跳转标题、返回上级标题共用同一份结果，不会出现「下拉叫库名、顶栏叫目录名」。
    // 309 / 1.6.62：详情页字幕卡的「将自动使用」改写**实际名称**（用户报「分不出是哪一条」）。
    //  · 原来那行只有「简体中文 · ASS · 外挂」，同一部片三四条简中（正片 / 双语 / 听障 /
    //    不同字幕组）在卡片上长得完全一样，看不出播放时会自动加载的是哪一个。
    //  · 外挂字幕取服务端 `Path` 末段并保留扩展名（`DisplayTitle` 常只给「中文（简体）- 外挂」，
    //    同语言几条会撞名，只有文件名能定位）；内嵌 / 服务端交付取 `DisplayTitle` 原文。
    //  · 名称与归一化语言名相同、或只是「语言 · 格式」的占位名时不显示，避免与下一行
    //    技术口径重复；语言 · 格式 · 来源 · 默认 退到第二行弱色。
    //  · 「全部字幕」抽屉里每行第二行同源（`文件名 · 外挂`），与卡片说的一致。
    // 310 / 1.6.62：界面文案统一成书面表述（用户报「用 GSY 播放」这种说法过于随意）。
    //  · mpv「更多」里的内核切换改为「切换到 GSY 内核」；GSY 控件条上的对称入口改成
    //    「切换到 mpv 内核」（原来叫「切换到 mpv 播放器」，与全局「内核」口径不一致）。
    //  · 顺带收口全站口语化措辞：错误态「哎呀，出了点小问题」→「加载失败」；
    //    搜索空态 / 截断提示去掉「试试」；「只算了 / 只处理已扫到的部分」→
    //    「仅统计 / 仅处理已扫描到的部分」；「再点一次换一批」→「再次点击换一批」；
    //    设置页「点一下」→「点击」、「手势更顺手」→「手势更灵敏」、
    //    「默认用…播放页」→「默认使用…播放页」。
    //  · 媒体库排序面板（右缘滑出）宽度 240dp → 176dp：排序项最长 4 个汉字，240dp 时
    //    右半边空着一大片（用户反馈「留白很多」）；176dp 仍容得下 1.4 倍字号下的
    //    「文字 + 箭头 + 对勾」。
    // 311 / 1.6.62：修「切换到 GSY 内核」在更多面板里被截断（用户反馈显示成「切换到 GS…」）。
    //  · 快捷格子的宽度是固定的 76dp、labelSmall 单行省略，容得下约 6 个汉字；
    //    而「切换到 GSY 内核」= 5 个汉字 + 3 个大写拉丁字母，拉丁字母按字宽算更占地方，
    //    实测溢出一截。文案收成「GSY 内核」（英文 `GSY engine`），与其他格子（解码器 /
    //    录制 GIF / 自动裁黑边）同一量级，语义仍是切换内核，不改布局也不改字号。
    // 312（重构轮，versionName 仍为 1.6.62）：EmbyClient 超大类按职责拆分。
    //  · 纯结构改动，无功能增删；拆出 EmbyHttpCore / EmbyItemFields / EmbyCollectionsApi /
    //    EmbyDisplayPrefsApi / EmbySessionApi / EmbyJsonObjects / EmbyPlaybackInfo /
    //    EmbyStreamApi / EmbyDeviceId / EmbyItemsApi / EmbyPeopleApi，
    //    EmbyClient 由 4010 行降到 2000 行量级，对外签名字与方法体行为逐字不变。
    //  · 目的：后续改 Emby 接口时不再挤在一个类里，改动面可预测。
    // 313 / 1.6.63：字幕实验室真正可用 —— 网络字幕的搜索 / 下载 / 预览 / 校准全线打通。
    //  · 实验室顶部新增 16:9 视频预览窗口（mpv 内核，与正式播放器同一套渲染）：
    //    播放 / 暂停 / 拖动进度 / ±10 秒 / 音量 / 字幕显示开关 / 当前时间；
    //    选中哪条已下载字幕，画面立刻换成哪条（需求 7.4「所见即所得」）；
    //    调 ±100 / ±500 / 精确偏移时画面同步变化（只改运行期 `sub-delay`，不动字幕文件）。
    //  · 预览内核按视界流 `FeedMpvEngine` 的既有做法「自己 initialize、退出即 destroy」，
    //    不占用播放页的内核，也不会在离开实验室后把 mpv 句柄留在半死状态。
    //  · 选片来源从「继续观看」扩到**媒体库搜索**（Movie / Episode / Video / MusicVideo）。
    //  · 在线字幕落盘改为「双份」：私有目录存权威副本（mpv 只认真实路径），若「设置 →
    //    字幕」里配了字幕保存目录，再另存一份 `xxx.online.<ext>` —— 目录名口径与 Emby
    //    字幕搜索、`scanLocalSubtitles` 完全一致，播放器能扫到、卸载重装也不丢。
    //  · 已下载字幕管理补齐：预览 / 使用（设优先 + 写手动绑定）/ 文件信息 / 重新下载
    //    （按记录里存的原始地址重放，不必再搜一次）/ 删除二次确认。
    //  · Emby 详情页字幕卡显示「本机已关联 N 条网络字幕 · 迅雷 x · SubtitleCat y」。
    //  · 搜索结果按「关键词 + 启用来源」缓存 10 分钟，手滑重搜不再重复打站点。
    // 314 / 1.6.64：字幕实验室可用性重做 + 预览闪退根治 + 字幕时间线。
    //  · 【闪退】「点预览 → 关预览 → 再点预览」必崩（native SIGSEGV）：旧实现在
    //    `stop()` 之后**立刻** `MPVLib.destroy()`，而 `stop` / `quit` 只是把命令投进
    //    队列，解码 / 音频线程仍在跑、持有即将释放的互斥量；关预览再开又要 create，
    //    撞在正在收尾的句柄上。现在：① 关闭预览 = 停播（不销毁内核），整页只
    //    create 一次；② 真正释放时按 PlayerActivity.cleanupMPV 的同一套收尾 ——
    //    pause → quit → 轮询 `idle-active`（上限 160ms）→ destroy。
    //  · 【时间线】新增字幕时间线：解析本地 SRT / VTT / ASS（含 GBK 兜底）列出
    //    「起止时间 + 台词」，点某一句预览画面直接 seek 到那一刻（`absolute+exact`，
    //    不用 keyframes，避免落点差一个 GOP）。面板高度 62% + 透明遮罩，画面仍可见。
    //  · 【选片】搜索结果带封面图（EmbyImage），一眼确认是不是同一部；
    //    支持**按媒体库筛选**（`getVirtualFolders` + `searchItems(parentId=…)`），
    //    不再只能全库搜；面板固定 85% 高，修「往下拖关闭时跳动」。
    //  · 【语义】已下载字幕的动作从「预览 / 使用 / 信息」三个 30dp 小按钮改成
    //    FlowRow 芯片：「试看 / 打开时间线 / 设为默认 / 文件信息 / 重新下载 / 删除」，
    //    文字不再被 30dp 高度裁掉，并补一句说明每个动作到底做什么。
    //  · 【详情页】字幕卡里原 28dp 的「网络字幕」小链接换成整行
    //    「搜索网络字幕并下载」按钮。
    //  · 【反馈】选片搜索 / 重新下载（带百分比）/ 预览准备 / 时间线解析全部有进度条，
    //    动作结果统一走 Snackbar；空态与失败态都给出下一步该做什么。
    // 315 / 1.6.65：详情页下载的网络字幕进播放器后既不在面板、也不自动挂 —— 根因修复。
    //  · 根因：详情页建的字幕绑定用**文件路径末段**（`ABC-123.mkv`）做键，播放页的
    //    `media-title` 却是 Emby 的**显示标题**（intent 的 `title` 优先于 `filename`），
    //    归一化后两边永远对不上；目录扫描同理（镜像目录按文件名建、扫描按显示名找）。
    //  · 修法：播放页改为按 `EmbyServer.id + ItemId` 读本地网络字幕库（那才是这部片子的
    //    稳定身份），把该条目下所有已下载字幕都 `sub-add` 成轨道；用户没有存档选择时
    //    自动选中「优先使用」那条（没有则最新下载的），并把选择权交给手动绑定标记，
    //    使 Emby 的自动策略不再抢选（只拉清单给面板）。
    //  · 顺带：挂载成功后补一条以播放页媒体名为键的绑定（仅在该键没有绑定时），
    //    `hasBoundSubtitle` / 下次 `restoreBoundSubtitle` 也能直接命中。
    // 316 / 1.6.66：网络字幕「详情页下载后进播放器不自动挂」根治 + 文案书面化 + 截断可见。
    //  · 【挂载】根因两条：① 详情页下载时只按**文件名**登记 `SubtitleBindings`，而播放页的
    //    `media-title` 是 Emby **显示标题**，归一化后永远对不上 ⇒ 走不到自动挂载；
    //    现在下载时把「文件名」与「Emby 显示标题」两个口径**各登记一次**，实验室「设为
    //    默认」同样双登记，谁能命中播放页的身份就由谁生效。
    //    ② `mountOnlineLibrarySubtitles` 早先无条件认为「已挂上」，文件其实没进 track-list
    //    也返回成功，调用方据此跳过 Emby 自动字幕 ⇒ 画面一条字幕都没有。现在以「轨道真的
    //    出现在 track-list 里」为准，全部失败时返回 false，让 Emby 自动策略继续兜底。
    //  · 【文案】详情页字幕卡改「播放该媒体时自动挂载，可在字幕面板切换」；字幕实验室空态 /
    //    删除确认 / 媒体库说明 / 试看与设为默认说明 / 偏移说明 / 使用步骤 / 时间线空态与
    //    无障碍描述统一书面化；在线字幕面板「用这条」→「使用」、「删除这条字幕？」→「删除该字幕？」。
    //  · 【截断】「搜索字幕 / 试看画面」按钮改为自适应换行，避免窄屏或大字体下文字被裁；
    //    时间线序号列由固定 34dp 改为最小 34dp，四位数序号不再折行；时间线条目超 6000 条
    //    时解析层回传 truncated，面板顶部明确提示「仅列出前 6000 条」，不再静默丢弃。
    // 317 / 1.6.67：字幕三条线的一轮收口。
    //  · 【实验室】「已下载字幕」支持检索（`DownloadedSubtitle.matchesQuery`，片名 / 标题 /
    //    文件名 / 来源 / 语言，空格分词全命中），标题右侧显示「命中 / 总数」，无命中给可清除空态。
    //  · 【详情页】字幕徽标拆成「Emby N · 网络 M」两段，两类来源不再合并成一个数字；
    //    服务端无字幕但本机已有网络字幕时，空态与说明同步改写。
    //  · 【播放页】字幕面板本来就是双字幕（`sid` 下方主 + `secondary-sid` 上方副，上限 2 条），
    //    但旧 UI 只有 Checkbox，看起来像任意多选。现在副字幕行打标、表头写明
    //    「再勾第三条会替换主字幕」。
    //  · 【网络字幕】搜索结果新增「时间线」预览：只读内容不落盘（`fetch()`），
    //    已下载条目直接读本地文件；来源 / 格式 / 语言改为独立徽章，窄屏不再截断。
    //  · 【修复】ASS 被判「不是可识别的字幕」：嗅探改为 BOM 感知（UTF-8 / UTF-16LE /
    //    UTF-16BE）、标记按包含匹配 + `[Events]`+`Dialogue:` 兜底、识别 PK 头自动解 zip；
    //    失败提示区分网页 / 压缩包 / 二进制。`SubtitleTimeline.decode` 同步补 UTF-16。
    // 318 / 1.6.68：时间线预览的两处补强。
    //  · 网络字幕面板的「已下载」条目也能看时间线（只读本地文件，零请求）。
    //  · 编码自动识别：旧逻辑「严格 UTF-8 失败就退 GBK」，遇到 Big5 / Shift_JIS /
    //    EUC-KR / 无 BOM UTF-16 必然整篇乱码（双字节编码互不报错）。改为
    //    BOM 优先 → 严格 UTF-8 → 候选编码打分裁决（常用字加分、生僻字与替换符扣分），
    //    候选由 universalchardet 统计检测 + 固定表组成，UTF-16 需通过字节结构闸门。
    //    实测覆盖 UTF-8/GBK/Big5/Shift_JIS/EUC-KR/UTF-16(含无 BOM)/windows-1252。
    // 319 / 1.6.69：残留乱码收口 + 预览控制条重排。
    //  · 【乱码 1】严格 UTF-8 失败后候选表里**没有 UTF-8**，于是一份「只坏了一两个
    //    字节」的 UTF-8 字幕会被 GB18030 硬解成整篇乱码 —— 比原来的两个坏字节糟得多。
    //    候选表补上 UTF-8（替换式解码），坏字节只影响它自己那一个字。
    //  · 【乱码 2】站点上「二次编码」的文件（UTF-8 字节被当 Latin-1 读过一遍再存成
    //    UTF-8，满屏 `Ã¤Â¸Â­`）字节完全合法，任何解码器都会「成功」。新增
    //    `repairDoubleEncoding`：仅当全文无 >0xFF 码点、拉丁扩展字符 ≥3 个、且还原后
    //    可信度明显提升（≥0.6 分/字符）时才采用，正常西文不会被改坏。
    //  · 【编码】候选表补 UTF-32（BOM 判断排在 UTF-16 之前，否则每 4 字节错位成
    //    2 个字符）与 EUC-JP；打分改为**按字符数归一**（UTF-16 解出只有一半字符，
    //    负分时反而占便宜）；半角片假名开始扣分（Shift_JIS 误判的典型残留）。
    //    `.verify/run_timeline_decode_test.py` 用例由 14 增至 19，全绿。
    //  · 【UI】字幕实验室预览控制条重排：原先「播放器行 + 进度条 + 音量行 + 偏移行」
    //    是四条各自不同的深色横带，割裂且占高。现在合并成一块面板 —— 时间读数与进度条
    //    同一基线、主按钮实心白圆做唯一焦点、音量「图标静音 + 细条 + 百分比」一段、
    //    偏移档并入面板并以 1dp 细线分隔；进度与音量改用自绘 SlimSlider（3dp 轨道 +
    //    10dp 圆点，按下放大），拖动时只在松手时 seek，避免逐帧 seek 把 mpv 拖卡。
    // 320 / 1.6.70：逐行解码（真·「有的乱码」根因）+ 时间线跟随播放 + 本地库治理。
    //  · 【编码】用户报的是「**有的**字幕乱码」而不是全篇 —— 整文件统一解码时选错编码
    //    应该全篇都错，出现「一部分对一部分错」只可能是文件内部混了两种编码（拼接字幕、
    //    站点分批转码）。`decode()` 末尾新增 `repairMixedLines`：按 `\n` 切字节行与解出
    //    的文本行一一对应，逐行算平均可信度，低于 0.5 分/字符（乱码行的典型区间，正常
    //    中文行 ≥1.5）才单独重解，且要求新结果好 0.5 分/字符以上才替换。
    //    候选**故意不含日韩**：GBK 字节用 EUC-KR 解会得到大片谚文、按现有打分比正确
    //    中文更高分，放开等于给「中文变韩文」开门；日文字幕由整篇判定负责。
    //    行数对不上（老式 `\r` 换行）直接放弃修复；>8MB 不做逐行扫描。
    //  · 【时间线】跟随播放：`LabPreviewPane` 每 250ms 把位置回调出去（独立
    //    `mutableDoubleStateOf`，只让时间线重组，不带着整页列表一起重组），时间线按
    //    「文件时间 = 播放位置 - 偏移」定位当前句，加底色与左侧竖条高亮；当前句在视野
    //    外才 `animateScrollToItem`（已在视野内不动，避免每句都居中导致画面抖）。
    //    顶部给「跟随中 / 已暂停跟随」开关，用户手动翻看时点一下即可停止。
    //  · 【本地库】新增占用统计与孤儿清理：`OnlineSubtitleLibrary.usage()` /
    //    `purgeOrphans()` 处理的是**反向孤儿** —— 磁盘上有、索引里没有的字幕文件
    //    （`all()` 只清「索引有、文件没了」）。清理只认字幕扩展名，不碰其它文件；
    //    清完的空媒体目录一并收掉。
    //  · 【UI】已下载字幕按媒体分组（同一部片多条字幕不再平铺，只在多部影片时显示
    //    分组标题），标题右侧显示该片条数与合计大小；列表上方新增概况卡
    //    「N 条 · M 部影片 · 占用」，有残留时才出现「清理残留」按钮。
    //  · 【UI】网络字幕的时间线预览浮层改成**贴底抽屉**：`usePlatformDefaultWidth=false`
    //    + 底对齐 + 只圆上两角 + 顶部拖拽把手（下拖 96dp 关闭，回弹走 Animatable），
    //    打开时从底部升起；内容补 `navigationBarsPadding()` 不被手势条压住。
    // 321 / 1.6.71：多版本名补前缀 + 网络字幕抽屉与时间线同高（用户反馈两件）。
    //  · 【多版本】Emby 合并版本时会削掉多个文件共有的前缀，于是 `KAWD-522A.mp4` /
    //    `KAWD-522B.mp4` 在详情页版本下拉里只剩 `522A.` / `522B.` —— 光看这一行认不出
    //    是哪部片。新增 `completeEmbyVersionPrefix`：拿 `MediaSources[].Path` 的文件名
    //    把被削掉的那一段接回来（只在「Emby 名 = 文件名后缀片段」且那段前缀像番号时动手：
    //    不含空白 / 点、≤12 字、以 `-` / `_` 收尾），`1080P` 这类本来就清爽的名字不动。
    //    详情页下拉、媒体信息、播放页版本名、连播队列共用同一个 `embyMediaSourceLabel`，
    //    一处修好四处一致；本机自定义名仍然优先。
    //  · 【UI】网络字幕抽屉（内容 0.86 窗口高）与字幕时间线浮层（0.78，且它的 Dialog
    //    窗口先被系统栏裁掉一截）高度不一致 ⇒ 时间线一开就是「短面板压着长面板」，
    //    后面那张从顶上露出一条。现在高度共用 `ONLINE_SUBTITLE_PANEL_HEIGHT_FRACTION`，
    //    时间线再补上抽屉自带的拖拽把手（48dp）并把 Dialog 改成 edge-to-edge，
    //    两者升到同一位置、完全对齐。
    // 322 / 1.6.72：多版本名补前缀**没生效**的返工（用户：「还有这个问题依然没有修复」）。
    //  · 上一版只有一个入口：拿 `MediaSources[].Path` 的文件名去比对 Emby 名。它有两个
    //    盲区，现场正好都踩上了：
    //    ① Emby 留在版本名尾巴上的容器噪音没剥 —— `522A.(mp4)` / `522A.mp4` 这串永远
    //       不可能是 `KAWD-522A` 的子串 ⇒ `indexOf` 直接落空，返回 null 原样显示。
    //    ② `Path` 缺失（详情页那一次查询不一定带）时没有任何第二来源 ⇒ 整条链路空转，
    //       表现为「别人的片子能补、这一部怎么都不补」。
    //    修法：新增 `versionNameCore` 先把括注 / 裸扩展名 / 尾随分隔符剥干净，再按
    //    「文件名后缀片段」比对（同名多处出现时逐位置试，只在前面恰好是番号前缀时采用）；
    //    文件名这条走不通时退回**标题里的番号**（`KAWD-522` + `522A` ⇒ `KAWD-522A`），
    //    前提是版本名以番号里那段数字开头且数字是完整一段（`5220P` 不会被当成 `522`）。
    //    `titleHint` 从详情页版本下拉 / 媒体信息 / 版本名编辑框 / 连播队列逐个传下去。
    //  · 【诊断】「编辑版本名」对话框在自动补过前缀时，额外显示「服务端原名」与「文件名」，
    //    再报「没补上」时一眼能看出是数据缺 Path 还是规则没命中，不用再靠猜。
    // 323 / 1.6.73：播放器「字幕时间线」面板（新功能）。
    //  · 【入口】字幕面板里新增一行「字幕时间线」（只在存在外挂轨时出现 —— 内嵌轨没有
    //    磁盘文件可读，给了入口也只能看到「读不到」）。点开是**独立一层** sheet，
    //    不叠在字幕面板上：播放器的面板都吃满底部 90% 高度，两层叠一起必然是「矮的压着高的」。
    //  · 【数据】`TrackNode.externalFilename` → `SubtitleTimeline.parseFileDetailed`，在 IO 线程
    //    读盘解析（SRT / VTT / ASS / SSA，含编码嗅探），结果按文件名缓存在面板生命周期内，
    //    来回切主副不重解析；`content://` 轨先抄到私有缓存（保留扩展名，解析器按扩展名挑语法）。
    //  · 【联动】主字幕（`sid`）与副字幕（`secondary-sid`）同时挂着时，顶部 chip 切换「看哪条」，
    //    chip 上标「主 / 副」；正在看的不是主字幕时给「设为主字幕」（新 `setPrimarySubtitle`：
    //    先清冲突的 `secondary-sid` 再设 `sid`，顺序反了会被 mpv 拒绝）。
    //  · 【跟随】与字幕实验室同一套口径：默认跟随、只在当前句不在视野内才滚、用户手动滑动不打断；
    //    高亮只对**真正在显示**的轨道生效（看没启用的轨就只定位不高亮，否则是撒谎）；
    //    `sub-delay` 参与换算（画面时刻 → 文件时刻）。
    //  · 【搜索】按台词文本过滤（空格分词 AND，忽略大小写），命中数写进标题；搜索时自动停跟，
    //    否则一按搜索就被拽回播放位置。
    //  · 【降级】无轨道 / 全是内嵌轨 / 文件被清理 / 解析不出条目，各自给一句人话 + 「字幕列表」出口。
    //
    // ── v324：时间线改悬浮面板 + 独立按钮 + 落点改帧精确 ──
    //  · 【位置】竖屏仍是底部抽屉（竖屏画面窄，抽屉不挤占可用宽度），横屏改成**右侧半透明悬浮面板**
    //    （`DraggablePanel`，与「字幕延迟」同一个壳）：不加遮罩、不盖画面主体，看时间线时画面照常在播。
    //    同一个 composable 按 `Configuration.orientation` 换壳，header / body 共用一份，
    //    所以主副切换、搜索、跟随、时间换算不会在两种形态间走岔。
    //  · 【入口】新增独立控件按钮 `PlayerButton.SUBTITLE_TIMELINE`（编号列表图标）：
    //    原来只能从字幕面板里进，等于「挂在字幕设置下面」；现在一键直达。
    //    老用户的控件簇 CSV 已落盘，改默认值无效 ⇒ `App.seedSubtitleTimelineButton()`
    //    启动时往横屏顶栏右侧 / 竖屏底部各追加一次（置标记，永不重复播种）。
    //  · 【跳转】`seekTo(position, exact = true)`：普通 seek 是 `absolute+keyframes`，
    //    长 GOP 片源会落在目标之前最近的关键帧上（差好几秒），现场表现就是
    //    「时间线写 2:03、点下去落在 1:56」。点台词要的是那一句，不是最近的关键帧。
    //
    // ── v325：时间线两种形态都「点画面即收回」+ 横屏进出场动画 ──
    //  · 【收回】横屏面板上方铺一层全屏**透明**点击层（不压暗画面）：面板之外任意位置被点到
    //    就收起。竖屏原本就有 —— `PlayerSheet` 的全屏遮罩做的是同一件事，两种形态口径统一。
    //  · 【动画】`PlayerSheets` 是裸 `when`，状态一落 `Sheets.None` 子树立刻被摘掉 ⇒ 面板会「啪」
    //    一下消失。所以关面板改成两步：先播滑出 + 淡出（190ms，`Animatable` 驱动、位移 420dp、
    //    读在 `graphicsLayer` 里只重绘不重组），**播完**再落状态；进场同样补 240ms 滑入。
    //    关闭入口（X / 返回键 / 点画面）统一走 `closePanel`，不会有一条路径跳过动画。
    //
    // ── v326：横屏时间线跟随/高亮 + 竖屏少挡画面 + 详情页字幕卡 ──
    //  · 【横屏跟随高亮失效】根因不在 `SubtitleTimelineSheet` 的判定逻辑，而在
    //    `DraggablePanel` 的非滚动分支用了 `fillMaxHeight()`：它拿的是 Surface 的**整个**高度，
    //    于是内层 Column 从「拖拽把手 + header」之下再伸出一整屏，尾巴被 Surface 圆角裁掉。
    //    列表视口因此比肉眼可见区域高出一截，`layoutInfo.visibleItemsInfo` 把**已被裁掉**的行
    //    也算成可见 ⇒ 跟随永远晚几行才触发、高亮沉进裁切区消失（横屏「没有跟随和高亮」）。
    //    改成 `weight(1f)`（吃掉 header 剩下的高度），视口与可见区域一致。
    //    顺带把跟随判据换成 `visibleItemsInfo.lastOrNull()?.index`，并提前一行滚动（贴到底边
    //    才滚会「掉出去一下再跳回来」）。
    //  · 【竖屏少挡画面】`PlayerSheet` 新增 `scrimAlpha`（真正接到 `.background(Color.Black.copy())`
    //    的那条链上）与 `heightFraction`（竖屏高度比例，键盘弹出时自动让位、不再压住搜索框）。
    //    时间线竖屏传 `scrimAlpha = 0f`（遮罩仍在、点空白仍能关，但不画黑）+ `heightFraction = 0.66f`
    //    ⇒ 上方三分之一画面完整露出且不被压暗。
    //  · 【详情页字幕卡】空态与「本机已关联网络字幕」两处都写了「播放该媒体时自动挂载，可在字幕
    //    面板切换」⇒ 同一句话出现两次。空态收敛为只陈述服务端事实、本机那一行只报条数与来源；
    //    并在「服务端轨」与「网络字幕」之间加一条 `HorizontalDivider`（左右各内缩 2dp，不顶到卡片圆角）。
    //
    // ── v327：竖屏时间线「黑边停靠」+ 抽屉半透明 ──
    //  · 【问题】竖屏放横屏影片时画面只占屏幕中间一条（16:9 在 360×800dp 上约 202dp 高），
    //    上下各留约 299dp 黑边；抽屉按屏高比例给（0.66 ≈ 528dp）必然压到画面。
    //  · 【停靠】新增纯函数 `letterboxBars(aspect, w, h)`（口径同 `GestureHandler` 的 fit 逻辑），
    //    量出下黑边高度，面板整块停靠进去 ⇒ 画面零遮挡。黑边扣掉导航栏后不足 240dp、
    //    读不到 `video-params/aspect`、或 `video-zoom` / `video-pan-y` 非 0（画面被手动缩放过，
    //    算出的黑边是错的）、或输入法弹起 ⇒ 一律退回 0.66 抽屉，不硬停。
    //  · 【留白】`PlayerSheet` 新增 `reserveStatusBar`：停靠形态不再预留状态栏高度
    //    （整块已在屏幕下半部，再吃一个状态栏高度会白少一行）。
    //  · 【透明】抽屉表面不透明度 0.88（`surfaceColor` + `tonalElevation = 0.dp`），
    //    停靠时更接近「从黑边里长出来」，退回大抽屉时还能隐约看见画面。
    //
    // ── v328：字幕编码「预览对、播放乱码」的根因修复 + 已下载字幕文件就地修复 ──
    //  · 【根因】`sub-add` 之后是 **mpv 自己再判一次编码**，判据与时间线预览不同。
    //    同一份 Big5 繁体字幕：预览按 Big5 解对了，画面上却是 GBK 乱码。不是谁判错，
    //    是两套判定各自为政的必然结果（样本 19 条里 2 条 Big5、其余 GBK / UTF-8）。
    //  · 【归一】新增 `SubtitleEncoding`：判定只保留 `SubtitleTimeline.decodeDetailed`
    //    一处，落盘 / 挂载前统一写成 UTF-8。三处写盘（迅雷下载、Emby 字幕缓存、
    //    私有库迁移）与四处挂载（播放页、同目录自动加载、intent extras、字幕实验室）
    //    全部接上 ⇒ mpv 不再需要猜编码。
    //  · 【损坏闸门】严格 UTF-8 成功**不等于**文件是好的：上游把 GBK/Big5 按替换式解过
    //    再另存，丢掉的字节变成字面量 `U+FFFD` 永久留在文件里（真实样本里 8/19 条占
    //    12~16%）。旧版会把这些行当「解错了」换编码 ⇒ 产出与原文毫无关系的第三种乱码
    //    （windows-1252 / EUC-KR）。现在一旦越线就停在 UTF-8 直读结果上，不再换编码，
    //    并在时间线面板如实提示「文件本身已损坏，约 N% 字符不可恢复」。
    //  · 【就地修复】新增 `SubtitleFileNormalizer`：`filesDir/online_subtitles` 与
    //    `cacheDir/emby_subtitles` 里的非 UTF-8 文件在启动时一次性重写为 UTF-8
    //    （原文件留 `.bak`，版本标记 `sub_encoding_migration_v`）。外部目录的文件
    //    一律不碰，只生成带 size+mtime 键的缓存副本给 `sub-add`。
    //  · 【验证】`.verify/subtitle_encoding/` 独立编译跑 124 项断言：19 条迅雷源真实
    //    样本 + 20 份构造样本，覆盖 GBK / Big5 / Shift_JIS / EUC-JP / EUC-KR / UTF-16 /
    //    二次编码 / 混合编码 / 稀疏 CJK / 已损坏。
    //
    // ── v329：「字幕保存目录」入口补回 + 重装后从目录恢复本地字幕库 ──
    //  · 【缺口】`SubtitlesPreferences.subtitleSaveFolder`（键 `sub_save_folder`）此前
    //    **只有读、没有写**：注释与 toast 都让用户「去设置 → 字幕里选一个」，但那一页
    //    没有这个条目 ⇒ 另存与本地扫描两条链永远是空跑。
    //  · 【入口】设置 → 字幕 末尾新增「字幕保存目录」：选目录走 **自研
    //    `FolderPickerDialog`**（与照片保存目录同一套交互，落绝对路径），摘要显示
    //    「内部存储/…」短标签，右侧「恢复」与「清除」两个动作；同步挂 `settingsAnchor`
    //    并进搜索索引。旧的 SAF 树 URI 值只作兜底保留（`sub_save_folder`），新设置一律
    //    写 `sub_save_dir_path`；两者解析集中在 `SubtitleSaveStore`（绝对路径优先）。
    //  · 【一份逻辑】新增 `SaveNode` 抽象（`FileSaveNode` / `TreeSaveNode`），另存、
    //    清单、恢复、播放目录扫描四处共用它 ⇒ 不会出现「新写的绝对路径分支忘了同名覆盖」
    //    这类分叉。
    //  · 【为什么需要清单】卸载重装会清掉私有字节**和**偏好里的本地库索引
    //    （`serverKey + itemId → 文件`），而保存目录里的副本文件名不含这两个字段。
    //    只凭文件名恢复只能靠片名猜，同名不同片（重制版 / 合集 / 同系列）会挂错。
    //    ⇒ 新增 `SubtitleSaveManifest`：下载另存成功后，把「记录主键 → 子目录 + 文件名」
    //    写进保存目录根部的 `_cineisle_subtitles.tsv`（.tsv 不在字幕扩展名里，不会被
    //    播放侧当候选扫进来）。清单行陈旧无害：文件不存在时恢复流程直接跳过。
    //  · 【恢复】新增 `SubtitleSaveRestore`：`plan()` 只统计（可恢复 / 已在本地 / 文件已
    //    不存在），`restore()` 才写盘 —— 读用户目录字节 → `SubtitleEncoding.normalize`
    //    再归一一次 → 写私有媒体目录 → `upsert` 重建索引（偏移量、优先标记一并还原）。
    //  · 【触发点】选完目录立即统计一次：重装后重新选目录是恢复索引的唯一入口，把提示
    //    放在用户本来就会做的那一步，而不是藏进二级菜单。清单缺失（旧版本下载的、用户
    //    手工拷入的）不做猜测性重建 —— 那类文件仍由 `LocalSubtitleScanner` 按番号 / 标题
    //    在保存目录里匹配，不重建索引不会「完全用不了」，只是不进「已下载」列表。
    // ── v330：聚合检索（多服务器并发检索，独立页）──
    //  · 【独立新功能】不改首页全库搜索的任何状态：入口是独立路由
    //    `AggregateSearchScreen`，关键词 / 结果 / 历史都在 `AggregateSearchViewModel`
    //    自持，历史写 `serverId = -1` 的独立分区 ⇒ 与现有搜索互不干扰、各司其职。
    //    复用的只有**无状态展示组件**（`EmbySearchTopBar` / `EmbySearchTabRow` /
    //    `EmbyMediaCard`），它们本身不持有搜索状态。
    //  · 【并发】`AggregateSearchEngine.search()` 用 `channelFlow` + 每台一个
    //    `Dispatchers.IO` 协程 + `Semaphore(4)` 并发，**每台返回一次就发一次**：
    //    一台慢不拖住其余（`awaitAll` 那类写法会让 8 台里 1 台卡 6 秒变成整页等 6 秒）。
    //  · 【不切服务器】新增 `EmbyRepository.ensureLoggedInNoSwitch()`：原
    //    `ensureLoggedIn()` 成功会 `setCurrentServer()`，聚合检索时每查一台就把用户
    //    当前服务器换一次，是不可接受的副作用。单台失败只影响自己那一格。
    //  · 【去重】`AggregateSearchKey`：ProviderIds（Tmdb → Imdb → Tvdb）优先，
    //    缺失时要求「名称 + 年份」同时可用，Episode 要求剧名 + 季 + 集三者齐全，
    //    Person 一律不合并 —— 原则是宁可少合并（看到两条重复）也不错合并
    //    （点开一部片进去是另一部）。
    //  · 【可区分】单台命中的卡片不加任何标记；多台命中右上角「N 台」角标，
    //    长按展开逐台副本（画质 · 体积 · 观看进度，首行标「默认」）；
    //    另有「分组视图」按服务器分段、完全不合并，作为合并逻辑的对照基线。
    //  · 【参与范围】chip 填充 = 参与，左侧状态点 = 查询状态；点击切换参与，
    //    长按 = 只搜这一台。偏好存**包含集**（全选写空串），服务器被删后与当前列表
    //    求交自然收敛；取消参与不发请求，恢复参与只补查那一台。
    //  · 【入口】搜索页顶栏新增「聚合检索」图标（只导航，不参与该页搜索状态）；
    //    服务器管理页首行加一张入口卡（两台以上才显示）。
    //  · 【取值】`searchItems` 全链路补 `fields` 参数（默认 `CORE`，聚合检索显式带
    //    `ProviderIds`）—— 默认值保证既有调用零变化。
    // ── v331（修复轮，versionName 仍为 1.6.80）：参与范围可读性与跳动 ──
    //  · 【状态可辨】chip 的「未参与」底色由 `surfaceContainerHigh` 改为**透明**：
    //    本主题下它与 `primaryContainer` 都是浅蓝，并排时两种状态无法区分（现场反馈）。
    //    现在填充只有一种含义 = 参与；未参与是透明底 + `outline` 描边 + 常规字重。
    //  · 【位置固定】标题行右侧动作常驻，按状态在「全选 / 取消全选」之间切换文案，
    //    槽位给 `widthIn(min = 78.dp)`。此前是「全选时才不画按钮」，点掉一台后按钮
    //    突然出现，标题与 chip 条整体被顶下去。取消全选保留当前服务器一台（不允许零参与）。
    // ── v332（修复轮，versionName 仍为 1.6.80）：参与范围 chip 刷新 + 入口文案工程化 ──
    //  · 【chip 不刷新】`AggregateServerStrip` 原先传 `vm::isParticipating` 方法引用，
    //    它内部读 `StateFlow.value`（非 Compose snapshot state）；`LazyRow` 按 serverId
    //    复用 item，`ServerOutcome` 内容没变时 item 被 skip ⇒ `selected` 永不重算。
    //    现场表现：点「全选」后「已选 N/M 台」变了，chip 却只有一部分跟着变；
    //    单独点选某台也不见底色变化。⇒ 改为把 `scopeIds` 作为参数传入，并把
    //    `selected` 折进 items 的数据（Pair），让它成为 item 输入值，范围一变必然重组。
    //  · 【文案工程化】服务器管理页入口卡描述改为「并行检索 N 台服务器；重复条目
    //    归并为单条，支持参与范围控制与分组视图」，去掉「在…中」「多台都有时」口语。
    // ── v333（功能轮，versionName 涨到 1.6.81）：聚合检索收尾 + 网络字幕自动挂载 + 全局文案工程化 ──
    //  · 【401 不再串 token】`EmbyHttp.retryInterceptor` 原先无条件用全局 `currentToken()`
    //    重放 401。聚合检索并发查多台时，B 台返回的 401 会被带上 A 台凭据重放 ——
    //    现场表现是「某台老是搜不出来、换个词偶尔又好了」。现在比对请求**实际发出**的
    //    `X-Emby-Token` 与当前 token，不一致就原样返回 401，不重登。
    //  · 【跨服分页】`searchItems(startIndex)` 贯通 Api / Client / Repository；
    //    `AggregateSearchEngine` 返回 `nextStartIndex` + `exhausted`，演员只在首页取。
    //    ViewModel 维护每台游标与页数，触底补页；上限 300 → 1200，单台上限 20 页。
    //    同时把搜索字段从 `CORE` 换成 `WITH_SORT_KEYS`，年份 / 评分 / 首播日期可用于排序。
    //  · 【默认打开按进度】`ServerHit.playedRatio` 用比例（不用绝对位置，避免不同版本
    //    时长差异误判），排在类型权重之后；都为 0 时回落「当前服务器优先」。
    //  · 【网络字幕自动挂载】新增 `OnlineSubtitleAutoFetch`：Emby 自动字幕失败后兜底检索，
    //    达阈值（默认 85，与 `SubtitleMatchLevel.HIGH` 同口径）才下载、归一编码、挂载。
    //    默认关闭；**只有成功才提示**「已挂载网络字幕：{标题}（匹配度 N%）」，
    //    低于阈值静默 —— 没改变播放状态就不该在起播时打扰。
    //  · 【清单外字幕可导入】保存目录里的副本命名只有 `标题.online.ext`，不含
    //    serverKey / itemId / originId，无法反推索引，因此**不做**「无清单时自动重建」
    //    （错误归属会被写死进 tsv）。改为：`plan()` 统计未登记条数并提示，用户在字幕
    //    实验室选定影片后「从目录导入」——归属来自用户，主键准确。
    //    `originId` 用相对路径哈希，重复导入是覆盖不是新增。
    //  · 【文案工程化】按「界面文案红线」全量清理：strings 精确替换 50 条（条数校验
    //    1268 不变），Kotlin 内联文案逐条重写（演员合并、GSY 设置、设置主页、搜索索引、
    //    权限说明、字幕实验室、网络工具箱、智能合并等）。
    //    `EmptyState(message)` 改为默认空值 + 空判不渲染，删除与标题重复的副文案。
    // ── v334（功能轮，versionName 涨到 1.6.82）：应用锁新增「敲地鼠」解锁方式 ──
    //  · 【定性】技能完成型门槛，不校验凭证：无密码、无备用入口，任何持有设备者
    //    均可通过，不提供访问控制。方式行 / 确认弹窗 / 解锁页底部三处文案均写明。
    //  · 【无失败判定】无时限、漏掉不扣分、敲错不扣分、进度单调不减 ⇒ 必然可达，
    //    因此不设「跳过」后门。目标次数 3 / 5 / 8 三档，默认 5。
    //  · 【状态机】`HitMoleGameState`（纯 Kotlin，可 JVM 单测）：`nextSpawn()` 一次
    //    定下 `holdMs`（760~1140ms）与 `gapMs`（380~720ms），UI 超时判定与动画读
    //    同一字段（两边各取一次随机会出现「看着还在、点下去已算漏」）；`tap()` 只
    //    锁格不计数，`commitHit()` 在落锤到位帧 +1 且幂等；格位可复用，随机仅排除
    //    上一只所在格。
    //  · 【绘制】`MoleArt` 固定 90×100 坐标系（三帧角度按此算出，整层缩放不改算）：
    //    土丘 / 土沿 / 洞 / 三层草叶；每格草按格子下标做种子抖动，九格各异、同格
    //    稳定（现取随机数会每帧重绘都在抖）。木槌绕手腕 (75,96) 旋转，锤头 21×9.5
    //    —— 再大会压住地鼠半张脸；只有命中才出锤，miss 仅抖格子。
    //  · 【落锤】四段共 290ms：入场 90ms（8°→-6°）/ 下落 70ms（-6°→-26°）/
    //    定格 40ms / 回弹 90ms（-26°→-12°）。压扁、冲击线、震动反馈与进度 +1
    //    全部与锤头落点同帧。
    //  · 【被打反馈】`cry` 作单一时间轴：命中瞬间 0.4（眼型切 `><`，泪珠同步起），
    //    320ms 到 1，泪珠位移与透明度均由它推导，不开第二条动画；`nextSpawn()`
    //    必须归零，否则上一只的哭脸会带到新出洞的那只。
    //  · 【门禁】`AppLockPreferences.hasCredential()` 对 `HIT_MOLE` 返回 true ——
    //    该方法真实语义是「该不该锁」，漏判的现场表现是开关打开但完全不锁且无报错。
    //    旧版本读到未知值走 `else` 分支不锁，方向安全（不锁 > 锁死）。
    //  · 【关闭流程】关闭应用锁改为完成一局即关闭，不要求输入凭证。
    // ── v335（功能轮，versionName 涨到 1.6.83）：媒体库卡片「中文字幕」斜丝带角标 ──
    //  · 【判定沿用】仍只走 `ChineseSubtitleFilter`（按 Path / 每个 MediaSources[].Path
    //    上的标记判定，规则见 `ChineseSubtitleMarks`：拉丁两侧边界、多字汉字子串、
    //    单字汉字独立成段）。不新增第二套判据 —— 筛选与角标必须同一个结论。
    //  · 【数据层标注】新增 `annotateChineseSubtitles(items)`：拉页时在 Default 线程
    //    把整页扫一遍，产出 `itemId → hit` 落进 `chineseHits`。三个入口接上：
    //    普通分页（reset 整批替换 / 续页合并）、全库扫描（原先不筛时填 null）、
    //    搜索结果快照回放（原先直接清空 ⇒ 从详情页退回时角标整片消失）。
    //    `Path` / `MediaSources` 本来就在 `ITEM_FIELDS`（CORE）里 ⇒ **零额外请求**。
    //    命中表随 `EmbyLibraryCache` 一起缓存，返回列表不重算。
    //  · 【卡片】`EmbyMediaCard` 新增 `chineseSubtitle`，在左上角画 −45° 丝带：
    //    带宽固定 16dp、字号固定 10sp，只有「离角距离」随卡片短边换算
    //    （`短边 × 0.22`，夹 20–34dp）。长度按 `L ≥ 2√2 × distance` 推导，
    //    否则端头会留在封面中间。避让右上心形 / 左下角标 / 底部进度条；
    //    多选态不画（左上角归对勾）。
    //  · 【容器不打】文件夹 / 合集不出丝带：目录里中字与非中字可能混装，
    //    在目录卡上标「中文字幕」是误导，结论要等点进去那一层才成立。
    //  · 【文案】`emby_card_chinese_subtitle`：zh「中文字幕」，en `CHS`（长串会溢出带外）。
    //  · 【顺带修崩溃】`maybeAutoFetchOnlineSubtitle()` 里的兜底 Toast 原先直接在调用方
    //    线程上弹 —— 队列连播那条路径从 `Dispatchers.IO` 进来，IO 线程没有 Looper，
    //    `Toast.makeText` 抛 `NPE: Can't toast on a thread that has not called
    //    Looper.prepare()`，起播阶段就崩（1.6.82 线上栈）。改为
    //    `withContext(Dispatchers.Main.immediate)`。其余 Toast 点核对过调用线程均在主线程，
    //    不代改。
    //  · 【详情页标签】`BackdropHeader` 的圆角角标行（年份 / 时长 / 评分 / 分级）末尾补一个
    //    「中文字幕」红底胶囊。判据仍是 `ChineseSubtitleFilter.hitOf(item)`，与卡片丝带同一份
    //    结论；详情条目的 `Fields`（`ITEM_FIELDS_WITH_EXTERNAL_URLS` ⊃ CORE）本来就带
    //    `Path` / `MediaSources` ⇒ 不发额外请求。`remember(item)` 缓存，头部每帧重排不重算。
    //    不可点：它是分类标识，不是筛选项（放进「类型/标签」那组会让人误以为能跳转）。
    // ── v337（功能轮，versionName 涨到 1.6.85）：网络字幕中字版本跳过 + 副本清理去重 ──
    //  · 【中字跳过】`SubtitlesPreferences.skipOnlineFetchForChineseVersion`（默认开）：
    //    `PlayerActivity.maybeAutoFetchOnlineSubtitle()` 起播前复用 `ChineseSubtitleFilter`
    //    按当前 MediaSource 的 Path 判定中字版本，命中跳过自动下载，避免内嵌中字又外挂网络字幕；
    //    只影响自动下载，手动搜索不受限。设置 → 字幕提供开关。
    //  · 【副本清理】新增 `OnlineSubtitleCleanup` 统一删除编排：权威副本 → 用户目录副本 → 清单行，
    //    三处删除入口（面板 / 实验室 / 全局）全部收口；文件不存在视为完成、SAF 失败只记日志仍删清单、
    //    同路径被其它记录引用只删本行、全程幂等。
    //  · 【面板去重】清单升格为「副本身份证」：`SubtitleSaveManifest.onlineCopyPaths()` 返回
    //    dirName/fileName 集合，与扫描候选 relativePath 同构；面板与起播两处扫描在入列前过滤，
    //    命中副本不再询问 / 重复挂载；清单不可读退化为现状，不误伤用户自己的字幕。
    // ── v338（修复轮，versionCode +1，versionName 不变）：抽屉手势隔离 + 搜索态菜单时序 ──
    //  · 【路径导航抽屉】`NetworkBrowserScreen.PathNavigatorSheet` 与
    //    `EmbyLibraryScreen.EmbyPathNavigatorSheet` 原来用默认的
    //    `rememberModalBottomSheetState()`：内容过半屏时会多出一个 PartiallyExpanded 锚点，
    //    内层 `verticalScroll` 滚到边界后余量交给抽屉的 nestedScroll 连接 / anchoredDraggable
    //    ⇒ 滚内容把整个抽屉一起上下拉动。改为 `skipPartiallyExpanded = true`（单锚点），
    //    并在滚动容器**外层**挂 `rememberSheetContentScrollGuard()`（新增
    //    `ui/browser/components/SheetScrollGuard.kt`）：空实现 draggable 吃掉边界拖拽，
    //    onPostScroll 把余量全吞，抽屉不再跟着动。仍可拖手柄 / 点 scrim / 返回键关闭。
    //  · 【搜索态「更多」菜单】原先 `clearFocus()` 与 `showOverflowMenu = true` 同帧执行：
    //    键盘还在时 `DropdownMenuPositionProvider` 按被压矮的 `windowSize.height` 摆位，
    //    键盘收完窗口变高 → 菜单重新定位，肉眼看到「闪一下 / 跳一下」。改为先把菜单挂进
    //    `pendingOverflowMenu`，用 `snapshotFlow` 等 ime inset 归零（窗口尺寸定稿）再展开，
    //    并带 600ms 兜底；非搜索态（无键盘）仍即时打开。
    // ── v339（重构轮，versionCode +1，versionName 不变）：API 调用收口 ──
    //  · 【端点注册表】新增 `domain/emby/EmbyPaths.kt`：90 余处散在 11 个文件里的 Emby
    //    路径字面量收敛为函数/常量，`PlaybackInfo`（被手抄 5 遍）等重复端点合一。
    //  · 【前缀收口】`EmbyHttpCore.absolute/absoluteBase/requestFor/unauthRequest`：
    //    全 App 只剩一处拼 `/emby` 前缀、一处做 query 编码；登录与探活两处手拼 URL 收编。
    //  · 【第三方地址】新增 `utils/net/RemoteEndpoints.kt`：GitHub releases / 迅雷字幕 /
    //    SubtitleCat / dandanplay 的地址与路径集中；更新检查的仓库地址改由
    //    `R.string.github_repo_url` 派生（不再与字符串资源双份真相）。
    //  · 【客户端工厂】新增 `utils/net/HttpClients.kt`：8 个非 Emby 客户端的
    //    `OkHttpClient.Builder()` 全部收成一处构造，各自仍保留独立连接池；
    //    UA 统一取 `BuildConfig.VERSION_NAME`（弹幕 UA 里写死的 1.2.5 一并修掉）。
    //  · 【播放预热】`PlayerActivity.warmUpNextEpisode` 不再每次新建客户端，
    //    复用 `preloadHttpClient` —— 新建等于把预热成果丢给一个随即被丢弃的连接池。
    //  · 【文案/链接】`PermissionDeniedState` 的仓库链接改走 `R.string.github_repo_url`
    //    （原硬编码上游仓库，点进去是别人的项目）。
    // ── v340（回滚验证包，versionCode +1）：整仓按文件回退到 v338，只涨号 ──
    //  · 用途：确认「播放闪退」是否由 v339 的 API 收口引入。结论：不是 —— 回退后现象
    //    照旧（远端源 / 反代不可达时，坏地址仍被交给 mpv）。
    //  · 该版不含 v339 的收口、也不含任何修复，已被 v341 整体取代。
    // ── v341（修复轮，versionCode +1，versionName 不变）：恢复 API 收口 + 播放地址失败优雅降级 ──
    //  · 【恢复 v339】`EmbyPaths` / `RemoteEndpoints` / `HttpClients` / `EmbyHttpCore`
    //    四处收口按 v339 原样写回（逐文件取 blob，不做整体 revert）。
    //  · 【5xx 判死】`EmbyStreamApi.resolveStreamUrl` 把 5xx 从 Unknown 改为 Denied：
    //    反代 / 上游挂掉时 `/Videos/{id}/stream` 稳定回 500 / 502 / 503，原来照样交给
    //    mpv ⇒ 界面停在加载层、进程在 native 侧中止。判死后地址不进内核，播放页出错误
    //    卡片；且明确结论不再重试，请求数从 2 次降到 1 次。
    //  · 【队列分支补齐】多版本队列 / 剧集连播两条路径原先只取 `urlOrNull`，`Denied`
    //    被静默丢成空 map ⇒ 坏地址照旧进播放器。现与单片分支同口径，拦在起播之前。
    //  · 【STRM 直链预检】`probeStrmDirect` 的 5xx 一并判死（该预检本来就是既有请求，
    //    不新增请求），失效直链回退正常流地址。
    //  · 【起播看门狗】`PlayerActivity.startStartupWatchdog`：40 秒仍无 `FILE_LOADED`
    //    ⇒ 错误卡片说明「取不到视频数据」，可继续等 / 可重试；不发请求、不中断播放，
    //    `handleFileLoaded` 一到就自动清卡片。
    //  · 【end-file 分类】`handleEndFileWithError` 读 `end-file.error` 区分「连不上」
    //    与「文件损坏」，前者给服务器 / 反代排查建议。
    //  · 【JNI 兜底】`startPlayback` 用 `runCatching` 兜住 `playFile` 抛出的异常。
    //  · 约束：全程不向 CDN / 网盘增加任何主动性探活；预解析开关关闭时仍是零请求。
    // ── v342（功能轮，versionCode +1，versionName 涨到 1.6.86）：画面旋转（顺时针 90° 步进）──
    //  · 【场景】修正拍摄方向颠倒 / 侧躺的片子。以前只能靠系统方向键把屏幕转过来，
    //    对「内容本身是歪的」无能为力。
    //  · 【实现】走 vf 滤镜 `rotate=<deg>:ow=rotw(<deg>):oh=roth(<deg>)`，标签 `@mpvex_rotate`。
    //    不用 `video-rotate` 属性：它与容器自带的旋转矩阵共用一个值，硬写会覆盖掉手机竖拍
    //    片子自带的 90°，之后无法还原。ow/oh 不能省 —— 否则只做仿射变换、90° 后画面被裁一半。
    //  · 【状态】`RotationState` 四态累计（0/90/180/270），第 4 次点击回 0° 并**彻底移除滤镜**
    //    （不挂 0° 空 rotate），所以「转四次」与初始像素级一致。长按 = 立即复位。
    //  · 【入口】① 控件条按钮（`PlayerButton.VIDEO_ROTATE`，推荐路径，一次点击一步）；
    //    ② 「更多」快捷宫格保底入口（点一下转、长按复位）。两者同源同一个 ViewModel 方法。
    //  · 【与既有功能的边界】
    //    - 直出模式（`vo=mediacodec_embed`）没有滤镜链：控件条按钮**不渲染**，
    //      宫格入口保留但点击时明确提示「请切换解码器」，不做静默失败。
    //    - `EngineFeature.VIDEO_ROTATE` 独立成项，**不**并入 MIRROR_FLIP —— GSY / VLC
    //      都没有实现，合进去会让那边冒出「能点但没反应」的按钮。
    //    - `getVideoOutAspect()`：`video-params/aspect` 已含容器 rotate，这里只再叠加
    //      滤镜角度，且只用于**比例判断**，不再把容器角算第二遍。
    //    - **旋转不改变屏幕方向**：竖屏 + 横版片 + 转 90° 的正确表现是「竖条居中 + 左右黑边」。
    //      若连屏幕一起翻，用户看到的仍是铺满的正常画面，等于白转。
    //    - 换片沿用（连播同一部剧拍摄方向一致）；退出 / 换内核 / 长按才复位。
    //  · 【验证】`VideoRotateTest` 11 项（转四次回原点、ow/oh 参数、角度归一、标签不带 @、
    //    直出不可用、奇偶圈数决定宽高互换）。
    // ── v343（功能轮，versionCode +1，versionName 涨到 1.6.87）：媒体库按「文件夹最新添加」排序 ──
    //  · 【场景】媒体库「文件夹」档里，用户想知道「哪个目录刚进了新片」。Emby 的
    //    `SortBy=DateCreated` 排的是**目录自己**的入库时间（＝这个目录被扫描到的时刻，
    //    一次性写死，此后加多少片都不变），与用户的期待完全不是一回事。
    //  · 【实现】纯客户端：递归拉一遍该层媒体（服务端已按 DateCreated 降序），
    //    把每条媒体按 **Path 分段边界前缀匹配**归到这一层的直接子目录，取每个目录最新的一条。
    //    ⚠️ 不用 `contains`：`/media/A` 与 `/media/AB` 互为子串，会把两个目录的新片算串。
    //    ⚠️ 路径取最长前缀；没有 Path 的服务端退回 `ParentId`（只认直接子项，宁可少算不错算）。
    //  · 【分页与提前终止】一页 200，边扫边填；「这一层所有目录都算出时间」即停；
    //    另设 40 页上限 + 连续 2 页无贡献即停，绝不整库翻完。
    //  · 【排序】有时间的前（新→旧），空目录垫底并保持原相对顺序；「点已选中项翻方向」
    //    也认（升序 = 老→新），但**空目录恒在最后**（它不是「最早」，是「没有信息」）。
    //  · 【入口】复用媒体库既有排序面板，新增一项「文件夹最新添加」；选中它时顺带把
    //    分类切到「文件夹」（这是它唯一成立的场景），不新建页面、不改卡片布局。
    //  · 【与既有功能的边界】
    //    - 这个值**不是** Emby 的 SortBy：发给服务端前统一换成 `SortName`（`serverSortBy`），
    //      否则兼容层可能 400。其他 11 档的查询口径一字未改。
    //    - 只在「文件夹」档 + 非搜索态生效；搜索结果仍走原有客户端排序。
    //    - 重排只作用在 `displayItems`，**不碰 `items`**，且集合恒定（不增不删）——
    //      数量行、空态、滚动定位全部照旧。
    //    - 目录清单独立拉全（一页 500），**不依赖网格分页**：否则目录超过一页时
    //      只有用户滚到底才会补，顺序会跳。
    //    - 缓存按 `服务器+用户+目录` 分桶，TTL 30 分钟；下拉刷新只作废当前这一条。
    //      已知取舍：TTL 内新建的目录排到最后，刷新一次即纠正。
    //  · 【验证】`FolderLatestAddedTest` 19 项（盘符保留、`/A` 与 `/AB` 不串、深埋归因、
    //    ParentId 兜底、取最新不覆盖、空目录垫底、同时间保持原序、提前终止、升序翻转、
    //    未知条目不丢）。
    // ── v344（功能轮，versionCode +1，versionName 涨到 1.6.88）：旋转角度修复 + 网络字幕媒体库排除 ──
    //  · 【画面旋转角度修复】旧实现走 `vf add @mpvex_rotate:rotate=<deg>`，当前内核
    //    （libmpv v0.41.0）已无内置 rotate 滤镜，`vf=rotate=…` 经 lavfi 桥接给
    //    libavfilter，其角度单位是**弧度**：`rotate=90` 被当成 90 弧度 ≈ 116.7°，画面是斜的。
    //    改用 mpv 原生属性 `video-rotate`（度、叠加在容器旋转元数据之上，mpv 自带菜单同款），
    //    90° 步进精确，根除单位错配；`ow/oh`、`rotw/roth` 一并移除。
    //  · 【网络字幕媒体库排除】网络字幕自动下载新增「排除媒体库」配置，设置 → 字幕页入口。
    //    默认全库生效；被排除库中的视频起播不再向字幕源发检索请求（省流量 / 免风控）。
    //    排除项按 `serverId:userId|libraryId` 三元组绑定，跨服务器 / 跨账号不串台；
    //    只影响自动下载，手动搜索不受限；认不出库时放行，不让配置把功能弄丢。
    //  · 【验证】VideoRotateTest 11 项（含「写度数非弧度」回归）、
    //    OnlineSubtitleLibraryScopeTest 5 项（跨服 / 跨账号不串台）；整模块 debug 编译通过。
    // ── v345（修复轮，versionCode +1，versionName 仍为 1.6.88）：字幕排除设置 UI 两处打磨 ──
    //  · 【摘要文案】默认由「全部媒体库」改为「未排除任何媒体库」，避免被理解成「默认排除全部」。
    //  · 【弹窗跳动】点开「网络字幕排除媒体库」改为先加载服务器/媒体库、完成后再显示弹窗，
    //    去掉先显示 loading 小圈再换成列表的尺寸突变，弹窗不再从偏右下跳到正中。
    // ── v346（功能轮不涨名，versionCode +1，versionName 仍为 1.6.88）：排除弹窗批量操作 ──
    //  · 【全选 / 取消全选 / 反选】弹窗列表上方加一行批量按钮，按勾选=排除语义批量勾选。
    //    批量操作只动当前服务器/账号可见的库（visibleKeys），保留其它账号的排除项，不串台。
    // ── v347（功能轮，versionCode +1，versionName 涨到 1.6.89）：倍速精度与上限扩展 ──
    //  · 【单一真源】新增 `ui/player/engine/PlaybackSpeed.kt` 收口范围 0.1~6.0、精度 0.1、
    //    横滑线性映射 `fromSwipe`、量化 `quantize`、显示 `display`；所有倍速入口只认这一份口径，
    //    根除旧版「GestureHandler preset 跳档 / Slider 0.05 / Sheet 0.05 / 兜底 ×20」四套口径并存。
    //  · 【横滑】长按后横滑由 preset 索引跳档改为数值线性映射，步长恒定 0.1、上限到 6.0；
    //    震动按每 0.5x 跨档触发一次，不再每 0.1 都震。
    //  · 【UI】动态倍速浮层改数值线性刻度尺（0.1/1/2/3/4/5/6 七个刻度），当前值大号一位小数，
    //    ± 走 0.1；「更多 → 倍速」面板 Slider 0.1~6.0、snap 0.1，预设补 4.5/5.0/5.5/6.0；
    //    VLC 内核倍速同步放开到 0.1~6.0（rate 是否接受 6x 需真机确认）。
    //  · 【验证】PlaybackSpeedTest 10 项（范围/精度/线性映射/边界/显示）。
    // ── v348（修复轮，versionCode +1，versionName 仍为 1.6.89）：「文件夹最新添加」排序两处修复 ──
    //  · 【首次进入不重组】排序状态不再用 remember(cacheKey)：cacheKey 含 sortOrder/筛选/
    //    categoryInherited 等不改变排序生效条件的项，它们一变就把顺序重置成 null、effect 又不重算，
    //    导致排序静默关掉、要下拉刷新才复活。改为不带 key 的 remember，状态只由计算 effect 管。
    //  · 【刷新后不回顶】这一档顺序异步落位、晚于 load() 的回顶，被 LazyGrid 按 key 重新锚定，
    //    刷新后停在列表中间。新增独立回顶信号：最终结论落位后计数 +1，UI 收到再 scrollToTop()，
    //    与首次进入/切档那条回顶互不干扰。
    //  · 【验证】compileStandardDebugKotlin 通过（0 个 e: 行）。
    // ── v349（修复轮，versionCode +1，versionName 仍为 1.6.89）：排序显示名 + 首次进入回顶 ──
    //  · 【显示名】「文件夹最新添加」档的 UI 文案改为「内容更新时间」；内部持久化
    //    key FOLDER_LATEST_ADDED_SORT="FolderLatestAdded" 不变，老用户偏好不失效。
    //  · 【首次进入回顶】顺序异步落位后统一回顶的计数不再只在下拉刷新时触发：
    //    首次进入 / 切档时首屏按原顺序组合、LazyGrid 记下锚点 key，随后重排会按 key
    //    把锚点重新定位到新顺序里的位置 ⇒ 停在列表底部。改为每次顺序落位都计数回顶。
    // ── v350（修复轮，versionCode +1，versionName 仍为 1.6.89）：消除排序切换的跳动感 ──
    //  · 【跳动感】用户切到「内容更新时间」档仍能看到「原顺序 → 跳到底部 → 增量重组 →
    //    回顶」的中间态。重排期间盖一张静态模糊快照 + 提示，落位后淡出，隐藏中间态。
    //  · 【模糊复用】抽 ui/utils/BackdropBlur.kt（截图 → 缩小 1/12 → 两遍盒式模糊，近似
    //    高斯、不依赖 RenderEffect、全版本可用），媒体实验室小窗预览改调同一份工具。
    //  · 遮罩只在真正要走网络递归的重排时出现：延迟 140ms 未落位才显示，缓存命中 /
    //    空目录这类快路径不闪；落位后最短展示 280ms 再淡出，避免一闪而过。
    // ── v351（修复轮，versionCode +1，versionName 仍为 1.6.89）：模糊快照不再定格动画中间帧 ──
    //  · 【截帧时机】v350 的遮罩是在 reorderRunning=true 之后延迟 140ms 才实时截图，
    //    此时 sortBy 已变、网格已开始重组/滚动 ⇒ 截到的是动画中间帧并定格在遮罩上。
    //    改为在**用户点排序项那一刻**（改 sortBy 之前）同步抓一张切换前的稳定画面，
    //    遮罩优先消费它；首次进入 / 记忆恢复等无点击场景才回退到实时截图。
    //  · 【工具拆分】BackdropBlur 拆出 captureWindowBitmap（主线程抓图）与
    //    blurCapturedBitmap（后台模糊），原 captureBlurredBackdrop 保持兼容。
    //  · 【资源回收】快路径（140ms 内落位）没用上的预截图在结束时回收，避免泄漏。
    // ── v352（功能轮，versionCode +1，versionName 仍为 1.6.89）：排序结果预解析 ──
    //  · 【持久化】FolderLatestCache 原先只在内存里，App 被杀后重进仍要重算。
    //    新增 attachDir()：结论（orderedIds + newestByFolderId）以临时文件 + rename
    //    原子写入 cacheDir/folder_latest，冷启动读回，TTL / LRU 淘汰口径不变。
    //  · 【后台预热】FolderLatestPrewarm：进库即先看缓存，未命中就在后台算好存起来
    //    （单路串行、失败静默、同 key 不重复发），用户切到这一档时顺序已是现成的。
    //  · 【降级】缓存未命中且预热没跑完时仍走 v351 的遮罩方案（下拉刷新同理），
    //    遮罩由「主要手段」降为兜底手段。
    // ── v353（修复轮，versionCode +1，versionName 仍为 1.6.89）：磨砂底图不再截图 + 启动即预热 ──
    //  · 【不再截图】排序遮罩的底图改为程序化生成的磨砂材质（主题色层叠柔光 + 模糊），
    //    与列表内容/滚动位置/动画进度完全无关。任何截图方案都无法保证画面稳定，
    //    因为截图时刻列表可能正在重组或惯性滑动。媒体实验室小窗预览仍用截图（页面静止）。
    //  · 【启动即预热】FolderLatestStartupPrewarm：服务器就绪后即按偏好里记住的分类型
    //    预热「文件夹」档的库（最多 3 个、串行、失败静默），不等用户进库。
    // ── v354（修复轮，versionCode +1，versionName 仍为 1.6.89）：返回上层不再重组 ──
    //  · 【根因】navigateToLibraryLevel 会截断导航栈 ⇒ 返回时上层 Composable 被销毁重建，
    //    remember 状态（folderLatestOrder）全部丢失，于是先按原顺序画一帧再换成排好的顺序。
    //  · 【修法】FolderLatestCache.peek 提供同步只读取结论，页面首次组合时直接作为
    //    folderLatestOrder 的初始值 ⇒ 重建那一帧就是最终顺序；且顺序未变时不发回顶信号。
    // ── v355（修复轮，versionCode +1，versionName 仍为 1.6.89）：网络字幕排除媒体库首轮尝试 ──
    //  · 仅在祖先链里优先匹配排除过的库 Id；UserView / 普通 Folder 的层级并不稳定，
    //    真机仍可能认错库，未作为最终方案。
    // ── v356（修复轮，versionCode +1，versionName 仍为 1.6.89）：字幕删除与媒体库排除收口 ──
    //  · 【本地字幕】卸载前持久记录屏蔽键，覆盖外挂文件、在线下载与 Emby 服务端字幕，
    //    重进播放器及自动恢复路径均过滤已删除项；不物理删除用户媒体目录里的文件。
    //  · 【媒体库归属】媒体库页起播时显式传递库 Id，单条 / 连播 / 多版本 / 随机播放
    //    均携带；队列拖动、删除和 mpv / GSY 切换保持同序同步。
    //  · 【排除判据】播放器优先采用显式库 Id；历史、搜索等未知入口才用祖先链、
    //    ParentId 上溯与 /Views 根路径兜底，按服务器 + 账号 + 库隔离。
    // ── v357（修复 + 体验轮，versionCode +1，versionName 仍为 1.6.89）：外部 STRM 与剧集入口 ──
    //  · 【外部 STRM】外部播放器改用 PlaybackInfo 中的真实远端地址，并携带服务端
    //    声明的请求头；普通媒体仍走原 Emby 静态流地址，不改变既有行为。
    //  · 【剧集入口】Classic / 聚合库 / Cine 点剧名直达剧集详情，季选择与分集卡集中在
    //    详情页；默认定位上次观看季，点卡片直接播放，长按集号进入单集详情。
    //  · 【单集详情】移除演员筛选分集区，同季数量包含当前集；演员作品推荐保持独立。
    //  · 【字幕仲裁】本地 / 网络 / Emby / Intent / 绑定 / 存档等字幕入口统一裁决，
    //    以播放会话隔离迟到的异步结果，避免删除项复活或换片后串轨。
    // ── v358（修复轮，versionCode +1，versionName 仍为 1.6.89）：剧集详情选集失效 ──
    //  · 【接口兼容】全剧分集不再发送 Limit=0；接口为空或返回不完整时，按通用分页
    //    查询剧集与各季，剧集查询失败也会继续逐季兜底。
    //  · 【状态可见】详情页展示分集加载 / 空状态并支持重试；开始播放与选集共用加载链路。
    // ── v359（修复轮，versionCode +1，versionName 仍为 1.6.89）：多季入口与演职员对齐 ──
    //  · 【多季选集】标题栏常驻「第 N 季」下拉，选择状态按剧集隔离；全剧分集校验
    //    服务端季覆盖，缺季逐季补齐，并用 SeasonId 回填缺失的 ParentIndexNumber。
    //  · 【默认季】Classic / Cine 统一优先定位最近播放集，无记录时按季号、集号找
    //    首个未看；不再沿用上一部剧的手动季选择。
    //  · 【演职员】Classic / Cine 的姓名与角色在固定宽度头像栏中显式居中。
    // ── v360（修复轮，versionCode +1，versionName 仍为 1.6.89）：网络字幕自动挂载 ──
    //  · 【选择权】存档明确关闭字幕时只清 sid 与选择 owner，不再以 SAVED 占位，
    //    避免随后满足阈值的网络自动字幕只能进轨道列表、不能自动选中。
    //  · 【选中校验】网络字幕等待 sub-add 轨道真实出现，并回读确认 sid 后才提示成功；
    //    下载期间用户手动操作或换片时，不执行迟到选中，也不误报「已挂载」。
    // ── v361（修复轮，versionCode +1，versionName 仍为 1.6.89）：网络字幕兜底优先级 ──
    //  · 【优先级回归】ONLINE_AUTO_FETCH 从 30 提升到 65：普通自动来源可能先占选择权
    //    但轨道最终未选中，网络兜底此前因此只能挂入列表；现在可顶掉这些未落地占用，
    //    仍不能越过存档、手动绑定、Intent 与用户本次的手动选择。
    //  · 【在线字幕库】只有轨道入列但 sid 未确认成功时，不再误报已就绪并阻断后续兜底；
    //    清理失败选择，让 Emby / 网络自动字幕继续接管。
    // ── v362（修复轮，versionCode +1，versionName 仍为 1.6.89）：网络字幕挂载提示 ──
    //  · 【本次下载】提示恢复按「轨道真实进入 track-list」判断，不再被 sid 仲裁失败吞掉；
    //    用户手动压制或换片时仍不提示，旧字幕库恢复与手动选择不重复弹窗。
    // ── v363（功能轮，versionCode +1，versionName 涨到 1.6.90）：网络文件夹长按视界流 ──
    //  · 【入口】网络目录浏览页的文件夹长按菜单新增「视界流播放」，与顶栏 ⋮ 菜单的
    //    同名项共用抽片 / 起播链路、数量口径与穿透开关；起点改为被长按的那一层目录。
    //  · 【范围】只在文件夹上出现，文件长按菜单保持原样；不必先进入目录再开播。
    // ── v364（修复轮，versionCode +1，versionName 仍为 1.6.90）：长按穿透口径 ──
    //  · 长按入口的穿透与否严格跟随顶栏 ⋮ 菜单的「穿透子文件夹」开关：开了递归
    //    子目录、关了只抽被长按这一层；长按只决定「从哪个文件夹起播」。
    // ── v365（功能轮，versionCode +1，versionName 涨到 1.6.91）：长按上传到此目录 ──
    //  · 【入口】网络目录浏览页的文件夹长按菜单（可写协议）新增「上传文件到此目录」，
    //    与顶栏 ⋮ 菜单的「上传到远程」共用 NetworkUploadSheet，落点换成被长按的目录。
    //  · 【隔离】落点只在本次面板生命周期内有效，关面板即清；顶栏入口仍落当前目录。
    // ── v366（修复轮，versionCode +1，versionName 仍为 1.6.91）：切集「播两秒跳回第一帧」──
    //  · 【根因】不是缓存也不是 seek，而是**视频链重建**：起播之后才写 hwdec / vo / vf
    //    或切 Window 色彩模式，mpv 会 reinit 视频链、从上一条关键帧重新解码。新一集播到
    //    两秒时那条关键帧就是第 0 帧，看上去就是「跳回开头重播」。
    //  · 【修法】① 上一集 DV P5 压的 hwdec 覆盖改到 loadfile **之前**撤掉（此时无画面，
    //    重建代价为零）；② 色彩模式只在首帧（playback-restart）之后判定与切换，file-loaded
    //    那次不再动 Window；③ 确实躲不掉的运行期重建（直出回退、卡死恢复、自动裁切）
    //    统一在重建后把位置还回去，并用 PlayerSeekTracker 记账，避免污染进度上报。
    //  · 【顺带】切集前取消在途 seek（上一集的节流/合并 seek 会落到新一集头上）；
    //    落盘缓存清理从 file-loaded 移到 loadfile 之前（原来会把 mpv 正在写的缓存删掉）；
    //    播放进度保存时快照 mediaIdentifier（原来上一集的进度可能写进下一集的记录）。
    // ── v367（修复轮，versionCode +1，versionName 仍为 1.6.91）：文件夹里「全部」+ 换排序后空白 ──
    //  · 【现象】进媒体库 → 点进一个文件夹 → 分类切「全部」→ 再换排序（如升降序），列表变空。
    //  · 【根因】文件夹下钻后的「全部」是**穿透模式**（递归摊平整个子树 + 剔掉所有容器）。
    //    这个查询在两种情况下会一条可显示的内容都不剩：
    //    ① 服务端对 `Recursive + ParentId + ExcludeItemTypes`（尤其换了 SortBy/SortOrder
    //       之后是另一个查询计划）直接回空页；
    //    ② 回来了但**全是目录**（兼容层不认 Recursive，只给这一层子目录），而穿透模式
    //       会把容器整体剔掉 ⇒ 屏幕上一条不剩。
    //  · 【修法】穿透落空（空页 / 全是目录）就自动退回「这一层装什么铺什么」：
    //    子目录卡片重新出现，想看的片子照样点得进去；口径变化进 cacheKey（fd=），
    //    退回后按非递归重拉一次。每页只退一次，用户再点一次「全部」会重新试穿透。
    //  · 【顺带】空态判据从 `items` 改成 `displayItems`（真正要铺的那批）——
    //    以前「服务端给了、全被本地过滤掉」会画出一个没有任何提示的空白页；
    //    另外错误提示为空串时回落到「加载失败」，不再出现一张没字的错误卡。
    // ── v368（修复轮，versionCode +1，versionName 仍为 1.6.91）：同一问题的第二轮 ──
    //  · 【反馈】v367 没修好：本来「全部」里有数据，升降序切一下就变空，切回原排序也不恢复。
    //  · 【v367 错在哪】把「穿透落空」当成查询口径问题，永久降级成非递归（fd= 进 cacheKey）。
    //    于是降级本身成了新的坑：一旦落空就再也回不到穿透态，用户怎么切排序都停在
    //    那个已经空掉的口径上；而且它压根没解决「一次空页把有内容的列表覆盖掉」这件事。
    //  · 【真根因】排序方向变化 ⇒ cacheKey 变化 ⇒ 新桶 initialItems 为空 ⇒ 整批重拉。
    //    这次重拉只要服务端回了空页（或只回了会被本地剔掉的容器），`items = page.items`
    //    就把眼前这份有内容的列表**整批换成空**，并且把「空」写进缓存 —— 于是切回
    //    原来的排序也还是空。数据的「有没有」被一次重排的成败绑死了。
    //  · 【修法】三条，各自独立生效：
    //    ① 同口径（只差排序）整批重拉回空时，用上一份非空快照按新方向本地重排顶上，
    //       并让游标对齐这份数据（不再反复重拉空页）；口径变了才允许空。
    //    ② 空页不写缓存：避免「抽风一次 = 这个排序组合永久为空」。
    //    ③ 穿透模式不再无脑剔容器：整页全是容器说明服务端没展开子树，那就把目录卡片
    //       显示出来（点得进去），而不是剔成空白。v367 的永久降级整段撤掉。
    // ── v369（修复轮，versionCode +1，versionName 仍为 1.6.91）：真正修在请求参数上 ──
    //  · 【反馈】v368 还是一样。两条新线索把问题钉死了：
    //    ① 切排序仍显示「这一层没有可播放的内容」；
    //    ② 左上角「1863 项」，实际只显示几十个。
    //  · 【从这两条反推】1863 是服务端算的 TotalRecordCount，几十个是本地过滤后剩下的。
    //    两个数字差这么远，只可能是**服务端把容器也计进了总数、也塞进了每一页**
    //    （PAGE_SIZE=100，剔完剩几十个，比例刚好），而某一页恰好全是容器时就被整页剔空。
    //  · 【为什么服务端会这样】穿透模式（文件夹 + 全部）走的是 contentAsIs 档，而这一档
    //    把 MediaTypes 与 IsFolder 都传成了 null（原意：要保留文件夹卡片）。剧集库里
    //    `mediaTypesFor` 还会把 tvshows 判成 null（「顶层是 Series」，那是为**库根**写的）。
    //    三个 null 叠加 ⇒ 这个请求等于在说「什么都行」⇒ Series / Season / 子目录 /
    //    Episode 全被算进 1863。之前一直靠 ExcludeItemTypes 兜，而兼容层经常整个忽略它。
    //  · 【v368 为什么没生效】`pageHasPlayable` 只给 contentAsIs 那一刀让了路，
    //    前面 `effectiveExclude` 那条按类型名的排除仍在剔容器 —— 整页全容器时照样剔空。
    //  · 【修法】请求层（根本）：
    //    · 穿透模式 `MediaTypes = Video,Photo`、`IsFolder = false`：只跟服务端要内容。
    //      总数、分页、排序三件事从这里开始才是自洽的。
    //    本地层（兜底）：`releaseContainers` = 穿透 + 整页全容器 ⇒ 三处剔容器的刀一起收手，
    //      把目录卡片显示出来，绝不给一张空白。
    // ── v370（功能，versionCode +1，versionName 仍为 1.6.91）：标题栏「跳转到」入口全档位放开 ──
    //  · 【现象】媒体库顶栏标题旁的下拉箭头（点开是「跳转到」层级抽屉）只在「文件夹」
    //    分类和文件夹下钻页出现，切到「全部 / 收藏 / 合集 / 继续播放」就没有了。
    //  · 【根因】入口判据复用了搜索框旁「仅本目录」开关的口径（`canScopeSearch`），
    //    而那个开关只在真有「本目录」的档位成立 —— 两件事刚好被写成了同一个条件。
    //  · 【修法】`pathNavEnabled` 与 `canScopeSearch` 解耦，只排除没有目录语义的两种页面：
    //    演员列表、某演员的作品子页。抽屉内容（祖先链）本来就与分类无关。
    // ── v371（修复轮，versionCode +1，versionName 仍为 1.6.91）：某个库下钻后导航里库名不见了 ──
    //  · 【现象】进 A 库 → 进它下面的文件夹 → 标题旁的下拉导航里，「A 库」这一层不见了
    //    （只剩「首页 / 子目录」）；同一个 B 库无论下钻多少级都正常，进法完全一样。
    //  · 【根因】`/Items/{Id}/Ancestors` 返回的层数不固定：有的库带回「顶层视图 + 库根」，
    //    有的库少一层、链直接从库根开始。抽屉把第 0 行**无条件**当成「首页」画，
    //    `resolveLibraryRowNames` 也从下标 1 开始找库根 —— 于是「库根就在第 0 行」的库，
    //    库名被「首页」三个字盖掉。两个库进法相同、表现不同，差别只在这。
    //  · 【修法】① `resolveLibraryRowNames` 第 0 行也参与判定（只用服务端凭据，顶层视图
    //    四条都命不中，不会被误改名）；② 抽屉里「认得出是库」的行显示库名并按目录跳，
    //    不再无条件显示首页；③ 第 0 行被库根占用时，单独补一行「首页」保住回首页的出口；
    //    ④ 服务端连库根都没给的库，用继承下来的库根 Id + 库名补一行虚拟库根。
    // ── v372（修复轮，versionCode +1，versionName 仍为 1.6.91）：导航里两行同名库根 ──
    //  · 【现象】v371 之后另一个库出现两行一模一样的层级：一行副标题「媒体库」、
    //    一行「文件夹」，点进去是同一个地方；且只在「媒体库 → 进子文件夹 → 用导航跳回库根」
    //    之后出现，深层文件夹看不到。
    //  · 【根因】v371 的补位行是凭空造的，判定又只看「链里有没有库根 Id」。可这个库的
    //    库名和它索引的磁盘目录名是同一个名字（只差空格），祖先链把两者都带回来了：
    //    库容器（CollectionFolder → 媒体库）+ 那层磁盘目录（Folder → 文件夹）。
    //    库里本来就有库根那一行，补位被跳过，但这两行本身就已经同名了；
    //    跳回库根那页时「当前位置」又跟它们重名，于是抽屉里同时出现 2~3 个库名。
    //  · 【修法】把补位判定从 composable 挪进纯函数 `buildPathLevels`（可单测），
    //    并加四条闸门：① 剔掉祖先链里的「自己」；② 库容器与同名目录只留库容器；
    //    ③ 本页即库根时不再补、并把链里同名的库根行一并剔掉（「当前位置」已有库名）；
    //    ④ 链里已有库容器 / 补位处两侧已有库名时不补。名字比对忽略大小写与空格分隔符
    //    （`Movies_HD` 与 `Movies HD` 视为同一个名字）。
    // ── v374（修复轮，versionCode +1，versionName 仍为 1.6.91）：抽屉里「库名」只能出现一行 ──
    //  · 【现象】v373 把「链尾是库容器」当成本页是库根，结果**正常文件夹页的库名行也被删了**
    //    （生产环境 6 个库都只剩「首页 / 当前位置」）；同时用户仍看到「当前位置」与
    //    「上一级 媒体库」重名。
    //  · 【实证】拿真实服务器（9 个库 / 67 页 / 最深 3 层）跑了一遍祖先链：Emby 的链至少三种形态 ——
    //    `[Media Folders, 库容器]`、`[root]`（库容器不出现）、深目录把库容器排在中间；
    //    而且库容器会把物理根目录那一层折叠掉。**没有一种 Id 判据能表达「用户眼里的同一层」**。
    //  · 【修法】判定全部改成按**名字**，并且只针对库名：
    //    ① 剔掉祖先链里的「自己」；② 顶着库名却不是库容器的目录让位（库名只留一行）；
    //    ③ 本页标题就是库名时连库容器那行也不画（库名交给「当前位置」）；
    //    ④ 链里已有库容器 / 本页就是库容器 / 补进去会重名 ⇒ 不补。
    //    ⚠️ 不做全局同名去重：两个真实层级恰好同名（`视频 / 视频`）必须都留着，
    //    删一行用户就跳不过去了。
    //  · 验证：`buildPathLevels` 抽成纯函数 + 单测 11 例；另有脚本按同一份逻辑对着
    //    真实服务器 67 个页面逐页核对，全部「库名恰好一行、无重名」。
    // ── v375（功能轮，versionCode +1，versionName 仍为 1.6.91）：详情页剧照 + 底部导航可配置 ──
    //  · 【一】详情页「画面 / 剧照」区（Classic 与 Cine 两套同时加）：
    //    落位在推荐之后 / 媒体信息之前 —— 先看「这部片长什么样」，再看编码参数。
    //    一行 16:9 横滑缩略图 + 右下角序号，点击进全屏查看器（黑底、左右翻页）。
    //    数据只来自条目自带的 `BackdropImageTags`：**新增 `imageUrl(index)` 走带序号的
    //    `/Images/Backdrop/{i}` 端点**（原来的无序号端点永远只返回第一张，循环调也没用）。
    //    ⚠️ 带序号时不传 tag：tag 是该序号那张图自己的指纹，传错会 404。
    //    条目没有背景图时整块不渲染（不画空盒子）；不拿父级封面冒充本片截图。
    //  · 【二】底部导航可配置：
    //    ① 设置 → 外观 → 界面 里新增「导航栏页签」五项开关 + 「默认页签」单选。
    //    ② 存储 `nav_tabs_visible_v1`（Set<String>，存 Tab 名）+ `nav_default_tab_v1`（枚举 name），
    //       两个 key 分开 —— 合成一个字段会让「关掉默认页签」顺手改掉用户的默认页选择。
    //    ③ 回退口径统一在 `resolveNavTabConfig`：不可见项按枚举序过滤 → 空集兜底「只留首页」
    //       → 默认页不可见时回落到可见列表首个。
    //    ④ 只剩 1 个页签时导航栏整条收起（点了也不换页），底部留空同步归零；
    //       Dock 在 2 项时收成自适应宽度，不再横贯整屏。
    //    ⑤ 运行中改设置即刻生效；隐藏当前停留的页签时平滑挪到默认页。
    //       页签的滚动位置仍按**稳定标识**（tab ordinal）保存，切显隐不会重置。
    //  · 边界：`ClassicTab` 与 `CineTab` 都与偏好层 `NavTab` 按 name 对应，
    //    任一侧多出枚举项时用 `firstOrNull` 丢弃而不是崩溃。
    // ── v376（修复轮，versionCode +1，versionName 仍为 1.6.91）：剧照查看器 + 缺失中文 ──
    //  · 【现象】① 详情页剧照标题显示英文 "Shots"；② 点单张剧照全屏后，竖屏下画面被
    //    横向放大到几乎铺满竖屏（16:9 的图被撑成竖长条），比例明显不对；③ 无法缩放、无法保存。
    //  · 【根因】① 整份 `values/strings.xml` 是英文、中文在 `values-zh-rCN`，
    //    v375 新增的 4 个 key 只加了英文侧 ⇒ 中文环境下回落到英文。
    //    ② 查看器画布用了 `aspectRatio(16f/9f)`：竖屏时这一页只有屏幕高度的一小截，
    //    `ContentScale.Fit` 在窄画布里会把整幅图放大到画布宽度，观感就是「横图变竖图」。
    //  · 【修法】① 补齐 4 条中文：剧照 / 底部导航页签 / 页签说明 / 默认页签
    //    （另全量比对了 1294 条英文与中文，确认只剩这 4 条缺失）。
    //    ② 画布改按**屏幕形态**给宽高比：竖屏 9:16、横屏 16:9，图片在内层 `Fit` ——
    //    竖屏得到「宽占满 + 上下黑边」的完整画面，横屏自然铺满。
    //    ③ 新增双指缩放 1x~6x（位移随缩放收敛，1x 锁定）、长按保存原图到相册
    //    （复用 `PhotoStorage`，与照片浏览器同一目录与设置）、点黑边关闭、右上角保存按钮。
    //    ④ 序号改为跟随实际翻页；翻页时缩放置 1x。
    // ── v377（功能轮，versionCode +1，versionName 仍为 1.6.91）：分区标题左侧主题色竖条 ──
    //  · 【需求】首页的「媒体库 / 继续观看 / 最新加入」等分区标题，左侧加一条主题色竖线起装饰作用。
    //  · 【做法】竖条做在标题组件内部（Cine 的 `CineSectionHeader`、Classic 的 `SectionHeader`），
    //    而不是各调用点自己拼 —— 首页、详情页、搜索页、收藏页几十处标题一次到位、不会漏。
    //  · 形状：宽 3dp、高 15dp、圆角胶囊，颜色取当前主题的主色（Cine 取 `colors.sectionAction`，
    //    即跟海报主色派生的强调色；Classic 取 `MaterialTheme.colorScheme.primary`）。
    //    与标题文字之间留 8dp。
    //  · 只影响「有标题的那一行」的左侧排布：标题过长仍然省略，右侧动作（全部 / 换一批）不受影响。
    // ── v378（修复轮，versionCode +1，versionName 仍为 1.6.91）：刮削抽屉加载动画太小 + 标题框取番号 ──
    //  · 【现象一】「外观 → 加载动画」选恐龙后，Emby 媒体库 → 长按 → 刮削元数据 / 编辑图片，
    //    抽屉里搜索中的恐龙只有指甲盖大（约 21dp 宽），跟旁边 44dp 高的输入框完全不搭。
    //  · 【根因一】`AppLoadingIndicator` 默认基准 40dp，而这套 Lottie 的**图形只占画布五六成**：
    //    恐龙画布 300×300，实测图形包围盒只有 160×232 ⇒ 40dp 画布下恐龙实际 21×31dp。
    //    「统一过尺寸」那轮统一的是**画布**，没考虑各动画的内容留白不一样。
    //    这几个抽屉（刮削 / 编辑图片 / 选图）此前都是裸调 `AppLoadingIndicator()`，没给尺寸。
    //  · 【修法一】抽屉里属于「独立一块的加载态」（不是行内微指示器），基准统一给 64dp
    //    （仍乘用户的缩放系数），恐龙实际约 34×49dp，与输入框同一视觉量级。
    //    顺带把「发现页 / 不喜欢管理页」两处同类裸调也补上 64dp。
    //  · 【现象二】手动刮削时标题框预填整条片名（`KAWD-522 新人NO.1STYLE …`），
    //    而 Emby 元数据源按标题模糊匹配，整串日文丢过去几乎匹配不到 ——
    //    用户的实际做法是自己删到只剩番号再搜，否则搜不出结果。
    //  · 【根因二】抽屉只是把 `item.Name` 原样塞进输入框、原样发给服务端，没做任何截取。
    //  · 【修法二】**复用** `ui/player/subtitle/smart/` 那套现成的番号提取（`TitleFacts.of`），
    //    新增 `domain/emby/EmbyTitleCode` 只做接线：置信度 ≥0.8 才认、多解不猜、结果取
    //    `Identifier.raw` 原样大写（不能按三段硬拼，`259LUXU` / `FC2-PPV` / 日期型都会拼错），
    //    `_` 先折成 `-` 再喂给提取器。预填截一次、点搜索**再截一次**
    //    （输入框可自由编辑，不能假设内容干净）；认不出番号时退回原名，行为与之前一致。
    //    Classic（`EmbyMediaActionDialog`）与 Cine（`CineMetadataDialogs`）两套同步。
    //  · 验证：`EmbyTitleCodeTest` 19 例；另有 Python 脚本复刻提取器八条规则逐条核对期望值。
    // ── v379（修复轮，versionCode +1，versionName 升到 1.6.92）：加载动画统一白色 + 剧照全屏铺满 + 复用照片浏览器 ──
    //  · 【现象一】同一次启动里，播放器画面上的加载层是**白色恐龙**，
    //    列表页 / 详情页 / 各种刮削抽屉里的却是**绿色恐龙**，用户直接指出「其他地方都是白的」。
    //  · 【根因一】`AppLoadingIndicator` 的 `tint` 参数是**三态**：
    //    `tint != null` 用 `Offscreen + SrcAtop` 把颜色涂在动画的不透明像素上（白）；
    //    `tint == null` 走「Lottie 原色」分支，而 yamby 那批动画（恐龙 `yamby_custom_loading4.json`）
    //    的填充色**本身写着绿色** `[0.58, 0.84, 0.58]`。此前只有播放器那三处传了白色，
    //    其余十九处都没传 ⇒ 同一个组件在不同页面显示成两种颜色。
    //  · 【修法一】口径统一为「加载态一律白色」，把 `src/main` 下**全部**调用点补齐
    //    `tint = Color.White`（共 19 处，逐文件核对过尺寸参数没被顺手改掉）。
    //    原色分支保留但不再有日常调用者；`AppLoadingIndicator` 的 KDoc 写明这条约定。
    //  · 【护栏】新增 `AppLoadingIndicatorTintTest`：扫描 `src/main` 下所有调用点，
    //    少传 `tint` 直接测试失败 —— 这是结构性约定，编译期不管、真机上也只在那一个页面可见，
    //    靠人工 review 兜不住。只有**显式**写 `tint = null` 才放行。
    //  · 【现象二】剧照全屏后，上下各留一条不是黑的窄边，压在状态栏 / 导航条位置，很脏。
    //  · 【根因二】查看器原先是 `Dialog` —— 它自带独立 Window 且 `decorFitsSystemWindows` 恒为 true，
    //    内容区被系统栏裁掉，外面那圈是**宿主 Activity 露出的一截**，画什么都不上去。
    //    （`usePlatformDefaultWidth = false` 只解决宽度，不解决系统栏。）
    //  · 【修法二】去 Dialog，改为 `MainActivity` 最外层的全屏叠加层：
    //    内容层（详情页）通过 `LocalShotViewer` 只「交状态」，渲染挂在 `Navigator` 之外、
    //    与主界面同在一个 Window，配合已有的 `enableEdgeToEdge` 天然铺到屏幕物理边缘。
    //    进入时用 `WindowCompat.getInsetsController` 把系统栏图标临时切成浅色（纯黑底上深色不可读），
    //    **退出按进图前的值还原**（不能写死，否则浅色主题下退出后白字白底）。
    //  · 【现象三 / 需求】全屏看剧照时不能换张，只能关掉重开。
    //  · 【修法三】不另写一套 —— 全屏剧照与「照片浏览器」对用户是同一件事，
    //    直接复用 `SharedPhotoViewer`（Emby 照片 / 网络位置两个入口共用的外壳）。
    //    于是左下「上一张 / 下一张」、底部胶片条（小图预览，跟随 `photoFilmstrip` 设置）、
    //    底部信息栏、下拉关闭、双指缩放、返回键先退沉浸**全部白拿到**，
    //    原先自研的 `LazyRow + ZoomableShot + 手搓序号` 一并删除。
    //    单页渲染复用 `EmbyPhotoPageImage`（含 zoomable / HEIC→JPEG 兜底 / 加载状态回填）。
    //  · 【取舍】剧照侧保留三处差异，都是参数不是分支：不播幻灯片、保存放顶栏「更多」菜单
    //    （并保留长按直接保存）、不提供旋转。胶片条格子故意用 `EmbyImage` 而非
    //    `EmbyPhotoThumbnail` —— 后者失败时会画重试钮，44dp 格子会被它盖满、吃掉点击。
    // ── v380（修复轮，versionCode +1，versionName 仍为 1.6.92）：剧照查看器返回穿透 ──
    //  · 【现象】详情页点开剧照全屏后，系统手势/返回键不是关掉查看器，
    //    而是连媒体详情页一起出栈，直接回到媒体库（甚至更上层）。
    //  · 【根因】共享照片外壳只在沉浸态注册了返回回调，普通查看态没有任何处理器 ⇒
    //    事件落到 `NavDisplay.onBack`（backStack.removeLastOrNull()）。剧照查看器挂在
    //    MainActivity 最外层、不在导航栈里 ⇒ 被弹掉的是它下面的详情页。
    //  · 【修法】`SharedPhotoViewer` 始终注册一个 BackHandler：沉浸态先退沉浸，
    //    普通态调用 `onBack()`（调用方自己的关闭逻辑）。剧照侧只关覆盖层、留在详情页；
    //    照片浏览器两个入口的 onBack 本就是 backStack.removeLastOrNull()，动作与原来一致。
    //  · 【边界】查看器关闭后该回调随之注销，普通页面返回与其它图片入口不受影响。
    // ── v381（修复轮，versionCode +1，versionName 仍为 1.6.92）：刮削结果自动回读 ──
    //  · 刮削 / 识别提交后服务端是异步写库，原来只靠一次即时重拉，卡片往往还是旧数据。
    //  · 提交成功后延迟回读单条条目，拿到新数据就地替换卡片与缓存；失败 / 超时保持原状。
    //  · 代际闸门：同条目重复提交只认最后一版；整页重载（含下拉刷新）作废在途回读。
    // ── v382（修复轮，versionCode +1，versionName 仍为 1.6.92）：刮削回读判定返工 ──
    //  · v381 只要读到非空条目就当成功，但服务端异步写库时首次 GET 拿到的还是旧条目，
    //    写回卡片后看不出变化 —— 表现为"干等着不变，手动下拉才更新"。
    //  · 改为以提交前的卡片为基线做指纹比对，字段真的变了才提前收口；未变则继续轮询，
    //    窗口末端用最后读到的服务端数据兜底刷新；仍读不到才保持原卡片。
    //  · 指纹只取列表与详情两端都回传的可见字段，排除 UserData / 详情专属字段，避免误判。
    // ── v383（功能轮，versionCode +1，versionName 涨到 1.6.93）：未刮削媒体扫描 ──
    //  · 设置页新增「未刮削媒体扫描」工具页：按媒体库找出缺元数据的条目，勾选后批量刮削。
    //  · 复用 EmbyRepository.scanItems 全量翻页、ScrapeSupport 判据/检索口径（与手动刮削一致）、
    //    SmartMergeManager 式进程级任务编排（进度 / 取消 / 逐条失败重试）。
    //  · EmbyScanQuery 增加带默认值的 fields 参数（默认 CORE，行为不变），
    //    扫描页传 RAW 以拿到 ProviderIds 等判据字段。
    // ── v384（修复轮，versionCode +1，versionName 仍为 1.6.93）：未刮削判据返工 ──
    //  · v383 把「名字能识别出番号」当成未刮削的充分条件 ⇒ 番号库 4662 条全被判未刮削。
    //  · 改为只看实际元数据：外部ID / 封面(ImageTags.Primary 或 PrimaryImageTag) / 简介 /
    //    年份 / 外部链接，命中任一即视为已刮削跳过；四项全无的裸条目才算未刮削。
    //  · 番号只用于拼检索词，不参与判定。新增「包含有封面但缺简介」严格模式开关（默认关）。
    //  · 扫描完成消息显示「扫描X条 / 未刮削N / 已跳过M」；多库进度改全局累计不再回退。
    // ── v385（功能轮，versionCode +1，versionName 涨到 1.6.94）：一键刮削 ──
    //  · 长按卡片菜单与「刮削元数据」抽屉各加一个「一键刮削」：自动取检索结果第一条直接应用，
    //    省掉"搜 → 从候选里挑一个"两步；写库前仍弹确认框（会覆盖现有元数据）。
    //  · 与手动刮削完全同一条链路（ScrapeSupport 检索口径 + 代际令牌 + 回读刷新卡片）；
    //    抽屉版用表单当前内容检索（用户改过的番号/年份/ID 生效），失败留在抽屉内可继续改。
    // ── v386（修复轮，versionCode +1，versionName 仍为 1.6.94）：刮削提示文案截断 ──
    //  · Toast 只有一行、超宽由系统从尾部截断 ⇒ 长片名会把结尾的「已刮削 / 失败」状态挤没。
    //  · 文案改为状态在前、片名在后，并按显示宽度（半角 1 / 全角 2）预裁片名补「…」，
    //    固定状态说明不再被截；未刮削扫描结果行同样给片名加宽带上限与省略号。
    // ── v387（功能轮，versionCode +1，versionName 涨到 1.6.95）：AList 协议能力补齐 ──
    //  · 在线解压：压缩包长按多一项「在线解压」，支持压缩包自身密码（错密码就地标红重试）、
    //    可选解到同名目录，按服务端任务队列轮询进度；入口只对服务端声明支持的格式出现。
    //  · 加密目录：撞到服务端「需要访问密码」时弹输入框，密码会话内按目录记忆、子目录继承，
    //    并把密码带上 fs/list / fs/get / fs/search —— 修掉"目录能列出但播放/看图 403"。
    //  · 两步验证：账号开启 2FA 时弹验证码框（区分"缺码"与"码错"），连接页与浏览页两条
    //    登录路径都覆盖；token 过期自动重登撞上 2FA 不再被吞成通用错误。
    //  · 其他：下拉刷新传 fs/list.refresh 让服务端重扫；按 fs/list.write 收窄只读目录的写入口；
    //    断开连接补 auth/logout（避免占满设备位）；根目录加密不再导致连接失败；
    //    Go 零值时间归一；受密码保护路径上的写操作给明确提示。
    // ── v388（功能轮，versionCode +1，versionName 涨到 1.6.96）：「中文字幕」角标按媒体库显示 ──
    //  · 设置 → Emby 卡片外观新增「中文字幕角标按媒体库显示」开关，配合一个勾选弹窗把
    //    这条丝带收窄到指定媒体库；默认关＝全部媒体库显示，与改之前零差异。
    //  · 卡片左上角丝带与详情页头部那枚「中文字幕」标签共用同一判据（`ChineseSubtitleBadgeScope`），
    //    不会出现「列表有丝带、详情页没标签」的互斥。
    //  · 只影响展示，不影响「只看中文字幕」筛选与网络字幕链路；key 格式与「网络字幕排除媒体库」一致。
    //  · 认不出库（深层目录 / 搜索 / 历史入口）或该服务器一条都没配过时一律照常显示，避免误伤。
    // ── v389（功能轮，versionCode +1，versionName 涨到 1.6.97）：首页媒体库随机抽取 ──
    //  · 首页「媒体库」区块标题右侧加「随机」：从参与名单里抽一个库，先弹揭晓层（封面 + 库名），
    //    用户点「进入」才真的进去，不满意点「重抽」原地再抽；连抽两次不会抽到同一个。
    //  · 设置 → Emby 推荐与首页新增「参与随机的媒体库」：按服务器分组勾选参与随机抽取的媒体库。
    //  · 名单存**排除项**：没配过＝全部参与，服务端新加的库自动参与；排除项全失效时回退为全部。
    //  · 抽中入口与「隐藏媒体库」联动：首页看不到的库不会被抽到；候选不足两个时该入口不显示。
    // ── v390（功能轮，versionCode +1，versionName 涨到 1.6.98）：睡眠定时 + 耳机断开自动暂停 ──
    //  · 播放器控件条新增「定时关闭」（默认显示，老用户启动时补一次）：六档时长 + 自定义小时/分钟滚轮
    //    + 「播完当前视频再停止」；开着的时候按钮直接显示剩余时间。
    //  · 定时器改为进程级单例 + elapsedRealtime 截止时刻：后台播放 / 息屏 / Doze 下也准点，
    //    不再随 Activity 销毁而丢。
    //  · 耳机 / 蓝牙断开自动暂停（设置 → 音频可关）：同时监听 ACTION_AUDIO_BECOMING_NOISY
    //    与设备移除回调，注册区间改成播放生命周期（Activity 与后台服务引用计数）。
    //  · 「更多」里的时长输入框废弃，改成直接跳到同一个定时面板。
    // ── v391（修复轮，versionCode +1，versionName 仍为 1.6.98）：播放器状态行在浅色主题下过淡 ──
    //  · 时钟 / 电量 / 实时网速原来取 `colorScheme.onSurface`（浅色主题下是近黑色），
    //    而播放器这一层底下永远是视频 + 深色渐变 ⇒ 读数糊在暗底上看不清。
    //  · 改取控件层的纯白 controlColor（白 90%），并照 GSY 的 `gsy_net_speed` 补一层淡投影。
    //  · A-B 循环那颗「清除」叉同属压在视频上的玻璃按钮，tint 一并对齐。
    // ── v392（修复轮，versionCode +1，versionName 仍为 1.6.98）：随机抽取揭晓层封面先取好再显示 ──
    //  · 点「随机」后先把封面按揭晓层的解码参数取进内存缓存，再弹层 ⇒ 第一帧就是成品图，
    //    不再「弹窗先出来、封面随后刷上去」。预取有 700ms 上限，超时照常显示。
    //  · 「重抽」改为新封面就绪后再换，旧封面不留空档；连点用序号作废迟到结果。
    // ── v393（修复轮，versionCode +1，versionName 仍为 1.6.98）：首页媒体库区距顶栏过远 ──
    //  · 第一块区块标题的额外 top padding 10dp→2dp（标题自身已有 vertical 8dp）。
    // ── v394（功能轮，versionCode +1，versionName 涨到 1.6.99）：花絮绑定到影片（无番号多版本 + 元数据按正片）──
    //  · 长按花絮 → 搜正片 → 两阶段绑定：MergeVersions + 正片身份字段整包回写。
    // ── v395（修复轮，versionCode +1，versionName 仍为 1.6.99）：花絮绑定 + strm 直链播放 ──
    //  · 菜单项「绑定花絮到影片」去掉末尾省略号（它直接开全屏选择器，不是半截待续动作）。
    //  · 修「点了没反应」：菜单 onClick 先 onDismissRequest() 把 actionTarget 置空，
    //    回调里又读 actionTarget ⇒ 永远拿 null。改由外层已捕获的 target 传参，不再回读。
    //  · 绑定成功后不再连弹两条 Toast：给 applyQuickMergeResult 加 showToast 开关，
    //    绑定路径关掉它内部的「已合并 N 个条目」，只留「已绑定 N 个花絮」。
    //  · 修「部分服务器 strm 提示 HTTP 403、vidhub 却能播」：strm 远端直连探不通时，
    //    原回退到不带 PlaySessionId 的裸 static=true 地址被服务器 403；现改回退到
    //    PlaybackInfo 的服务器直出地址（带 PlaySessionId，仍不转码），与 vidhub 同源。
    // ── v396（修复轮，versionCode +1，versionName 仍为 1.6.99）：绑定花絮窗口全屏化 + Toast ──
    //  · 「绑定花絮到影片」全屏对话框改为 edge-to-edge（decorFitsSystemWindows=false）：
    //    状态栏 / 底部导航条区域不再露出下层页面，Surface 底色铺满整屏；内容仍用
    //    systemBars padding 让开系统栏，不会被压住。
    //  · 绑定结果 Toast 过长被系统截断：固定状态放最前、片名按显示宽度预裁（复用
    //    truncateForToast），技术原因不再塞进 Toast（已在「智能媒体合并 → 历史」里）。
    // ── v397（修复轮，versionCode +1，versionName 仍为 1.6.99）：合并后版本绑定被重复扩散 ──
    //  · 现象：绑定后正片与花絮都显示 2 个版本（僵尸条目）。
    //  · 根因：合并后回读到的结果条目 MediaSources 已含两条来源，元数据回写又把整包
    //    JSON 原样 POST/PUT 回去，兼容服务端据此再次扩散版本绑定。
    //  · 修法：回写只带身份字段（去掉 MediaSources / MediaStreams），并优先把正片当回写目标。
    // ── v398（修复轮，versionCode +1，versionName 仍为 1.6.99）：绑定后两条僵尸 + 快照解析 ──
    //  · 修「绑定后正片和花絮都变成 2 个版本、留下两条条目」：兼容服务端的 MergeVersions
    //    只在两边元数据一致时才收敛成一条（这正是「合并同番号」不出问题的原因）。改为
    //    **合并前**先把正片身份字段复刻到每个花絮上（只写元数据、不碰 MediaSources），
    //    再合并；合并后先只读校验，一致就不回写，与「合并同番号」走同一条收敛路径。
    //  · 修「无法完整保存合并前快照 / Unexpected JSON token at offset …」：原文先落盘，
    //    解析失败只降级摘要、不再阻止绑定；JSON 配置放宽（isLenient + coerceInputValues）。
    //  · 合并失败时还原被复刻的花絮元数据，不留改了一半的状态。
    // ── v399（修复轮，versionCode +1，versionName 仍为 1.6.99）：多版本只允许一次性成组 ──
    //  · 兼容服务端的 MergeVersions 不支持「往已有多版本里追加」（分次绑定第 3 个会出僵尸），
    //    只支持把 N 个单版本一次性并成一条。故把「已是多版本」拦截改为用合并前原文
    //    （RAW，含 MediaSources）判断 —— 之前用 getItemsByIds(CORE) 永远查不出多版本、形同虚设。
    //  · 命中时提示：先在 Emby「拆分版本」，再一次性勾选所有花絮重新绑定。
    //  · 写回排除字段扩到所有 MediaSource* / MediaStream* / AlternateSources。
    //  · 修「要绑定的花絮」列不出同目录其它视频：库列表 Fields 没带 ParentId（恒为 null），
    //    同目录匹配永远为空。CORE 补上 ParentId；候选改从全部已加载 items 取、去掉 12 上限。
    //  · 绑定弹窗新增「搜索添加花絮」：同目录之外的花絮也能搜索后加入待绑列表；
    //    正片仍单独搜索指定，最后一次性 MergeVersions 成组。
    // ── v400（修复 + 行为纠正轮，versionCode +1，versionName 仍为 1.6.99）：
    //    「绑了花絮，花絮却不消失」的根因纠正 ──
    //  · 服务端实测（Emby 4.10.1，192.168.2.124）：`MergeVersions` 只在**同一个媒体库**
    //    内才会把被并条目从库里折叠掉（同库同目录 3 条 → 父目录 TotalRecordCount 3→1）；
    //    跨库合并接口同样回 204，但两边目录一条都不少，只是把来源挂到一起 —— 于是
    //    「提示绑定成功、花絮还在原库」。v398 推测的「元数据一致才收敛」被证伪：同库时
    //    元数据毫不相干也照样折叠，跨库时两条改成同名也不折叠。
    //  · 故 pre-merge 的「把正片身份复刻到花絮」整段删除（既无用又会在失败时留下半改状态），
    //    改为**同库闸门**：识别出跨库就明确拒绝并让用户先移文件，而不是假装成功。
    //    判库复用网络字幕排除项那套 `OnlineSubtitleLibraryScope`（祖先链优先认已知库 Id →
    //    再认 CollectionFolder / UserView → 最后按库根路径最长前缀匹配），不另写一份。
    //  · `MergeVersions(Ids=A,B,C)` 后服务端保留的是 **Id 最小那条**（v4011 复测纠正：不是列表
    //    第一个）。正片不一定是 Id 最小者，所以「谁被留下」只能事后查目录列表确认，
    //    不能靠排序控制；`originalItemIds` 只含真实参与项，列表就地更新按核实结果删。
    //  · 「花絮是否真的消失」改用**花絮原父目录的条目列表**核对（不再按旧 Id 回读 ——
    //    服务端对已折叠的旧 Id 也返回整组来源，看着像"花絮也变多版本了"）；仍未消失就
    //    如实提示"仍在原目录"，不再报一句绑定成功糊过去。
    //  · 列表侧：就地更新后若页面被并空、或结果条目读不回来，退回 `load(reset = true)`
    //    整页重拉，避免"合并成功但这一页空了"。
    //  · 不再从当前目录拉花絮候选（长按项之外一律靠搜索追加），候选范围完全可预期。
    //
    // 401（修复轮，versionName 仍为 1.6.99）：v400 真机复现「合并了但花絮没消失，
    //    两边点进去都是多版本」。对用户服务器（Emby 4.10.1）逐字节复刻 web 端 payload 实测：
    //    同目录三条真实媒体 807→805 真折叠、拆回 807；同库不同目录 / 跨库都只是各挂来源、
    //    条目数不变。据此四处改动：
    //  · 闸门从「同一个媒体库」收紧到「同一个父目录」（ParentId 唯一）——同库不同子目录
    //    也会回 204 却不折叠，这正是僵尸形态的成因。
    //  · 残留判据从「按 Id 查目录」改成「父目录 TotalRecordCount 的净减少量」：服务端对被
    //    折叠掉的旧 Id 仍返回完整来源集，按 Id 查永远判成"还在"。
    //  · 去掉合并前的 `POST /Items/{id}/Refresh`——web 端没有这一步，它会与合并产生竞态。
    //  · 列表侧不再把结果条目"插入"花絮所在目录（正片不在本目录时会凭空多一张卡）。
    // 4011（修复轮，versionName 仍为 1.6.99）：用户反馈「网页端能合、App 说不能」，
    //    说明按「父目录必须相同」硬拦会挡掉本来能成功的操作。改为**只警告不拦截**：
    //    跨目录 / 跨库都照常提交合并，结果完全以「阶段 1.5」的目录条目数核对为准，
    //    真没折叠就如实提示，不谎报成功。日志新增一条「花絮绑定目录核查」，
    //    会打印正片/每条花絮的 ParentId 与判定结论，便于真机对照。
    // 4012（修复轮，versionName 仍为 1.6.99）：多版本队列「怎么切都是同一个版本」。
    //    用户报「mpv 播放时把其它版本也加载进队列，但切集切到哪都是同一个版本」。
    //    对用户服务器（STRM + 兼容层，条目 2547328 共 4 个 MediaSource）实测：
    //    · PlaybackInfo 里四个版本声明的大小各不相同（11876665224 / 7252769884 /
    //      76530073 / 161887797），说明服务端**知道**它们是不同文件；
    //    · 但 `/Videos/{id}/stream` 对这四个 MediaSourceId **全部返回 11876665224**
    //      —— 服务端完全忽略 MediaSourceId（带 PlaySessionId、`Static=true` 大写均无关）。
    //      旧实现队列里每条 URL 参数不同、拉到的字节完全相同 ⇒ 切集永远同一个版本。
    //    · `MediaSources[].Path`（`/smartstrm?item_id=…&media_id=…`）实测按版本正确区分，
    //      且无需鉴权。故队列改为**逐条按版本**取 Path 当直链（并发，1.5s 超时封顶）。
    //    · 逐条取直链不受「STRM 直链播放」开关约束：这不是省中转的优化，而是多版本
    //      队列唯一能让切集换片的途径，被开关挡住等于功能失效。仍只在条目 Path 确实是
    //      `.strm` 时生效，取不到一律回退原流地址，绝不让它成为打不开的原因。
    // 4013（修复轮，versionName 仍为 1.6.99）：设置里的「默认页签」看起来没生效。
    //    · 【现象】外观 → 默认页签设成「收藏」，冷启动仍落在首页；运行中改完返回也不动。
    //    · 【根因】（两套界面各有一份，同一个坑）
    //      ① 页签选中态是 `rememberSaveable`（转屏 / 进程被回收后回来还停在原页，
    //         这是刻意的）。而 `rememberSaveable` 会随 Activity 状态一起恢复 ——
    //         从「最近任务」划回来的冷启动带着上一轮的旧值，把默认页签盖掉。
    //      ② `tabIndex`/`selectedTab` 的初值取自默认页签，但只在**第一次**组合时读：
    //         之后设置页里改了偏好，返回时这两个状态都已存在，没人再把它们拽到新默认页
    //         （`LaunchedEffect(navTabs, defaultTab)` 只在「当前页被关掉」时才动）。
    //    · 【修法】`MainScreen` 加进程内一次性的票据 `pendingDefaultTab`（AtomicBoolean）：
    //      进程内第一次组合时无条件按默认页签落位一次并消费掉；之后转屏 / 从别的页返回
    //      一律尊重保存值。Cine 的 `CineRoot` 通过 `MainScreen.takeStartupDefaultTab()`
    //      共用同一个票据（`UiStyle` 切换后由另一边接手也不会把机会吃掉）。
    //      ⚠️ 票据不能做成 `rememberSaveable` —— 那就等于跟着 Activity 一起恢复，白做。
    //    · 边界：冷启动时若同时存在「回首页」票据，以它为准（用户主动点的目标优先）。
    //
    // ── v4014（功能轮，versionCode +1，versionName 保持 1.6.99）：mpv 缓存修复 + 进度条显示已缓存区间 ──
    //  · 【缓存「好像没生效」（一）：少了最关键的 `cache-on-disk`】
    //    旧实现只给 `cache-dir` + `cache-persize` + `cache=yes`。mpv 里这三项合起来表达的是
    //    「回看缓冲也落盘，并且**关闭文件时删掉**」—— 目录里能看到东西，但下次播同一部
    //    仍然完整重拉，正是用户描述的「缓存好像没生效」。真正「边播边写、片子留一份」
    //    那层语义是 `cache-on-disk=yes`（配合 `cache-persize` 限单流体积）。
    //  · 【缓存「好像没生效」（二）：超限清理会连刚缓存的片子一起删】
    //    `MpvDiskCache.trimIfNeeded` 旧实现：用量过 90% 就 `deleteRecursively()` **整个目录**。
    //    总量越接近上限，越可能每场开播前都白清一遍 —— 刚看完的那部转手就没了。
    //    改为按 `lastModified` 从旧到新**逐文件淘汰**，压到上限的 75%（留出下一集的写入余量），
    //    并且 15 分钟内动过的文件不参与淘汰（正在追的那部不会被自己挤掉）。
    //  · 【进度条显示已缓存区间】
    //    新增 `MpvCacheProgressSampler`：读 `demuxer-cache-state` 的 `seekable-ranges`，
    //    归一成「秒 → 像素」的区间，由 `PlayerViewModel.cachedRanges` 与网速共用同一条
    //    1 秒轮询下发。三种样式（Wavy 自绘波浪 / Standard / Thick）都在**未播的那一截**上
    //    叠一层青色（`0xFF40C4D8` @75%）：已播段保持主题色（「当前在哪」优先），
    //    A-B 循环的琥珀色不被占用，青色与主题色在色相上直接分得开。
    //    只用于显示，不参与任何 seek / 缓冲判断；换片时清空，避免用上一集的时间轴画色块。
    //  · 边界：仅 mpv 内核、仅网络流（本地文件没有「下载」这回事）；`seekable-ranges`
    //    拿不到时整条不画，而不是退化成「全绿」的假信号。
    //
    // ── v4015（修复轮，versionCode +1，versionName 仍 1.6.99）：进度条「已缓存」色块看不见 ──
    //  · 【现象】用户（mpv 内核 + Emby 网络流）反馈进度条上完全没有缓存那部分的颜色。
    //  · 【根因】三条叠在一起：
    //    ① 只画在**滑块右侧**：暂停时控制条只露一小截、滑块又停在中间，色块几乎不可见；
    //    ② 数据源只认 `demuxer-cache-state.seekable-ranges`，而网络流上这个 key
    //       常常缺席（它描述的是「可寻址」区间，不是「已缓冲」区间）⇒ 一直是空列表；
    //    ③ 颜色是 75% 透明度的青，压在视频亮部被底灰拉掉。
    //  · 【修法】① 改成整段已缓存都涂色、再用主题色把「已播段」盖回来
    //    （层级仍是 已播 > 已缓存 > 未播）；② 补 `cache-start`..`cache-end` 兜底，
    //    两者都没有时退化成「已播到哪算到哪」；③ 换成不透明的 teal-400；
    //    ④ 顺带把缓存区间改成 StateFlow 直接透传到进度条内部 collect，
    //    避免整个控制条每秒重组一次。
    //  · 诊断：详细日志开着时会有 `cache: ranges=N 12.3-58.9 dur=… pos=… cache=yes`，
    //    ranges=0 即说明采样侧没拿到数据，而不是绘制问题。
    // ── v4016（修复轮，versionCode +1，versionName 仍 1.6.99）：日志太大，一导出就崩溃 ──
    //  · 【现象】用户点设置 → 高级 → 「导出日志」，App 直接崩。
    //  · 【根因】四层叠加，全部指向「把超大量文本一次性放进内存 / Binder」：
    //    ① `mpv-log.txt` 由 mpv 自己按 `log-file` 写，**mpv 对此没有任何大小上限**，
    //       `msg-level=all=v` 下播几小时能到几十上百 MB，而我们从不清它；
    //    ② `collectLogcat()` 用 `logcat -d` 拉**全量**再逐行 appendLine 进 StringBuilder
    //       —— 先产生几十 MB String，再 `concatLogs` 拼第二份；
    //    ③ 「导出日志」的 onBefore 里同时做了 `clipboard.setText(全量)` 和 `shareLogs(全量)`，
    //       前者必然 TransactionTooLargeException，后者 `appendText` 又复制第三份 ⇒ OOM；
    //    ④ v4015 新加的 `cache:` 诊断日志在「区间为空」时**每秒一行**，几分钟刷满 512KB。
    //  · 【修法】
    //    ① `PlayerDiagLog.prepareForPlayback()`：每次开播、在设 `log-file` **之前**把
    //       超 8MB 的 `mpv-log.txt` 截到尾部 3MB（按块倒着搬、对齐行首、写临时文件再改名）；
    //    ② `collectLogcat()` 改成 `logcat -d -t 4000` + 读取时 80 万字符封顶，只留尾部；
    //    ③ 「导出日志」只走「写文件 + FileProvider 分享」，文件用 bufferedWriter 顺序写
    //       （不再拼大 String）；分享面板拉不起来才退回剪贴板，且已按 60k 字符截断；
    //    ④ `cache:` 诊断改成「签名变化或每 10 秒」才写，空区间不再刷屏。
    // ── v4017（回滚轮，versionCode +1，versionName 仍 1.6.99）：撤掉进度条上的缓存色 ──
    //  · 用户要求移除「在进度条上绘制已缓存区间颜色」的改动，v4014/v4015 两轮都没能
    //    在真机上达到可用的观感，索性整体撤回，回到 v4013 的进度条。
    //  · 撤掉的东西：`MpvCacheProgress.kt`（采样器）、`PlayerViewModel` 的
    //    `cachedRanges` / `resetCachedRanges` / `cache:` 诊断日志、
    //    `PlayerControls` 的透传、`Seekbar.kt` 三处样式里的 `cachedRanges` 参数与绘制。
    //  · **保留**：`cache-on-disk=yes` 与 `MpvDiskCache` 的最旧优先淘汰 —— 那是
    //    「缓存到底有没有生效」的修复，与进度条显示无关，不能一起撤。
    // ── v4018（修复轮，versionCode +1，versionName 仍 1.6.99）：刮削纠错 + 拖动回源 ──
    //  · 手动 / 批量刮削优先从原始路径与文件名提取高可信番号，纠正已刮削的错误标题；
    //    剧集、多版本冲突、低置信度与歧义场景保持原行为，Classic / Cine 两套同步。
    //  · mpv 拖动进度条改为「首次立即预览 + 停手 300ms 合并预览 + 松手最终落点」，
    //    预览走关键帧定位，避免连续拖动时反复触发 HTTP Range 回源。
    // ── v4019（修复轮，versionCode +1，versionName 仍 1.6.99）：拖动跟手 + 缓冲加深 ──
    //  · 拖动预览从「停手 300ms」改为「首次立即 + 140ms 间隔 + ≥1s 位移闸门 +
    //    220ms 松手兜底」，画面持续跟手，同时把一次拖动的 seek 次数压在十次以内。
    //  · demux 池子 192MB→256MB、回看区 64MB→96MB、cache-secs 45→60；
    //    低内存设备原样不动。不改 cache-pause，播放失败降级链路未碰。
    // ── v4020（修复轮，versionCode +1，versionName 仍 1.6.99）：横滑快进时长自适应 ──
    //  · 横滑快进从「像素 × 固定 0.05」改为「时长归一化 + 凸函数距离映射」：
    //    满屏跨度 = 时长 × 15%（夹 25s~900s），越滑倍率越高（0.7→1.3），
    //    灵敏度偏好降级为倍率调节；震动档位随时长伸缩，滑满全屏约震 10 次。
    // ── v4021（功能轮，versionCode +1，versionName 仍 1.6.99）：mpv 前向预读重做 + 进度条缓存区间回归 ──
    //  · 【现象】用户对比同类播放器：开局下载能稳在几十兆，本工程播一会儿就掉到 100KB/s
    //    上下，像「只缓存了一小段就停」。
    //  · 【根因】mpv 的前向预读量是 **min(秒数窗口, 字节上限)**，谁先到算谁。旧配置把
    //    `cache-secs` / `demuxer-readahead-secs` 钉在 60，而 4 Mbps 的 60 秒只有 30MB、
    //    800 Kbps 的 60 秒只有 6MB —— 千兆局域网一两秒拉满，之后 mpv 只按**消费速率**补数据，
    //    速率自然从几十兆落到播放码率量级。限流的不是网络，是那个「秒」。
    //  · 【修法】① 两个秒数窗口放开到 3600，让字节预算成为唯一闸门；
    //    ② `demuxer-max-bytes` 按**物理内存**分档 512 / 384 / 256 / 128MB（低内存机 64MB），
    //    回看区取前向四成；③ `demuxer-hysteresis-secs=0`，去掉「降到水位才肯再拉」的回差；
    //    ④ 起播先攒 4 秒（`cache-pause-initial`），抖动能自愈。`cache-pause` 仍不开。
    //  · 【顺带纠正】旧的 `cache-on-disk` + `cache-dir` + `cache-persize` 那套落盘缓存
    //    在这版 libmpv（v0.41.0）上从来没成立过：`cache-persize` 已不存在，写它只会得到
    //    `Error parsing option`；`cache-on-disk` / `cache-dir` 是 deprecated 旧语义，
    //    只管回看包淘汰后落不落盘。mpv 侧没有「向前落盘」能力，故摘除这三行
    //    （设置页「落盘播放缓存」开关因此空转，待单独清理）。
    //  · 【进度条】新增 `PlayerCacheWindow`：500ms 在 Default 线程采样 `demuxer-cache-state`，
    //    v0.41 已无 `cache-start` ⇒ 起点按 `bof-cached` → `seekable-ranges` → `time-pos`
    //    三级兜底，终点取 `cache-end`，并用 `time-pos` 把区间夹住防 seek 瞬间回缩。
    //    绘制层级 未播 → 已缓存（不透明 teal 0xFF2DD4BF）→ 已播，三种样式同步；
    //    仅 mpv + 仅网络流，换片 `reset()`。
    // ── v4022（修复轮，versionCode +1，versionName 仍 1.6.99）：进度条缓存段一段都不显示 ──
    //  · 【现象】v4021 真机（mpv + 网络流）播放：下载速率正常了，但进度条上始终没有
    //    青色缓存段，等再久也不出现。
    //  · 【改法·数据】① 不再唯 JSON 一家：node 拿 `asMap()`/`asDouble()` 直读 `cache-end`，
    //    拿不到就退到标量 `demuxer-cache-duration`（终点 = 播放头 + 该值）——
    //    后者与 `cache-speed` 同一条读取路径，已经在这台机器上被网速显示验证过；
    //    ② 砍掉起点推断（v0.41 的 `demuxer-cache-state` 没有 `cache-start`），
    //    起点恒等于播放头：少一层推断就少一处能静默失败的地方；
    //    ③ 路径属性读不到时放行（fail-open），不因为一个字符串拿不到就整条关闭；
    //    ④ 探针日志：取不到数据时 15 秒一行 `[cachewin] reason/pos/node-end/ahead`，
    //    详细日志开着就能看出断在哪一环。
    //  · 【改法·绘制】缓存段不再按拇指豁口切成两截：拇指是 6dp 的实心圆点、本来就压在
    //    轨道上层，而豁口有 14dp —— 缓冲短的时候两侧各剩几像素，看着就是「没有」。
    //    现在从播放头一路画到缓存末端，色带与拇指相连。
    // ── v4023（设计轮，versionCode +1，versionName 仍 1.6.99）：进度条改明度阶梯，去掉青色 ──
    //  · 【反馈】加上已缓存段之后进度条看着很乱，「几种样式互相打架」。
    //  · 【根因】一条 8dp 的带子上同时堆了四套颜色：主题色（已播）+ teal（已缓存）+
    //    主题色 30%（未播）+ 琥珀（A-B），旁边还有白色计时器。缓存段另开一个色相，
    //    等于在本来就满的调色板上再挤一路，谁都读不出来。
    //  · 【改法】只留 `colorScheme.primary` 一个色相，靠**明度**分三层：
    //    已播 100% > 已缓存 45% > 未缓存 16%（TrackCachedAlpha / TrackRestAlpha）。
    //    三段互不重叠、按底→上顺序绘制，接缝留直角（圆角会咬出月牙缺口）、只有最外端是圆头，
    //    每段往左多铺 1px 盖住抗锯齿接缝。
    //  · 【播放头】从 6×24dp 圆点改成 3dp 细竖条（Thick 4dp），高度 = 轨道 + 10dp：
    //    圆点压住的轨道比刚起播时的缓存段还宽，主次颠倒；竖条只占 3dp，
    //    已播 / 当前位置 / 已缓存三层关系一眼可读。同时去掉两侧 14dp 豁口。
    //  · Wavy 同步换成同一套阶梯色，波形只承担「播放中」的动效。
    // ── v4024（修复轮，versionCode +1，versionName 仍 1.6.99）：视界流拖进度条不跟手 ──
    //  · 【现象】用户对比后反馈：普通播放器（mpv）拖进度条很跟手，视界流「有点不跟」。
    //  · 【根因】两条：① 视界流只在**松手**时 seek 一次，拖动全程画面一动不动 ——
    //    主播放器 v4018/v4019 早就做了「首次立即 + 140ms 间隔 + 位移闸门」的预览，
    //    两套手感因此对不上；② 松手瞬间 `scrubbing` 清空，value 立刻回落到 250ms 前的
    //    心跳位置，滑块先回弹一格再追上来。
    //  · 【修法】① `FeedPlayerController` 增 `previewSeekTo`，拖动中按「首次立即、
    //    之后 ≥140ms、时间位移 ≥1 秒」节流下发预览 seek —— 不节流会让 ExoPlayer
    //    反复丢缓冲重拉，网络流上越拖越卡；松手仍走 `seekTo` 并无条件重置预览基线，
    //    保证下一轮第一下立即跟手；
    //    ② 松手后用 `committed` 顶住目标位置，等心跳追到 2% 以内才交还，消除回弹；
    //    切条时 `scrubbing` / `committed` 一并清空。
    // ── v4025（功能轮，versionCode +1，versionName 仍 1.6.99）：长按倍速上限 6x → 10x ──
    //  · 【需求】长按倍速现在最高 6x，要能到 10x；顺带把浮窗的倍速 UI 理顺。
    //  · 【口径】`PlaybackSpeed.MAX` 6.0 → 10.0（`SPAN` 5.9 → 9.9），量化步长仍是 0.1，
    //    所有入口照旧只认 `quantize()`。设置页「长按倍速」滑杆同步放到 0~10，
    //    存值精度从两位小数收到一位（0.1 步进下两位是假精度），摘要显示 `x.x x`。
    //  · 【曲线】新增 `toFraction` / `fromFraction`：轨道位置 = 倍速的**开方**。
    //    量程翻到 10 倍后线性刻度会把 0.5~2 这段最常用区间压到轨道左侧不到两成，
    //    而且横滑一像素就是零点几倍，根本调不准；开方后 0.1~2 占 44%、2~10 占 56%，
    //    低速细高速粗。横滑（`fromSwipe`）、浮窗游标、面板滑杆、VLC 滑杆共用这一条曲线，
    //    灵敏度从「3.5 个量程/屏宽」改回 1.0（整屏 ≈ 走完整条轨道）。
    //  · 【浮窗】原来四行（图标+大数 / 刻度标签 / 轨道 / 减号+数值+加号），数值说了两遍。
    //    收成三行：`− 2.0x +` 一行（数值居中、主色）、轨道（底色 + 到达段 + 六个锚点 + 游标）、
    //    锚点标签（0.1 / 1 / 2 / 4 / 6 / 10，按曲线落位、首尾贴边）。
    //    顺带补上：点 ± 立刻回写 `playerUpdate`，数值当场跟手并把收起计时重新顶满
    //    （此前只改了 mpv 的 speed，浮窗数字停着不动，要等下一次手势才刷新）。
    //  · 长按起速的斜坡 5 步 → 8 步：单步跨度变大后一次跳太远，音高滤波器会响。
    // ── v4026（功能轮，versionCode +1，versionName 仍 1.6.99）：倍速浮窗开关拆分 ──
    //  · 【问题】`show_dynamic_speed_overlay` 一个布尔同时管三件事：①长按后能否横滑微调、
    //    ②长按弹完整卡片还是小胶囊、③浮窗到底有没有。而且关掉它并不等于「没有浮窗」——
    //    走的是 `PlayerUpdates.MultipleSpeed`，渲染的仍是 `CompactSpeedIndicator` 胶囊，
    //    只是顺手砍掉了横滑。所以「只关浮窗、保留调速」在界面上无法表达。
    //  · 【拆法】外观与能力分开：
    //    `speed_overlay_style`（enum：Full / Compact / Off）只决定画什么；
    //    `speed_swipe_adjust`（boolean）只决定长按后能否横滑。
    //    两者正交，「不显示 + 可横滑」因此成立：长按跳档、松手回 1x、横滑微调全部保留，
    //    仅不绘制任何提示。`hold_for_multiple_speed = 0` 时两项在设置页一并置灰。
    //  · 【迁移】旧键只读不写，仅用于推导新键默认值：true → Full + 可横滑；
    //    false → Compact + 不可横滑（旧版关掉后的真实表现就是胶囊且滑不动，零回归）。
    //    用户在新设置里动过任意一项后新键落盘，此后不再读旧键；不写迁移脚本、不删旧键。
    //  · 【附带修正】删除 `PlayerUpdates.MultipleSpeed` 与 `MultipleSpeedPlayerUpdate`：
    //    它拿偏好值 `hold_for_multiple_speed` 当当前速度显示，长按后被横滑改过速就会显示
    //    错误数值；现在统一走 `DynamicSpeedControl(speed)`。`player_speed_decrease/increase`
    //    的文案从 0.05 倍更正为实际步长 0.1 倍。
    // versionCode 4027（versionName 仍为 1.6.99，修复轮不涨名）：演员作品页 / 类型·标签·
    //    工作室作品页从详情页返回后丢失滚动位置 —— 这两页在返回栈恢复时组合是新建的，
    //    列表数据归零导致先渲染骨架、恢复出的下标被夹到 0。现把「已加载条目 + 落点 +
    //    页面内筛选」存进 `EmbyFacetMemory`，返回首帧即带着数据落回原位；
    //    列表刷新照旧，落点由 LazyGrid 的 key 锚定保住。
    // versionCode 4028（versionName 仍为 1.6.99，功能轮但不动名）：任务视图隐私遮挡 ——
    //    离开应用后最近任务不显示页面画面。Android 13+ 用 setRecentsScreenshotEnabled(false)
    //    管缩略图，全版本在窗口不可见时置 FLAG_SECURE 管上划过程中的实时画面；
    //    两者都在 Application 级生命周期回调里统一处理，覆盖主页、播放器与图标别名。
    //    全局页面转场同时收敛为单一参数表（`ui/utils/ScreenTransition.kt`）：位移从半个
    //    屏宽收到 6%、两层不再同时淡出、时长 280/240ms，预测性返回幅度由 0.9 收到 0.96。
    // versionCode 4029（versionName 仍为 1.6.99，修复轮不涨名）：v4028 的页面转场出现叠影 ——
    //    位移收到 2% 后两页几乎完全重叠，而退出页延迟 90ms 才淡出，两页同时半透明即重影。
    //    现改为严格「先退后进」：退出 90ms 纯淡出（不带位移与缩放），进入延迟 90ms 才淡入，
    //    两页同屏可见时间约 0。时长进入 200ms / 退出 90ms。
    // versionCode 4030（versionName 仍为 1.6.99，修复轮不涨名）：4029 的「先退后进」虽然没有
    //    叠影，却把两页之间留出 90ms 的整屏空白 —— 内容全部淡光、进入页还没开始，只剩窗口
    //    底色，暗色主题下就是一次刺眼的黑闪。同时整页 `scaleIn(0.98)` 让文字做非整数倍缩放，
    //    边缘持续重栅格化，读起来是「闪」不是「动」。
    //    现改为只留一帧级交接：退出 70ms、进入 60ms 即起跑，两页只在 60~70ms 间同时在场
    //    （此时旧页已淡到约 5%），整屏空白消失；去掉整页缩放，只保留 2% 横向位移做方向暗示；
    //    进出都用 LinearOutSlowIn 起步快、尾巴长。进入 190ms、退出 70ms，合计约 260ms。
    // versionCode 4031（versionName 仍为 1.6.99，修复轮不涨名）：4030 把空白压掉后，位移只剩
    //    2%（约 8dp），肉眼看不到横向移动 ⇒ 观感退化为「只有明暗闪一下」，没有「页面推出来」
    //    的层级感。现在把位移抬回可见量级：进入页从右侧 14%（约 55dp）滑回原位，旧页同时
    //    向左漂离 6% 并淡出 —— 两页横坐标始终错开，所以允许它们在 120ms 内同时在场而不叠字
    //    （v4028 的叠影是两页停在同一位置且都半透明）。退出时长随之从 70ms 拉到 160ms，
    //    让旧页一直盖住画面直到新页滑进来，中途不露窗口底色。节奏：进入 200ms（延迟 40ms）、
    //    退出 160ms，合计约 240ms，比 4030 的 260ms 更紧一点。
    // versionCode 4032（versionName 仍为 1.6.99，修复轮不涨名）：横滑快进太灵敏、不吃准。
    //    ① 曲线从凸映射 `p×(0.7+0.3p)` 改为幂次 `p^2.8`（掺 4% 线性兜底）：旧曲线在 300px
    //       位移上就跳 196 秒（2 小时片「随便拖一下就是两三分钟」），新曲线同样位移约 34 秒，
    //       100px 约 4 秒；滑满全屏仍是时长的 15%（上限 900 秒），大跨度能力没减。
    //    ② 灵敏度滑块范围 0.02..0.1（倍率 0.4~2.0）放大到 0.005..0.15（倍率 0.1~3.0）——
    //       旧下限 0.4 倍正是「拉到底还是太灵敏」的原因；摘要改为 `×0.40 · 精细` 的中文倍率显示。
    //    ③ 震动分格从「按秒」（满屏跨度÷10，2 小时片即 90 秒一档，用户反馈「两分钟才震一次」）
    //       改为「按像素」（一屏 16 格）：曲线起点细、末端粗，但每格手指位移相同，像刻度尺。
    //    ④ VLC 内核的横滑仍是老的线性实现（`dx × sensitivity`，与时长无关），本轮刻意不动，
    //       避免在无法真机验证的路径上引入回归；要统一时把它的 deltaMs 换成
    //       `HorizontalSeekMath.seekSeconds` 即可。
    // versionCode 4033（versionName 仍为 1.6.99，修复轮不涨名）：横滑在临界点来回抖。
    //    ① 目标值加「平滑 + 迟滞」两级：EMA(0.45) 压掉高频颤动，再比较
    //       「已生效整秒 ± (0.5 + 0.15) 秒」，没越过就一律不动。只有迟滞时，原始值恰好停在
    //       四舍五入边界会两边都触发（44.7→45、44.3→44），所以平滑是必需的。
    //    只在目标真的变了才 scrubTo，避免对同一位置反复 seek（每次都会重启预览解复用器）。
    //    ② 进度条在拖动期间改跟「目标」而不是跟 mpv 读数：预览 seek 走 `absolute+keyframes`，
    //       读数是关键帧位置（GOP 5 秒时就是「40 与 45 横跳」的主因）。ViewModel 新增
    //       `scrubTargetSec`，scrubTo 写入、commitScrubSeek 后等读数追到目标 ±2 秒再交还
    //       （最多 3 秒兜底）；PlayerControls 用 `scrubTarget ?: precisePosition`。
    // versionCode 4034（versionName 仍为 1.6.99，修复轮不涨名）：任务视图隐私从「事后
    //    置窗口标志」改成「离开瞬间主动遮挡」，并修掉它带来的状态栏跳变。
    //    ① 触发点从 `onStop` 提前到 `onPause`：上划动画从应用还是前台时就开始逐帧取
    //       窗口实时画面，`onStop` 太晚，动画前段一直露着真实内容。
    //    ② 手段换成视图层：Android 12+ 给 DecorView 上 `RenderEffect` 高斯模糊（26dp）
    //       再压一层 24% 主题底色；12 以下退回不透明遮挡。两者都不碰窗口标志 ⇒ 回前台
    //       撤掉它只是「一帧重绘」，不再触发 relayout + 缓冲区重分配（那正是「顶部先闪
    //       一层主题色再变沉浸式」的来源）。
    //    ③ 画面在 `SurfaceView` 独立图层里的页面（播放器 / 视界流）应用侧盖不住，
    //       这一段仍走 `FLAG_SECURE`，但同样提前到 `onPause`，并排除画中画
    //       （`isInPictureInPictureMode`），小窗与后台播放不受影响。
    //    ④ 状态栏：`enableEdgeToEdge` 从组合体挪到 `onCreate` 只调一次并用默认的全透明，
    //       主题里补 `android:statusBarColor = transparent`；图标明暗改由
    //       `LaunchedEffect(isDarkMode)` 单独下发。窗口任何一次 re-attach 之后的第一帧
    //       都是沉浸式，不再有色带。
    // versionCode 4035（versionName 仍为 1.6.99，修复轮不涨名）：4034 的模糊「太慢」——
    //    用户对比另一个应用：那边划上一点点就糊了，这边要完全划上去才糊。根因是触发点还
    //    在 `onPause`：上划进最近任务是系统手势，手指落在底部手势区，事件由桌面接管，应用
    //    一个触摸事件都收不到；而系统在启动上划动画的同一帧才把焦点交给桌面，`onPause`
    //    则要等松手落位。现在改为**窗口失焦即遮挡**（`ViewTreeObserver` 焦点监听），提前
    //    整整一个手势，松手回来立刻恢复。为免误伤，失焦要过滤四类：正在销毁 / 转屏重建、
    //    画中画、分屏自由窗口（焦点跑到另一侧时本窗口仍在屏幕上）、以及「本窗口内刚有
    //    抬手或按键」——对话框、底部弹层、下拉菜单都是独立窗口，弹出会抢焦点，而它们几乎
    //    都由刚落下的那一下点击触发，上划手势则不产生本窗口任何输入事件。`onPause` /
    //    `onStop` 保留为兜底；播放页仍走 `FLAG_SECURE`（SurfaceView 独立图层盖不住），
    //    按键过滤正是为了音量浮层那一下不来回加/清窗口标志闪黑。
    // versionCode 4036（versionName 仍为 1.6.99，修复轮不涨名）：4035 的失焦触发在真机上
    //    仍不够快，重写为独立控制器 `privacy/AppBackgroundBlurController`（状态机
    //    NORMAL / GESTURE_POSSIBLE / BLUR_ACTIVE / BACKGROUND / RESTORING）。
    //    ① 新增 `onUserLeaveHint` 作为**最早**触发点：系统在判定「用户要走了」的瞬间下发，
    //       早于 `onPause`；本项目播放页的自动小窗就挂在这条回调上（小窗动画要跟手势走），
    //       可作「它落得很早」的旁证。主页 / 三个播放页 / 视界流 / 媒体信息 / 分享上传
    //       共 7 个入口各加一行转发。该回调只覆盖「用户主动离开」，不覆盖应用内跳转，
    //       所以不会误伤正常导航。
    //    ② 焦点改为双路：`ViewTreeObserver` 监听 + `Window.Callback.onWindowFocusChanged`
    //       转发，任一路在就一定能看见失焦；两条都到也只会动手一次（幂等）。
    //    ③ 去掉遮挡层的淡入动画：手势里多一帧渐变就是多一帧暴露，触发当帧即满 alpha。
    //    ④ 遮挡层在 `onResume` 预挂（alpha=0、不可点击、不参与无障碍），触发时只翻 alpha，
    //       省掉一次 `addView` 的 measure/layout；`hasVideoSurface` 结果按次缓存。
    //    ⑤ 进小窗时（`onPause` 且 `isInPictureInPictureMode`）改为 `reveal`，小窗不会被糊。
    //    ⑥ 加 `AppBlur` 打点日志（leaveHint / focusLost / obscure），真机上可用
    //       `adb logcat -s AppBlur` 直接看出是哪个信号先到。
    // versionCode 4037（versionName 仍为 1.6.99，修复轮不涨名）：4036 只确认了「重点页面」，
    //    这一版把最早信号补到全部 Activity —— 清单里共 8 个 Activity（主页 + 播放器三内核 +
    //    视界流 + 媒体信息 + 分享上传 + 崩溃页），外加 8 个图标别名共用 `MainActivity`，
    //    因此 8 处 `onUserLeaveHint` 转发即覆盖整个应用（应用内所有页都是 MainActivity 里的
    //    Compose 目的地，跟着同一个窗口走）。焦点与 `onPause` 两条本来就挂在 Application 上，
    //    无需逐页接入；漏接的页面只是少了最早那一档，不会没有保护。
    // versionCode 4038（versionName 仍为 1.6.99，修复轮不涨名）：主动进小窗后自动回桌面。
    //    用户报「进画中画后除小窗外面还停在媒体详情页，要手动按 Home」。根因是系统的既定
    //    行为：进小窗时把该 Activity 挪进 pinned 任务，同一任务里它下面的页面（本项目的
    //    媒体详情页，Compose 目的地都在 MainActivity 里）重新回到前台。
    //    ① 新增 `ui/player/PipAutoHome`：在 `onPictureInPictureModeChanged(true)` 里把桌面
    //       拉到前台。用 `ACTION_MAIN` + `CATEGORY_HOME` 而不是 `moveTaskToBack` —— 后者只
    //       作用于调用者自己那个 pinned 任务，退不掉下面装着详情页的任务。
    //    ② 只接管**用户主动点画中画键**这一条路径（mpv / GSY / VLC 三处）。系统自动小窗
    //       （`setAutoEnterEnabled`：按 Home、上划）不打标记 —— 否则「上划看最近任务」会被
    //       改成「直接跳回桌面」；「开着返回键进小窗」时的返回键同样不打标记，它的语义是
    //       「退出播放页、回上一页」，进小窗后应当停在媒体详情页。
    //    ③ 标记带 3 秒寿命并在退出小窗时清除：`enterPictureInPictureMode` 失败不会有回调，
    //       不能让残留标记落到下一次自动小窗上。
    //    ④ 延时 200ms 再切桌面：等小窗收缩动画走完，半途切走会让入场闪一下。
    //    ⑤ 顺手补「关小窗」的会话清理（v4038 实现，**真机未通过**，v4039 重做）。
    //    只动任务栈、前台窗口与退出路径的清理，播放/进度/遥控键/小窗窗口都不受影响。
    // versionCode 4039（versionName 仍为 1.6.99，修复轮不涨名）：4038 的关小窗清理没生效。
    //    现象：叉掉小窗后画面消失，播放会话仍在，状态栏媒体通知可点开继续播。
    //    根因（顺序判据不可靠）：4038 用「退出小窗后有没有紧跟一次 `onResume`」区分
    //    「展开回全屏」与「叉掉」，并在 `onResume` 里清标记。真机上关闭小窗的过渡动画
    //    也会给一次瞬时 `onResume`（此时 `isInPictureInPictureMode` 已是 false），
    //    标记被提前清掉 ⇒ `onStop` 里的清理条件永远不成立，整段逻辑空转。
    //    改法：只判**终态**，不判回调顺序。
    //    ① `pipEntered`：进过小窗就置位，只在「判定为展开」或「会话已结束」时清掉；
    //    ② 收到退出小窗（或 `onStop` 发现已不在小窗态）时只登记 `pipExitPending`，
    //       延时 700ms 由 `settlePipExit()` 看活动最终停在哪：`RESUMED` = 展开（放行），
    //       否则 = 关掉（清理）。瞬时 `onResume` 影响不了这个判定；
    //    ③ `onDestroy` 兜底再判一次（有的 ROM 直接销毁活动，不给终态时间）；
    //    ④ `endPipSession()`：落续播位置（`stop` 之后 `time-pos` 读不到）→ 停播放 →
    //       **无条件** `endBackgroundPlayback()`（按 `serviceBound` 判会漏掉「已启动未绑定」）
    //       → 撤媒体会话 → `finish()`，等价于用户亲手退出播放页；
    //    ⑤ 息屏 / 被其他全屏应用盖住时仍在小窗态，判定直接放行，不误杀后台播放。
    // versionCode 4040（versionName 仍为 1.6.99，修复轮不涨名）：播放器网速读数长期偏低。
    //    现象：10 MB/s 的线路，读数常在 1~2 MB/s，有时只有几百 KB/s。
    //    两处原因叠加：
    //    ① 平滑器里「超过均值 4 倍 + 2MB/s 就按均值 ×2 参与」的尖峰钳制，对起播这种
    //       「几百 KB/s 跃到 10 MB/s」的真实上升等于每拍最多翻一倍 ⇒ 读数越追越远；
    //    ② 缓存填满后 mpv 主动停止下载，`cache-speed` 归零或只剩码率量级，平滑器把这个 0
    //       当真 ⇒ 读数随即掉到 0（「几百 KB/s」就是这么来的）。
    //    改法：
    //    ① 平滑器换成「中位数去尖峰（最近 3 拍）+ 非对称 EMA（涨 0.6 / 落 0.3）」，
    //       删掉按均值倍数封顶的规则 —— 持续高速在第 3 拍即被完整采纳，单拍毛刺被中位数夹掉；
    //    ② 口径改为「最近一次实测到的下载速度」：`cache-speed` 与
    //       「Δ `demuxer-cache-time` × `file-size/duration`」两条取大值。后者就是
    //       「按已缓存数据推算」，且不受 mpv 那个属性刷新时序的影响；
    //    ③ 两条都为 0 时看 `demuxer-cache-duration`：≥5 秒说明是缓存已满、不需要下载 ⇒
    //       `hold()` 保持读数；缓冲见底才是真的断流，才归零；
    //    ④ seek（位置跳 >3s、缓存末端后退 >1s）那一拍作废并重建基线，负增量不参与计算。
    // versionCode 4041（versionName 仍为 1.6.99，修复轮不涨名）：音量滑块被中央控件遮挡。
    //    现象：竖滑调音量时滑块浮层只看得见一部分，右侧压在中央那排控件下面，
    //    连播模式（中央那排更宽）时更明显。
    //    根因：控件层是 `ConstraintLayout`，**绘制顺序 = 子项声明顺序**；滑块先于中央
    //    控件声明，两者横向范围在竖屏下重叠 ⇒ 被后声明者覆盖。此版本
    //    `constraintlayout-compose`（1.1.1）不响应 `Modifier.zIndex`，改层级只能调顺序。
    //    改法：音量/亮度滑块移到 `ConstraintLayout` 最后一个子项，最后绘制，恒在控件之上。
    //    约束、位置、进出动画、驻留时长、手势判定全部未动。
    // versionCode 4042（versionName 仍为 1.6.99，修复轮不涨名）：4041 的滑块**完全不显示**。
    //    根因：滑块被留在控件层（`ConstraintLayout`）内部、只改了声明顺序 —— 该版本控件层
    //    在运行时不再为这两个后置子项上屏（`performLayout` 虽按 measurables 顺序 place，
    //    实际结果是不绘制）。方向没错（绘制顺序 = 组合顺序），错在把浮层留在控件层里。
    //    改法：滑块抽成 `ConstraintLayout` 的**兄弟**浮层 —— 组合在控件层之后、
    //    用 `Box(fillMaxSize)` + `Alignment.CenterStart/CenterEnd` 定位，位置用量换算等价
    //    （原 top=32/bottom=48 双锚居中 ⇒ 居中后上移 8dp）。控件层内不再有滑块节点，
    //    `createRefs()` 里对应的两个 ref 同时删除。
    // versionCode 4043（versionName 仍为 1.6.99，修复轮不涨名）：4042 的滑块轨道变**实心黑**。
    //    根因：`VerticalSlider` 的未填充轨道用 `colorScheme.background` 作底色 —— 深色/AMOLED 主题下
    //    该色为深色或纯黑，是不透明实色。此前滑块被控件层压住，未填充区没有完整露出，
    //    4042 抽成独立浮层后整条轨道完整可见，黑底才暴露。
    //    改法：未填充轨道改为 `onSurface` 10% 透明的玻璃底 —— 深色主题下是白色低透明度、
    //    浅色主题下是深色低透明度，两种主题都不会出现实心黑，1dp `outlineVariant` 描边保留，
    //    「空心」轮廓不丢。已填充段（`tertiary`）与溢出段（`errorContainer`）配色未动。
    // versionCode 4044（versionName 仍为 1.6.99，修复轮不涨名）：拖动进度条会弹出片尾「下一集」卡片。
    //    根因：片尾盯梢协程每 500ms 拿 mpv 的 `time-pos` 算「距片尾还剩几秒」，而拖动期间
    //    `time-pos` 只是**预览关键帧**的位置（节流下发的 seek 落点）—— 手一滑到结尾就被判成
    //    「马上播完」，于是「下一集」悬停卡与「下一个视频 N」胶囊在拖动过程中淡入/滑入。
    //    改法：盯梢这一拍先看 `scrubTargetSec`（拖动跟手覆盖，松手后到落点交还播放器读数为止
    //    都为非空）；非空即视为「读数不可信」，收起两张卡片并跳过这一拍，不取消连播、不置
    //    `autoplayCancelled`。另在 `scrubTo` 的 firstMove 先手收一次，避免等下一拍（≤500ms）
    //    才收导致卡片闪一下。卡片自身动画、出现时长、切集时机均未改动。
    // versionCode 4045（versionName 仍为 1.6.99，修复轮不涨名）：Emby 长时间连不上会**崩进程**。
    //    现场：`SocketTimeoutException ... after 15000ms`（`EmbyHttp` 重试 3 次、总耗时 82s）
    //    → 0.4s 后 `System.exit called, status: 0` → 系统重启进程。
    //    根因：抛异常的是**组合作用域**的协程（现场堆栈的 suppressed 上下文为
    //    `MotionDurationScaleImpl + BroadcastFrameClock + StandaloneCoroutine + AndroidUiDispatcher`，
    //    且带 kotlinx 的 `DiagnosticCoroutineContextException` —— 该标记只在「上下文里没有
    //    `CoroutineExceptionHandler`、只能上报给全局」时追加）。这类协程挂在 Recomposer 的效果作业下，
    //    没人 catch 就一路走到 `GlobalExceptionHandler` → 崩溃页 + `exitProcess(0)`。
    //    全工程「事件回调 / LaunchedEffect 里直接 await Emby」而未接异常的点有 20 余处，
    //    逐个补必然漏、新代码还会再写出来，所以在**构造 Recomposer 时**注入一个处理器：
    //    只吞 `IOException` 一族与 `EmbyApiException`（服务器应答了但状态码不对），
    //    其余异常原样抛出，崩溃页与上报语义不变。另把演员页两处直通的
    //    `loadPersonFavoriteState` / `loadPersonById` 自己接住（读不到红心只该灰着）。
    //    网络层重试次数、超时、UI 文案与任何业务逻辑均未改动。
    // versionCode 4046（versionName 仍为 1.6.99，功能轮但不动名）：Emby API 的协议策略可在设置里切换。
    //    Emby 默认入口是 `http://`（`EmbyServer.useHttps=false`），ALPN 只在 TLS 握手发生，
    //    所以明文永远不会协商 h2 —— 这一项的实际覆盖面是「HTTPS 反向代理 + 支持 h2 的服务端」。
    //    两档：自动（显式 `[HTTP_2, HTTP_1_1]`，与 OkHttp 默认一致）/ 仅 HTTP/1.1（排障用）。
    //    不提供 `H2_PRIOR_KNOWLEDGE`：它不能与 `HTTP_1_1` 并列，且要求服务端支持 h2c，
    //    服务端不支持时整条链路直接连不上。
    //    生效方式：五档客户端是进程级 lazy 单例，且被 `EmbyHttpCore.httpClient` /
    //    `EmbyImageLoader.client` / `EmbyDownloadManager.client` 三处字段固定持有，
    //    热重建既不彻底也会泄漏线程池 ⇒ 改为「改完重启生效」。
    //    另加协议读数（`resp.protocol` → StateFlow），设置页显示最近一次 API 请求实际用的协议；
    //    没有这个读数时用户在内网开「自动」看不出任何变化。播放链路不受影响（native 走 curl，无 h2）。
    // versionCode 4047（versionName 涨到 1.7.0，功能轮）：五项。
    //    1) 剪贴板加服：从分享文本解析地址 / 端口 / 账号 / 密码（标签优先、支持多线路），
    //       **先弹确认框**摆出解析结果并可编辑，用户点「登录并添加」才请求服务器；
    //       识别不到地址时只提示、不写库。备用线路在登录成功后登记为备用入口。
    //    2) 客户端身份：`EmbyUserAgent` 统一提供 User-Agent 与 `X-Emby-Authorization` 的
    //       Client / Version（两处必须同源），预设含网页端与常见播放器名，也可填整段自定义
    //       （支持 `[MODEL]` / `[SDK]` 占位符）。`STREAM_USER_AGENT` 改为动态读取，
    //       探测与拉流自动同源；改完下一次请求即生效，不需要重启。
    //    3) 解码器徽章单击在「自动 → HW+ → HW → SW」之间循环并即时下发到 mpv，
    //       `HW+` 同步 `vo=mediacodec_embed`（只改 hwdec 会静默退化成回拷）；
    //       长按仍打开完整面板（循环未收录 `AutoCopy` 等档位）。老用户的控件 CSV 一次性补入徽章。
    //    4) 外挂播放器不再直接拿到带 `api_key` 的直链：改由本机回环服务发放一次性票据
    //       （`http://127.0.0.1:<port>/s/<token>/<文件名>`，6 小时过期），鉴权头与 UA 由代理补；
    //       `Range` 与 `Content-Range` 原样转发，否则能播不能拖。STRM 直链分支不变。
    //    5) 收藏页影片 tab 增加媒体库筛选条：条件下推服务端 `ParentId`（不做本地过滤，
    //       否则分页切分与总数都不对）；换库时按新口径重拉首页并回顶。
    // versionCode 4048（versionName 仍为 1.7.0，修复轮不涨名）：收藏页切库回顶修复。
    //    换库回顶信号原来直接挂在 favoriteLibraryId 上，点选那一帧就发出、作用在旧列表；
    //    随后 loadMovies(force=true) 异步回填，LazyGrid 按 item key 把视口锚回原位置，
    //    表现为「切了库却停在中段」。改成数据落地后才 +1 的 libraryScrollTick。
    // versionCode 4049（versionName 仍为 1.7.0，修复轮不涨名）：解码徽章四档循环修复。
    //    徽章档位原来取 hwdec-current（协商后的实际生效值），它没有 auto 档，导致 Auto
    //    与零拷贝 HW+ 一按下就弹回 HW，循环退化成 HW↔SW。改取 hwdec（用户设置值，
    //    四档齐全，且与 DecoderSwitcher.apply 写入同一属性）。
    // versionCode 4050（versionName 仍为 1.7.0，修复轮不涨名）：拖动松手落点与退场竞态。
    //    1) 松手落点：预览 seek 走 absolute+keyframes，落点吸在目标之前的关键帧；旧逻辑
    //       把「预览已发过同一目标」当成收尾完成，画面停在关键帧上，scrubTargetSec 等不到
    //       读数追上，超时清空时进度条跳回旧位置。改为松手一律 exact 帧精确寻帧；起手
    //       基准改取 scrubTargetSec → precisePosition → time-pos，同一位置连续拖动不再
    //       算回旧位置。
    //    2) 退场竞态：切 tab / 切页 / 页面弹出瞬间 scope.launch 抛出的
    //       LeftCompositionCancellationException 会直达崩溃页。ComposeCoroutineGuard 按
    //       类名+文案沿 cause 链判定后当取消吞掉（其他异常照旧抛），收藏页批量操作与
    //       刷新改经 launchGuarded 就地兜底。
    // versionCode 4051（versionName 仍为 1.7.0，重构轮不涨名）：设置页内核入口整理。
    //    1) 删除主设置页独立的「GSY 播放器」入口，GSY 配置改从「播放内核设置」页
    //       的 GSY 卡片进入；播放器设置页里的 GSY 跳转项保留。
    //    2) 「默认播放内核」从 GSY 设置页移到「播放内核设置」页顶部卡片下方，
    //       搜索索引落点同步改到该页。
    //    3) 三张内核卡片等高：「默认」一行改为始终占位、未选中用透明色。
    //    4) README 重写为工程化结构，突出核心优势，功能清单按代码核对补全。
    // versionCode 4052（versionName 仍为 1.7.0，修复轮不涨名）：长按菜单误触发背景模糊。
    //    长按卡片弹出菜单时 onLongPress 在抬手前抢焦点，隐私遮挡控制器只放行「刚抬手
    //    350ms 内」的失焦，长按被误判成任务切换，整个画布被 RenderEffect 高斯模糊。
    //    给 Session 加 pressing，触摸按下/抬起/取消维护；失焦判定中「手指仍按在本
    //    窗口且非底部手势区」直接忽略。真实切后台仍走生命周期与手势区判定，不受影响。
    // versionCode 4053（versionName 仍为 1.7.0，修复轮不涨名）：
    //    1) mpv 网速误算：demuxer-cache-time 是**绝对媒体时间**，seek 后整段前移，
    //       按「Δ缓存末端 × 码率 / Δt」换算会把重填缓存算成几百 MB/s。改为拖动与
    //       松手静默期内只 rebase + 保持读数，并用「位置漂移 vs 经过时间」识别 seek；
    //       换算通道再加一道最大重填倍率上限，异常样本直接丢弃。
    //    2) 切集后「不喜欢」红心滞留：mpv 侧原来只靠播放进度 10s 轮询去绑当前条目，
    //       切集后最多 10 秒还显示上一集的状态。改为 loadPlaylistItemInternal 里
    //       换完 playlistIndex 就当场 bind（同 key 幂等，轮询那条保留）。
    // versionCode 4054（versionName 1.7.1，功能轮）：可选应用字体，按需下载。
    //    字体不进 APK（一款中文全字库 8~17 MB，装四款抵得上半个安装包），改为在
    //    「设置 → 外观 → 字体」里选中时从发布资产下载到 files/fonts，落地校验字体
    //    魔数后再切全局 Typography；删除只删文件、偏好回落系统字体。清单含思源黑体
    //    （简/日）、MiSans、OPPO Sans，日文单独一款解决中日汉字字形混排。
    // versionCode 4055（versionName 仍为 1.7.1）：字体清单扩充 + 支持第三方直链。
    //    1) 新增霞鹜新晰黑（7.5 MB，最轻的中文字体）、霞鹜文楷 GB（楷体）、思源宋体
    //       （Noto Serif SC 可变字体，清单里唯一衬线，长段简介更好读）。
    //    2) AppFontAsset 增加 url：非空的字体直接从作者发布页取，不进本项目发布资产，
    //       社区字体跟着作者发版比我们转发副本更不容易过期。地址优先级
    //       自填镜像 > 字体自带直链 > 本项目 fonts 资产。
    // versionCode 4056（versionName 1.7.1，版本号纠正）：4054 与 4055 误把 versionName
    //    从 1.7.0 直接进位到 1.8.0。约定是**末段 +1**（1.7.0 → 1.7.1 → … → 1.7.99
    //    才进 1.8.0），versionCode 每个包 +1 且不跳。此处把名字改回 1.7.1，并递增
    //    versionCode，避免「同 versionCode 两个 versionName」。
    // versionCode 4057（versionName 仍为 1.7.1，修复轮不涨名）：底部抽屉键盘跳动。
    //    现象：刮削元数据抽屉里输入法弹起后切到另一个输入框，整张抽屉跳到另一个高度。
    //    根因：ModalBottomSheet 窗口根已 imePadding()，内容默认 contentWindowInsets
    //    （safeDrawing）又含 IME ⇒ 键盘高度扣两次，内容可用高度随键盘布局变化；而
    //    draggableAnchors 每帧按 fullHeight − sheetHeight 重算锚点且直接吸附、无过渡。
    //    修法：新增 ui/utils/SheetIme.kt，键盘可见时内容内边距只留顶部并撑满可用高度
    //    （锚点恒为 0），键盘收起沿用 M3 原口径。已接入 EmbyActionSheet / CineSheetFrame /
    //    网络连接表单 / 链接播放 / 媒体库筛选 / 字幕实验室（时间线与选片）/ 网络字幕面板。
    // versionCode 4058（versionName 仍为 1.7.1，修复轮不涨名）：4057 的做法没解决问题 ——
    //    只要位置还由 M3 的 DraggableAnchors 决定，IME 尺寸一变就会吸附，「点了没反应」
    //    正是吸附落在按下与抬起之间把 click 判成移动取消。改为项目自己的 FormSheet：
    //    全屏 Dialog（decorFitsSystemWindows=false ⇒ 系统不再 resize/pan），抽屉贴底、
    //    高度由内容决定，键盘只体现为一次 200ms 过渡的底部内边距，位置由布局连续求解，
    //    没有任何锚点与吸附；拖拽关闭只挂在顶部拖拽条上，不与内容滚动抢手势。
    // versionCode 4059（versionName 仍为 1.7.1，修复轮不涨名）：FormSheet 拖拽条水平居中。
    //    4058 把 dragHandle 放进 fillMaxWidth() 的 Box 却没给对齐方式，默认那条 32dp 的
    //    BottomSheetDefaults.DragHandle 就贴到了左边；M3 自己是在 DragHandleWithTooltip 里
    //    用 Box(fillMaxWidth(), contentAlignment = Center) 居中的，补回这一层即可。
    //    Cine 自绘拖拽条本身 fillMaxWidth + 内部居中，不受影响。
    // versionCode 4060（versionName 仍为 1.7.1，修复轮不涨名）：FormSheet 底部缝隙与键盘回落。
    //    1) 4059 把 max(键盘, 导航栏) 当外层底部内边距，抽屉表面就停在导航栏上方，
    //       底下漏出一条能看到遮罩后内容的缝。改为表面一路铺到窗口底，inset 只打在
    //       表面内部的内容上 —— 键盘收起时留导航栏，弹起时由外层抬升，任何时候都没有缝。
    //    2) 4059 自己造了 200ms 的 inset 过渡，与系统键盘动画各跑一套：键盘已经落完，
    //       内边距还在慢慢追，看起来就是抽屉「从上面掉下来」。改为整个抽屉吃 imePadding()
    //       （与 M3 自己的 Box(fillMaxSize().imePadding()) 同口径），IME inset 由系统逐帧
    //       下发，天然同步；内容侧只再让开导航栏，避免同一块键盘被扣两次。
    // versionName 1.7.2 / versionCode 4061（功能轮，末段 +1）：网络位置显示项目数。
    //    1) 目录页：类型筛选 / 排序那一行的右侧显示当前目录的项目数。数值取**过滤后**的
    //       条数（类型筛选 + 搜索词都已生效），被收窄时写成「12 / 348 项」—— 只给一个
    //       小数字会被当成「这个文件夹只有 12 个 / 没加载全」。
    //    2) 网络页：收藏的目录、网络位置、搜索结果三个段落标题追加条目数。搜索态取命中数
    //       （visibleConnections.size），不是连接总数，否则标题与数字自相矛盾。
    //    计数全部落在页面固定区（筛选条 / 段落标题），不随列表滚动消失。
    // versionCode 4062（versionName 仍为 1.7.2，修复轮不涨名）：列表从详情页返回后丢滚动位置。
    //    媒体库页、收藏页（影片 tab）、播放历史页三条列表点进详情再返回都会落在顶部：
    //    nav3 的 NavDisplay 只组合栈顶 entry，返回后本页是全新组合，而 rememberLazyGridState /
    //    rememberLazyListState 的初始下标（以及 saveable 恢复出来的下标）只在**首次 measure
    //    时列表已有条目**才作数 —— 首帧为空就被夹到 0，数据回来也不会自己回到原位。
    //    1) 媒体库：新增 EmbyListMemory.ListScrollMemory，滚动位置与条目缓存分桶解耦
    //       （EmbyLibraryCache 上限 16，翻几个目录就可能把桶挤掉），数据落位后显式
    //       scrollToItem 一次；「文件夹最新添加时间」那一档的异步落位回顶在返回这一趟让位。
    //    2) 收藏页：以 EmbyFacetMemory 票据快照恢复已加载页 + 位置（续页游标一起），
    //       首帧即有内容，不闪骨架、不重拉；快照按 server / tab / 排序 / 库筛选校验。
    //    3) 播放历史：改用 EmbyHistoryMemory 存「继续观看 + 已加载页 + 位置」，
    //       顶部横排与列表一起恢复，避免两段高度不一致把接回的坐标弄错。
    // versionName 1.7.3 / versionCode 4063（体验轮，末段 +1）：页面推拉转场放慢。
    //    用户反馈「动画太快看不清推拉过程」。原参数为进入 200ms（延迟 40ms 起跑）、
    //    退出 160ms、位移 14%，缓动 LinearOutSlowInEasing 起步即满速 —— 一帧跨掉大半位移。
    //    现在进入 320ms（无延迟）、退出 300ms、位移 18%（约 70dp），进入改 FastOutSlowIn
    //    （起止都有减速段），退出仍用 LinearOutSlowIn（前期淡得快、尽早让位）。
    //    预测性返回单独取 220ms：那是跟手的收尾，不该跟着变慢。改的仍只有
    //    ui/utils/ScreenTransition.kt 一处，NavDisplay 与底部页签同时生效。
    // versionName 1.7.4 / versionCode 4064（界面轮，末段 +1）：重做「关于」页身份卡。
    //    上一版把四套视觉语言叠在同一张卡里（会呼吸的径向渐变 + 描边玻璃按钮 + hairline
    //    状态行 + 卡内再嵌一块同款玻璃面板），且底色写死绿系、刻意不跟随主题 —— 一屏之内
    //    抓眼，但切进切出像另一个应用，深色下与纯黑同屏边界发脏，常驻光斑也让人误以为在加载。
    //    现在按「身份层 / 行为层 / 信息层」拆开，每层只用一种语言：
    //      ① 身份卡：主题容器色 + 右上角主色 10%（深色 16%）辉光 + 顶部柔光 + 1dp 发丝边，
    //         全部画在同一个节点上（不再有嵌套矩形导致的圆角错位）；光**不随时间移动**。
    //         字阶三级：宽字距品牌词标 / 应用名 / 版本与构建类型两枚胶囊（一实一虚）。
    //      ② 行为卡：四个入口回到 PreferenceCard 标准行，右侧「值」=状态型动作（检查更新、
    //         联系开发者），右侧「箭头」=跳转型动作（开源许可、GitHub），用一种形态替代
    //         原来的「两颗玻璃按钮 + 两条状态行 + 一条胶囊」。
    //      ③ 信息卡：设备信息独立成普通卡，分组小标题弱色提示、键值两列对齐，复制动作收进
    //         段标题右侧（整卡可点最容易误触）。
    //    颜色全部取自 colorScheme，主色只以低透明度辉光出现 —— 换主题/深浅/AMOLED 都自洽。
    // versionName 1.7.5 / versionCode 4065（界面轮，末段 +1）：关于页中文名与英文名并排。
    //    原先英文名是中文名上方的一行宽字距词标（labelSmall + 2.4sp、全大写），上下两行
    //    各说各话。现在合并成一行「中文名 + 英文名」字标锁排：中文 headlineSmall Bold（字距
    //    -0.4sp）为主字，英文 titleMedium Medium（原始大小写）跟在后面 7dp，用
    //    **基线对齐**（alignByBaseline）—— 字号不同时只有基线能真正齐平，居中对齐会让
    //    英文浮起一两个像素。英文回归原始大小写：与中文并排时全大写会变成第二个主字。
    // versionName 1.7.6 / versionCode 4066（功能轮，末段 +1）：mpv 网速读数前显示链路图标。
    //    原来只有「↓ 12.3 MB/s」，用户看到数字才追问「这是在用流量吗」，而这个判断恰恰在
    //    蜂窝下最要紧。现在读数前加一枚 14dp 链路图标（Wi-Fi / 蜂窝 / 网线 / VPN），
    //    由新增的 NetworkTransportMonitor 读**系统当前默认网络**的传输类型 —— 不是按 URL
    //    猜协议：同一地址在家走 Wi-Fi、路上走蜂窝，图标跟着变。判定顺序「先物理后虚拟」，
    //    开了 VPN 而系统透出底层链路时仍显示 Wi-Fi/蜂窝（这才是用户想知道的）。
    //    图标画两遍（黑色 45% 偏下 1dp + 正常色）补投影，与旁边文字的投影口径一致；
    //    链路取不到（NONE/OTHER）时不画图标，猜一个比不显示更糟。
    // 1.7.7 / 4067 —— 播放器「系统返回二次确认」。
    //    首次系统返回不退出：震动 + Toast 提示，仅在时间窗口内第二次返回才结束播放。
    //    只挂在 `PlayerActivity` 的系统返回分发器上，页面内左上角返回按钮仍是一次退出；
    //    抽屉 / 面板先关、自动画中画先收小窗，这两种都不消耗确认次数。
    //    开关与时间窗口（1.5 / 2 / 3 秒）在「播放器设置 → 返回二次确认」。
    // 1.7.8 / 4068 —— 随机起播的「正在打开」遮罩改成整窗阻塞层。
    //    以前是页面内容区的 Box：只盖得住网格，工具栏（随机播放就在里面）/ 顶栏 / 底部页签
    //    仍可点；而且随机播放走的是 fire-and-forget 起播，`finally` 在挂起之前就撤了遮罩，
    //    用户对着空列表干等到播放器「突然」弹出来。现在改成独立窗口的 BusyOverlay + 等宿主
    //    ON_STOP 才撤层，遮罩消失与播放器上屏是同一瞬间。
    // 1.7.9 / 4069 —— 桌面小组件重做：一组会自己动的卡片。
    //    「继续观看」从 3 条固定行改成 4 条两页、6.5 秒淡入淡出翻页，行内补上集号与
    //    剩余时长，右上角标出进度来自哪台服务器；退出播放器时主动刷一次，不必等
    //    系统那 30 分钟的周期。新增「随机发现」（每次刷新重抽四部，右上角「换一张」
    //    立刻重抽）与「媒体库概览」（电影 / 剧集 / 收藏计数 + 最近添加）。
    //    翻页由宿主进程里的 ViewFlipper 自己完成 —— 不订闹钟、不唤醒我们的进程，
    //    动起来但不耗电；内容不足一页时停在第 1 页（`setAutoStart` 没有
    //    `@RemotableViewMethod`，下发会抛 ActionException，改用 setFlipInterval 推到极大）。
    //    三块组件共用 widget/WidgetSupport 的取数、缩图与跳转口径。
    // 4070（修复轮，versionName 仍为 1.7.9）：小组件「添加时提示无法添加微件」。
    //    根因不在清单也不在 Provider：三个 widget 布局用 `<View>` 做分割线与弹性占位，而
    //    `android.view.View` 没有 `@RemoteView` 注解 —— RemoteViews 的 inflater 只放行带注解的类，
    //    inflate 阶段直接抛 InflateException，桌面据此判定组件加载失败、拒绝添加。
    //    改用无文字的 TextView 做同样的活；顺带把三个 receiver 的 exported 放成 true
    //    （定制桌面对 provider 可达性的判断不一致）、去掉只有 Android 12+ 认的 targetCell 尺寸。
    // 4071（修复轮，versionName 仍为 1.7.9）：小组件点击只打开首页，不带页面参数。
    //    改为按点击位置落到各自的目标页：继续观看的行、随机发现的卡片、概览的「电影 /
    //    剧集 / 收藏 / 最近添加」分别进详情页、媒体库页、收藏页签与那条内容的详情。
    //    Intent 只带 Id 与标题（目标页自己重新拉数据，不会显示过期快照）；导航在
    //    MainActivity 解析 extras 后交给 nav3 压栈，热启动走 onNewIntent 同一套解析。
    //    PendingIntent 的 requestCode 按小组件分号段 —— 它不比较 extras，撞号会互相覆盖。
    // versionName 1.7.10 / 4072（功能轮，末段 +1）：控件收起时的迷你播放进度条（可拖动）。
    //    控件收起后屏幕上只剩左下角的上一条 / 下一条悬浮按钮，播到哪儿了完全看不到 ——
    //    点一下屏幕呼出控制条、看一眼、再等它收起，三次操作只为读一个进度。现在在屏幕
    //    最底边画一条 2dp 的进度线：控制条收起、未锁屏、无弹窗、时长已知时才出现，
    //    与悬浮按钮同层但**不依赖队列**（单文件播放时按钮不显示，那时最需要它）。
    //    线上方 28dp 是透明热区，横向拖动即可直接改进度，拖动时线加粗，并在屏幕中部偏上
    //    显示当前时间与总时长（贴底会被手背挡、跟手左右乱飘，所以固定位置）；
    //    seek 口径与底部 seekbar 完全一致：beginSeekPause → scrubTo → commitScrubSeek → endSeekPause。
    //    ⚠️ 拖动必须 change.consume()：否则下层横向快进手势会再读一遍，两边同时改进度。
    //    底边没有位移的一按一抬仍按单击处理（唤出控件），拖动消费后 tap 检测会自动取消。
    //    配色用主色系的低饱和藕紫（已播实色 / 未播同色相 20%），不用纯白：白线在亮画面
    //    上发光、暗画面上像划痕，单色相明暗差更耐看。播放器叠加层不吃 MaterialTheme，
    //    颜色写死在 PlayerMiniProgressLine 里。
    //    设置项「播放器设置 → 迷你播放进度条」默认开启（show_mini_progress_line）；
    //    关掉后连底边 28dp 热区一起撤掉，避免「看不见却能拖」。
    //    ⚠️ 本版尚未发布，故沿用 4072 不另起新号：1.7.10 一次性带走这条进度线的全部形态。
    // versionName 1.7.11 / 4073（功能轮，末段 +1）：迷你进度条支持点按定位。
    //    1.7.10 只做了拖动与单击唤出控件，用户「点一下底边」实际什么都不跳 —— 而控件
    //    收起时这条线就是进度界面本身，「点哪儿跳哪儿」才是它该有的语义。
    //    单击与拖动共用同一套 seek 口径（beginSeekPause → scrubTo → commitScrubSeek →
    //    endSeekPause），只是四步在同一个 tap 事件里同步跑完，点完即帧精确落点。
    //    单击后在中部时间胶囊停留约 1.1s 作为落点反馈；不再顺手唤出控制条 ——
    //    控制条展开时本组件整体不显示，那时底边单击仍由 GestureHandler 收起控制条。
    //    ⚠️ 连点同一位置时浮点值不变，提示停留计时用序号做 key，否则第二次点不会续期。
    // 4074（1.7.11 同轮追加，功能）：演员 / 导演作品页补「中文字幕」丝带。
    //    媒体库卡片左上角那条丝带由「标记配置 + 路径命中 + 角标显示范围」三层判出来，
    //    作品页当初没接这一层，同一个条目在媒体库里带丝带、点进演员页就没了。
    //    现在两处走同一套判定；差别只在**归属库**：作品页是跨库集合，没有「当前库」，
    //    逐条按条目的 ParentId 认库，认不出（单集挂在季下、服务端给的是目录）就按
    //    ChineseSubtitleBadgeScope 的「认不出就放行」处理，避免拿季 Id 比勾选集合而误伤。
    //    判定结果按网格 key（Id ?: Name）预先算成集合，卡片侧只做一次查表。
    // 4075（1.7.11 同轮追加，重构）：中文字幕丝带的判定收成一个共用入口。
    //    丝带要同时满足「标记命中路径」「条目所在库在显示范围内」两件事，这两件散在
    //    ChineseSubtitleMarks / ChineseSubtitleFilter / ChineseSubtitleBadgeScope /
    //    EmbyClient.libraryNameIndex 四处；每多接一个页面就多一份复制，漏一环就出现
    //    「同一部片在媒体库有丝带、进别的页就没有」。现在统一为
    //    components.rememberChineseSubtitleRibbonIndex(items, server)：
    //    - 逐条按条目 ParentId 认库，认不出（季 Id / 普通目录）就放行；
    //    - 跨服务器集合（聚合库 / 聚合搜索）传 null，只按路径判；
    //    - 结果按 Id ?: Name 落地成集合，卡片侧只查表。
    //    接入：演员作品、收藏、类型/标签条目、发现页（相似推荐 + 连播网格）、
    //    聚合库、聚合搜索。直播频道不接 —— 频道没有字幕文件，路径是流地址，判定恒空。
    //  ── 4076（修复轮不涨名，versionName 仍为 1.7.11）──────────────────────
    //     视界流「横滑调进度拖到片尾会当场翻到下一条」。
    //     根因：两个内核的播完判据都只看**结果**——ExoPlayer 看位置是否到
    //     `duration - 500ms`，mpv 看 `eof-reached`——而 seek 到片尾会让两者立刻
    //     成立；拖动中每 120ms 就下发一次预览 seek，于是手指还没松开，250ms 心跳
    //     已经调 onPlaybackEnded，Pager 就在指头底下滚走了。
    //     修法：新增 feed/FeedEndGuard.kt，两道判据同时成立才允许自动切：
    //     ① 最后一跳的落点不在片尾区间（min(1 秒, 时长/10)）——这条专为 mpv 补：
    //        它按 absolute+keyframes 落地，拖到片尾会停在最后一个关键帧上，后面
    //        还剩小半个 GOP 真的会播出去，只靠 ② 挡不住；
    //     ② 自上次跳转以来播放头真实推进 ≥1 秒（单拍增量 1~2000ms 才累加，
    //        回退 / 大跳变一律清零）——顺带把「seekTo(0) 后状态异步复位」
    //        那一拍的误判一起治了。
    //     接线：视界流四处 seek（手势预览 / 手势松手 / 底部滑块预览 / 滑块松手）
    //     收敛到 applySeek() 记账；tick() 与 tickMpv() 各 observe 一次；换页
    //     reset()。落点在片尾松手时提示「已到片尾，上滑看下一条」。
    //     主播放器（PlayerActivity.handleEndOfFile）同一机制仍在，本轮未改 ——
    //     那里是显式「自动下一集」设置 + 片尾倒计时卡片，语义不同。
    // versionName 1.7.12 / 4077（功能轮，末段 +1）：第三方能力换供应商 —— 腾讯 Bugly 换成
    //     友盟三件套（U-App 统计 / U-APM 性能 / U-Push 推送）。依赖仍只打进 standard / playstore，
    //     fdroid 不含任何上报 SDK；接入层改走反射（`UmengReporter`），初始化照旧在同意隐私政策
    //     之后执行。隐私政策升到 1.1 并改写第三方 SDK 章节，老用户下次启动需要重新确认。
    // versionName 1.7.13 / 4078（功能轮，末段 +1）：新增「生成卡片」——把当前媒体排成一张
    //     信息图，可保存到系统相册。十一套版式按画布比例与排版结构区分（满版海报 / 电影票 /
    //     胶片 / 杂志 / 极简 / 终端 / 黑胶 / 竖屏 / 拼贴 / 榜单 / 拍立得），版式由
    //     `CineCardRenderer` 直接画进 Bitmap（预览即成品，导出不随屏幕密度变）。面板带封面
    //     模糊开关；入口挂在详情页「更多」与媒体库长按共用的动作面板里。
    //     versionCode 4079：同版本重建 —— 入口从维护组（首屏外，需滚动）上移到「播放」组，
    //     4078 那个包未发布，直接作废。
    // versionName 1.7.14 / 4080（功能轮，末段 +1）：生成卡片补齐经典 UI —— 1.7.13 只接了
    //     Cine 那套界面，经典界面的详情页「更多」与媒体库长按菜单都没有入口。本轮：
    //     ① 经典长按菜单加「生成卡片」（排第 3 项，首屏可见）；② 详情页「更多」加同名入口；
    //     ③ 新增 `ui/browser/emby/card/EmbyCardComposerSheet`：与 Cine 共用同一个渲染器，
    //        外壳换成 Material 抽屉（经典页面不在 CineTheme 子树里，硬塞会取不到主题）；
    //     ④ 两套面板的封面改按导出尺寸重新拼地址（1080 / 1600），此前用的是列表缩略图
    //        （420 宽），1080 宽的成品等于放大糊图。
    // versionName 1.7.15 / 4081（界面轮，末段 +1）：生成卡片的模板阵容整体换成 jdb 风格 ——
    //     原有十一套换成十套（海报 / 电影票 / 毛玻璃 / 午夜 / 纸感 / 大字 / 粗野 / 窗口 /
    //     推文·亮 / 推文·暗），按画布比例与信息层级重排。版式坐标不再写死中段，改为
    //     「从底部往上推」与「由内容倒推分区」，长片名不再叠字；场景图统一走裁切铺满或
    //     主色渐变；新增星级行。两套界面共用同一渲染器，外壳不变。
    // versionName 1.7.16 / 4082（体验轮，末段 +1）：卡片补齐参考版式的共有元素 ——
    //     番号独立成行、星级与分数同排、类型标签胶囊、右下品牌水印。
    //     封面槽改为「比例接近才裁切铺满，否则整张 contain 居中」，竖版海报不再被切到认不出；
    //     推文卡图位收成近方形。标题改为四级字号阶梯：先缩字尽量整句放下，放不下才两行省略号。
    // versionName 1.7.17 / 4083（体验轮，末段 +1）：生成卡片按真机反馈补细节 ——
    //     ① 预览区支持左右横滑切换模板；② 封面优先取 Emby fanart 横版图，横条图位不再切到认不出；
    //     ③ 午夜 / 粗野 / 推文模板补演员头像与名称，更多模板显示评分星级，大字模板演员显示姓名；
    //     ④ 模糊封面说明改为「部分封面尺度较大，分享前请留意」。
    // versionName 1.7.18 / 4084（修复轮，末段 +1）：1.7.17 两处硬伤返工 ——
    //     ① 封面按图框比例选图（coverFor）：竖框用竖版 Primary、横框才用 fanart。
    //        1.7.17 把所有图位都换成横 fanart，竖框只能 contain 居中、上下留白，等于没法看；
    //     ② 横滑一次手势只切一档、到头停住不回卷。旧逻辑按位移算多档且首尾回卷，
    //        从第一张左滑会直接绕到第十张，下标乱跳。
    // versionName 1.7.19 / 4085（修复轮，末段 +1）：STRM 播放串台修复 ——
    //     ① resolveStrmDirectUnconditional 收紧准入：只有条目自身 Path 明确是 .strm
    //        才走 STRM 直链；旧逻辑对 Path 为空/空白的普通媒体放行，把 PlaybackInfo
    //        的 Path 当直链覆盖 /Videos/{id}/stream，表现为播过 STRM 库后普通库播什么都串台。
    //        单条播放、随机播放、多版本/分集队列共用此函数，一处收紧全部覆盖。
    //     ② launchSingle 加 emby_single_launch 标记，PlayerActivity.onNewIntent 据此
    //        清空上一场残留的 playlist / ItemId 平行数组，避免 singleTask 复用时串台。
    // versionCode 4086（修复轮，不涨名，versionName 仍为 1.7.19）：播放器「下一集」图标
    //     切集后立刻拖进度条会重播一次滑入动画。SkipEpisodeIcon 记住已播过的 pressTick，
    //     只有 tick 变大才算一次新点击，控件重建带入的旧值不再误触发。
    // versionName 1.7.20 / 4087（功能轮，末段 +1）：视界流控制栏新增队列级播放内核切换 ——
    //     单击在 自动 → mpv → 内置（Media3）之间循环；选定后本队列后续视频固定走该
    //     内核并禁用自动回退链（不再每条视频都重新试一遍软解 / 换内核）。
    // versionName 1.7.21 / 4088（功能轮，末段 +1）：统一页面状态留存（跨压栈 / 返回）——
    //     新增路由级状态仓库（RouteStateKeep）：导航层给每个 NavEntry 下发独立仓库，
    //     页面状态 / Lazy 列表与网格位置按路由留存，返回时等首帧真实数据落位再接回；
    //     路由出栈即清理，只活在进程内存，不占 saved state 预算。
    // versionCode 4089（修复轮，不涨名，versionName 仍为 1.7.21）：进度条已缓存区间
    //     与圆角不一致修复 —— 缓存段原先按独立矩形绘制，仅端点恰好贴边才加圆角，
    //     缓存末端距最右端还差几像素时会把轨道右侧圆头盖成直角。现改为每段先与整条
    //     胶囊外轮廓求交再绘制，缓存段始终受圆角边界约束，到达终点保持原有圆角。
    // versionName 1.7.22 / 4090（功能轮，末段 +1）：照片浏览器加载动画换成
    //     res/raw/photo_loading.gif（600×400，3:2）。GIF 放 raw 不做密度缩放，显示宽度
    //     按原始像素宽度换算 dp 封顶（只缩不放，高分屏清晰、3:2 不变形）；API 28+ 走
    //     ImageDecoder → AnimatedImageDrawable 后台解码 + 硬件合成无限循环，API 26~27
    //     走 Movie 兜底（IO 解码 + withFrameNanos 帧时钟 + Canvas 等比绘制），解码均不占主线程。
    // versionCode 4091（修复轮，不涨名，versionName 仍为 1.7.22）：上一轮误改在照片库
    //     网格页的圆环加载态（用户说的是大图加载时的「空心圆角矩形」骨架占位）——
    //     现把 EmbyPhotoPageImage / NetworkPhotoPageImage 的 Loading 分支（4:3 圆角
    //     shimmer 骨架块 + 细进度条）换成 PhotoLoadingGif，网格页恢复原 AppLoadingIndicator。
    // versionCode 4092（修复轮，不涨名，versionName 仍为 1.7.22）：加载 GIF 体验修复 ——
    //     ① GIF 加 12dp 圆角矩形裁切；② 下方恢复原有 LinearProgressIndicator；
    //     ③ 弃用 AndroidView+ImageView 改为 Compose Canvas 自绘：AnimatedImageDrawable
    //        通过 Drawable.Callback→tick 驱动重绘（不再因视图可见性变化停播/黑屏），
    //        API 28+ 用 ByteBuffer 解码、26~27 用 Movie.decodeByteArray + withFrameNanos 帧时钟；
    //     ④ Loading 与 Empty 都显示加载态（避免请求刚发出时闪黑帧）。
    // versionCode 4093（修复轮，不涨名，versionName 仍为 1.7.22）：加载图进程级内存缓存 ——
    //     原先每次进入加载态都重新读 raw + 重新解码，Loading 态很短时解码来不及 ⇒ 偶发
    //     「不显示 loading 图」。改为 PhotoLoadingGifCache 单例只解码一次、结果常驻内存
    //     （Drawable/Movie 为 Compose State，解码完成自动触发重组），后续加载态首帧即有图；
    //     解码在缓存自己的协程里跑不随页面销毁取消；AnimatedImageDrawable 用引用计数
    //     retain/release 管理 start/stop，多加载态共享同一实例。
    // versionName 1.7.23 / 4094（功能轮，末段 +1）：mpv 内核播放器右上角新增片源 HDR 格式徽标 ——
    //     新增独立 HDRFormat 枚举与 HDRFormatDetector（监听 video-params/gamma、colormatrix、
    //     scene-max-* / scene-avg、vid），按 Dolby Vision > HLG > HDR10+ > HDR10 > SDR 判定，
    //     结果经 StateFlow 通知 HDRFormatBadge；SDR / UNKNOWN 不显示，仅 mpv 内核生效。
    // versionCode 4095（修复轮，不涨名，versionName 仍为 1.7.23）：HDR 徽标位置调整 ——
    //     竖屏从顶栏下方挪到标题右侧同一行（长标题只压自己跑马灯，不挤掉徽章），
    //     横屏从右上按钮簇下方挪到与按钮簇同一行、排在按钮左侧。
    // versionName 1.7.24 / 4096（功能轮，末段 +1）：视界流播放器新增片源 HDR 格式徽标 ——
    //     混合内核两条路径都接：内置 Media3 ExoPlayer 走 Format.colorInfo / DV codec 识别
    //     （无 HDR10+ 动态元数据，PQ 非 DV 降级 HDR10）；mpv 兜底路径经 FeedHdrFormatDetector
    //     监听同一套 mpv 属性。结果写入 FeedViewModel.hdrFormat，FeedScreen 顶栏标题右侧
    //     复用 HDRFormatBadge，随控件显隐，SDR / UNKNOWN 不占位。
    // versionName 1.7.25 / 4097（功能轮，末段 +1）：移动数据网络播放提醒 ——
    //     NetworkTransportMonitor == CELLULAR 且片源为远程 http(s) 流时，起播前弹三按钮框
    //     （继续播放 / 取消播放 / 不再提示）；设置页「播放器 → 常规」新增总开关，
    //     「不再提示」写同一个偏好键。覆盖 mpv / GSY / VLC / 视界流四个播放入口。
    // versionName 1.7.25 / 4098（修包轮，不涨名）：移动数据提醒补「内网地址」提示 ——
    //     片源主机是 RFC1918 / 回环 / .local 等内网地址时，提醒弹窗与 mpv 40s 起播看门狗
    //     卡片都会注明「移动数据网络下通常无法访问，可能一直加载」，不再让用户对着
    //     无限转圈猜原因（LAN IP 在蜂窝网络下本来就路由不到）。
    versionCode = 4098
    versionName = "1.7.25"

    vectorDrawables {
      useSupportLibrary = true
    }

    buildConfigField("String", "GIT_SHA", "\"${getCommitSha()}\"")
    buildConfigField("int", "GIT_COUNT", getCommitCount())

    // ── dandanplay 开放平台凭证（可选，**刻意不硬编码**）──
    // 为什么走 local.properties 而不是写死：
    //   官方文档明确不建议在客户端硬编码 AppSecret（源码一开源就等于公开）。
    //   所以这里是「构建期从本机文件读 → 注入 BuildConfig → 运行期由用户可覆盖」。
    //   local.properties 已被 .gitignore 忽略，仓库里永远不会出现密钥。
    // 没配 local.properties 也能编：两个字段为空串 ⇒ 运行时不下发签名头，
    // 弹幕只对「自建服务端 / 未开认证的兼容服务端」可用（这本身就是一条有效路径）。
    // ⚠️ 这里**直接调函数**，不经过文件末尾的顶层 `val`：
    //    Kotlin 脚本的顶层属性按声明顺序初始化，而 `android {}` 在本脚本里排在那些
    //    val **之前**执行 —— 模板里读到的会是未初始化的 null，最终在 BuildConfig 里
    //    生成字面量字符串 "null"（v336 之前 dandan 的两个字段正是这样，一直在发
    //    `appId=null` 的签名头）。函数没有这个顺序问题。
    buildConfigField("String", "DANDAN_APP_ID", "\"${localSecret("dandan.appId")}\"")
    buildConfigField("String", "DANDAN_APP_SECRET", "\"${localSecret("dandan.appSecret")}\"")

    // ── 友盟 U-App / U-APM / U-Push 的公共配置（可选，**不硬编码密钥**）──
    // AppKey 与渠道名都不是密钥（它们会随包分发、可被反编译读到），所以写成常量；
    // 渠道名固定 GitHub —— 本工程只从 GitHub Release 分发，后台按渠道拆数据时能直接对上。
    // ⭐ Message Secret **刻意不进包、不进仓库**：它只用于服务端「推送到达 / 点击」回查，
    //    客户端 SDK 初始化完全不需要；把它塞进 APK 等于把服务端凭据交给反编译者。
    //    需要回查时用环境变量 UMENG_PUSH_MESSAGE_SECRET 传，见发布脚本。
    buildConfigField("String", "UMENG_APP_KEY", "\"6b1f45bf6705f5232664237e\"")
    buildConfigField("String", "UMENG_CHANNEL", "\"GitHub\"")
  }

  flavorDimensions += "distribution"

  productFlavors {
    create("standard") {
      dimension = "distribution"
      isDefault = true
      buildConfigField("boolean", "ENABLE_UPDATE_FEATURE", "true")
      buildConfigField("boolean", "SCOPED_STORAGE_ONLY", "false")
      // 友盟：自有渠道的分发包含统计 / APM / 推送（见文件末尾的风味专属依赖）
      buildConfigField("boolean", "ENABLE_UMENG", "true")
    }

    create("playstore") {
      dimension = "distribution"
      versionNameSuffix = "-playstore"
      buildConfigField("boolean", "ENABLE_UPDATE_FEATURE", "false")
      buildConfigField("boolean", "SCOPED_STORAGE_ONLY", "true")
      buildConfigField("boolean", "ENABLE_UMENG", "true")
    }

    create("fdroid") {
      dimension = "distribution"
      versionNameSuffix = "-fdroid"
      buildConfigField("boolean", "ENABLE_UPDATE_FEATURE", "false")
      buildConfigField("boolean", "SCOPED_STORAGE_ONLY", "false")
      // ⚠️ F-Droid 的分发要求不含第三方统计 / 上报 SDK，这个风味**不打包**友盟：
      //    依赖是风味专属的（根本没有 umsdk 坐标），代码侧走反射调用 ⇒ 缺类即空转。
      buildConfigField("boolean", "ENABLE_UMENG", "false")

      ndk {
        // 与 splits 的 ABI 过滤互斥：单包模式（-Pabi / -Parm64Only）下必须留空，否则 AGP 直接报配置冲突
        if (singleAbi == null) abiFilters += "arm64-v8a"
      }
    }
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }

  splits {
    abi {
      isEnable = true
      reset()
      if (singleAbi != null) {
        include(singleAbi)
        isUniversalApk = false
      } else {
        include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        isUniversalApk = true
      }
    }
  }

  // ── Release 签名 ──
  // 私钥路径与口令统一放在仓库根的 keystore.properties（.gitignore 已屏蔽），
  // 避免把口令硬编码进构建脚本。该文件缺失时（例如 CI 只跑 assembleDebug / lint）
  // 不抛异常，仅表现为 release 未签名，不让「有没有签名」变成「能不能构建」的硬依赖。
  val keystorePropsFile = rootProject.file("keystore.properties")
  val keystoreProps = Properties()
  if (keystorePropsFile.exists()) {
    keystorePropsFile.inputStream().use { keystoreProps.load(it) }
  }
  val releaseKeystoreFile: File? =
    keystoreProps.getProperty("storeFile")?.trim()?.takeIf { it.isNotEmpty() }?.let { rootProject.file(it) }
  val hasReleaseKeystore = releaseKeystoreFile?.exists() == true

  if (!hasReleaseKeystore) {
    logger.lifecycle(
      "[CineIsle] 未找到 keystore.properties 或 jks 文件，release 变体将产出未签名 APK。"
    )
  }

  signingConfigs {
    if (hasReleaseKeystore) {
      create("release") {
        storeFile = releaseKeystoreFile
        storePassword = keystoreProps.getProperty("storePassword")
        keyAlias = keystoreProps.getProperty("keyAlias")
        keyPassword = keystoreProps.getProperty("keyPassword")
        // minSdk 26 → V2 已全线支持，无需 V1（省掉 META-INF 里的冗余签名文件）。
        enableV1Signing = false
        enableV2Signing = true
        enableV3Signing = true
      }
    }
  }

  buildTypes {
    named("release") {
      signingConfig = signingConfigs.findByName("release")
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro"
      )
      ndk {
        debugSymbolLevel = "none"
      }
    }

    create("preview") {
      initWith(getByName("release"))
      signingConfig = null
      applicationIdSuffix = ".preview"
      versionNameSuffix = "-${getCommitCount()}"
    }

    named("debug") {
      applicationIdSuffix = ".debug"
      versionNameSuffix = "-${getCommitCount()}"
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
    viewBinding = true
    buildConfig = true
  }

  // ── 测试（清单 1.2）──
  sourceSets {
    getByName("androidTest") {
      // Room 迁移测试靠 MigrationTestHelper 从 **assets** 里读导出的 schema
      // （路径固定为 schema/<canonicalName 首字母小写>/<version>.json，
      //   本项目即 schema/app.marlboroadvance.mpvex.database.mpvExDatabase/12.json）。
      // 不把 $projectDir/schemas 挂进 androidTest assets 的话，
      // createDatabase()/runMigrationsAndValidate() 会全部抛
      //「Unable to find schema file」—— 测试代码写得再对也一条都跑不了。
      assets.srcDirs("$projectDir/schemas")
    }
  }

  testOptions {
    unitTests {
      // Robolectric 需要 android.jar 的全部资源（不只是桩方法），
      // 不开这个它读不到主题/字符串，纯逻辑测试也会在初始化时炸。
      isIncludeAndroidResources = true
      isReturnDefaultValues = true
    }
  }

  // ── Lint（清单 1.2）──
  // 规则集本身在 app/lint.xml 里（致命项 error、存量噪音降级 warning、误报 ignore）。
  lint {
    // 静态检查出错就中断构建 —— 前提是 lint.xml 已把存量噪音降级，
    // 否则第一次跑就会被几百条历史问题卡住，配置也就白配了。
    abortOnError = true
    // 警告不阻断出包，但会写进报告供体检用。
    warningsAsErrors = false
    checkDependencies = false
    // 项目里大量日志用的是 android.util.Log 而不是封装类，
    // 这条与本项目现状相悖，直接关掉免得刷屏。
    disable += "LogDetector"
    // release 变体的 lint 检查很慢（实测 lintVitalAnalyze 要 7 分钟），
    // 日常出包关掉；上线前体检加 -PlintVital=true 跑一次。
    // 与下面那段 tasks.matching { name.startsWith("lintVital") } 开关是同一件事，
    // 这里从 lint 配置侧再关一次，保证不带参数时任何路径都不会误触发。
    checkReleaseBuilds = lintVitalOn
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
      excludes += "META-INF/DEPENDENCIES"
      excludes += "META-INF/LICENSE*"
      excludes += "META-INF/NOTICE*"
      excludes += "META-INF/*.kotlin_module"
      excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
    }
    jniLibs {
      useLegacyPackaging = true
      // mpv / NextLib / GSY / VLC 都自带 libc++_shared.so；符号检查确认 app 侧这份
      // 覆盖 VLC 需要的全部 C++ 符号，固定取 app 侧，避免 AGP 版本升级后选择不定。
      pickFirsts += "**/libc++_shared.so"
    }
  }

  @Suppress("UnstableApiUsage")
  androidResources {
    generateLocaleConfig = true
  }
}

// ── 构建提速：默认关掉 release 的 lintVital ──
//
// 实测（本机 6 核 i7-8750H）assembleStandardRelease 任务耗时分布：
//   lintVitalAnalyzeStandardRelease   7m02s  ← 比 R8 还慢
//   minifyStandardReleaseWithR8       6m31s
//   compileJavaWithJavac                54s
//   其余全部                          ~3m
// lintVital 是 AGP 给 release 变体加的「致命问题」静态检查，跑在 R8 之后、
// 且几乎吃不掉并行度（它和 R8 抢 CPU），是本机构建最大的一块纯开销。
// 日常出包关掉它；要上线前体检时加 -PlintVital=true 跑一次即可。
// 值复用 android {} 之前声明的 lintVitalOn（那里 lint { checkReleaseBuilds } 也要用），
// 避免同一个开关在两处各解析一遍。
tasks.matching { it.name.startsWith("lintVital") }.configureEach {
  enabled = lintVitalOn
}

androidComponents {
  val abiCodes = mapOf(
    "armeabi-v7a" to 1,
    "arm64-v8a" to 2,
    "x86" to 3,
    "x86_64" to 4
  )

  onVariants { variant ->
    variant.outputs.forEach { output ->
      val abi = output.filters
        .find { it.filterType == FilterConfiguration.FilterType.ABI }
        ?.identifier

      output.versionCode.set(
        (output.versionCode.orNull ?: 0) * 10 + (abiCodes[abi] ?: 0)
      )
    }
  }
}

kotlin {
  compilerOptions {
    freeCompilerArgs.addAll(
      "-Xcontext-parameters",
      "-Xannotation-default-target=param-property",
      "-opt-in=com.google.accompanist.permissions.ExperimentalPermissionsApi",
      "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
      // 视界流翻页要用 VerticalPager（来自 androidx.compose.foundation）
      "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi"
    )
    jvmTarget.set(JvmTarget.JVM_17)
  }
}

composeCompiler {
  // 源信息（把重组对应回源码行号）只有 debug 的 Compose 工具链用得上。
  // release 打开会给每个 composable 塞额外字符串元数据：Compose 编译器更慢、
  // R8 要处理的代码量更大（R8 占 release 构建 6m31s），产物也更大。
  includeSourceInformation = false
}

room {
  schemaDirectory("$projectDir/schemas")
}

dependencies {
  implementation(libs.androidx.activity.compose)
  // 应用锁判「是不是真的退出了 App」用 ProcessLifecycleOwner（进程级生命周期）——
  // 它不在 activity-compose 的传递依赖里，必须显式声明；版本与 lifecycle-runtime 对齐（2.10.0）。
  implementation("androidx.lifecycle:lifecycle-process:2.10.0")
  // 字幕编码自动识别（Mozilla universalchardet 的 Java 版，纯 JVM、无 Android 依赖）。
  // 只作为 `SubtitleTimeline.decode` 的**候选来源**之一，最终仍由内置打分器裁决 ——
  // 短文本上它常把 GBK 报成 windows-1252，直接采信会解出乱码。
  implementation("com.googlecode.juniversalchardet:juniversalchardet:1.0.3")
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.ui)
  implementation(libs.androidx.ui.graphics)
  implementation(libs.androidx.material3.android)
  implementation("com.google.android.material:material:1.13.0")
  implementation(libs.androidx.compose.material)
  implementation(libs.androidx.ui.tooling.preview)
  debugImplementation(libs.androidx.ui.tooling)
  implementation(libs.bundles.compose.navigation3)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.compose.constraintlayout)
  implementation("androidx.preference:preference-ktx:1.2.1")
  implementation("androidx.constraintlayout:constraintlayout:2.2.0")
  implementation(libs.androidx.material3.icons.extended)
  implementation(libs.androidx.compose.animation.graphics)
  // 视界流（仿抖音竖屏连播）：ExoPlayer 多实例 + Compose VerticalPager。
  // foundation 显式声明是为了 VerticalPager —— 原来它是靠 ui 传递进来的，
  // 现在翻页是视界流的核心路径，不该依赖传递关系。
  implementation(libs.androidx.compose.foundation)
  // 背景模糊（Cine 玻璃层）。Compose 官方只有 `Modifier.blur()`（模糊自己），
  // 没有 CSS `backdrop-filter` 的等价物 —— 设计稿里 Dock / 顶栏 / 长按菜单那种
  // 「透出下面内容并磨砂」的效果只能靠它。
  // ⚠️ 只在 ui/cine/** 里用；Classic 界面零引用，所以对老 UI 的实际影响为 0。
  implementation(libs.haze)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.ui)
  // NextLib 本地兼容 fork：保留上游 FFmpeg 9 / Media3 1.11.1 实现与 native ABI，
  // 扩展 MPEG-4 Part 2 / VC-1 / WMV / RealVideo / VP6 的 MIME → decoder 映射。
  // 只在平台解码器不支持/不吐帧时接管；上游 NextLib 为 GPL-3.0，分发义务不变。
  implementation(project(":nextlib-patched"))
  implementation(libs.mediasession)
  implementation(libs.androidx.documentfile)
  implementation(libs.saveable)

  implementation(platform(libs.koin.bom))
  implementation(libs.bundles.koin)

  implementation(libs.seeker)
  implementation(libs.compose.prefs)
  implementation(libs.aboutlibraries.compose.m3)

  implementation(libs.accompanist.permissions)

  implementation(libs.room.runtime)
  ksp(libs.room.compiler)
  implementation(libs.room.ktx)

  implementation(libs.kotlinx.immutable.collections)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.okhttp)

  // 弹幕：DanmakuFlameMaster **源码内置**（v115）—— 源码在 app/src/main/java/master/flame/danmaku/
  // （+ tv/cjump/jni/），解析仍走我们自己的 parser（见 domain/danmaku/）。
  // 为什么内置：要修引擎自身缺陷（v115：滚动速度系数与存活寿命同源、计时器高刷屏超前），
  // 详见 2026-10-19.md v115 段与 DanmakuOverlay.kt 类头说明。
  // 原先的 AAR 依赖 `com.github.ctiao:dfm:0.9.25` 已移除；proguard 里补了 keep 规则。

  // Lottie：加载动画可换（外观 → 加载动画）。搬的是 Yamby 内置的那 12 个 json（res/raw/yamby_*.json）
  // + 自研的两套，用 lottie-compose 在 Compose 里渲染。
  implementation(libs.lottie.compose)
  // Telephoto：照片浏览器（图集）的捏合缩放 / 拖动平移 / 双击放大手势。
  // 只依赖核心 zoomable 模块 —— 手势与「图片怎么加载」是两件事，图片交给下面的 Coil。
  implementation(libs.telephoto.zoomable)
  // Coil 3：照片链路（浏览器 + 照片网格卡）的图片渲染层。
  // 字节仍然由项目自己的 EmbyImageLoader 取（节流 + 双鉴权 + 缩放失败退回原图），
  // 交给 Coil 的是「解码 / 采样 / 缓存 / 取消」，
  // 见 ui/browser/emby/photo/EmbyPhotoImageLoader.kt。
  // ⚠️ 刻意**没有**引官方的 coil-network-okhttp：那套网络实现不知道 Emby 的鉴权，
  //    引了还要跟我们自己的 Fetcher 抢 String 类型的请求。
  implementation(libs.coil.compose)
  // Coil 的视频首帧解码器：上传选择器的相册网格要显示视频缩略图。
  // 没有它，`content://media/external/video/...` 会被当普通图片交给 BitmapFactory，必然失败。
  implementation(libs.coil.video)
  // DLNA 投屏：UPnPCast 源码内置在 app/src/main/java/com/yinnho/upnpcast/ 下（同 embyclient 的做法），
  // 版本为上游 master / v1.3.0。
  // 为什么不用 Maven Central 的 com.yinnho.upnpcast:upnpcast:1.1.2：
  //   1.1.2 的 SSDP 有致命缺陷 —— SO_REUSEADDR 在 bind 之后才设置（等于没设）、1900 端口被占就再
  //   也搜不到设备、去重表跨搜索不清空（第二次搜索起永远返回空列表，必须重启 App）、
  //   search() 一发现首个设备就返回导致列表不全、location 无端口时拼出 http://host:-1/...、
  //   本地文件一律用 application/octet-stream（部分电视直接拒收）。
  //   这些正是 1.2.0 的修复项（upstream CHANGELOG 逐条对应：discovery #1 / MulticastLock /
  //   Control URL / search() semantics / MIME by extension）。1.3.0 只上了 JitPack，
  //   Maven Central 仍停留在 1.1.2，所以直接内置源码。
  // 运行时依赖：kotlinx.coroutines + nanohttpd（均已在本文件声明）。

    implementation(libs.truetype.parser)
    implementation(libs.fsaf)
    implementation(libs.mediainfo.lib)
    implementation(libs.mpv.android)
    // VLC 独立内核：自己的 Activity / 控件 / 设置页，不与 mpv/GSY 共用播放页
    implementation(libs.libvlc.all)

    // GSYVideoPlayer —— 双播放内核中的第二个内核（默认仍是 mpv）
    // java = 播放器 View + IJK Java 绑定；exo2 = GSY 的 ExoPlayer 内核；
    // arm64 / armv7a / x86 / x64 = IJK 的原生 so（按 ABI 拆包，缺了 IJK 起不来）。
    implementation(libs.gsy.java)
    implementation(libs.gsy.exo2)
    implementation(libs.gsy.arm64)
    implementation(libs.gsy.armv7a)
    implementation(libs.gsy.x86)
    implementation(libs.gsy.x64)

    // Network protocol libraries
    implementation(libs.smbj)
    implementation(libs.commons.net)
    implementation(libs.sardine.android) {
        exclude(group = "xpp3", module = "xpp3")
    }
    implementation(libs.nanohttpd)
    // v178：侧边滚动条改成自绘（ui/utils/SideScrollbar.kt），不再依赖 LazyColumnScrollbar。
    // 库的拖动实现每帧起协程 + 连做两次 scrollToItem（先回跳到行首、再落到真实位置），
    // 慢拖时画面来回抽搐，且无法从外部关闭该行为 —— 直接去掉依赖，漏改的调用点会编译报错。
    implementation(libs.reorderable)

    // ── Emby Java SDK (OpenAPI 生成) ──
    // 源码 `app/src/main/java/embyclient/` 已从 sourceSet 排除（见上方 android{} 里的说明），
    // 它原本带来的 OkHttp 2 + Gson + gson-fire + swagger-annotations 依赖**全部移除**：
    //   - OkHttp 2 (`com.squareup.okhttp`) 早已 EOL，且与主用的 OkHttp 5 并存
    //     （OkHttp 5 的 Maven 坐标仍是 `com.squareup.okhttp3`，包名也仍是 `okhttp3.*`）；
    //   - Gson 同理，主项目统一用 kotlinx.serialization；
    //   - 主项目源码里 grep 不到 gson / swagger / javax.annotation 的任何引用。
    // 端点路径与参数仍可查 embyclient/ 源码（不参与编译，只作参考）。
    // javax.annotation.* 在 Android 上缺失，若将来真要启用那份 SDK 再补 jsr250-api。

    // ── 测试依赖（清单 1.2）──
    // 之前项目**一个测试都没有**（app/src/test 与 androidTest 目录都不存在），
    // 11 段手写 Room 迁移零覆盖 —— 这是全项目最高的风险点。
    //
    // 分工：
    //   testImplementation  → JVM 单测（分页状态机、错误分类、正则筛选、排序…），秒级
    //   androidTestImplementation → Room 迁移测试（MigrationTestHelper 需要真 SQLite）
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.truth)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.truth)
    androidTestImplementation(libs.room.testing)

    // ── 友盟 U-App / U-APM / U-Push（**风味专属**，只进 standard / playstore）──
    // 走 Maven Central 官方坐标（`com.umeng.umsdk:*`）。四个坐标分工：
    //   common  → 统计与APM共用的基础库（UMConfigure）；
    //   asms    → 统计的采集/上报链路（缺它统计只初始化不上报）；
    //   apm     → U-APM 崩溃/卡顿/启动耗时，随 common 自动初始化，无需额外调用；
    //   push    → U-Push 推送（含厂商通道适配，但不含各家厂商 SDK 本体）。
    // ⚠️ 版本**钉死**，不用 `+`/`latest.release`：动态版本让构建结果随仓库漂移，
    //    出问题无法回溯（官方集成脚本默认写 `+`，这里改掉）。
    // ⚠️ 为什么是 `标准Implementation` 而不是 `implementation`：fdroid 风味按 F-Droid 的
    //    分发要求不能带第三方统计/上报 SDK，写成全局会把 umsdk 也塞进 fdroid 包。
    //    代码侧因此走反射调用（`UmengReporter`），缺类即空转 —— 编译期不依赖这些坐标。
    "standardImplementation"(libs.umeng.common)
    "standardImplementation"(libs.umeng.asms)
    "standardImplementation"(libs.umeng.apm)
    "standardImplementation"(libs.umeng.push)
    "playstoreImplementation"(libs.umeng.common)
    "playstoreImplementation"(libs.umeng.asms)
    "playstoreImplementation"(libs.umeng.apm)
    "playstoreImplementation"(libs.umeng.push)
}

/*
 * ── 关于 Emby Java SDK（OpenAPI 生成）目录 `app/src/main/java/embyclient/` ──
 *
 * 它**已从源码目录移出**到 `app/embyclient-reference/`，故不再参与编译，
 * 上面那批 OkHttp 2 + Gson + gson-fire + swagger-annotations 依赖才能全部移除。
 *
 * 移出理由（全部已核实，不是猜测）：
 *   - 全项目零引用：`Grep "^import embyclient"` 在 mpvex 下无命中。实际请求全部走
 *     `domain/emby/EmbyClient.kt` 手写的 OkHttp 5 + kotlinx.serialization。
 *   - OkHttp 2 (`com.squareup.okhttp`) 早已 EOL，却和主用的 OkHttp 5 并存 ——
 *     后者坐标仍是 `com.squareup.okhttp3`，包体、混淆、依赖冲突三重风险。
 *   - Gson 与主项目统一的 kotlinx.serialization 重复；主项目源码里 grep 不到
 *     gson / swagger / javax.annotation 的任何引用。
 *
 * ⚠️ 源码没删，只是挪了位置 —— 查某个 Emby 端点的确切路径 / 参数名时，
 * 去 `app/embyclient-reference/` 照抄到 EmbyClient 手写即可，这本来就是生成它的用途。
 * 新加的功能（播放列表 / 字幕下载 / 相似推荐 / 虚拟库等）都按这个流程做。
 */


/* ---------------- Git helpers ---------------- */

/**
 * 本机可用的 git 可执行文件（找不到就是 null）。
 *
 * 为什么要先找绝对路径：本机 git **不在 PATH 上**（只有 GitHub Desktop 自带的那份），
 * 直接 exec "git" 必然起不来；而配置期起外部进程失败会让 Gradle 9 判定配置缓存无效
 * （实测报 "failed to compute value with custom source ... starting process 'command 'git''"，
 * 缓存每次被丢弃）。所以只在**确认文件存在**时才真的调用。
 */
fun findGitExecutable(): String? {
  val candidates = mutableListOf<String>()
  System.getenv("GIT_EXE")?.let(candidates::add)
  val ghRoot = System.getenv("LOCALAPPDATA")?.let { File(it, "GitHubDesktop") }
  ghRoot
    ?.listFiles()
    ?.filter { it.isDirectory && it.name.startsWith("app-") }
    ?.forEach { appDir ->
      candidates += File(appDir, "resources/app/git/cmd/git.exe").absolutePath
    }
  return candidates.firstOrNull { File(it).exists() }
}

/** 提交数（用作 versionCode / debug 版本号后缀）；拿不到就退回 0 */
fun getCommitCount(): String = runGit("rev-list", "--count", "HEAD") ?: "0"

/** 短提交号（写进 BuildConfig.GIT_SHA）；拿不到就退回 unknown */
fun getCommitSha(): String = runGit("rev-parse", "--short", "HEAD") ?: "unknown"

/**
 * 从本机 `local.properties` 读一个键；读不到返回空串。
 *
 * ⚠️ 只在**值看起来合法**时才返回 —— 它要进 `buildConfigField` 的字符串字面量，
 * 一个没转义的 `"` 或 `\` 会让生成的 BuildConfig.java 语法错误，
 * 而报错信息指向 BuildConfig、完全不提local.properties，极难定位。
 */
fun localSecret(key: String): String {
  val file = rootProject.file("local.properties")
  if (!file.exists()) return ""
  return try {
    val line = file.readLines()
      .map { it.trim() }
      .firstOrNull { it.startsWith("$key=") }
      ?.substringAfter('=')
      ?.trim()
      .orEmpty()
    // 只放行字母数字、下划线与连字符：AppId / AppKey 本来就只由这些字符组成
    // （第三方平台下发的 App Key 常见形如 `060e3085-b529-41c0-8413-e725147dc261`，带连字符）。
    // 这几种字符在 Java 字符串字面量里都不需要转义，所以放行它们是安全的。
    if (line.isNotEmpty() && line.all { it.isLetterOrDigit() || it == '_' || it == '-' }) line else ""
  } catch (e: Exception) {
    ""
  }
}

/**
 * 凭据都在 `defaultConfig` 里**直接**调 [localSecret] 取值，不在这里缓存成顶层 val ——
 * 脚本顶层属性按声明顺序初始化，而 `android {}` 段执行得更早，缓存成 val 会让模板读到
 * 未初始化的 null（字面量 "null" 就这样进了 BuildConfig，v336 之前 dandan 那两处即是）。
 */

/**
 * 用 providers.exec 而不是 ProcessBuilder 起 git。
 *
 * providers.exec 会被 Gradle 当构建输入跟踪，配置缓存能正常命中；
 * 而 ProcessBuilder 属于「配置期外部进程」，Gradle 9 直接判缓存无效。
 */
fun runGit(vararg args: String): String? {
  val exe = findGitExecutable() ?: return null
  return try {
    providers.exec {
      commandLine(listOf(exe) + args)
      // 不在 git 仓库时不要让构建失败
      isIgnoreExitValue = true
    }.standardOutput.asText.get().trim().ifEmpty { null }
  } catch (e: Exception) {
    null
  }
}
