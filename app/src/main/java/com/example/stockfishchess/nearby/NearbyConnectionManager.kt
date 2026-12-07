package com.example.stockfishchess.nearby

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.stockfishchess.BuildConfig
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class DiscoveredHost(
    val endpointId: String,
    val name: String
)

sealed interface NearbyConnectionState {
    data object Idle : NearbyConnectionState
    data class Advertising(val hostName: String) : NearbyConnectionState
    data class Discovering(val hosts: List<DiscoveredHost>) : NearbyConnectionState
    data class Connecting(val endpointId: String, val peerName: String) : NearbyConnectionState
    data class ConfirmingConnection(
        val endpointId: String,
        val peerName: String,
        val authDigits: String,
        val isIncoming: Boolean,
        val localAccepted: Boolean = false
    ) : NearbyConnectionState
    data class Connected(
        val endpointId: String,
        val peerName: String,
        val isHost: Boolean
    ) : NearbyConnectionState
    data class Disconnected(val reason: String) : NearbyConnectionState
    data class Error(val message: String) : NearbyConnectionState
}

class NearbyConnectionManager(context: Context) {
    companion object {
        private const val TAG = "NearbyConnManager"
        private const val SERVICE_ID = "com.example.smartchess.nearby"
        private const val MAX_DISCOVERED_HOSTS = 32
        private const val CONNECT_TIMEOUT_MS = 15_000L
        private const val START_HANDSHAKE_TIMEOUT_MS = 12_000L
        private val STRATEGY = Strategy.P2P_POINT_TO_POINT
    }

    private val appContext = context.applicationContext
    private val connectionsClient: ConnectionsClient by lazy { Nearby.getConnectionsClient(appContext) }
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow<NearbyConnectionState>(NearbyConnectionState.Idle)
    val state: StateFlow<NearbyConnectionState> = _state.asStateFlow()

    private val _isBluetoothEnabled = MutableStateFlow(checkBluetoothEnabled())
    val isBluetoothEnabled: StateFlow<Boolean> = _isBluetoothEnabled.asStateFlow()

    private val _isWifiEnabled = MutableStateFlow(checkWifiEnabled())
    val isWifiEnabled: StateFlow<Boolean> = _isWifiEnabled.asStateFlow()

    private val _localNotice = MutableStateFlow<String?>(null)
    val localNotice: StateFlow<String?> = _localNotice.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<NearbyMessage>(extraBufferCapacity = 64)
    val incomingMessages: SharedFlow<NearbyMessage> = _incomingMessages.asSharedFlow()

    private val discoveredHosts = linkedMapOf<String, DiscoveredHost>()
    private var isHostRole: Boolean = false
    private var localDisplayName: String = "Player"
    private var activeEndpointId: String? = null
    private var locallyRejectedEndpointId: String? = null
    private var pendingPeerName: String = "Opponent"
    private var deliberateDisconnect: Boolean = false
    private var operationSeq: Int = 0
    private var connectTimeoutRunnable: Runnable? = null
    private var startHandshakeTimeoutRunnable: Runnable? = null
    private var radioReceiverRegistered: Boolean = false

    private val radioStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            mainHandler.post { refreshRadioStates() }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                radioStateReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            radioReceiverRegistered = true
        }.onFailure { e ->
            if (BuildConfig.DEBUG) Log.w(TAG, "Failed to register radio receiver", e)
        }
    }

    fun hasAnyNearbyRadio(): Boolean = _isBluetoothEnabled.value || _isWifiEnabled.value

    fun refreshRadioStates(): Boolean {
        val bt = checkBluetoothEnabled()
        val wifi = checkWifiEnabled()
        _isBluetoothEnabled.value = bt
        _isWifiEnabled.value = wifi
        val anyOn = bt || wifi
        if (!anyOn) {
            when (_state.value) {
                is NearbyConnectionState.Advertising,
                is NearbyConnectionState.Discovering,
                is NearbyConnectionState.Connecting,
                is NearbyConnectionState.ConfirmingConnection -> {
                    operationSeq++
                    cancelAllTimers()
                    stopInternal(resetToIdle = false)
                    _state.value = NearbyConnectionState.Error(
                        "Bluetooth and Wi-Fi were turned off. Turn on at least one to host or join a Nearby game."
                    )
                }
                is NearbyConnectionState.Connected -> {
                    operationSeq++
                    cancelAllTimers()
                    stopInternal(resetToIdle = false)
                    _state.value = NearbyConnectionState.Disconnected(
                        "Bluetooth and Wi-Fi were turned off."
                    )
                }
                else -> Unit
            }
        }
        return anyOn
    }

    private fun checkBluetoothEnabled(): Boolean = runCatching {
        val bm = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        bm?.adapter?.isEnabled == true
    }.getOrDefault(false)

    private fun checkWifiEnabled(): Boolean = runCatching {
        val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wm?.isWifiEnabled == true
    }.getOrDefault(false)

    private fun scheduleConnectTimeout(seq: Int, message: String) {
        cancelConnectTimeout()
        val runnable = Runnable {
            if (operationSeq != seq) return@Runnable
            val current = _state.value
            if (current is NearbyConnectionState.Connecting ||
                current is NearbyConnectionState.ConfirmingConnection
            ) {
                val ep = activeEndpointId
                if (ep != null) {
                    locallyRejectedEndpointId = ep
                    connectionsClient.rejectConnection(ep)
                    connectionsClient.disconnectFromEndpoint(ep)
                }
                activeEndpointId = null
                _state.value = NearbyConnectionState.Error(message)
            }
        }
        connectTimeoutRunnable = runnable
        mainHandler.postDelayed(runnable, CONNECT_TIMEOUT_MS)
    }

    private fun cancelConnectTimeout() {
        connectTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        connectTimeoutRunnable = null
    }

    private fun scheduleStartHandshakeTimeout(seq: Int) {
        cancelStartHandshakeTimeout()
        val runnable = Runnable {
            if (operationSeq != seq) return@Runnable
            if (_state.value is NearbyConnectionState.Connected && !isHostRole) {
                deliberateDisconnect = true
                stopInternal(resetToIdle = false)
                _state.value = NearbyConnectionState.Error(
                    "Host did not start the match in time. Please try again."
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

    private fun cancelAllTimers() {
        cancelConnectTimeout()
        cancelStartHandshakeTimeout()
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            // Strictly enforce authenticated, connected active endpoint
            val currentState = _state.value
            if (currentState !is NearbyConnectionState.Connected || endpointId != activeEndpointId) {
                return
            }
            if (payload.type != Payload.Type.BYTES) return
            val bytes = payload.asBytes() ?: return
            if (bytes.size > NearbyProtocol.MAX_PAYLOAD_BYTES) return
            val message = NearbyProtocol.decode(bytes)
            if (message != null) {
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Received message from $endpointId: $message")
                }
                _incomingMessages.tryEmit(message)
            } else if (BuildConfig.DEBUG) {
                Log.w(TAG, "Failed to decode payload from $endpointId")
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            // Byte payloads are delivered atomically in onPayloadReceived.
        }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (info.serviceId != SERVICE_ID) return
            if (endpointId !in discoveredHosts && discoveredHosts.size >= MAX_DISCOVERED_HOSTS) {
                return
            }
            val safeName = NearbyProtocol.sanitizePeerName(info.endpointName, "SmartChess Host")
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Endpoint found: $endpointId ($safeName)")
            }
            discoveredHosts[endpointId] = DiscoveredHost(
                endpointId = endpointId,
                name = safeName
            )
            if (_state.value is NearbyConnectionState.Discovering) {
                _state.value = NearbyConnectionState.Discovering(discoveredHosts.values.toList())
            }
        }

        override fun onEndpointLost(endpointId: String) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Endpoint lost: $endpointId")
            }
            discoveredHosts.remove(endpointId)
            if (_state.value is NearbyConnectionState.Discovering) {
                _state.value = NearbyConnectionState.Discovering(discoveredHosts.values.toList())
            }
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, connectionInfo: ConnectionInfo) {
            val safeName = NearbyProtocol.sanitizePeerName(connectionInfo.endpointName, "Opponent")
            if (BuildConfig.DEBUG) {
                Log.d(
                    TAG,
                    "Connection initiated with $endpointId ($safeName), incoming=${connectionInfo.isIncomingConnection}"
                )
            }
            // If we already have an active or pending endpoint, reject extra incoming requests cleanly.
            if (activeEndpointId != null && activeEndpointId != endpointId) {
                connectionsClient.rejectConnection(endpointId)
                return
            }
            cancelConnectTimeout()
            activeEndpointId = endpointId
            locallyRejectedEndpointId = null
            _localNotice.value = null
            pendingPeerName = safeName
            _state.value = NearbyConnectionState.ConfirmingConnection(
                endpointId = endpointId,
                peerName = pendingPeerName,
                authDigits = connectionInfo.authenticationDigits,
                isIncoming = connectionInfo.isIncomingConnection
            )
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            val statusCode = result.status.statusCode
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Connection result for $endpointId: status=$statusCode")
            }
            if (locallyRejectedEndpointId == endpointId) {
                locallyRejectedEndpointId = null
                return
            }
            if (activeEndpointId != null && activeEndpointId != endpointId) {
                if (statusCode == ConnectionsStatusCodes.STATUS_OK) {
                    connectionsClient.disconnectFromEndpoint(endpointId)
                }
                return
            }
            cancelConnectTimeout()
            when (statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    connectionsClient.stopAdvertising()
                    connectionsClient.stopDiscovery()
                    discoveredHosts.clear()
                    activeEndpointId = endpointId
                    _localNotice.value = null
                    val seq = ++operationSeq
                    _state.value = NearbyConnectionState.Connected(
                        endpointId = endpointId,
                        peerName = pendingPeerName,
                        isHost = isHostRole
                    )
                    if (!isHostRole) {
                        scheduleStartHandshakeTimeout(seq)
                    }
                }

                ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED -> {
                    if (activeEndpointId == endpointId) activeEndpointId = null
                    _state.value = NearbyConnectionState.Error("Connection was declined by $pendingPeerName.")
                }

                else -> {
                    if (activeEndpointId == endpointId) activeEndpointId = null
                    _state.value = NearbyConnectionState.Error(
                        friendlyStatusMessage(statusCode, "Could not connect to $pendingPeerName.")
                    )
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Disconnected from $endpointId (deliberate=$deliberateDisconnect)")
            }
            // Ignore stale/non-active endpoint disconnects
            if (activeEndpointId != endpointId) return
            cancelAllTimers()
            activeEndpointId = null
            if (deliberateDisconnect) {
                deliberateDisconnect = false
                _state.value = NearbyConnectionState.Idle
            } else {
                _state.value = NearbyConnectionState.Disconnected("$pendingPeerName disconnected.")
            }
        }
    }

    private fun isPlayServicesAvailable(): Boolean {
        val status = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext)
        return status == ConnectionResult.SUCCESS
    }

    fun startHosting(playerName: String) {
        if (!ensureReady()) return
        operationSeq++
        cancelAllTimers()
        stopInternal(resetToIdle = false)
        isHostRole = true
        localDisplayName = NearbyProtocol.sanitizePeerName(playerName, "Host")
        deliberateDisconnect = false

        val options = AdvertisingOptions.Builder()
            .setStrategy(STRATEGY)
            .build()

        _state.value = NearbyConnectionState.Advertising(localDisplayName)
        connectionsClient.startAdvertising(
            localDisplayName,
            SERVICE_ID,
            connectionLifecycleCallback,
            options
        ).addOnFailureListener { e ->
            if (BuildConfig.DEBUG) Log.e(TAG, "startAdvertising failed", e)
            _state.value = NearbyConnectionState.Error(friendlyExceptionMessage(e, "Failed to start hosting."))
        }
    }

    fun startDiscovering(playerName: String) {
        if (!ensureReady()) return
        operationSeq++
        cancelAllTimers()
        stopInternal(resetToIdle = false)
        isHostRole = false
        localDisplayName = NearbyProtocol.sanitizePeerName(playerName, "Player")
        deliberateDisconnect = false
        discoveredHosts.clear()

        val options = DiscoveryOptions.Builder()
            .setStrategy(STRATEGY)
            .build()

        _state.value = NearbyConnectionState.Discovering(emptyList())
        connectionsClient.startDiscovery(
            SERVICE_ID,
            endpointDiscoveryCallback,
            options
        ).addOnFailureListener { e ->
            if (BuildConfig.DEBUG) Log.e(TAG, "startDiscovery failed", e)
            _state.value = NearbyConnectionState.Error(friendlyExceptionMessage(e, "Failed to scan for nearby games."))
        }
    }

    fun requestConnection(endpointId: String, peerName: String) {
        if (!refreshRadioStates()) return
        val seq = ++operationSeq
        pendingPeerName = NearbyProtocol.sanitizePeerName(peerName, "Host")
        activeEndpointId = endpointId
        locallyRejectedEndpointId = null
        _localNotice.value = null
        _state.value = NearbyConnectionState.Connecting(endpointId, pendingPeerName)
        scheduleConnectTimeout(
            seq = seq,
            message = "Connection to $pendingPeerName timed out. Make sure both devices are nearby and try again."
        )

        connectionsClient.requestConnection(
            localDisplayName,
            endpointId,
            connectionLifecycleCallback
        ).addOnFailureListener { e ->
            if (operationSeq != seq) return@addOnFailureListener
            cancelConnectTimeout()
            if (BuildConfig.DEBUG) Log.e(TAG, "requestConnection failed", e)
            if (activeEndpointId == endpointId) activeEndpointId = null
            _state.value = NearbyConnectionState.Error(friendlyExceptionMessage(e, "Could not reach $pendingPeerName."))
        }
    }

    fun acceptConnection(endpointId: String) {
        val confirming = _state.value as? NearbyConnectionState.ConfirmingConnection ?: return
        if (confirming.endpointId != endpointId || confirming.localAccepted) return
        val seq = ++operationSeq
        _localNotice.value = null
        _state.value = confirming.copy(localAccepted = true)
        scheduleConnectTimeout(
            seq = seq,
            message = "$pendingPeerName did not confirm in time. Please try again."
        )
        connectionsClient.acceptConnection(endpointId, payloadCallback)
            .addOnFailureListener { e ->
                if (operationSeq != seq) return@addOnFailureListener
                cancelConnectTimeout()
                if (BuildConfig.DEBUG) Log.e(TAG, "acceptConnection failed", e)
                if (activeEndpointId == endpointId) activeEndpointId = null
                _state.value = NearbyConnectionState.Error(friendlyExceptionMessage(e, "Failed to accept connection."))
            }
    }

    fun rejectConnection(endpointId: String) {
        operationSeq++
        cancelConnectTimeout()
        locallyRejectedEndpointId = endpointId
        connectionsClient.rejectConnection(endpointId)
        if (activeEndpointId == endpointId) {
            activeEndpointId = null
        }
        _localNotice.value = "Connection was declined by you."
        _state.value = if (isHostRole) {
            NearbyConnectionState.Advertising(localDisplayName)
        } else {
            NearbyConnectionState.Discovering(discoveredHosts.values.toList())
        }
    }

    fun sendMessage(message: NearbyMessage): Boolean {
        if (_state.value !is NearbyConnectionState.Connected) return false
        val endpointId = activeEndpointId ?: return false
        val bytes = NearbyProtocol.encode(message)
        connectionsClient.sendPayload(endpointId, Payload.fromBytes(bytes))
            .addOnFailureListener { e ->
                if (BuildConfig.DEBUG) Log.e(TAG, "sendPayload failed", e)
            }
        return true
    }

    fun disconnect(notifyPeer: Boolean = true) {
        if (notifyPeer && _state.value is NearbyConnectionState.Connected && activeEndpointId != null) {
            sendMessage(NearbyMessage.Leave)
        }
        operationSeq++
        cancelAllTimers()
        deliberateDisconnect = true
        stopInternal(resetToIdle = true)
    }

    fun stopBrowsing() {
        operationSeq++
        cancelConnectTimeout()
        connectionsClient.stopAdvertising()
        connectionsClient.stopDiscovery()
        discoveredHosts.clear()
        _localNotice.value = null
        val current = _state.value
        if (current !is NearbyConnectionState.Connected) {
            val pendingId = activeEndpointId
            if (pendingId != null &&
                (current is NearbyConnectionState.ConfirmingConnection || current is NearbyConnectionState.Connecting)
            ) {
                locallyRejectedEndpointId = pendingId
                connectionsClient.rejectConnection(pendingId)
                activeEndpointId = null
            }
            _state.value = NearbyConnectionState.Idle
        }
    }

    fun clearError() {
        _localNotice.value = null
        if (_state.value is NearbyConnectionState.Error || _state.value is NearbyConnectionState.Disconnected) {
            _state.value = NearbyConnectionState.Idle
        }
    }

    fun release() {
        cancelAllTimers()
        if (radioReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(radioStateReceiver) }
            radioReceiverRegistered = false
        }
    }

    private fun stopInternal(resetToIdle: Boolean) {
        connectionsClient.stopAdvertising()
        connectionsClient.stopDiscovery()
        connectionsClient.stopAllEndpoints()
        discoveredHosts.clear()
        activeEndpointId = null
        locallyRejectedEndpointId = null
        _localNotice.value = null
        if (resetToIdle) {
            _state.value = NearbyConnectionState.Idle
        }
    }

    private fun ensureReady(): Boolean {
        if (!isPlayServicesAvailable()) {
            _state.value = NearbyConnectionState.Error(
                "Google Play Services is required for Nearby Multiplayer and is unavailable on this device."
            )
            return false
        }
        if (!NearbyPermissions.hasAllPermissions(appContext)) {
            _state.value = NearbyConnectionState.Error(
                "Nearby Devices permissions are required before hosting or joining."
            )
            return false
        }
        if (!refreshRadioStates()) {
            _state.value = NearbyConnectionState.Error(
                "Bluetooth and Wi-Fi are both turned off. Turn on at least one to host or join a Nearby game."
            )
            return false
        }
        return true
    }

    private fun friendlyExceptionMessage(e: Exception, fallback: String): String {
        val apiException = e as? ApiException
        return if (apiException != null) {
            friendlyStatusMessage(apiException.statusCode, fallback)
        } else {
            e.localizedMessage ?: fallback
        }
    }

    @Suppress("DEPRECATION")
    private fun friendlyStatusMessage(statusCode: Int, fallback: String): String = when (statusCode) {
        ConnectionsStatusCodes.STATUS_BLUETOOTH_ERROR ->
            "Bluetooth error. Make sure Bluetooth or Wi-Fi is turned on and try again."
        ConnectionsStatusCodes.STATUS_ENDPOINT_IO_ERROR ->
            "Connection dropped while communicating with the nearby device. Please try again."
        ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED ->
            "Connection was declined."
        ConnectionsStatusCodes.STATUS_NOT_CONNECTED_TO_ENDPOINT ->
            "Not connected to opponent."
        ConnectionsStatusCodes.STATUS_OUT_OF_ORDER_API_CALL ->
            "Connection state was busy. Please try again."
        ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH,
        ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_ADMIN,
        ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_SCAN,
        ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_ADVERTISE,
        ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_CONNECT,
        ConnectionsStatusCodes.MISSING_PERMISSION_ACCESS_FINE_LOCATION,
        ConnectionsStatusCodes.MISSING_PERMISSION_ACCESS_COARSE_LOCATION,
        ConnectionsStatusCodes.MISSING_PERMISSION_NEARBY_WIFI_DEVICES ->
            "Missing Nearby permissions. Please grant Bluetooth and Nearby Wi-Fi permissions."
        else -> "$fallback (code $statusCode)"
    }
}
