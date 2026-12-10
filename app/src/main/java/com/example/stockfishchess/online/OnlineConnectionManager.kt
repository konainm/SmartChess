package com.example.stockfishchess.online

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.example.stockfishchess.BuildConfig
import com.example.stockfishchess.nearby.NearbyMessage
import com.example.stockfishchess.nearby.NearbyProtocol
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.charset.StandardCharsets
import java.security.SecureRandom

sealed interface OnlineConnectionState {
    data object Idle : OnlineConnectionState
    data object CreatingRoom : OnlineConnectionState
    data class WaitingForGuest(val roomCode: String, val hostName: String) : OnlineConnectionState
    data class JoiningRoom(val roomCode: String) : OnlineConnectionState
    data class Connected(
        val roomCode: String,
        val peerName: String,
        val isHost: Boolean
    ) : OnlineConnectionState
    data class Disconnected(val reason: String) : OnlineConnectionState
    data class Error(val message: String) : OnlineConnectionState
}

/**
 * Zero-account online 2-player chess transport backed by Firebase Anonymous Auth
 * and Firebase Realtime Database. Reuses [NearbyProtocol] for identical move,
 * timer, draw-offer, resign, and rematch semantics as Nearby Multiplayer.
 */
class OnlineConnectionManager(context: Context) {
    companion object {
        private const val TAG = "OnlineConnManager"
        private const val ROOMS_NODE = "rooms"
        private const val CODE_LENGTH = 6
        private const val MAX_ONLINE_PAYLOAD_CHARS = 256
        private const val MAX_ROOM_MESSAGES = 4000
        private const val OPERATION_TIMEOUT_MS = 12_000L
        private const val START_HANDSHAKE_TIMEOUT_MS = 12_000L
        private const val OFFLINE_GRACE_MS = 6_000L
        private const val SERVER_DISCONNECT_GRACE_MS = 8_000L
        // Unambiguous uppercase alphabet (excludes 0, 1, I, O)
        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val secureRandom = SecureRandom()

        fun generateRoomCode(): String {
            val chars = CharArray(CODE_LENGTH) {
                CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)]
            }
            return String(chars)
        }

        fun normalizeRoomCode(raw: String): String =
            raw.uppercase().filter { it in CODE_ALPHABET }.take(CODE_LENGTH)

        fun formatRoomCode(code: String): String {
            val clean = normalizeRoomCode(code)
            return if (clean.length > 3) "${clean.substring(0, 3)}-${clean.substring(3)}" else clean
        }

        fun isValidRoomCode(raw: String): Boolean = normalizeRoomCode(raw).length == CODE_LENGTH
    }

    private val appContext = context.applicationContext
    private val connectivityManager: ConnectivityManager? =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val database: FirebaseDatabase by lazy { FirebaseDatabase.getInstance() }

    private var currentDefaultNetwork: Network? = null
    private var isDefaultNetworkBlocked: Boolean = false
    private var lastLostNetwork: Network? = null
    private var lastLostAtElapsedMs: Long = 0L

    private val _state = MutableStateFlow<OnlineConnectionState>(OnlineConnectionState.Idle)
    val state: StateFlow<OnlineConnectionState> = _state.asStateFlow()

    private val _isInternetAvailable = MutableStateFlow(checkActiveInternet())
    val isInternetAvailable: StateFlow<Boolean> = _isInternetAvailable.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<NearbyMessage>(extraBufferCapacity = 64)
    val incomingMessages: SharedFlow<NearbyMessage> = _incomingMessages.asSharedFlow()

    private var activeRoomCode: String? = null
    private var activeRoomRef: DatabaseReference? = null
    private var roomValueListener: ValueEventListener? = null
    private var messagesChildListener: ChildEventListener? = null
    private var serverConnectedRef: DatabaseReference? = null
    private var serverConnectedListener: ValueEventListener? = null
    private var hasObservedServerConnected: Boolean = false
    private var isHostRole: Boolean = false
    private var localUid: String? = null
    private var peerUid: String? = null
    private var localDisplayName: String = "Player"
    private var peerDisplayName: String = "Opponent"
    private var deliberateDisconnect: Boolean = false
    private var operationSeq: Int = 0
    private val seenMessageIds = HashSet<String>()

    private var operationTimeoutRunnable: Runnable? = null
    private var startHandshakeTimeoutRunnable: Runnable? = null
    private var offlineGraceRunnable: Runnable? = null
    private var serverDisconnectGraceRunnable: Runnable? = null
    private var delayedRecheckRunnables: MutableList<Runnable> = mutableListOf()
    private var networkCallbackRegistered: Boolean = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            mainHandler.post {
                currentDefaultNetwork = network
                isDefaultNetworkBlocked = false
                if (lastLostNetwork == network) {
                    lastLostNetwork = null
                }
                handleConnectivityUpdate(checkActiveInternet())
                scheduleDelayedConnectivityRechecks()
            }
        }

        override fun onLost(network: Network) {
            mainHandler.post {
                lastLostNetwork = network
                lastLostAtElapsedMs = SystemClock.elapsedRealtime()
                if (currentDefaultNetwork == null || currentDefaultNetwork == network) {
                    currentDefaultNetwork = null
                    isDefaultNetworkBlocked = false
                    // With registerDefaultNetworkCallback, onLost indicates the system default
                    // network is gone; update immediately without racing cm.activeNetwork teardown.
                    handleConnectivityUpdate(false)
                    scheduleDelayedConnectivityRechecks()
                } else {
                    handleConnectivityUpdate(checkActiveInternet())
                }
            }
        }

        override fun onUnavailable() {
            mainHandler.post {
                currentDefaultNetwork = null
                isDefaultNetworkBlocked = false
                handleConnectivityUpdate(false)
            }
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val capsOnline = isCapabilitiesOnline(networkCapabilities)
            mainHandler.post {
                currentDefaultNetwork = network
                if (capsOnline && lastLostNetwork == network) {
                    lastLostNetwork = null
                }
                handleConnectivityUpdate(capsOnline && !isDefaultNetworkBlocked)
            }
        }

        override fun onBlockedStatusChanged(network: Network, blocked: Boolean) {
            mainHandler.post {
                if (currentDefaultNetwork == null || currentDefaultNetwork == network) {
                    isDefaultNetworkBlocked = blocked
                    handleConnectivityUpdate(!blocked && checkActiveInternet())
                }
            }
        }
    }

    init {
        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = connectivityManager != null
        }.onFailure { e ->
            if (BuildConfig.DEBUG) Log.w(TAG, "Failed to register network callback", e)
        }
    }

    fun refreshNetworkState(): Boolean {
        val online = checkActiveInternet()
        handleConnectivityUpdate(online)
        return online
    }

    private fun scheduleDelayedConnectivityRechecks() {
        cancelDelayedConnectivityRechecks()
        for (delayMs in listOf(500L, 1500L)) {
            val runnable = Runnable {
                handleConnectivityUpdate(checkActiveInternet())
            }
            delayedRecheckRunnables.add(runnable)
            mainHandler.postDelayed(runnable, delayMs)
        }
    }

    private fun cancelDelayedConnectivityRechecks() {
        for (runnable in delayedRecheckRunnables) {
            mainHandler.removeCallbacks(runnable)
        }
        delayedRecheckRunnables.clear()
    }

    private fun isCapabilitiesOnline(caps: NetworkCapabilities?): Boolean {
        if (caps == null) return false
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        if (!hasInternet) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        ) {
            return false
        }
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)
    }

    private fun checkActiveInternet(): Boolean {
        val cm = connectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        if (active == lastLostNetwork &&
            SystemClock.elapsedRealtime() - lastLostAtElapsedMs < 2_000L
        ) {
            return false
        }
        if (isDefaultNetworkBlocked && active == currentDefaultNetwork) {
            return false
        }
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return isCapabilitiesOnline(caps)
    }

    private fun handleConnectivityUpdate(isOnline: Boolean) {
        _isInternetAvailable.value = isOnline
        if (isOnline) {
            cancelOfflineGraceTimer()
            return
        }
        when (_state.value) {
            is OnlineConnectionState.CreatingRoom,
            is OnlineConnectionState.JoiningRoom -> {
                operationSeq++
                cancelAllTimers()
                cleanupListenersOnly(removeRoomIfWaiting = false)
                _state.value = OnlineConnectionState.Error(
                    "No internet connection. Please check your network and try again."
                )
            }
            is OnlineConnectionState.WaitingForGuest -> {
                scheduleOfflineGraceTimer(
                    message = "Internet connection lost. Your room was closed.",
                    asDisconnect = false
                )
            }
            is OnlineConnectionState.Connected -> {
                scheduleOfflineGraceTimer(
                    message = "Internet connection lost.",
                    asDisconnect = true
                )
            }
            else -> Unit
        }
    }

    private fun scheduleOperationTimeout(seq: Int, timeoutMessage: String) {
        cancelOperationTimeout()
        val runnable = Runnable {
            if (operationSeq != seq) return@Runnable
            if (_state.value is OnlineConnectionState.CreatingRoom ||
                _state.value is OnlineConnectionState.JoiningRoom
            ) {
                operationSeq++
                cancelAllTimers()
                cleanupListenersOnly(removeRoomIfWaiting = false)
                _state.value = OnlineConnectionState.Error(timeoutMessage)
            }
        }
        operationTimeoutRunnable = runnable
        mainHandler.postDelayed(runnable, OPERATION_TIMEOUT_MS)
    }

    private fun cancelOperationTimeout() {
        operationTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        operationTimeoutRunnable = null
    }

    private fun scheduleStartHandshakeTimeout(seq: Int) {
        cancelStartHandshakeTimeout()
        val runnable = Runnable {
            if (operationSeq != seq) return@Runnable
            if (_state.value is OnlineConnectionState.Connected && !isHostRole) {
                operationSeq++
                cancelAllTimers()
                deliberateDisconnect = true
                activeRoomRef?.child("status")?.onDisconnect()?.cancel()
                activeRoomRef?.child("status")?.setValue("closed")
                cleanupListenersOnly(removeRoomIfWaiting = false)
                _state.value = OnlineConnectionState.Error(
                    "Host did not start the match in time. Please try joining again."
                )
            }
        }
        startHandshakeTimeoutRunnable = runnable
        mainHandler.postDelayed(runnable, START_HANDSHAKE_TIMEOUT_MS)
    }

    fun cancelStartHandshakeTimeout() {
        startHandshakeTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        startHandshakeTimeoutRunnable = null
    }

    private fun scheduleOfflineGraceTimer(message: String, asDisconnect: Boolean) {
        if (offlineGraceRunnable != null) return
        val runnable = Runnable {
            offlineGraceRunnable = null
            val stillOffline = !checkActiveInternet()
            _isInternetAvailable.value = !stillOffline
            if (!stillOffline || deliberateDisconnect) return@Runnable
            val current = _state.value
            if ((asDisconnect && current is OnlineConnectionState.Connected) ||
                (!asDisconnect && current is OnlineConnectionState.WaitingForGuest)
            ) {
                operationSeq++
                cancelAllTimers()
                cleanupListenersOnly(removeRoomIfWaiting = false)
                _state.value = if (asDisconnect) {
                    OnlineConnectionState.Disconnected(message)
                } else {
                    OnlineConnectionState.Error(message)
                }
            }
        }
        offlineGraceRunnable = runnable
        mainHandler.postDelayed(runnable, OFFLINE_GRACE_MS)
    }

    private fun cancelOfflineGraceTimer() {
        offlineGraceRunnable?.let { mainHandler.removeCallbacks(it) }
        offlineGraceRunnable = null
    }

    private fun scheduleServerDisconnectGraceTimer() {
        if (serverDisconnectGraceRunnable != null) return
        val runnable = Runnable {
            serverDisconnectGraceRunnable = null
            if (deliberateDisconnect) return@Runnable
            when (_state.value) {
                is OnlineConnectionState.Connected -> {
                    operationSeq++
                    cancelAllTimers()
                    cleanupListenersOnly(removeRoomIfWaiting = false)
                    _state.value = OnlineConnectionState.Disconnected(
                        "Lost connection to online servers."
                    )
                }
                is OnlineConnectionState.WaitingForGuest -> {
                    operationSeq++
                    cancelAllTimers()
                    cleanupListenersOnly(removeRoomIfWaiting = false)
                    _state.value = OnlineConnectionState.Error(
                        "Lost connection to online servers. Your room was closed."
                    )
                }
                else -> Unit
            }
        }
        serverDisconnectGraceRunnable = runnable
        mainHandler.postDelayed(runnable, SERVER_DISCONNECT_GRACE_MS)
    }

    private fun cancelServerDisconnectGraceTimer() {
        serverDisconnectGraceRunnable?.let { mainHandler.removeCallbacks(it) }
        serverDisconnectGraceRunnable = null
    }

    private fun cancelAllTimers() {
        cancelOperationTimeout()
        cancelStartHandshakeTimeout()
        cancelOfflineGraceTimer()
        cancelServerDisconnectGraceTimer()
    }

    private fun attachServerConnectionMonitor() {
        detachServerConnectionMonitor()
        hasObservedServerConnected = false
        val ref = database.getReference(".info/connected")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = snapshot.getValue(Boolean::class.java) == true
                if (connected) {
                    hasObservedServerConnected = true
                    cancelServerDisconnectGraceTimer()
                } else if (hasObservedServerConnected && !deliberateDisconnect) {
                    if (_state.value is OnlineConnectionState.Connected ||
                        _state.value is OnlineConnectionState.WaitingForGuest
                    ) {
                        scheduleServerDisconnectGraceTimer()
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        serverConnectedRef = ref
        serverConnectedListener = listener
        ref.addValueEventListener(listener)
    }

    private fun detachServerConnectionMonitor() {
        val ref = serverConnectedRef
        val listener = serverConnectedListener
        if (ref != null && listener != null) {
            ref.removeEventListener(listener)
        }
        serverConnectedRef = null
        serverConnectedListener = null
        hasObservedServerConnected = false
        cancelServerDisconnectGraceTimer()
    }

    fun startHosting(playerName: String) {
        if (!refreshNetworkState()) {
            _state.value = OnlineConnectionState.Error(
                "No internet connection. Connect to Wi-Fi or mobile data and try again."
            )
            return
        }
        operationSeq++
        val seq = operationSeq
        cancelAllTimers()
        cleanupListenersOnly(removeRoomIfWaiting = true)
        isHostRole = true
        deliberateDisconnect = false
        localDisplayName = NearbyProtocol.sanitizePeerName(playerName, "Host")
        _state.value = OnlineConnectionState.CreatingRoom
        scheduleOperationTimeout(
            seq = seq,
            timeoutMessage = "Connection timed out while creating the room. Check your internet connection and try again."
        )

        ensureAnonymousAuth(
            onSuccess = { uid ->
                if (operationSeq != seq) return@ensureAnonymousAuth
                localUid = uid
                tryCreateUniqueRoom(uid, seq, attemptsLeft = 4)
            },
            onFailure = { msg ->
                if (operationSeq != seq) return@ensureAnonymousAuth
                cancelOperationTimeout()
                _state.value = OnlineConnectionState.Error(msg)
            }
        )
    }

    fun joinRoom(rawCode: String, playerName: String) {
        val code = normalizeRoomCode(rawCode)
        if (code.length != CODE_LENGTH) {
            _state.value = OnlineConnectionState.Error("Please enter a valid 6-character room code.")
            return
        }
        if (!refreshNetworkState()) {
            _state.value = OnlineConnectionState.Error(
                "No internet connection. Connect to Wi-Fi or mobile data and try again."
            )
            return
        }
        operationSeq++
        val seq = operationSeq
        cancelAllTimers()
        cleanupListenersOnly(removeRoomIfWaiting = true)
        isHostRole = false
        deliberateDisconnect = false
        localDisplayName = NearbyProtocol.sanitizePeerName(playerName, "Player")
        _state.value = OnlineConnectionState.JoiningRoom(code)
        scheduleOperationTimeout(
            seq = seq,
            timeoutMessage = "Connection timed out while joining room ${formatRoomCode(code)}. Check your internet connection and try again."
        )

        ensureAnonymousAuth(
            onSuccess = { uid ->
                if (operationSeq != seq) return@ensureAnonymousAuth
                localUid = uid
                val roomRef = database.reference.child(ROOMS_NODE).child(code)
                roomRef.get()
                    .addOnSuccessListener { snapshot ->
                        if (operationSeq != seq || _state.value !is OnlineConnectionState.JoiningRoom) {
                            return@addOnSuccessListener
                        }
                        if (!snapshot.exists()) {
                            cancelOperationTimeout()
                            _state.value = OnlineConnectionState.Error(
                                "Room ${formatRoomCode(code)} was not found. Check the code and try again."
                            )
                            return@addOnSuccessListener
                        }
                        val status = snapshot.child("status").getValue(String::class.java)
                        val hostUid = snapshot.child("hostUid").getValue(String::class.java)
                        val existingGuestUid = snapshot.child("guestUid").getValue(String::class.java)
                        val hostName = NearbyProtocol.sanitizePeerName(
                            snapshot.child("hostName").getValue(String::class.java).orEmpty(),
                            "Host"
                        )
                        when {
                            hostUid == uid -> {
                                cancelOperationTimeout()
                                _state.value = OnlineConnectionState.Error(
                                    "You cannot join your own room from the same device."
                                )
                            }
                            status != "waiting" || !existingGuestUid.isNullOrBlank() -> {
                                cancelOperationTimeout()
                                _state.value = OnlineConnectionState.Error(
                                    "Room ${formatRoomCode(code)} is already full or closed."
                                )
                            }
                            else -> {
                                val joinUpdates = mapOf<String, Any>(
                                    "guestUid" to uid,
                                    "guestName" to localDisplayName,
                                    "status" to "connected"
                                )
                                roomRef.updateChildren(joinUpdates)
                                    .addOnSuccessListener {
                                        if (operationSeq != seq || _state.value !is OnlineConnectionState.JoiningRoom) {
                                            roomRef.child("status").setValue("closed")
                                            return@addOnSuccessListener
                                        }
                                        cancelOperationTimeout()
                                        activeRoomCode = code
                                        activeRoomRef = roomRef
                                        peerUid = hostUid
                                        peerDisplayName = hostName
                                        seenMessageIds.clear()
                                        roomRef.child("status").onDisconnect().setValue("closed")
                                        attachServerConnectionMonitor()
                                        _state.value = OnlineConnectionState.Connected(
                                            roomCode = code,
                                            peerName = hostName,
                                            isHost = false
                                        )
                                        scheduleStartHandshakeTimeout(seq)
                                        attachMessagesListener(roomRef, code, uid, hostUid)
                                        attachRoomStatusListener(roomRef, code, isHost = false)
                                    }
                                    .addOnFailureListener { e ->
                                        if (operationSeq != seq) return@addOnFailureListener
                                        cancelOperationTimeout()
                                        if (BuildConfig.DEBUG) Log.e(TAG, "joinRoom update failed", e)
                                        _state.value = OnlineConnectionState.Error(
                                            friendlyFirebaseError(e, "Could not join room ${formatRoomCode(code)}.")
                                        )
                                    }
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        if (operationSeq != seq) return@addOnFailureListener
                        cancelOperationTimeout()
                        if (BuildConfig.DEBUG) Log.e(TAG, "joinRoom get failed", e)
                        _state.value = OnlineConnectionState.Error(
                            friendlyFirebaseError(e, "Could not connect to SmartChess Online. Check your internet connection.")
                        )
                    }
            },
            onFailure = { msg ->
                if (operationSeq != seq) return@ensureAnonymousAuth
                cancelOperationTimeout()
                _state.value = OnlineConnectionState.Error(msg)
            }
        )
    }

    fun sendMessage(message: NearbyMessage): Boolean {
        val currentState = _state.value
        if (currentState !is OnlineConnectionState.Connected) return false
        val roomRef = activeRoomRef ?: return false
        val uid = localUid ?: return false
        if (!checkActiveInternet()) {
            _isInternetAvailable.value = false
            scheduleOfflineGraceTimer(
                message = "Internet connection lost.",
                asDisconnect = true
            )
            return false
        }
        val payloadStr = String(NearbyProtocol.encode(message), StandardCharsets.UTF_8)
        if (payloadStr.isEmpty() || payloadStr.length > MAX_ONLINE_PAYLOAD_CHARS) return false
        val msgData = mapOf<String, Any>(
            "senderUid" to uid,
            "payload" to payloadStr,
            "ts" to ServerValue.TIMESTAMP
        )
        roomRef.child("messages").push().setValue(msgData)
            .addOnFailureListener { e ->
                if (BuildConfig.DEBUG) Log.e(TAG, "sendMessage failed", e)
            }
        return true
    }

    fun cancelHostingOrJoining() {
        operationSeq++
        deliberateDisconnect = true
        cancelAllTimers()
        cleanupListenersOnly(removeRoomIfWaiting = true)
        _state.value = OnlineConnectionState.Idle
    }

    fun disconnect(notifyPeer: Boolean = true) {
        val wasConnected = _state.value is OnlineConnectionState.Connected
        val roomRef = activeRoomRef
        if (notifyPeer && wasConnected && roomRef != null && checkActiveInternet()) {
            sendMessage(NearbyMessage.Leave)
        }
        operationSeq++
        deliberateDisconnect = true
        cancelAllTimers()
        if (roomRef != null) {
            roomRef.onDisconnect().cancel()
            roomRef.child("status").onDisconnect().cancel()
            if (wasConnected) {
                roomRef.child("status").setValue("closed")
            } else if (isHostRole) {
                roomRef.removeValue()
            }
        }
        cleanupListenersOnly(removeRoomIfWaiting = false)
        _state.value = OnlineConnectionState.Idle
    }

    fun clearError() {
        if (_state.value is OnlineConnectionState.Error || _state.value is OnlineConnectionState.Disconnected) {
            _state.value = OnlineConnectionState.Idle
        }
    }

    fun release() {
        cancelAllTimers()
        cancelDelayedConnectivityRechecks()
        cleanupListenersOnly(removeRoomIfWaiting = false)
        if (networkCallbackRegistered) {
            runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
            networkCallbackRegistered = false
        }
    }

    private fun ensureAnonymousAuth(
        onSuccess: (uid: String) -> Unit,
        onFailure: (message: String) -> Unit
    ) {
        val current = auth.currentUser
        if (current != null) {
            onSuccess(current.uid)
            return
        }
        auth.signInAnonymously()
            .addOnSuccessListener { result ->
                val uid = result.user?.uid
                if (uid != null) {
                    onSuccess(uid)
                } else {
                    onFailure("Could not initialize online session. Please try again.")
                }
            }
            .addOnFailureListener { e ->
                if (BuildConfig.DEBUG) Log.e(TAG, "signInAnonymously failed", e)
                onFailure(friendlyFirebaseError(e, "No internet connection. Please check your network and try again."))
            }
    }

    private fun tryCreateUniqueRoom(uid: String, seq: Int, attemptsLeft: Int) {
        if (operationSeq != seq || _state.value !is OnlineConnectionState.CreatingRoom) return
        if (attemptsLeft <= 0) {
            cancelOperationTimeout()
            _state.value = OnlineConnectionState.Error("Could not allocate a room code. Please try again.")
            return
        }
        val code = generateRoomCode()
        val roomRef = database.reference.child(ROOMS_NODE).child(code)
        roomRef.get()
            .addOnSuccessListener { snapshot ->
                if (operationSeq != seq || _state.value !is OnlineConnectionState.CreatingRoom) return@addOnSuccessListener
                if (snapshot.exists()) {
                    tryCreateUniqueRoom(uid, seq, attemptsLeft - 1)
                    return@addOnSuccessListener
                }
                val roomData = mapOf<String, Any>(
                    "hostUid" to uid,
                    "hostName" to localDisplayName,
                    "status" to "waiting",
                    "createdAt" to ServerValue.TIMESTAMP
                )
                roomRef.setValue(roomData)
                    .addOnSuccessListener {
                        if (operationSeq != seq || _state.value !is OnlineConnectionState.CreatingRoom) {
                            roomRef.removeValue()
                            return@addOnSuccessListener
                        }
                        cancelOperationTimeout()
                        activeRoomCode = code
                        activeRoomRef = roomRef
                        seenMessageIds.clear()
                        roomRef.onDisconnect().removeValue()
                        attachServerConnectionMonitor()
                        attachRoomStatusListener(roomRef, code, isHost = true)
                        _state.value = OnlineConnectionState.WaitingForGuest(
                            roomCode = code,
                            hostName = localDisplayName
                        )
                    }
                    .addOnFailureListener { e ->
                        if (operationSeq != seq) return@addOnFailureListener
                        if (BuildConfig.DEBUG) Log.e(TAG, "createRoom setValue failed", e)
                        if (e.localizedMessage?.contains("Permission denied", ignoreCase = true) == true && attemptsLeft > 1) {
                            // Room code collision race; retry with a fresh code
                            tryCreateUniqueRoom(uid, seq, attemptsLeft - 1)
                        } else {
                            cancelOperationTimeout()
                            _state.value = OnlineConnectionState.Error(
                                friendlyFirebaseError(e, "Failed to create online room. Please try again.")
                            )
                        }
                    }
            }
            .addOnFailureListener { e ->
                if (operationSeq != seq) return@addOnFailureListener
                cancelOperationTimeout()
                if (BuildConfig.DEBUG) Log.e(TAG, "createRoom check failed", e)
                _state.value = OnlineConnectionState.Error(
                    friendlyFirebaseError(e, "Could not reach online servers. Check your internet connection.")
                )
            }
    }

    private fun attachRoomStatusListener(roomRef: DatabaseReference, code: String, isHost: Boolean) {
        roomValueListener?.let { roomRef.removeEventListener(it) }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (activeRoomCode != code) return
                if (!snapshot.exists()) {
                    if (_state.value is OnlineConnectionState.Connected && !deliberateDisconnect) {
                        cancelAllTimers()
                        cleanupListenersOnly(removeRoomIfWaiting = false)
                        _state.value = OnlineConnectionState.Disconnected("$peerDisplayName disconnected.")
                    }
                    return
                }
                val status = snapshot.child("status").getValue(String::class.java)
                if (isHost && _state.value is OnlineConnectionState.WaitingForGuest && status == "connected") {
                    val guestUid = snapshot.child("guestUid").getValue(String::class.java)
                    if (!guestUid.isNullOrBlank()) {
                        val guestName = NearbyProtocol.sanitizePeerName(
                            snapshot.child("guestName").getValue(String::class.java).orEmpty(),
                            "Opponent"
                        )
                        peerUid = guestUid
                        peerDisplayName = guestName
                        // Switch onDisconnect from removing room to marking closed so guest gets a clean disconnect notice
                        roomRef.onDisconnect().cancel()
                        roomRef.child("status").onDisconnect().setValue("closed")
                        val uid = localUid ?: return
                        _state.value = OnlineConnectionState.Connected(
                            roomCode = code,
                            peerName = guestName,
                            isHost = true
                        )
                        attachMessagesListener(roomRef, code, uid, guestUid)
                    }
                } else if (status == "closed" && _state.value is OnlineConnectionState.Connected && !deliberateDisconnect) {
                    cancelAllTimers()
                    cleanupListenersOnly(removeRoomIfWaiting = false)
                    _state.value = OnlineConnectionState.Disconnected("$peerDisplayName left the match.")
                }
            }

            override fun onCancelled(error: DatabaseError) {
                if (BuildConfig.DEBUG) Log.w(TAG, "roomValueListener cancelled: ${error.message}")
                if (activeRoomCode == code && !deliberateDisconnect) {
                    cancelAllTimers()
                    cleanupListenersOnly(removeRoomIfWaiting = false)
                    _state.value = OnlineConnectionState.Disconnected("Lost connection to online match.")
                }
            }
        }
        roomValueListener = listener
        roomRef.addValueEventListener(listener)
    }

    private fun attachMessagesListener(
        roomRef: DatabaseReference,
        code: String,
        myUid: String,
        expectedPeerUid: String?
    ) {
        val messagesRef = roomRef.child("messages")
        messagesChildListener?.let { messagesRef.removeEventListener(it) }
        val childListener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                if (activeRoomCode != code || _state.value !is OnlineConnectionState.Connected) return
                val msgId = snapshot.key ?: return
                if (!seenMessageIds.add(msgId)) return
                if (seenMessageIds.size > MAX_ROOM_MESSAGES) {
                    // Guard against message-flood memory abuse from a modified client
                    disconnect(notifyPeer = false)
                    _state.value = OnlineConnectionState.Disconnected("Match closed due to excessive traffic.")
                    return
                }
                val senderUid = snapshot.child("senderUid").getValue(String::class.java) ?: return
                if (senderUid == myUid) return
                if (expectedPeerUid != null && senderUid != expectedPeerUid) return
                val payload = snapshot.child("payload").getValue(String::class.java) ?: return
                if (payload.isEmpty() || payload.length > MAX_ONLINE_PAYLOAD_CHARS) return
                val bytes = payload.toByteArray(StandardCharsets.UTF_8)
                val decoded = NearbyProtocol.decode(bytes) ?: return
                if (BuildConfig.DEBUG) Log.d(TAG, "Received online message: $decoded")
                _incomingMessages.tryEmit(decoded)
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) {
                if (BuildConfig.DEBUG) Log.w(TAG, "messagesChildListener cancelled: ${error.message}")
            }
        }
        messagesChildListener = childListener
        messagesRef.addChildEventListener(childListener)
    }

    private fun cleanupListenersOnly(removeRoomIfWaiting: Boolean) {
        detachServerConnectionMonitor()
        val roomRef = activeRoomRef
        if (roomRef != null) {
            roomValueListener?.let { roomRef.removeEventListener(it) }
            messagesChildListener?.let { roomRef.child("messages").removeEventListener(it) }
            if (removeRoomIfWaiting && _state.value is OnlineConnectionState.WaitingForGuest) {
                roomRef.onDisconnect().cancel()
                roomRef.removeValue()
            }
        }
        roomValueListener = null
        messagesChildListener = null
        activeRoomRef = null
        activeRoomCode = null
        peerUid = null
        seenMessageIds.clear()
    }

    private fun friendlyFirebaseError(e: Exception, fallback: String): String {
        val msg = e.localizedMessage.orEmpty()
        return when {
            msg.contains("network", ignoreCase = true) ||
                msg.contains("Unable to resolve host", ignoreCase = true) ->
                "No internet connection. Please check your network and try again."
            msg.contains("Permission denied", ignoreCase = true) ->
                "Room is no longer available. Please check the code and try again."
            else -> fallback
        }
    }
}
