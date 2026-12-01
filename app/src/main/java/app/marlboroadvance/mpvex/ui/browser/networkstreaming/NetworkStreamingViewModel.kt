package app.marlboroadvance.mpvex.ui.browser.networkstreaming

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.marlboroadvance.mpvex.domain.network.ConnectionStatus
import app.marlboroadvance.mpvex.domain.network.NetworkConnection
import app.marlboroadvance.mpvex.repository.NetworkRepository
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.clients.AlistOtpRequiredException
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.clients.AlistSessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * ViewModel for managing network connections
 * Follows MVVM pattern with proper separation of concerns
 */
class NetworkStreamingViewModel(
  application: Application,
) : AndroidViewModel(application),
  KoinComponent {
  private val repository: NetworkRepository by inject()

  /**
   * Observable list of all saved network connections
   */
  val connections: StateFlow<List<NetworkConnection>> =
    repository
      .getAllConnections()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
      )

  /**
   * Observable connection statuses
   */
  val connectionStatuses: StateFlow<Map<Long, ConnectionStatus>> = repository.connectionStatuses

  /**
   * Add a new network connection
   */
  fun addConnection(connection: NetworkConnection) {
    viewModelScope.launch {
      repository.addConnection(connection)
    }
  }

  /**
   * Update an existing connection
   */
  fun updateConnection(connection: NetworkConnection) {
    viewModelScope.launch {
      repository.updateConnection(connection)
    }
  }

  /**
   * Delete a connection
   */
  fun deleteConnection(connection: NetworkConnection) {
    viewModelScope.launch {
      repository.deleteConnection(connection)
    }
  }

  /**
   * 置顶 / 取消置顶一个连接（只改列表顺序，不断开已有连接）
   */
  fun setPinned(id: Long, pinned: Boolean) {
    viewModelScope.launch {
      repository.setPinned(id, pinned)
    }
  }

  /**
   * 需要输入两步验证码时的提示（null = 不需要）。
   *
   * ## 为什么要等 `connect` 的结果才知道
   *
   * AList 没有「这个账号是否需要 2FA」的公开查询（`/api/me` 要登录后才看得到 `otp`），
   * 唯一可靠的办法就是登一次：`auth/login` 回 **402** 就说明要码。
   * 所以 [connect] 必须把异常类型留下来，不能只写进 `status.error` 字符串。
   */
  private val _otpPrompt = MutableStateFlow<OtpPrompt?>(null)
  val otpPrompt: StateFlow<OtpPrompt?> = _otpPrompt.asStateFlow()

  /**
   * Connect to a network share
   *
   * 失败原因里如果是「要两步验证码」，顺手把输入框弹出来；
   * 其余失败交给连接卡上的 `error` 显示，这里不重复提示。
   */
  fun connect(connection: NetworkConnection) {
    viewModelScope.launch {
      val failure = repository.connect(connection).exceptionOrNull()
      if (failure is AlistOtpRequiredException) {
        _otpPrompt.value = OtpPrompt(connection = connection, rejected = failure.codeRejected)
      }
    }
  }

  /** 提交两步验证码：存进会话态后立刻重连（token 只在登录那一刻才拿得到） */
  fun submitOtp(code: String) {
    val prompt = _otpPrompt.value ?: return
    AlistSessionState.putOtp(prompt.connection.id, code)
    _otpPrompt.value = null
    connect(prompt.connection)
  }

  /**
   * 关掉验证码输入框。
   *
   * ⚠️ 不清 [AlistSessionState] 里的旧码：如果是「码过期」导致的拒绝，用户下次点连接
   *    会带着同一个旧码再试一次（仍会弹框），但如果是网关卡住重试，旧码还有效 —— 清掉
   *    反而白让用户重输。
   */
  fun dismissOtpPrompt() {
    _otpPrompt.value = null
  }

  /**
   * Disconnect from a network share
   */
  fun disconnect(connection: NetworkConnection) {
    viewModelScope.launch {
      repository.disconnect(connection)
    }
  }

  override fun onCleared() {
    super.onCleared()
    // Clean up all connections when ViewModel is destroyed
    viewModelScope.launch {
      repository.disconnectAll()
    }
  }

  companion object {
    fun factory(application: Application): ViewModelProvider.Factory =
      viewModelFactory {
        initializer {
          NetworkStreamingViewModel(application)
        }
      }
  }
}

/**
 * 「这条连接要两步验证码」的提示状态。
 *
 * @param rejected true = 上一轮带上来的码被服务端拒了（提示语换成「验证码不正确或已过期」）
 */
data class OtpPrompt(
  val connection: NetworkConnection,
  val rejected: Boolean,
)
