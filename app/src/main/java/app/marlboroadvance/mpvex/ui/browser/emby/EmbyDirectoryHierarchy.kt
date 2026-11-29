package app.marlboroadvance.mpvex.ui.browser.emby

import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.domain.emby.LibraryNameIndex
import app.marlboroadvance.mpvex.domain.emby.nameTokens
import app.marlboroadvance.mpvex.domain.emby.pathLastSegment

/**
 * Emby 目录层级推导（经典界面与 Cine 界面共用的唯一实现）。
 *
 * ## 为什么需要这个文件
 *
 * 「返回上一级」的正确语义是**去父目录**（文件管理器口径），而不是弹历史栈。
 * 弹栈退的是「上一次看的是哪」，用目录导航跳层之后两者会分叉：
 * 从深目录跳回上层再按返回，会又弹回那个深目录。
 *
 * 要按层级返回，就必须能回答「某个目录的父目录是谁」。这个问题跟界面无关，
 * 只跟 Emby 的数据结构有关 —— 所以两套界面（`ui/browser/emby` 与 `ui/cine`）
 * **不应该各写一份**，否则口径一改就得改两处，漏一处就是一边好一边坏。
 *
 * ## 数据来源的约定
 *
 * 祖先链来自 `GET /Items/{Id}/Ancestors`。服务端返回顺序是**由近到远**
 * （直接父目录在前、最外层容器在后），`EmbyViewModel.loadItemAncestors` 已统一
 * 归一化为**由远到近**。本文件所有函数都按「由远到近」解释传入的链。
 *
 * ## ⚠️ 不要在这些函数里做网络请求
 *
 * 全部是纯函数：拿不到就是 null，由调用方决定要不要现查一次。这样测试不需要
 * 服务器，也不会因为「顺手发个请求」把返回手势拖出几百毫秒的延迟。
 */

/**
 * 从祖先链里取 [itemId] 的**直接父目录**。
 *
 * @param chain 祖先链，**由远到近**（最外层容器在前），且**不含 [itemId] 自己**
 * @param itemId 要查父目录的那一层
 * @return 直接父目录；[itemId] 就是链里最外层的下一层（即它父级是最外层容器）时
 *         返回 null —— 那时「返回」意味着离开这个库回首页，调用方需要自己处理
 */
internal fun parentInChain(chain: List<EmbyItem>, itemId: String): EmbyItem? {
  val pos = chain.indexOfFirst { it.Id == itemId }
  if (pos <= 0) return null
  return chain[pos - 1]
}

/**
 * 当前层在祖先链里的位置。
 *
 * - `-1`：链里没有这一层（链是**祖先**链，正常情况下不含自己；出现 -1 说明
 *   调用方传错了链，或者传的是自己的 Id 而不是祖先链）
 * - `0`：自己是最外层容器的直接子级 ⇒ 再返回就该离开这个库
 * - `> 0`：正常层级，父目录 = `chain[pos - 1]`
 */
internal fun depthInChain(chain: List<EmbyItem>, itemId: String): Int =
  chain.indexOfFirst { it.Id == itemId }

/**
 * 是否已经处于「库的最上层目录」—— 此时按返回等于离开库、回 App 首页。
 *
 * ⚠️ 判据是「自己在链里的位置」而不是「链的长度」：链的长度只说明**父级**有多深，
 * 说明不了自己在哪一层。位置 0 才是「父级就是最外层容器」。
 *
 * 链还没取到时返回 false（保守：按普通层级返回，别把人直接踢回首页）。
 */
internal fun isAtLibraryTopLevel(chain: List<EmbyItem>, itemId: String): Boolean =
  depthInChain(chain, itemId) == 0

/**
 * 目录层级里显示「这一层叫什么」。
 *
 * ## 为什么不能只用 `Name`
 *
 * `/Items/{Id}/Ancestors` 不带 Fields 时返回**精简对象**，名字类字段可能缺失，
 * `Name` 只剩磁盘目录名的一段甚至为空 —— 这时需要靠 `Path` 末段 / `SortName` 兜底。
 *
 * ## ⚠️ 但这个函数**不负责**「库根该叫什么」
 *
 * 有一类现象很容易误判成上面的「名字被裁短」：用户给媒体库起名「Movies_HD」，
 * 而它索引的磁盘目录叫 `HD`，祖先链里那一层就返回 `Name=HD`。
 * 实测 `Name`、`SortName`、`Path` 末段三者完全一致，**没有任何截断迹象** ——
 * 因为 `HD` 本来就是目录的真实名字，跟库名是两回事：
 *
 * - 库名 = 用户在 Emby 里手动设置的（`/Users/{uid}/Views` 的 `Name`）
 * - 目录名 = `/Items/{Id}/Ancestors` 里那些 `Folder` 条目的 `Name`
 *
 * 把库挂到「张三」目录，祖先链就返回「张三」；换成一长串无意义的名字也一样。
 * 这**不是客户端能推断或还原的问题**：从数据里看，那个名字就是正确的目录名。
 * 所以库根那一行的名字必须由调用方按 Id 查权威库名（见
 * `EmbyClient.libraryDisplayName`），再作为 [preferredName] 传进来；本函数只处理
 * 「精简对象导致名字字段缺失」这一类，绝不要拿 `Path` 去覆盖正常的 `Name`。
 *
 * 取值顺序：
 * 1. [preferredName]：调用方手上已知正确的名字（库根用权威库名、其余层可传本页标题）
 * 2. `Name`：正常情况服务端给的就是它；与 `Path` 末段一致时直接用
 * 3. `Path` 末段：仅当 `Name` 缺失、或看起来是从带下划线的全名里被裁出一段时
 * 4. `SortName`：排序名通常是全名，最后一层兜底
 *
 * @param item 该层条目
 * @param preferredName 调用方已知正确的名字（可空）
 * @return 显示名；全部为空时返回 null，由调用方决定兜底文案
 */
internal fun levelDisplayName(item: EmbyItem, preferredName: String? = null): String? {
  preferredName?.takeIf { it.isNotBlank() }?.let { return it }

  val name = item.Name?.takeIf { it.isNotBlank() }
  // Path 末段：兼容 Windows 反斜杠与 POSIX 正斜杠，去掉尾部斜杠再取最后一段
  val fromPath = pathLastSegment(item.Path)

  if (fromPath != null) {
    // 与磁盘名一致 ⇒ `Name` 就是原样，直接用
    if (name == null || name == fromPath) return fromPath
    // 名字带下划线分段、而 `Name` 只是其中一段 ⇒ 精简对象裁剪，用磁盘真名兜底
    if (looksTruncated(name, fromPath)) return fromPath
  }

  if (name != null) return name
  return item.SortName?.takeIf { it.isNotBlank() }
}

/**
 * [name] 看起来是 [fullName] 被**截掉首尾只留一段**之后的结果。
 *
 * 判据三条同时成立才算：
 * 1. [fullName] 用下划线分成两段以上；
 * 2. [name] 等于其中某一段（相等即「只剩这一段」）；
 * 3. [name] 比 [fullName] 短（本来就是同一个名字则不算）。
 *
 * 只认下划线这一种分隔形态，是因为实测出问题的就是它；换成更宽的规则
 * （任意子串）会误伤「用户真把目录改名成短名」的情况。
 */
private fun looksTruncated(name: String, fullName: String): Boolean {
  if (name.length >= fullName.length) return false
  if (!fullName.contains('_')) return false
  return fullName.split('_').any { it.isNotBlank() && it == name }
}

// ════════════════════════════════════════════════════════════════════════
// 库根那一行该显示什么名字
// ════════════════════════════════════════════════════════════════════════

/**
 * 在祖先链里找出「哪一行代表媒体库」，并给出它该显示的名字。
 *
 * ## 要解决的问题
 *
 * 用户给库起名「Movies_HD」、挂载目录叫 `/mnt/data/HD`，进入子目录后面包屑下拉
 * 显示成「首页 / HD / A / B / C」—— 库名被目录名顶掉了。挂到乱码目录同理。
 *
 * 根因是数据源不同，不是字符串被截断：
 * `/Items/{Id}/Ancestors` 返回的是**磁盘目录条目**，`Name` 天生就是目录名；
 * 用户设置的库名只存在于 `/Users/{uid}/Views`。所以必须在渲染前把那一行换掉。
 *
 * ## 判定顺序（前四条是凭据，第五条是启发式）
 *
 * 1. **Id 命中库根**：调用方已经知道库根 Id（[rootId]）与它的库名（[rootTitle]）。
 * 2. **Id 是某个库**：[index] 的 `byId` 里有它 —— 服务端把库根当普通目录返回时，
 *    也仍可能保留库 Id。
 * 3. **父级 Id 是某个库**：库根下面的第一层磁盘目录，`ParentId` 就是库本身。
 *    ⭐ 实测最常见的形态就是这一条：库根那一行被服务端标成 `Folder`、名字是 `HD`，
 *    它自己不是库，但它爹是库 —— 于是「HD」换成「Movies_HD」。
 * 4. **磁盘目录末段命中**：[index] 的 `bySegment` 里有 `Path` 的末段（`/mnt/data/HD` → `HD`）。
 *    这一条对上「乱码挂载目录」也成立，因为比对的是服务端给的路径，不是人起的名字。
 * 5. **名字分段命中**（启发式，兜底）：只有在 1–4 全都没命中时才用，而且**只看最浅的
 *    两行、浅者优先**。库名按 `_ - .` 切段后与这一行的名字有交集（`Movies_HD` 与 `HD`）
 *    —— 这正是用户描述的「文本替换」，但只对最浅那一行生效，不会把深层同名子目录一起改掉。
 *
 * ## 为什么只认一行
 *
 * 库根有且只有一个。若放任每一行都去匹配，`/mnt/data/HD/HD` 这种同名子目录会被一起改名，
 * 甚至出现上下两行都叫「Movies_HD」的重复。所以命中即停，取**最浅**的那一行。
 *
 * ## 与「返回上一级」的关系
 *
 * 本函数只回答「显示什么」，不改层级、不改 Id。跳转仍然按 Id 走
 * （点库根 = 跳到那个目录的 Id），所以命名口径与导航行为互不牵连。
 *
 * @param chain 祖先链，**由远到近**（最外层在前），不含当前层
 * @param index 库名索引（见 `EmbyClient.libraryNameIndex`）；空表时只有第 1 条可能命中
 * @param rootId 调用方已知的库根 Id（可空）
 * @param rootTitle [rootId] 对应的库名（可空）
 * @param libraryName 当前这一条下钻链所属的库名（可空）；第 5 条启发式要用它
 * @return `行 Id → 该行显示的名字`，**最多一条**；认不出返回空表
 */
internal fun resolveLibraryRowNames(
  chain: List<EmbyItem>,
  index: LibraryNameIndex,
  rootId: String?,
  rootTitle: String?,
  libraryName: String?,
): Map<String, String> {
  if (chain.isEmpty()) return emptyMap()

  // 第 0 行可能是 Emby 的顶层视图（代表 App 首页入口），也可能**就是媒体库本身** ——
  // `/Ancestors` 返回的层数不固定，有的库会少给「顶层视图」那一层，链直接从库根开始。
  //
  // ⚠️ 所以**不能无条件跳过第 0 行**：那样第二种库的库名整个不见。用户报的现象正是
  //    这个 —— 同一个入口进两个库，一个导航里看得到库名、另一个看不到。
  //
  // 改成一律参与判定是安全的：`confidentLibraryName` 只认服务端凭据（库 Id、父级 Id、
  // 磁盘路径），顶层视图四条都命不中，不会被误改名。
  for (i in chain.indices) {
    val level = chain[i]
    val id = level.Id?.takeIf { it.isNotBlank() } ?: continue
    val name = confidentLibraryName(level, index, rootId, rootTitle) ?: continue
    return mapOf(id to name)
  }

  // 凭据一条都没对上，才动启发式，而且**只看最浅的两行**：
  // 库根下面那一层磁盘目录永远是最浅的真实目录，往下都是它的子目录 ——
  // 逐行比对的话，`Movie` 这种和库名 `Movies 4K` 沾边的深层子目录也会被改名。
  //
  // ⚠️ 候选里带上第 0 行（而不是固定只看第 1 行）：链可能只有一行（服务端连顶层视图
  //    都没给，那一行就是库根），也可能两行都是真实目录。按「浅者优先」试，命中即停，
  //    所以不会因为多看一行就把深层同名目录一起改掉。
  if (chain.isEmpty()) return emptyMap()
  val knownLibraryName = libraryName?.takeIf { it.isNotBlank() } ?: return emptyMap()
  val wanted = nameTokens(knownLibraryName)
  if (wanted.isEmpty()) return emptyMap()
  for (level in chain.take(2)) {
    val id = level.Id?.takeIf { it.isNotBlank() } ?: continue
    val rowTokens = nameTokens(level.Name) + nameTokens(pathLastSegment(level.Path))
    if (rowTokens.any { it in wanted }) return mapOf(id to knownLibraryName)
  }
  return emptyMap()
}

/**
 * 抽屉真正铺出来的层级 = 祖先链（必要时补一行虚拟库根）。
 *
 * ## 为什么要补
 *
 * `/Items/{Id}/Ancestors` 返回的层数**不是固定的**：有的库带回「顶层视图 + 库根」，
 * 有的库只给顶层视图（库根那层被服务端省略）。后者的直接表现是进文件夹后
 * 导航里**找不到自己的库名**。补出来的行 Id 用 [rootId]，所以「点它 = 跳到库根」
 * 走的是和真实库根行完全一样的路径。
 *
 * ## 为什么补位要卡这么多条件
 *
 * 补位行是**凭空造出来的**，一旦与服务端给的某一行同名，抽屉里就会出现两行
 * 看起来一模一样、副标题却一个「媒体库」一个「文件夹」的层级 —— 用户会以为
 * 层级重复了。而这种情况真的会发生：库名和它索引的磁盘目录名常常就是同一个名字
 * （或者只差空格），服务端的祖先链里两者都回来了。
 *
 * 所以六条闸门，按顺序：
 *
 * 1. 剔掉「自己」（`Id == [currentId]`）：祖先链理论上不含当前层，但个别服务端会把
 *    当前容器也列进去，那会与抽屉末尾的「当前位置」重名。
 * 2. **库名只准出现在一行上**：顶着库名、却不是库容器的目录让位给库容器。
 *    ⚠️ 只针对库名。两个不同层级只是恰好同名（`视频 / 视频`）是真实层级，
 *    不能一起删 —— 那会让用户跳不过去。
 * 3. 库名已经由「当前位置」承担（本页标题就是库名）⇒ 连库容器那一行也不画。
 * 4. 链里已有库容器那一行 ⇒ 不补。
 * 5. 本页就是库容器本身 ⇒ 不补。
 * 6. 补不出来（库名 / 库根 Id 缺失），或者补进去就是一对重名 ⇒ 不补。
 *
 * 名字比对用 [nameKey]（忽略大小写与空格 / 分隔符），因为「同名」在用户眼里
 * `Movies_HD` 和 `Movies HD` 就是同一个名字。
 *
 * ⚠️ 不要试图用「本页是不是库根」来判重 —— 实测（生产环境 9 个库）两种形态都存在：
 *    有的库祖先链是 `[Media Folders, 库容器]`，有的是 `[root]`（库容器不出现），
 *    还有的深目录会把库容器排在链尾。`Id` 认不出「用户眼里的同一层」，
 *    只有名字能。
 *
 * @param chain 祖先链，由远到近，不含当前层
 * @param rowNames 「行 Id → 该行显示的名字」（见 [resolveLibraryRowNames]）
 * @param rootId 库根 Id（可空；为空则无法补位，因为补出来的行没有可跳转的 Id）
 * @param rootTitle 库名（可空）
 * @param currentId 当前层 Id（可空）
 * @param currentTitle 当前层标题 —— 抽屉末尾「当前位置」显示的就是它
 */
internal fun buildPathLevels(
  chain: List<EmbyItem>,
  rowNames: Map<String, String> = emptyMap(),
  rootId: String? = null,
  rootTitle: String? = null,
  currentId: String? = null,
  currentTitle: String? = null,
): List<EmbyItem> {
  // ① 剔掉自己
  val levels = chain.filter { currentId.isNullOrBlank() || it.Id != currentId }
  if (levels.isEmpty()) return levels

  val title = rootTitle?.trim().orEmpty()
  val titleKey = nameKey(title)
  val currentKey = nameKey(currentTitle)

  fun shownName(level: EmbyItem): String? = level.Id?.let { rowNames[it] } ?: levelDisplayName(level)

  val hasContainerRow = !rootId.isNullOrBlank() && levels.any { it.Id == rootId }

  // ② 库名只准出现在**一行**上：顶着库名、却不是库容器的目录让位。
  //
  //    ⚠️ 只针对库名，不做全局同名去重。两个不同层级只是恰好同名（`视频 / 视频`）
  //    是真实层级，删掉一行用户就跳不过去了 —— 那是另一个 bug。
  val withoutShadow =
    if (titleKey.isEmpty()) {
      levels
    } else {
      levels.filter { level -> level.Id == rootId || nameKey(shownName(level)) != titleKey }
    }

  // ③ 库名已经由「当前位置」承担（本页标题就是库名）⇒ 连库容器那一行也不画。
  //
  //    用户报的「当前位置和上一级媒体库重名」就是这一条：页内落在一个和库同名的目录上，
  //    上面还有个「媒体库」行写着库名。名字一样，画两行就是重复。
  val deduped =
    if (hasContainerRow && titleKey.isNotEmpty() && currentKey == titleKey) {
      withoutShadow.filterNot { it.Id == rootId }
    } else {
      withoutShadow
    }

  // ④ 链里已有库容器 ⇒ 不补
  if (!rootId.isNullOrBlank() && deduped.any { it.Id == rootId }) return deduped
  // ⑤ 本页就是库容器本身 ⇒ 不补
  if (!rootId.isNullOrBlank() && currentId == rootId) return deduped
  // ⑥ 补不出来，或者补进去就是一对重名 ⇒ 不补
  if (titleKey.isEmpty() || rootId.isNullOrBlank()) return deduped
  if (titleKey == currentKey) return deduped
  if (deduped.any { nameKey(shownName(it)) == titleKey }) return deduped

  return deduped.toMutableList().apply {
    add(
      index = 1.coerceAtMost(size),
      element = EmbyItem(Id = rootId, Name = title, Type = "CollectionFolder"),
    )
  }
}

/**
 * 名字的比对键：只保留字母 / 数字并转小写。
 *
 * 用于判断「两行在用户眼里是不是同一个名字」。用户说「Movies_HD」和
 * 「Movies HD」是不一样的字符串、却是同一个名字 —— 空格、下划线、点、连字符
 * 这些分隔符都不该影响判断，大小写同理。
 */
private fun nameKey(raw: String?): String {
  val text = raw?.trim().orEmpty()
  if (text.isEmpty()) return ""
  return buildString(text.length) {
    for (c in text) if (c.isLetterOrDigit()) append(c.lowercaseChar())
  }
}

/**
 * 第 1–4 条判据：只用服务端给的凭据回答「这一行是不是媒体库」。
 *
 * 全部落空返回 null —— 由 [resolveLibraryRowNames] 决定要不要退到启发式。
 */
private fun confidentLibraryName(
  level: EmbyItem,
  index: LibraryNameIndex,
  rootId: String?,
  rootTitle: String?,
): String? {
  val id = level.Id?.takeIf { it.isNotBlank() }

  // ① 调用方手上就有：库根 Id + 库名（进库那一刻记下、一路继承下来的）
  if (id != null && rootId != null && id == rootId) {
    rootTitle?.takeIf { it.isNotBlank() }?.let { return it }
  }
  // ② 这一行本身是某个库（`/Views` 里登记过的 Id）
  if (id != null) index.byId[id]?.takeIf { it.isNotBlank() }?.let { return it }
  // ③ 它爹是某个库 ⇒ 它就是库根下面那一层磁盘目录
  val parentId = level.ParentId?.takeIf { it.isNotBlank() }
  if (parentId != null) index.byId[parentId]?.takeIf { it.isNotBlank() }?.let { return it }
  // ④ 磁盘目录末段对上某个库的挂载目录（乱码路径也照样对得上）
  val segment = (pathLastSegment(level.Path) ?: level.Name)?.lowercase()
  if (!segment.isNullOrBlank()) {
    index.bySegment[segment]?.takeIf { it.isNotBlank() }?.let { return it }
  }
  return null
}
