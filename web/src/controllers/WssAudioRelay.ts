// Lightweight TCP/TLS 443 WebSocket audio relay fallback for VPN/firewall networks
// Captures 8kHz mono PCM16 in ~100ms chunks over existing authenticated WSS signaling.

class WssAudioRelayManager {
  private active = false;
  private micMuted = false;
  private audioCtx: AudioContext | null = null;
  private mediaStream: MediaStream | null = null;
  private sourceNode: MediaStreamAudioSourceNode | null = null;
  private processorNode: ScriptProcessorNode | null = null;
  private nextPlayTime = 0;
  private sampleRate = 8000;

  isActive(): boolean {
    return this.active;
  }

  setMicMuted(muted: boolean) {
    this.micMuted = muted;
  }

  async start(sendChunk: (pcmBase64: string, sampleRate: number) => void): Promise<void> {
    if (this.active) return;
    this.active = true;
    try {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      this.audioCtx = new AudioCtx();
      if (this.audioCtx.state === 'suspended') {
        await this.audioCtx.resume();
      }
      this.nextPlayTime = this.audioCtx.currentTime;

      const stream = await navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
        video: false,
      });
      this.mediaStream = stream;
      this.sourceNode = this.audioCtx.createMediaStreamSource(stream);
      this.processorNode = this.audioCtx.createScriptProcessor(4096, 1, 1);

      const inputRate = this.audioCtx.sampleRate;
      const ratio = inputRate / this.sampleRate;

      this.processorNode.onaudioprocess = (ev) => {
        if (!this.active || this.micMuted) return;
        const input = ev.inputBuffer.getChannelData(0);
        const outLen = Math.floor(input.length / ratio);
        if (outLen <= 0) return;
        const pcm = new Int16Array(outLen);
        for (let i = 0; i < outLen; i++) {
          const sample = input[Math.floor(i * ratio)] || 0;
          const clamped = Math.max(-1, Math.min(1, sample));
          pcm[i] = clamped < 0 ? clamped * 0x8000 : clamped * 0x7fff;
        }
        const bytes = new Uint8Array(pcm.buffer);
        let binary = '';
        for (let i = 0; i < bytes.length; i++) {
          binary += String.fromCharCode(bytes[i]);
        }
        sendChunk(btoa(binary), this.sampleRate);
      };

      this.sourceNode.connect(this.processorNode);
      this.processorNode.connect(this.audioCtx.destination);
    } catch {
      this.stop();
      throw new Error('WSS Audio Relay mikrofonini ochib bo‘lmadi');
    }
  }

  playChunk(pcmBase64: string, sampleRate = 8000) {
    if (!this.active || !this.audioCtx) return;
    try {
      const binary = atob(pcmBase64);
      const len = binary.length;
      if (len < 2) return;
      const bytes = new Uint8Array(len);
      for (let i = 0; i < len; i++) {
        bytes[i] = binary.charCodeAt(i);
      }
      const view = new Int16Array(bytes.buffer, bytes.byteOffset, Math.floor(len / 2));
      const audioBuffer = this.audioCtx.createBuffer(1, view.length, sampleRate);
      const channel = audioBuffer.getChannelData(0);
      for (let i = 0; i < view.length; i++) {
        channel[i] = view[i] / 0x8000;
      }
      const src = this.audioCtx.createBufferSource();
      src.buffer = audioBuffer;
      src.connect(this.audioCtx.destination);
      const now = this.audioCtx.currentTime;
      if (this.nextPlayTime < now || this.nextPlayTime - now > 0.5) {
        this.nextPlayTime = now + 0.04;
      }
      src.start(this.nextPlayTime);
      this.nextPlayTime += audioBuffer.duration;
    } catch {
      // ignore malformed chunk
    }
  }

  stop() {
    this.active = false;
    try { this.processorNode?.disconnect(); } catch { /* ignore */ }
    try { this.sourceNode?.disconnect(); } catch { /* ignore */ }
    this.processorNode = null;
    this.sourceNode = null;
    if (this.mediaStream) {
      this.mediaStream.getTracks().forEach((t) => t.stop());
      this.mediaStream = null;
    }
    if (this.audioCtx) {
      this.audioCtx.close().catch(() => {});
      this.audioCtx = null;
    }
    this.nextPlayTime = 0;
  }
}

export const WssAudioRelay = new WssAudioRelayManager();
