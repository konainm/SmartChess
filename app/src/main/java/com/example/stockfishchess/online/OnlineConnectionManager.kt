package com.example.stockfishchess.online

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
class OnlineConnectionManager {
    companion object {
        private const val TAG = "OnlineConnManager"
        private const val ROOMS_NODE = "rooms"
        private const val CODE_LENGTH = 6
        private const val MAX_ONLINE_PAYLOAD_CHARS = 256
        private const val MAX_ROOM_MESSAGES = 4000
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

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val database: FirebaseDatabase by lazy { FirebaseDatabase.getInstance() }

    private val _state = MutableStateFlow<OnlineConnectionState>(OnlineConnectionState.Idle)
    val state: StateFlow<OnlineConnectionState> = _state.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<NearbyMessage>(extraBufferCapacity = 64)
    val incomingMessages: SharedFlow<NearbyMessage> = _incomingMessages.asSharedFlow()

    private var activeRoomCode: String? = null
    private var activeRoomRef: DatabaseReference? = null
    private var roomValueListener: ValueEventListener? = null
    private var messagesChildListener: ChildEventListener? = null
    private var isHostRole: Boolean = false
    private var localUid: String? = null
    private var peerUid: String? = null
    private var localDisplayName: String = "Player"
    private var peerDisplayName: String = "Opponent"
    private var deliberateDisconnect: Boolean = false
    private val seenMessageIds = HashSet<String>()

    fun startHosting(playerName: String) {
        cleanupListenersOnly(removeRoomIfWaiting = true)
        isHostRole = true
        deliberateDisconnect = false
        localDisplayName = NearbyProtocol.sanitizePeerName(playerName, "Host")
        _state.value = OnlineConnectionState.CreatingRoom

        ensureAnonymousAuth(
            onSuccess = { uid ->
                localUid = uid
                tryCreateUniqueRoom(uid, attemptsLeft = 4)
            },
            onFailure = { msg ->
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
        cleanupListenersOnly(removeRoomIfWaiting = true)
        isHostRole = false
        deliberateDisconnect = false
        localDisplayName = NearbyProtocol.sanitizePeerName(playerName, "Player")
        _state.value = OnlineConnectionState.JoiningRoom(code)

        ensureAnonymousAuth(
            onSuccess = { uid ->
                localUid = uid
                val roomRef = database.reference.child(ROOMS_NODE).child(code)
                roomRef.get()
                    .addOnSuccessListener { snapshot ->
                        if (_state.value !is OnlineConnectionState.JoiningRoom) return@addOnSuccessListener
                        if (!snapshot.exists()) {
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
                                _state.value = OnlineConnectionState.Error(
                                    "You cannot join your own room from the same device."
                                )
                            }
                            status != "waiting" || !existingGuestUid.isNullOrBlank() -> {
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
                                        if (_state.value !is OnlineConnectionState.JoiningRoom) {
                                            roomRef.child("status").setValue("closed")
                                            return@addOnSuccessListener
                                        }
                                        activeRoomCode = code
                                        activeRoomRef = roomRef
                                        peerUid = hostUid
                                        peerDisplayName = hostName
                                        seenMessageIds.clear()
                                        roomRef.child("status").onDisconnect().setValue("closed")
                                        _state.value = OnlineConnectionState.Connected(
                                            roomCode = code,
                                            peerName = hostName,
                                            isHost = false
                                        )
                                        attachMessagesListener(roomRef, code, uid, hostUid)
                                        attachRoomStatusListener(roomRef, code, isHost = false)
                                    }
                                    .addOnFailureListener { e ->
                                        if (BuildConfig.DEBUG) Log.e(TAG, "joinRoom update failed", e)
                                        _state.value = OnlineConnectionState.Error(
                                            friendlyFirebaseError(e, "Could not join room ${formatRoomCode(code)}.")
                                        )
                                    }
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        if (BuildConfig.DEBUG) Log.e(TAG, "joinRoom get failed", e)
                        _state.value = OnlineConnectionState.Error(
                            friendlyFirebaseError(e, "Could not connect to SmartChess Online. Check your internet connection.")
                        )
                    }
            },
            onFailure = { msg ->
                _state.value = OnlineConnectionState.Error(msg)
            }
        )
    }

    fun sendMessage(message: NearbyMessage): Boolean {
        val currentState = _state.value
        if (currentState !is OnlineConnectionState.Connected) return false
        val roomRef = activeRoomRef ?: return false
        val uid = localUid ?: return false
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
        deliberateDisconnect = true
        cleanupListenersOnly(removeRoomIfWaiting = true)
        _state.value = OnlineConnectionState.Idle
    }

    fun disconnect(notifyPeer: Boolean = true) {
        val wasConnected = _state.value is OnlineConnectionState.Connected
        val roomRef = activeRoomRef
        if (notifyPeer && wasConnected && roomRef != null) {
            sendMessage(NearbyMessage.Leave)
        }
        deliberateDisconnect = true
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

    private fun tryCreateUniqueRoom(uid: String, attemptsLeft: Int) {
        if (_state.value !is OnlineConnectionState.CreatingRoom) return
        if (attemptsLeft <= 0) {
            _state.value = OnlineConnectionState.Error("Could not allocate a room code. Please try again.")
            return
        }
        val code = generateRoomCode()
        val roomRef = database.reference.child(ROOMS_NODE).child(code)
        roomRef.get()
            .addOnSuccessListener { snapshot ->
                if (_state.value !is OnlineConnectionState.CreatingRoom) return@addOnSuccessListener
                if (snapshot.exists()) {
                    tryCreateUniqueRoom(uid, attemptsLeft - 1)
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
                        if (_state.value !is OnlineConnectionState.CreatingRoom) {
                            roomRef.removeValue()
                            return@addOnSuccessListener
                        }
                        activeRoomCode = code
                        activeRoomRef = roomRef
                        seenMessageIds.clear()
                        roomRef.onDisconnect().removeValue()
                        attachRoomStatusListener(roomRef, code, isHost = true)
                        _state.value = OnlineConnectionState.WaitingForGuest(
                            roomCode = code,
                            hostName = localDisplayName
                        )
                    }
                    .addOnFailureListener { e ->
                        if (BuildConfig.DEBUG) Log.e(TAG, "createRoom setValue failed", e)
                        if (e.localizedMessage?.contains("Permission denied", ignoreCase = true) == true && attemptsLeft > 1) {
                            // Room code collision race; retry with a fresh code
                            tryCreateUniqueRoom(uid, attemptsLeft - 1)
                        } else {
                            _state.value = OnlineConnectionState.Error(
                                friendlyFirebaseError(e, "Failed to create online room. Please try again.")
                            )
                        }
                    }
            }
            .addOnFailureListener { e ->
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
                    cleanupListenersOnly(removeRoomIfWaiting = false)
                    _state.value = OnlineConnectionState.Disconnected("$peerDisplayName left the match.")
                }
            }

            override fun onCancelled(error: DatabaseError) {
                if (BuildConfig.DEBUG) Log.w(TAG, "roomValueListener cancelled: ${error.message}")
                if (activeRoomCode == code && !deliberateDisconnect) {
                    cleanupListenersOnly(removeRoomIfWaiting = false)
                    _state.value = OnlineConnectionState.Error("Lost connection to online match.")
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
