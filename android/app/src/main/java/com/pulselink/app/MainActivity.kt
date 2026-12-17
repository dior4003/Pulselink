package com.pulselink.app

import android.Manifest
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.pulselink.app.data.*
import com.pulselink.app.network.ApiClient
import com.pulselink.app.network.SignalingClient
import com.pulselink.app.ui.screens.*
import com.pulselink.app.ui.theme.PulseLinkTheme
import com.pulselink.app.webrtc.WebRtcManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.IceCandidate
import org.webrtc.SessionDescription
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {}

    private var activeRingtone: Ringtone? = null

    private fun startRingtone() {
        runCatching {
            stopRingtone()
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            activeRingtone = RingtoneManager.getRingtone(applicationContext, uri)?.apply { play() }
        }
    }

    private fun stopRingtone() {
        runCatching {
            activeRingtone?.stop()
            activeRingtone = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permissionLauncher.launch(
            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        )

        val session = SessionManager(applicationContext)

        setContent {
            var isDarkTheme by remember { mutableStateOf(session.darkTheme) }
            var isDevMode by remember { mutableStateOf(session.devMode) }
            var notifMessages by remember { mutableStateOf(session.notifMessages) }
            var notifCalls by remember { mutableStateOf(session.notifCalls) }
            var notifSound by remember { mutableStateOf(session.notifSound) }
            var showPeerProfile by remember { mutableStateOf(false) }
            var serverUrl by remember { mutableStateOf(session.serverUrl) }
            val api = remember { ApiClient(serverUrl).apply { token = session.token } }
            val scope = rememberCoroutineScope()
            val credentialManager = remember { CredentialManager.create(this) }

            var currentUser by remember { mutableStateOf<UserProfile?>(null) }
            var isCheckingSession by remember { mutableStateOf(session.token.isNotEmpty()) }
            var authError by remember { mutableStateOf<String?>(null) }
            var authLoading by remember { mutableStateOf(false) }
            var wsConnected by remember { mutableStateOf(false) }
            var dbEngine by remember { mutableStateOf("MySQL/MariaDB") }
            var serverVersion by remember { mutableStateOf("2.1.8") }
            var versionMismatchMsg by remember { mutableStateOf<String?>(null) }
            var iceServers by remember { mutableStateOf<List<IceServerConfig>>(emptyList()) }
            var devLogs by remember { mutableStateOf<List<String>>(emptyList()) }

            var chats by remember { mutableStateOf<List<ChatSummary>>(emptyList()) }
            var users by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
            var calls by remember { mutableStateOf<List<CallRecord>>(emptyList()) }

            var activePeer by remember { mutableStateOf<UserProfile?>(null) }
            var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
            var isPeerTyping by remember { mutableStateOf(false) }

            var incomingCaller by remember { mutableStateOf<UserProfile?>(null) }
            var incomingCallId by remember { mutableStateOf<String?>(null) }
            var incomingCallType by remember { mutableStateOf("video") }

            var activeCallPeer by remember { mutableStateOf<UserProfile?>(null) }
            var activeCallId by remember { mutableStateOf<String?>(null) }
            var activeCallType by remember { mutableStateOf("video") }
            var callConnectionState by remember { mutableStateOf("calling") }
            var localRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
            var remoteRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

            fun addDevLog(line: String) {
                devLogs = (listOf(line) + devLogs).take(40)
            }

            fun refreshConfig(checkVersion: Boolean = false) {
                scope.launch {
                    runCatching {
                        val cfg = api.getConfig()
                        dbEngine = cfg.database
                        iceServers = cfg.iceServers
                        serverVersion = cfg.version
                        addDevLog("CFG ok: ICE=${cfg.iceServers.size} v=${cfg.version}")
                        if (checkVersion && cfg.version.isNotBlank() && cfg.version != "2.1.8") {
                            versionMismatchMsg = "Yangi versiya mavjud: v${cfg.version} (sizda v2.1.8)"
                            addDevLog("VERSION MISMATCH: server=${cfg.version} app=2.1.8")
                            android.widget.Toast.makeText(this@MainActivity, versionMismatchMsg, android.widget.Toast.LENGTH_LONG).show()
                        }
                    }.onFailure { err ->
                        addDevLog("CFG err: ${err.message}")
                    }
                }
            }

            val signalingRef = remember { arrayOfNulls<SignalingClient>(1) }
            val webRtcRef = remember { arrayOfNulls<WebRtcManager>(1) }
            val activeCallPeerIdRef = remember { arrayOfNulls<String>(1) }
            val activeCallIdRef = remember { arrayOfNulls<String>(1) }
            val pendingRemoteVideoTrackRef = remember { arrayOfNulls<VideoTrack>(1) }

            fun refreshLists() {
                scope.launch {
                    runCatching {
                        chats = api.getChats()
                        users = api.getUsers()
                        calls = api.getCalls()
                    }
                }
            }

            fun endCallCleanup() {
                stopRingtone()
                webRtcRef[0]?.close()
                incomingCaller = null
                incomingCallId = null
                activeCallPeer = null
                activeCallId = null
                activeCallPeerIdRef[0] = null
                activeCallIdRef[0] = null
                pendingRemoteVideoTrackRef[0] = null
                callConnectionState = "calling"
                refreshLists()
            }

            val webRtc = remember {
                WebRtcManager(
                    context = this,
                    onIceCandidate = { cand ->
                        val targetId = activeCallPeerIdRef[0] ?: activeCallPeer?.id ?: return@WebRtcManager
                        val cId = activeCallIdRef[0] ?: activeCallId ?: return@WebRtcManager
                        signalingRef[0]?.send(
                            "call:ice",
                            JSONObject()
                                .put("targetId", targetId)
                                .put("callId", cId)
                                .put(
                                    "candidate",
                                    JSONObject()
                                        .put("sdpMid", cand.sdpMid ?: JSONObject.NULL)
                                        .put("sdpMLineIndex", cand.sdpMLineIndex)
                                        .put("candidate", cand.sdp)
                                )
                        )
                    },
                    onRemoteVideoTrack = { track ->
                        pendingRemoteVideoTrackRef[0] = track
                        val view = remoteRenderer
                        if (view != null) {
                            runCatching { track.addSink(view) }
                        } else {
                            addDevLog("RTC remote video cached (waiting for renderer)")
                        }
                    },
                    onConnectionStateChanged = { st ->
                        scope.launch { callConnectionState = st }
                    },
                    onLog = { line ->
                        scope.launch { addDevLog(line) }
                    }
                ).also { webRtcRef[0] = it }
            }

            val signaling = remember {
                SignalingClient(
                    onConnectionChanged = { connected ->
                        scope.launch {
                            wsConnected = connected
                            addDevLog(if (connected) "WS connected" else "WS disconnected")
                        }
                    },
                    onEvent = { event, data ->
                        scope.launch {
                            runCatching {
                            addDevLog("WS <- $event")
                            when (event) {
                                "chat:message" -> {
                                    val msg = ApiClient.parseMessage(data)
                                    val peer = activePeer
                                    if (peer != null && (msg.senderId == peer.id || msg.receiverId == peer.id)) {
                                        if (messages.none { it.id == msg.id }) {
                                            messages = messages + msg
                                        }
                                    }
                                    refreshLists()
                                }
                                "chat:typing" -> {
                                    if (activePeer?.id == data.optString("userId")) {
                                        isPeerTyping = data.optBoolean("isTyping", false)
                                    }
                                }
                                "presence:update" -> refreshLists()
                                "call:created" -> {
                                    val cId = data.optString("callId")
                                    activeCallId = cId
                                    activeCallIdRef[0] = cId
                                }
                                "call:incoming" -> {
                                    if (!notifCalls) return@runCatching
                                    incomingCallId = data.optString("callId")
                                    incomingCallType = data.optString("callType", "video")
                                    incomingCaller = ApiClient.parseUser(data.getJSONObject("caller"))
                                    if (notifSound) startRingtone()
                                }
                                "call:accepted" -> {
                                    val cId = data.optString("callId")
                                    activeCallId = cId
                                    activeCallIdRef[0] = cId
                                    if (iceServers.isEmpty()) {
                                        runCatching { iceServers = api.getConfig().iceServers }
                                    }
                                    webRtc.createPeerConnection(iceServers)
                                    webRtc.createOffer { sdp ->
                                        signalingRef[0]?.send(
                                            "call:offer",
                                            JSONObject()
                                                .put("targetId", activeCallPeerIdRef[0] ?: activeCallPeer?.id)
                                                .put("callId", activeCallIdRef[0] ?: activeCallId)
                                                .put(
                                                    "sdp",
                                                    JSONObject()
                                                        .put("type", sdp.type.canonicalForm())
                                                        .put("sdp", sdp.description)
                                                )
                                        )
                                    }
                                }
                                "call:offer" -> {
                                    val fromId = data.getString("fromId")
                                    val sdpObj = data.getJSONObject("sdp")
                                    val sdp = SessionDescription(
                                        SessionDescription.Type.fromCanonicalForm(sdpObj.getString("type")),
                                        sdpObj.getString("sdp")
                                    )
                                    if (iceServers.isEmpty()) {
                                        runCatching { iceServers = api.getConfig().iceServers }
                                    }
                                    webRtc.createPeerConnection(iceServers)
                                    webRtc.handleRemoteOffer(sdp) { answer ->
                                        signalingRef[0]?.send(
                                            "call:answer",
                                            JSONObject()
                                                .put("targetId", fromId)
                                                .put("callId", data.optString("callId"))
                                                .put(
                                                    "sdp",
                                                    JSONObject()
                                                        .put("type", answer.type.canonicalForm())
                                                        .put("sdp", answer.description)
                                                )
                                        )
                                    }
                                }
                                "call:answer" -> {
                                    val sdpObj = data.getJSONObject("sdp")
                                    val sdp = SessionDescription(
                                        SessionDescription.Type.fromCanonicalForm(sdpObj.getString("type")),
                                        sdpObj.getString("sdp")
                                    )
                                    webRtc.handleRemoteAnswer(sdp)
                                }
                                "call:ice" -> {
                                    val c = data.optJSONObject("candidate") ?: return@runCatching
                                    val sdpMidRaw = c.opt("sdpMid")
                                    val sdpMid = if (sdpMidRaw == null || sdpMidRaw == JSONObject.NULL) null else sdpMidRaw.toString()
                                    val sdpMLineIndex = c.optInt("sdpMLineIndex", 0)
                                    val candStr = c.optString("candidate", "")
                                    if (candStr.isNotEmpty()) {
                                        webRtc.addIceCandidate(IceCandidate(sdpMid, sdpMLineIndex, candStr))
                                    }
                                }
                                "call:rejected", "call:timeout", "call:unavailable", "call:hangup" -> endCallCleanup()
                            }
                            }.onFailure { err ->
                                addDevLog("WS ERR ($event): ${err.message}")
                            }
                        }
                    }
                ).also { signalingRef[0] = it }
            }

            LaunchedEffect(Unit) {
                val startedAt = System.currentTimeMillis()
                runCatching {
                    val cfg = api.getConfig()
                    dbEngine = cfg.database
                    iceServers = cfg.iceServers
                    serverVersion = cfg.version
                    addDevLog("CFG ok: ICE=${cfg.iceServers.size} v=${cfg.version}")
                    if (cfg.version.isNotBlank() && cfg.version != "2.1.8") {
                        versionMismatchMsg = "Yangi versiya mavjud: v${cfg.version} (sizda v2.1.8)"
                        addDevLog("VERSION MISMATCH: server=${cfg.version} app=2.1.8")
                        android.widget.Toast.makeText(this@MainActivity, versionMismatchMsg, android.widget.Toast.LENGTH_LONG).show()
                    }
                }.onFailure { err ->
                    addDevLog("CFG err: ${err.message}")
                }
                if (session.token.isNotEmpty()) {
                    runCatching { api.getMe() }
                        .onSuccess { user ->
                            currentUser = user
                            signaling.connect(api.getWsUrl())
                            refreshLists()
                        }
                        .onFailure {
                            session.clearAuth()
                            api.token = ""
                        }
                    val elapsed = System.currentTimeMillis() - startedAt
                    if (elapsed < 700L) delay(700L - elapsed)
                }
                isCheckingSession = false
            }

            PulseLinkTheme(darkTheme = isDarkTheme) {
                BackHandler(
                    enabled = activeCallPeer != null || incomingCaller != null || showPeerProfile || activePeer != null
                ) {
                    when {
                        activeCallPeer != null -> {
                            signalingRef[0]?.send(
                                "call:hangup",
                                JSONObject().put("callId", activeCallId).put("targetId", activeCallPeer?.id)
                            )
                            endCallCleanup()
                        }
                        incomingCaller != null -> {
                            stopRingtone()
                            signalingRef[0]?.send("call:reject", JSONObject().put("callId", incomingCallId))
                            incomingCaller = null
                            incomingCallId = null
                        }
                        showPeerProfile -> {
                            showPeerProfile = false
                        }
                        activePeer != null -> {
                            activePeer = null
                        }
                    }
                }

                val user = currentUser
                if (isCheckingSession) {
                    LoadingScreen(statusText = "Hisobingiz tekshirilmoqda...")
                } else if (user == null) {
                    AuthScreen(
                        serverUrl = serverUrl,
                        onServerUrlChange = {
                            serverUrl = it
                            session.serverUrl = it
                            api.updateBaseUrl(it)
                            refreshConfig(checkVersion = false)
                        },
                        onLogin = { identifier, password ->
                            scope.launch {
                                authLoading = true
                                authError = null
                                runCatching { api.login(identifier, password) }
                                    .onSuccess { res ->
                                        api.token = res.token
                                        session.token = res.token
                                        currentUser = res.user
                                        refreshConfig(checkVersion = false)
                                        signaling.connect(api.getWsUrl())
                                        refreshLists()
                                    }
                                    .onFailure { authError = it.message }
                                authLoading = false
                            }
                        },
                        onRegister = { name, email, uname, phone, pass ->
                            scope.launch {
                                authLoading = true
                                authError = null
                                runCatching { api.register(name, email, uname, phone, pass) }
                                    .onSuccess { res ->
                                        api.token = res.token
                                        session.token = res.token
                                        currentUser = res.user
                                        refreshConfig(checkVersion = false)
                                        signaling.connect(api.getWsUrl())
                                        refreshLists()
                                    }
                                    .onFailure { authError = it.message }
                                authLoading = false
                            }
                        },
                        onGoogleSignIn = {
                            scope.launch {
                                authLoading = true
                                authError = null
                                runCatching {
                                    val cfg = api.getConfig()
                                    dbEngine = cfg.database
                                    iceServers = cfg.iceServers
                                    if (cfg.googleClientId.isBlank()) {
                                        throw IllegalStateException("Serverda GOOGLE_CLIENT_ID sozlanmagan")
                                    }
                                    val googleIdOption = GetGoogleIdOption.Builder()
                                        .setFilterByAuthorizedAccounts(false)
                                        .setServerClientId(cfg.googleClientId)
                                        .build()
                                    val request = GetCredentialRequest.Builder()
                                        .addCredentialOption(googleIdOption)
                                        .build()
                                    val result = credentialManager.getCredential(this@MainActivity, request)
                                    val cred = GoogleIdTokenCredential.createFrom(result.credential.data)
                                    api.loginWithGoogle(cred.idToken)
                                }.onSuccess { res ->
                                    api.token = res.token
                                    session.token = res.token
                                    currentUser = res.user
                                    signaling.connect(api.getWsUrl())
                                    refreshLists()
                                }.onFailure {
                                    authError = it.message
                                }
                                authLoading = false
                            }
                        },
                        errorMessage = authError,
                        isLoading = authLoading
                    )
                } else {
                    val peer = activePeer
                    if (peer == null) {
                        HomeScreen(
                            currentUser = user,
                            chats = chats,
                            users = users,
                            calls = calls,
                            isConnected = wsConnected,
                            isDarkTheme = isDarkTheme,
                            isDevMode = isDevMode,
                            notifMessages = notifMessages,
                            notifCalls = notifCalls,
                            notifSound = notifSound,
                            serverUrl = api.getBaseUrl(),
                            dbEngine = dbEngine,
                            devLogs = devLogs,
                            resolveMediaUrl = { api.resolveMediaUrl(it) },
                            onToggleTheme = {
                                isDarkTheme = !isDarkTheme
                                session.darkTheme = isDarkTheme
                            },
                            onToggleDevMode = {
                                isDevMode = it
                                session.devMode = it
                            },
                            onUpdateNotifPrefs = { m, c, s ->
                                notifMessages = m
                                notifCalls = c
                                notifSound = s
                                session.notifMessages = m
                                session.notifCalls = c
                                session.notifSound = s
                            },
                            onOpenChat = { selected ->
                                showPeerProfile = false
                                activePeer = selected
                                scope.launch {
                                    runCatching { messages = api.getMessages(selected.id).distinctBy { it.id } }
                                }
                            },
                            onUpdateProfile = { dName, uname, bio, phone, color ->
                                scope.launch {
                                    runCatching {
                                        currentUser = api.updateMe(
                                            displayName = dName,
                                            username = uname,
                                            bio = bio,
                                            phone = phone,
                                            avatarColor = color
                                        )
                                    }.onSuccess {
                                        android.widget.Toast.makeText(this@MainActivity, "Profil saqlandi!", android.widget.Toast.LENGTH_SHORT).show()
                                    }.onFailure {
                                        addDevLog("Profile err: ${it.message}")
                                        android.widget.Toast.makeText(this@MainActivity, "Xatolik: ${it.message}", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onUploadAvatar = { fileName, bytes ->
                                scope.launch {
                                    runCatching {
                                        val (url, _) = api.uploadMedia(fileName, bytes)
                                        currentUser = api.updateMe(avatarUrl = url)
                                    }.onSuccess {
                                        android.widget.Toast.makeText(this@MainActivity, "Profil rasmi yangilandi!", android.widget.Toast.LENGTH_SHORT).show()
                                    }.onFailure {
                                        addDevLog("Avatar err: ${it.message}")
                                        android.widget.Toast.makeText(this@MainActivity, "Rasm yuklanmadi: ${it.message}", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onDeleteAvatar = {
                                scope.launch {
                                    runCatching {
                                        currentUser = api.updateMe(avatarUrl = "")
                                    }.onSuccess {
                                        android.widget.Toast.makeText(this@MainActivity, "Profil rasmi o‘chirildi", android.widget.Toast.LENGTH_SHORT).show()
                                    }.onFailure {
                                        addDevLog("Avatar del err: ${it.message}")
                                    }
                                }
                            },
                            onLogout = {
                                signaling.disconnect()
                                session.clearAuth()
                                api.token = ""
                                currentUser = null
                                activePeer = null
                            }
                        )
                    } else {
                        if (showPeerProfile) {
                            PeerProfileScreen(
                                peer = peer,
                                resolveMediaUrl = { api.resolveMediaUrl(it) },
                                onBack = { showPeerProfile = false },
                                onStartAudioCall = {
                                    showPeerProfile = false
                                    activeCallPeer = peer
                                    activeCallPeerIdRef[0] = peer.id
                                    activeCallType = "audio"
                                    callConnectionState = "calling"
                                    webRtc.startLocalMedia(false, null)
                                    signaling.send(
                                        "call:invite",
                                        JSONObject().put("receiverId", peer.id).put("callType", "audio")
                                    )
                                },
                                onStartVideoCall = {
                                    showPeerProfile = false
                                    activeCallPeer = peer
                                    activeCallPeerIdRef[0] = peer.id
                                    activeCallType = "video"
                                    callConnectionState = "calling"
                                    webRtc.startLocalMedia(true, localRenderer)
                                    signaling.send(
                                        "call:invite",
                                        JSONObject().put("receiverId", peer.id).put("callType", "video")
                                    )
                                }
                            )
                        } else ChatScreen(
                            currentUserId = user.id,
                            peer = peer,
                            messages = messages,
                            isPeerTyping = isPeerTyping,
                            resolveMediaUrl = { api.resolveMediaUrl(it) },
                            onBack = { activePeer = null },
                            onOpenPeerProfile = { showPeerProfile = true },
                            onSendMedia = { fileName, bytes, forcedType ->
                                scope.launch {
                                    runCatching {
                                        val (url, detectedType) = api.uploadMedia(fileName, bytes)
                                        val finalType = forcedType ?: detectedType
                                        signaling.send(
                                            "chat:send",
                                            JSONObject()
                                                .put("receiverId", peer.id)
                                                .put("text", if (finalType == "audio") "Ovozli xabar" else fileName)
                                                .put("type", finalType)
                                                .put("mediaUrl", url)
                                        )
                                    }.onFailure { addDevLog("Upload err: ${it.message}") }
                                }
                            },
                            onSendMessage = { txt ->
                                signaling.send(
                                    "chat:send",
                                    JSONObject().put("receiverId", peer.id).put("text", txt)
                                )
                            },
                            onTyping = { typing ->
                                signaling.send(
                                    "chat:typing",
                                    JSONObject().put("receiverId", peer.id).put("isTyping", typing)
                                )
                            },
                            onStartAudioCall = {
                                activeCallPeer = peer
                                activeCallPeerIdRef[0] = peer.id
                                activeCallType = "audio"
                                callConnectionState = "calling"
                                webRtc.startLocalMedia(false, null)
                                signaling.send(
                                    "call:invite",
                                    JSONObject().put("receiverId", peer.id).put("callType", "audio")
                                )
                            },
                            onStartVideoCall = {
                                activeCallPeer = peer
                                activeCallPeerIdRef[0] = peer.id
                                activeCallType = "video"
                                callConnectionState = "calling"
                                webRtc.startLocalMedia(true, localRenderer)
                                signaling.send(
                                    "call:invite",
                                    JSONObject().put("receiverId", peer.id).put("callType", "video")
                                )
                            }
                        )
                    }

                    incomingCaller?.let { caller ->
                        IncomingCallDialog(
                            caller = caller,
                            callType = incomingCallType,
                            avatarUrl = api.resolveMediaUrl(caller.avatarUrl),
                            onAccept = {
                                stopRingtone()
                                activeCallPeer = caller
                                activeCallPeerIdRef[0] = caller.id
                                activeCallId = incomingCallId
                                activeCallIdRef[0] = incomingCallId
                                activeCallType = incomingCallType
                                callConnectionState = "connecting"
                                incomingCaller = null
                                webRtc.startLocalMedia(activeCallType == "video", localRenderer)
                                signaling.send("call:accept", JSONObject().put("callId", activeCallId))
                            },
                            onReject = {
                                stopRingtone()
                                signaling.send("call:reject", JSONObject().put("callId", incomingCallId))
                                incomingCaller = null
                                incomingCallId = null
                            }
                        )
                    }

                    activeCallPeer?.let { callPeer ->
                        ActiveCallScreen(
                            peer = callPeer,
                            callType = activeCallType,
                            avatarUrl = api.resolveMediaUrl(callPeer.avatarUrl),
                            connectionState = callConnectionState,
                            eglBase = webRtc.eglBase,
                            onLocalRendererReady = {
                                localRenderer = it
                                if (activeCallType == "video") {
                                    webRtc.attachLocalRenderer(it)
                                }
                            },
                            onRemoteRendererReady = { view ->
                                remoteRenderer = view
                                pendingRemoteVideoTrackRef[0]?.let { track ->
                                    runCatching { track.addSink(view) }
                                }
                            },
                            onToggleMic = { webRtc.setAudioEnabled(it) },
                            onToggleCam = { webRtc.setVideoEnabled(it) },
                            onToggleSpeaker = { webRtc.setSpeakerphone(it) },
                            onSwitchCamera = { webRtc.switchCamera() },
                            onRetryRelay = {
                                scope.launch {
                                    if (iceServers.isEmpty()) {
                                        runCatching { iceServers = api.getConfig().iceServers }
                                    }
                                    webRtc.createPeerConnection(iceServers, relayOnly = true)
                                    webRtc.createOffer { sdp ->
                                        signalingRef[0]?.send(
                                            "call:offer",
                                            JSONObject()
                                                .put("targetId", activeCallPeerIdRef[0] ?: callPeer.id)
                                                .put("callId", activeCallIdRef[0] ?: activeCallId)
                                                .put(
                                                    "sdp",
                                                    JSONObject()
                                                        .put("type", sdp.type.canonicalForm())
                                                        .put("sdp", sdp.description)
                                                )
                                        )
                                    }
                                }
                            },
                            onHangup = {
                                signaling.send(
                                    "call:hangup",
                                    JSONObject().put("callId", activeCallId).put("targetId", callPeer.id)
                                )
                                endCallCleanup()
                            }
                        )
                    }
                }
            }
        }
    }
}
