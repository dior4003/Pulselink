package com.pulselink.app.webrtc

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Lightweight 8kHz mono PCM16 audio relay over the existing WSS (TCP/TLS 443) signaling socket.
 * Bypasses UDP/STUN/TURN restrictions on VPNs and strict carrier firewalls.
 */
class WssAudioRelay(
    context: Context,
    private val onChunk: (pcmBase64: String, sampleRate: Int) -> Unit,
    private val onLog: (String) -> Unit = {}
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val sampleRate = 8000
    private val running = AtomicBoolean(false)
    @Volatile private var micEnabled = true
    @Volatile private var audioRecord: AudioRecord? = null
    @Volatile private var audioTrack: AudioTrack? = null
    private var captureThread: Thread? = null

    fun isActive(): Boolean = running.get()

    fun setMicEnabled(enabled: Boolean) {
        micEnabled = enabled
    }

    fun setSpeakerphone(enabled: Boolean) {
        runCatching { audioManager.isSpeakerphoneOn = enabled }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (!running.compareAndSet(false, true)) return
        onLog("WSS Audio Relay: starting (8kHz PCM16 over TCP/TLS 443)")
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isSpeakerphoneOn = false
        }

        // 1. Playback AudioTrack
        runCatching {
            val minPlayBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)
            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minPlayBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            audioTrack?.play()
        }.onFailure {
            onLog("WSS AudioTrack err: ${it.message}")
        }

        // 2. Capture AudioRecord (~100ms chunks = 1600 bytes raw / 800 samples)
        captureThread = thread(start = true, name = "WssAudioCapture") {
            try {
                val chunkBytes = 1600 // 800 samples * 2 bytes = 100ms @ 8kHz
                val minRecBuf = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(chunkBytes * 2)
                val rec = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minRecBuf
                )
                audioRecord = rec
                rec.startRecording()
                val buf = ByteArray(chunkBytes)
                while (running.get()) {
                    val read = rec.read(buf, 0, buf.size)
                    if (read > 0 && micEnabled) {
                        val b64 = Base64.encodeToString(buf, 0, read, Base64.NO_WRAP)
                        onChunk(b64, sampleRate)
                    }
                }
            } catch (e: Exception) {
                onLog("WSS AudioRecord err: ${e.message}")
            }
        }
    }

    fun playChunk(pcmBase64: String) {
        if (!running.get()) return
        runCatching {
            val data = Base64.decode(pcmBase64, Base64.NO_WRAP)
            if (data.isNotEmpty()) {
                audioTrack?.write(data, 0, data.size)
            }
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        onLog("WSS Audio Relay: stopped")
        runCatching { captureThread?.interrupt() }
        captureThread = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        runCatching {
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }
}
