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
    private val onLog: (String) -> Unit = {}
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
        }

        runCatching {
            if (localAudioTrack == null) {
                val audioSource = factory.createAudioSource(MediaConstraints())
                localAudioTrack = factory.createAudioTrack("ARDAMSa0", audioSource)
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
                    localVideoTrack = factory.createVideoTrack("ARDAMSv0", videoSource)
                }
            }.onFailure { onLog("Video err: ${it.message}") }
        }

        localRenderer?.let { renderer ->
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
    }

    fun createPeerConnection(customIceServers: List<IceServerConfig> = emptyList()) {
        runCatching {
            peerConnection?.close()
            peerConnection = null
        }
        hasRemoteDescription = false
        synchronized(pendingIce) { pendingIce.clear() }

        val iceServers = if (customIceServers.isNotEmpty()) {
            customIceServers.map { cfg ->
                PeerConnection.IceServer.builder(cfg.urls).apply {
                    if (!cfg.username.isNullOrEmpty()) setUsername(cfg.username)
                    if (!cfg.credential.isNullOrEmpty()) setPassword(cfg.credential)
                }.createIceServer()
            }
        } else {
            listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
            )
        }
        onLog("RTC ICE count=${iceServers.size}")

        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        peerConnection = factory.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                runCatching { onIceCandidate(candidate) }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    mainHandler.post { runCatching { onRemoteVideoTrack(track) } }
                }
            }

            override fun onSignalingChange(s: PeerConnection.SignalingState?) {
                onLog("RTC sig=${s?.name}")
            }

            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {
                onLog("RTC ice=${s?.name}")
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                onLog("RTC conn=${newState?.name}")
            }

            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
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
        }
    }

    fun createOffer(onCreated: (SessionDescription) -> Unit) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        runCatching {
            peerConnection?.createOffer(object : SdpAdapter() {
                override fun onCreateSuccess(sdp: SessionDescription) {
                    peerConnection?.setLocalDescription(object : SdpAdapter() {
                        override fun onSetFailure(err: String?) { onLog("setLocalOffer fail: $err") }
                    }, sdp)
                    onCreated(sdp)
                }
                override fun onCreateFailure(err: String?) { onLog("createOffer fail: $err") }
            }, constraints)
        }
    }

    fun handleRemoteOffer(sdp: SessionDescription, onAnswerCreated: (SessionDescription) -> Unit) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        runCatching {
            peerConnection?.setRemoteDescription(object : SdpAdapter() {
                override fun onSetSuccess() {
                    hasRemoteDescription = true
                    flushPendingIce()
                    peerConnection?.createAnswer(object : SdpAdapter() {
                        override fun onCreateSuccess(answer: SessionDescription) {
                            peerConnection?.setLocalDescription(object : SdpAdapter() {
                                override fun onSetFailure(err: String?) { onLog("setLocalAns fail: $err") }
                            }, answer)
                            onAnswerCreated(answer)
                        }
                        override fun onCreateFailure(err: String?) { onLog("createAns fail: $err") }
                    }, constraints)
                }
                override fun onSetFailure(err: String?) { onLog("setRemoteOffer fail: $err") }
            }, sdp)
        }
    }

    fun handleRemoteAnswer(sdp: SessionDescription) {
        runCatching {
            peerConnection?.setRemoteDescription(object : SdpAdapter() {
                override fun onSetSuccess() {
                    hasRemoteDescription = true
                    flushPendingIce()
                }
                override fun onSetFailure(err: String?) { onLog("setRemoteAns fail: $err") }
            }, sdp)
        }
    }

    fun addIceCandidate(candidate: IceCandidate) {
        synchronized(pendingIce) {
            if (!hasRemoteDescription || peerConnection == null) {
                pendingIce.add(candidate)
                return
            }
        }
        runCatching { peerConnection?.addIceCandidate(candidate) }
    }

    private fun flushPendingIce() {
        val copy: List<IceCandidate>
        synchronized(pendingIce) {
            copy = pendingIce.toList()
            pendingIce.clear()
        }
        for (c in copy) {
            runCatching { peerConnection?.addIceCandidate(c) }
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
    }

    private open class SdpAdapter : SdpObserver {
        override fun onCreateSuccess(p0: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(p0: String?) {}
        override fun onSetFailure(p0: String?) {}
    }
}
