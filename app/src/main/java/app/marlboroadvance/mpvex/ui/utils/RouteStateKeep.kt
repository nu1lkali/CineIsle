package app.marlboroadvance.mpvex.ui.utils

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull

/**
 * 路由级状态留存（跨「压栈 / 返回」的统一处理）。
 *
 * ## 为什么需要它
 * navigation3 的 `NavDisplay` **只组合栈顶 entry**：从 A 页压栈到 B 页时，A 页的整棵组合会被销毁。
 * 于是 A 页里所有：
 * - 普通 `remember { ... }`（已加载列表、分页状态机、筛选 / 展开态等）直接丢失；
 * - `rememberLazyListState()` / `rememberLazyGridState()` 虽然走 `rememberSaveable`，
 *   但返回时首帧数据往往还是空的（数据也在 `remember` 里，一起没了），恢复出的下标被夹到 0；
 * - `remember { LazyListState() }` 这类连 saveable 都没走，位置必丢。
 *
 * 之前的做法是逐页补 `EmbyFacetMemory` / `EmbyHistoryMemory` / `EmbySearchMemory` 等专用表，
 * 页面一多就覆盖不全。这里改为在导航层按**路由**统一管理一份状态仓库：
 *
 * - [MainActivity.Navigator] 给每个 `NavEntry` 下发它自己的 [RouteStateStore]；
 * - 页面里用 [rememberRouteState] / [rememberRouteIntState] 保存页面级状态（数据、筛选、展开态）；
 * - 列表 / 网格用 [rememberRouteListState] / [rememberRouteGridState]，位置自动随滚动写入，
 *   返回时**等首帧真实数据落位后再显式 scrollToItem 接回**（规矩同 `ScrollToTop.kt`）；
 * - 路由从返回栈出栈时统一清掉对应仓库，重新进入页面就是全新状态。
 *
 * 只活在进程内存里，不写 Bundle —— 不占 `onSaveInstanceState` 的 512KB 预算。
 */
internal class RouteStateStore {
  /** 页面级 `MutableState`（含 PagedList 这类内部自己带快照状态的对象，引用留住即可）。 */
  private val states = HashMap<String, Any>()

  /** 滚动位置：key → [index, offset]。offset 为 0 时表示纵向 Column 的滚动值。 */
  private val scrolls = HashMap<String, IntArray>()

  @Suppress("UNCHECKED_CAST")
  fun <T> mutableState(
    key: String,
    init: () -> MutableState<T>,
  ): MutableState<T> = synchronized(this) {
    states.getOrPut(key) { init() } as MutableState<T>
  }

  fun <K, V> stateMap(
    key: String,
    init: () -> SnapshotStateMap<K, V>,
  ): SnapshotStateMap<K, V> {
    val holder = mutableState(key) { mutableStateOf(init()) }
    return holder.value
  }

  fun savedScroll(key: String): IntArray? = synchronized(this) { scrolls[key]?.copyOf() }

  fun saveScroll(
    key: String,
    index: Int,
    offset: Int,
  ) {
    synchronized(this) {
      // 停在顶部就是默认状态，不留条目：用户主动回顶后返回应当就在顶部。
      if (index <= 0 && offset <= 0) scrolls.remove(key) else scrolls[key] = intArrayOf(index, offset)
    }
  }
}

/** 路由 → 状态仓库。只保留仍在返回栈里的路由；出栈即丢弃。 */
internal object RouteStateRegistry {
  private val stores = HashMap<Any, RouteStateStore>()

  @Synchronized
  fun store(route: Any): RouteStateStore = stores.getOrPut(route) { RouteStateStore() }

  /** 返回栈变化时调用：删除已出栈路由的仓库（与返回栈同生命周期）。 */
  @Synchronized
  fun retainOnly(routes: Set<Any>) {
    val iterator = stores.keys.iterator()
    while (iterator.hasNext()) {
      if (iterator.next() !in routes) iterator.remove()
    }
  }
}

/**
 * 当前 `NavEntry` 的状态仓库。不在导航栈内（预览 / 对话框独立组合）时为 null，
 * 所有 `rememberRoute*` 自动退化为普通 `remember` 行为。
 */
internal val LocalRouteStateStore = staticCompositionLocalOf<RouteStateStore?> { null }

/**
 * 页面级状态留存：语义与 `remember { mutableStateOf(init()) }` 相同，但压栈返回后保留。
 *
 * ⚠️ `key` 在**同一路由内必须唯一**（如 `"search.tab"` / `"page"`）；路由本身已是命名空间，
 *    不同页面可以复用同名 key。
 */
@Composable
fun <T> rememberRouteState(
  key: String,
  init: () -> T,
): MutableState<T> {
  val store = LocalRouteStateStore.current
  return remember(store, key) {
    store?.mutableState(key) { mutableStateOf(init()) } ?: mutableStateOf(init())
  }
}

/** Int 版 [rememberRouteState]（走 `mutableIntStateOf`，避免每帧装箱）。 */
@Composable
fun rememberRouteIntState(
  key: String,
  init: Int = 0,
): MutableState<Int> {
  val store = LocalRouteStateStore.current
  return remember(store, key) {
    store?.mutableState(key) { mutableIntStateOf(init) } ?: mutableIntStateOf(init)
  }
}

/** 可观察 Map 版 [rememberRouteState]（对应 `remember { mutableStateMapOf() }`）。 */
@Composable
fun <K, V> rememberRouteStateMap(key: String): SnapshotStateMap<K, V> {
  val store = LocalRouteStateStore.current
  return remember(store, key) {
    store?.stateMap(key) { mutableStateMapOf<K, V>() } ?: mutableStateMapOf<K, V>()
  }
}

/**
 * 路由级 [LazyListState]：替代 `rememberLazyListState()`。
 *
 * 中心跳过了 `rememberSaveable`（恢复值会被空列表夹到 0），改由本仓库保存下标 + 偏移；
 * 返回组合时先以离开时的位置建态，等列表**真正有数据**（`totalItemsCount > 0`）后
 * 再显式 `scrollToItem` 接回。首帧骨架 / 加载态期间不会被覆盖成 0。
 */
@Composable
fun rememberRouteListState(key: String = "list"): LazyListState {
  val store = LocalRouteStateStore.current ?: return rememberLazyListState()
  val saved = remember(store, key) { store.savedScroll(key) }
  val state = remember(store, key) {
    if (saved != null) LazyListState(saved[0], saved[1]) else LazyListState()
  }
  RouteScrollKeeper(
    saved = saved,
    totalItems = { state.layoutInfo.totalItemsCount },
    current = { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset },
    toItem = { index, offset -> state.scrollToItem(index, offset) },
    save = { index, offset -> store.saveScroll(key, index, offset) },
  )
  return state
}

/** 路由级 [LazyGridState]：替代 `rememberLazyGridState()`，恢复规则同 [rememberRouteListState]。 */
@Composable
fun rememberRouteGridState(key: String = "grid"): LazyGridState {
  val store = LocalRouteStateStore.current ?: return rememberLazyGridState()
  val saved = remember(store, key) { store.savedScroll(key) }
  val state = remember(store, key) {
    if (saved != null) LazyGridState(saved[0], saved[1]) else LazyGridState()
  }
  RouteScrollKeeper(
    saved = saved,
    totalItems = { state.layoutInfo.totalItemsCount },
    current = { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset },
    toItem = { index, offset -> state.scrollToItem(index, offset) },
    save = { index, offset -> store.saveScroll(key, index, offset) },
  )
  return state
}

/** 路由级 [ScrollState]：替代 `rememberScrollState()`（纵向 `Column.verticalScroll` 页面）。 */
@Composable
fun rememberRouteScrollState(key: String = "scroll"): ScrollState {
  val store = LocalRouteStateStore.current ?: return rememberScrollState()
  val saved = remember(store, key) { store.savedScroll(key)?.get(0) }
  val state = remember(store, key) { ScrollState(saved ?: 0) }
  var restored by remember(store, key) { mutableStateOf(saved == null || saved <= 0) }
  LaunchedEffect(restored) {
    if (!restored) {
      val max = snapshotFlow { state.maxValue }.first { it > 0 }
      state.scrollTo(saved!!.coerceAtMost(max))
      restored = true
    } else {
      snapshotFlow { if (state.maxValue > 0) state.value else null }
        .filterNotNull()
        .collect { value -> store.saveScroll(key, value, 0) }
    }
  }
  return state
}

/** 统一驱动的「恢复 → 持续记录」逻辑，列表 / 网格共用（两者没有带 scrollToItem 的共同父类）。 */
@Composable
private fun RouteScrollKeeper(
  saved: IntArray?,
  totalItems: () -> Int,
  current: () -> Pair<Int, Int>,
  toItem: suspend (index: Int, offset: Int) -> Unit,
  save: (index: Int, offset: Int) -> Unit,
) {
  var restored by remember { mutableStateOf(saved == null) }
  LaunchedEffect(restored) {
    if (!restored) {
      val target = saved ?: return@LaunchedEffect
      // 空列表上 scrollToItem 会被 clamp 成 0，必须等首帧真实数据落位
      val count = snapshotFlow { totalItems() }.first { it > 0 }
      val index = target[0].coerceIn(0, (count - 1).coerceAtLeast(0))
      toItem(index, target[1])
      restored = true
    } else {
      snapshotFlow {
        if (totalItems() > 0) current() else null
      }
        .filterNotNull()
        .collect { (index, offset) -> save(index, offset) }
    }
  }
}
