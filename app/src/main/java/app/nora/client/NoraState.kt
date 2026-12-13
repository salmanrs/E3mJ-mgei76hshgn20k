package app.nora.client

import java.net.Socket
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VpnStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

object NoraState {
    @Volatile
    var protectSocket: ((Socket) -> Boolean)? = null

    private val mutableStatus = MutableStateFlow(VpnStatus.DISCONNECTED)
    private val mutableProfile = MutableStateFlow<String?>(null)
    private val mutableMessage = MutableStateFlow<String?>(null)

    val status = mutableStatus.asStateFlow()
    val activeProfile = mutableProfile.asStateFlow()
    val message = mutableMessage.asStateFlow()

    fun update(status: VpnStatus, profile: String? = null, message: String? = null) {
        mutableStatus.value = status
        mutableProfile.value = profile
        mutableMessage.value = message
    }
}
