package com.pulselink.app.webrtc

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.pulselink.app.data.IceServerConfig
import org.webrtc.*

class WebRtcManager(
    private val context: Context,
    private val onIceCandidate: (IceCandidate) -> Unit,
    private val onRemoteVideoTrack: (VideoTrack) -> Unit,
    private val onConnectionStateChanged: (String) -> Unit = {},
    private val onLog: (String) -> Unit = {},
    private val onIceRestartNeeded: () -> Unit = {}
) {
    val eglBase: EglBase = EglBase.create()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val factory: PeerConnectionFactory
    private var peerConnection: PeerConnection? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var localVideoTrack: VideoTrack? = null
    private var localAudioTrack: AudioTrack? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var currentLocalRenderer: SurfaceViewRenderer? = null
    private var hasRemoteDescription = false
    private val pendingIce = mutableListOf<IceCandidate>()

    init {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .createInitializationOptions()
        )
        factory = PeerConnectionFactory.builder()
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .createPeerConnectionFactory()
    }

    fun startLocalMedia(enableVideo: Boolean, localRenderer: SurfaceViewRenderer?) {
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isSpeakerphoneOn = enableVideo
        }.onFailure { onLog("AudioManager err: ${it.message}") }

        runCatching {
            if (localAudioTrack == null) {
                val audioConstraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
                }
                val audioSource = factory.createAudioSource(audioConstraints)
                localAudioTrack = factory.createAudioTrack("ARDAMSa0", audioSource).apply {
                    setEnabled(true)
                }
            } else {
                localAudioTrack?.setEnabled(true)
            }
        }.onFailure { onLog("Audio err: ${it.message}") }

        if (enableVideo && localVideoTrack == null) {
            runCatching {
                val enumerator = Camera2Enumerator(context)
                val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                    ?: enumerator.deviceNames.firstOrNull()
                if (deviceName != null) {
                    videoCapturer = enumerator.createCapturer(deviceName, null)
                    surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", eglBase.eglBaseContext)
                    val videoSource = factory.createVideoSource(false)
                    videoCapturer?.initialize(surfaceTextureHelper, context, videoSource.capturerObserver)
                    videoCapturer?.startCapture(720, 1280, 30)
                    localVideoTrack = factory.createVideoTrack("ARDAMSv0", videoSource).apply {
                        setEnabled(true)
                    }
                }
            }.onFailure { onLog("Video err: ${it.message}") }
        }

        attachLocalRenderer(localRenderer)
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer?) {
        renderer ?: return
        mainHandler.post {
            runCatching {
                if (currentLocalRenderer !== renderer) {
                    currentLocalRenderer?.let { old -> localVideoTrack?.removeSink(old) }
                    currentLocalRenderer = renderer
                }
                localVideoTrack?.addSink(renderer)
            }
        }
    }

    private fun buildIceServers(customIceServers: List<IceServerConfig>): List<PeerConnection.IceServer> {
        val result = mutableListOf<PeerConnection.IceServer>()
        val seen = mutableSetOf<String>()

        fun addServer(url: String, username: String? = null, credential: String? = null) {
            val clean = url.trim()
            if (clean.isEmpty() || !seen.add(clean)) return
            val server = PeerConnection.IceServer.builder(clean).apply {
                if (!username.isNullOrEmpty()) setUsername(username)
                if (!credential.isNullOrEmpty()) setPassword(credential)
            }.createIceServer()
            result.add(server)
        }

        if (customIceServers.isNotEmpty()) {
            var addedMetered = false
            for (cfg in customIceServers) {
                val lower = cfg.urls.lowercase()
                if ((lower.startsWith("turns:") || lower.startsWith("turn:")) && lower.contains("relay.metered.ca")) {
                    if (!addedMetered) {
                        val host = cfg.urls.substringAfter("://").substringAfter("turns:").substringAfter("turn:").substringBefore(":").substringBefore("?")
                        addServer("turn:$host:80", cfg.username, cfg.credential)
                        addServer("turn:$host:80?transport=tcp", cfg.username, cfg.credential)
                        addServer("turns:$host:443?transport=tcp", cfg.username, cfg.credential)
                        addedMetered = true
                    }
                } else {
                    addServer(cfg.urls, cfg.username, cfg.credential)
                }
            }
        } else {
            addServer("stun:stun.l.google.com:19302")
            addServer("stun:stun1.l.google.com:19302")
        }
        return result
    }

    private var currentQualityMode = "HD"
    private var goodNetworkTicks = 0
    private var statsRunnable: Runnable? = null
    private var disconnectRunnable: Runnable? = null

    private fun patchOpusSdp(sdp: String): String {
        val m = Regex("""a=rtpmap:(\d+) opus/48000/2""", RegexOption.IGNORE_CASE).find(sdp) ?: return sdp
        val pt = m.groupValues[1]
        val fmtpRe = Regex("""a=fmtp:$pt ([^\r\n]+)""", RegexOption.IGNORE_CASE)
        val existing = fmtpRe.find(sdp)
        return if (existing != null) {
            var params = existing.groupValues[1].trim()
            if (!params.contains("useinbandfec=", ignoreCase = true)) params += ";useinbandfec=1"
            if (!params.contains("usedtx=", ignoreCase = true)) params += ";usedtx=1"
            if (!params.contains("minptime=", ignoreCase = true)) params += ";minptime=10"
            sdp.replaceRange(existing.range, "a=fmtp:$pt $params")
        } else {
            val rtpmapLine = m.value
            sdp.replaceFirst(rtpmapLine, "$rtpmapLine\r\na=fmtp:$pt minptime=10;useinbandfec=1;usedtx=1")
        }
    }

    private fun applyAdaptiveQuality(mode: String) {
        currentQualityMode = mode
        val pc = peerConnection ?: return
        val (vBitrate, vFps, vScale, aBitrate) = when (mode) {
            "LOW" -> listOf(150_000, 12, 4.0, 18_000)
            "SD" -> listOf(450_000, 20, 2.0, 28_000)
            else -> listOf(1_500_000, 30, 1.0, 48_000)
        }
        runCatching {
            pc.senders.forEach { sender ->
                val kind = sender.track()?.kind()
                val params = sender.parameters ?: return@forEach
                if (params.encodings.isEmpty()) return@forEach
                val enc = params.encodings[0]
                if (kind == "video") {
                    enc.maxBitrateBps = vBitrate as Int
                    enc.maxFramerate = vFps as Int
                    enc.scaleResolutionDownBy = vScale as Double
                    sender.parameters = params
                } else if (kind == "audio") {
                    enc.maxBitrateBps = aBitrate as Int
                    sender.parameters = params
                }
            }
        }
    }

    private fun startAdaptiveStatsLoop() {
        stopAdaptiveStatsLoop()
        goodNetworkTicks = 0
        currentQualityMode = "HD"
        val r = object : Runnable {
            override fun run() {
                val pc = peerConnection ?: return
                runCatching {
                    pc.getStats { report ->
                        var rttMs: Int? = null
                        var lossPct = 0.0
                        report.statsMap.values.forEach { stat ->
                            if (stat.type == "candidate-pair" && stat.members["state"] == "succeeded") {
                                val rtt = (stat.members["currentRoundTripTime"] as? Number)?.toDouble()
                                if (rtt != null) rttMs = (rtt * 1000.0).toInt()
                            }
                            if (stat.type == "remote-inbound-rtp") {
                                val fl = (stat.members["fractionLost"] as? Number)?.toDouble()
                                if (fl != null) lossPct = maxOf(lossPct, fl * 100.0)
                            }
                        }
                        val ms = rttMs
                        if (ms != null) {
                            val cur = currentQualityMode
                            when {
                                ms > 650 || lossPct > 12.0 -> {
                                    goodNetworkTicks = 0
                                    if (cur != "LOW") {
                                        onLog("ADAPT: $cur -> LOW (rtt=${ms}ms loss=${lossPct.toInt()}%)")
                                        applyAdaptiveQuality("LOW")
                                    }
                                }
                                ms > 300 || lossPct > 5.0 -> {
                                    goodNetworkTicks = 0
                                    if (cur != "SD") {
                                        onLog("ADAPT: $cur -> SD (rtt=${ms}ms loss=${lossPct.toInt()}%)")
                                        applyAdaptiveQuality("SD")
                                    }
                                }
                                ms < 200 && lossPct < 2.0 -> {
                                    goodNetworkTicks += 1
                                    if (goodNetworkTicks >= 2 && cur != "HD") {
                                        val next = if (cur == "LOW") "SD" else "HD"
                                        goodNetworkTicks = 0
                                        onLog("ADAPT: $cur -> $next (rtt=${ms}ms loss=${lossPct.toInt()}%)")
                                        applyAdaptiveQuality(next)
                                    }
                                }
                                else -> goodNetworkTicks = 0
                            }
                        }
                    }
                }
                mainHandler.postDelayed(this, 3000L)
            }
        }
        statsRunnable = r
        mainHandler.postDelayed(r, 5000L)
    }

    private fun stopAdaptiveStatsLoop() {
        statsRunnable?.let { mainHandler.removeCallbacks(it) }
        statsRunnable = null
    }

    private fun describeCandidate(sdp: String): String {
        val typ = Regex("""typ (\w+)""").find(sdp)?.groupValues?.getOrNull(1) ?: "?"
        val proto = Regex("""candidate:\S+ \d+ (\w+)""").find(sdp)?.groupValues?.getOrNull(1) ?: "?"
        return "$typ/$proto"
    }

    fun createPeerConnection(customIceServers: List<IceServerConfig> = emptyList(), relayOnly: Boolean = false) {
        runCatching {
            peerConnection?.close()
            peerConnection = null
        }
        hasRemoteDescription = false
        synchronized(pendingIce) { pendingIce.clear() }

        val iceServers = buildIceServers(customIceServers)
        onLog("RTC ICE=${iceServers.size} relayOnly=$relayOnly")
        notifyState("connecting")

        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = if (relayOnly) PeerConnection.IceTransportsType.RELAY else PeerConnection.IceTransportsType.ALL
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
        }

        peerConnection = factory.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                onLog("ICE out: ${describeCandidate(candidate.sdp)}")
                runCatching { onIceCandidate(candidate) }
            }

            override fun onIceCandidateError(event: IceCandidateErrorEvent?) {
                if (event != null) {
                    val shortUrl = event.url.substringBefore("?")
                    onLog("ICE ERR ${event.errorCode}: ${event.errorText} ($shortUrl)")
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                onLog("RTC remote track: ${track?.kind()}")
                if (track is VideoTrack) {
                    mainHandler.post { runCatching { onRemoteVideoTrack(track) } }
                }
            }

            override fun onSignalingChange(s: PeerConnection.SignalingState?) {
                onLog("RTC sig=${s?.name}")
            }

            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {
                val name = s?.name ?: return
                onLog("RTC ice=$name")
                when (s) {
                    PeerConnection.IceConnectionState.CHECKING -> notifyState("checking")
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        notifyState("connected")
                        mainHandler.post { startAdaptiveStatsLoop() }
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        notifyState("disconnected")
                        disconnectRunnable?.let { mainHandler.removeCallbacks(it) }
                        val dr = Runnable {
                            val st = peerConnection?.iceConnectionState()
                            if (st == PeerConnection.IceConnectionState.DISCONNECTED) {
                                onLog("ICE RESTART: 10s disconnected -> restarting ICE")
                                mainHandler.post { runCatching { onIceRestartNeeded() } }
                            }
                        }
                        disconnectRunnable = dr
                        mainHandler.postDelayed(dr, 10_000L)
                    }
                    PeerConnection.IceConnectionState.FAILED -> notifyState("failed")
                    PeerConnection.IceConnectionState.CLOSED -> notifyState("closed")
                    else -> {}
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                val name = newState?.name ?: return
                onLog("RTC conn=$name")
                when (newState) {
                    PeerConnection.PeerConnectionState.CONNECTING -> notifyState("connecting")
                    PeerConnection.PeerConnectionState.CONNECTED -> notifyState("connected")
                    PeerConnection.PeerConnectionState.DISCONNECTED -> notifyState("disconnected")
                    PeerConnection.PeerConnectionState.FAILED -> notifyState("failed")
                    PeerConnection.PeerConnectionState.CLOSED -> notifyState("closed")
                    else -> {}
                }
            }

            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) {
                onLog("RTC gather=${s?.name}")
            }

            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
        })

        runCatching {
            localAudioTrack?.let { peerConnection?.addTrack(it, listOf("ARDAMS")) }
            localVideoTrack?.let { peerConnection?.addTrack(it, listOf("ARDAMS")) }
        }.onFailure { onLog("addTrack err: ${it.message}") }
    }

    private fun notifyState(state: String) {
        mainHandler.post { runCatching { onConnectionStateChanged(state) } }
    }


    fun restartIceOffer(onCreated: (SessionDescription) -> Unit) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (localVideoTrack != null) "true" else "false"))
        }
        runCatching {
            peerConnection?.createOffer(object : SdpAdapter() {
                override fun onCreateSuccess(rawSdp: SessionDescription) {
                    val sdp = SessionDescription(rawSdp.type, patchOpusSdp(rawSdp.description))
                    peerConnection?.setLocalDescription(object : SdpAdapter() {
                        override fun onSetSuccess() {
                            onLog("setLocalIceRestart ok")
                            onCreated(peerConnection?.localDescription ?: sdp)
                        }
                        override fun onSetFailure(err: String?) { onLog("setLocalIceRestart fail: $err") }
                    }, sdp)
                }
                override fun onCreateFailure(err: String?) { onLog("createIceRestart fail: $err") }
            }, constraints)
        }.onFailure { onLog("restartIceOffer exc: ${it.message}") }
    }

    fun createOffer(onCreated: (SessionDescription) -> Unit) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (localVideoTrack != null) "true" else "false"))
        }
        runCatching {
            peerConnection?.createOffer(object : SdpAdapter() {
                override fun onCreateSuccess(rawSdp: SessionDescription) {
                    val sdp = SessionDescription(rawSdp.type, patchOpusSdp(rawSdp.description))
                    peerConnection?.setLocalDescription(object : SdpAdapter() {
                        override fun onSetSuccess() {
                            onLog("setLocalOffer ok")
                            onCreated(peerConnection?.localDescription ?: sdp)
                        }
                        override fun onSetFailure(err: String?) {
                            onLog("setLocalOffer fail: $err")
                        }
                    }, sdp)
                }
                override fun onCreateFailure(err: String?) { onLog("createOffer fail: $err") }
            }, constraints)
        }.onFailure { onLog("createOffer exc: ${it.message}") }
    }

    fun handleRemoteOffer(sdp: SessionDescription, onAnswerCreated: (SessionDescription) -> Unit) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        runCatching {
            peerConnection?.setRemoteDescription(object : SdpAdapter() {
                override fun onSetSuccess() {
                    onLog("setRemoteOffer ok")
                    hasRemoteDescription = true
                    flushPendingIce()
                    peerConnection?.createAnswer(object : SdpAdapter() {
                        override fun onCreateSuccess(rawAnswer: SessionDescription) {
                            val answer = SessionDescription(rawAnswer.type, patchOpusSdp(rawAnswer.description))
                            peerConnection?.setLocalDescription(object : SdpAdapter() {
                                override fun onSetSuccess() {
                                    onLog("setLocalAns ok")
                                    onAnswerCreated(peerConnection?.localDescription ?: answer)
                                }
                                override fun onSetFailure(err: String?) {
                                    onLog("setLocalAns fail: $err")
                                }
                            }, answer)
                        }
                        override fun onCreateFailure(err: String?) { onLog("createAns fail: $err") }
                    }, constraints)
                }
                override fun onSetFailure(err: String?) { onLog("setRemoteOffer fail: $err") }
            }, sdp)
        }.onFailure { onLog("handleRemoteOffer exc: ${it.message}") }
    }

    fun handleRemoteAnswer(sdp: SessionDescription) {
        runCatching {
            peerConnection?.setRemoteDescription(object : SdpAdapter() {
                override fun onSetSuccess() {
                    onLog("setRemoteAns ok")
                    hasRemoteDescription = true
                    flushPendingIce()
                }
                override fun onSetFailure(err: String?) { onLog("setRemoteAns fail: $err") }
            }, sdp)
        }.onFailure { onLog("handleRemoteAnswer exc: ${it.message}") }
    }

    fun addIceCandidate(candidate: IceCandidate) {
        synchronized(pendingIce) {
            if (!hasRemoteDescription || peerConnection == null) {
                pendingIce.add(candidate)
                return
            }
        }
        val desc = describeCandidate(candidate.sdp)
        val ok = runCatching { peerConnection?.addIceCandidate(candidate) ?: false }.getOrDefault(false)
        onLog(if (ok) "ICE in: $desc" else "ICE in FAIL: $desc")
    }

    private fun flushPendingIce() {
        val copy: List<IceCandidate>
        synchronized(pendingIce) {
            copy = pendingIce.toList()
            pendingIce.clear()
        }
        for (c in copy) {
            val ok = runCatching { peerConnection?.addIceCandidate(c) ?: false }.getOrDefault(false)
            if (!ok) onLog("flushIce fail: ${c.sdpMid ?: "null"}")
        }
    }

    fun setAudioEnabled(enabled: Boolean) {
        runCatching { localAudioTrack?.setEnabled(enabled) }
    }

    fun setVideoEnabled(enabled: Boolean) {
        runCatching { localVideoTrack?.setEnabled(enabled) }
    }

    fun setSpeakerphone(enabled: Boolean) {
        runCatching { audioManager.isSpeakerphoneOn = enabled }
    }

    fun switchCamera() {
        runCatching { videoCapturer?.switchCamera(null) }
    }

    fun close() {
        stopAdaptiveStatsLoop()
        disconnectRunnable?.let { mainHandler.removeCallbacks(it) }
        disconnectRunnable = null
        hasRemoteDescription = false
        synchronized(pendingIce) { pendingIce.clear() }
        runCatching {
            currentLocalRenderer?.let { localVideoTrack?.removeSink(it) }
            currentLocalRenderer = null
        }
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { peerConnection?.close() }
        peerConnection = null
        runCatching {
            audioManager.mode = AudioManager.MODE_NORMAL
            audioManager.isSpeakerphoneOn = false
        }
        notifyState("closed")
    }

    private open class SdpAdapter : SdpObserver {
        override fun onCreateSuccess(p0: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(p0: String?) {}
        override fun onSetFailure(p0: String?) {}
    }
}
