package com.example.sms

import com.example.util.PhoneNumberUtilsExt
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class IncomingSmsLiveEvent(
    val threadId: Long,
    val address: String,
    val senderName: String,
    val body: String,
    val timestampMillis: Long,
    val subscriptionId: Int,
    val otpCode: String?,
    val isBlocked: Boolean = false,
    val isAutoArchived: Boolean = false
)

/**
 * Process-wide live bridge between Telephony BroadcastReceivers and the open UI / ViewModel.
 * Guarantees instant inbox & open-chat updates even when OEM ContentObservers are delayed or suppressed,
 * and prevents duplicate processing when both SMS_DELIVER and SMS_RECEIVED fire.
 */
object IncomingSmsEventBus {

    private const val DEDUP_WINDOW_MS = 6_000L

    private val _incomingEvents = MutableSharedFlow<IncomingSmsLiveEvent>(extraBufferCapacity = 32)
    val incomingEvents: SharedFlow<IncomingSmsLiveEvent> = _incomingEvents.asSharedFlow()

    private val _storeChangedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 32)
    val storeChangedEvents: SharedFlow<Unit> = _storeChangedEvents.asSharedFlow()

    private val _isAppInForeground = MutableStateFlow(false)
    val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

    private val _activeThreadId = MutableStateFlow<Long?>(null)
    private val _activeAddressMatchKey = MutableStateFlow<String?>(null)

    private val dedupLock = Any()
    private val recentSignatures = LinkedHashMap<String, Long>()

    fun setAppForeground(inForeground: Boolean) {
        _isAppInForeground.value = inForeground
    }

    fun setActiveConversation(threadId: Long?, address: String?) {
        _activeThreadId.value = threadId?.takeIf { it > 0L }
        _activeAddressMatchKey.value = address?.takeIf { it.isNotBlank() }?.let {
            PhoneNumberUtilsExt.matchKey(it)
        }
    }

    fun isViewingConversation(threadId: Long, address: String): Boolean {
        if (!_isAppInForeground.value) return false
        val openTid = _activeThreadId.value
        val openKey = _activeAddressMatchKey.value
        if (openTid != null && threadId > 0L && openTid == threadId) return true
        val incomingKey = PhoneNumberUtilsExt.matchKey(address)
        return !openKey.isNullOrBlank() && incomingKey.isNotBlank() && openKey == incomingKey
    }

    /**
     * Emits an incoming SMS event if an identical (sender + body) event wasn't already emitted
     * within [DEDUP_WINDOW_MS]. Returns true if emitted, false if deduplicated.
     */
    fun emitIncoming(event: IncomingSmsLiveEvent, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val signature = buildSignature(event.address, event.body)
        val shouldEmit = synchronized(dedupLock) {
            pruneExpiredLocked(nowMillis)
            val prev = recentSignatures[signature]
            if (prev != null && (nowMillis - prev) <= DEDUP_WINDOW_MS) {
                false
            } else {
                recentSignatures[signature] = nowMillis
                true
            }
        }
        if (shouldEmit) {
            _incomingEvents.tryEmit(event)
            _storeChangedEvents.tryEmit(Unit)
        }
        return shouldEmit
    }

    fun notifyStoreChanged() {
        _storeChangedEvents.tryEmit(Unit)
    }

    internal fun clearDedupForTest() {
        synchronized(dedupLock) {
            recentSignatures.clear()
        }
    }

    private fun buildSignature(address: String, body: String): String {
        val key = PhoneNumberUtilsExt.matchKey(address).ifBlank { address.trim().lowercase() }
        return "$key|${body.trim()}"
    }

    private fun pruneExpiredLocked(nowMillis: Long) {
        val iter = recentSignatures.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (nowMillis - entry.value > DEDUP_WINDOW_MS) {
                iter.remove()
            }
        }
    }
}
