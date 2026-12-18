import { store } from '../store/store';
import {
  bumpMediaRev,
  QualityMode,
  setCallConnectionState,
  setCameraOff,
  setMicMuted,
  setQuality,
  setRttMs,
  setScreenSharing,
} from '../store/slices/callSlice';
import { addDevLog } from '../store/slices/settingsSlice';

const BITRATE_MAP: Record<QualityMode, number> = {
  HD: 1_500_000,
  SD: 550_000,
  LOW: 180_000,
};

function patchOpusSdp(sdp?: string): string | undefined {
  if (!sdp) return sdp;
  const match = sdp.match(/a=rtpmap:(\d+) opus\/48000\/2/i);
  if (!match) return sdp;
  const pt = match[1];
  const fmtpRe = new RegExp(`a=fmtp:${pt} ([^\r\n]+)`, 'i');
  const ensure = (params: string) => {
    let out = params.trim();
    if (!/useinbandfec=/i.test(out)) out += ';useinbandfec=1';
    if (!/usedtx=/i.test(out)) out += ';usedtx=1';
    if (!/minptime=/i.test(out)) out += ';minptime=10';
    return out;
  };
  if (fmtpRe.test(sdp)) {
    return sdp.replace(fmtpRe, (_m, p1) => `a=fmtp:${pt} ${ensure(p1)}`);
  }
  return sdp.replace(
    new RegExp(`(a=rtpmap:${pt} opus\/48000\/2\r?\n)`, 'i'),
    `$1a=fmtp:${pt} minptime=10;useinbandfec=1;usedtx=1\r\n`
  );
}

class WebRtcManager {
  private goodTicks = 0;
  private connectedAt = 0;
  private currentQuality: QualityMode = 'HD';
  private pc: RTCPeerConnection | null = null;
  private localStream: MediaStream | null = null;
  private remoteStream: MediaStream | null = null;
  private cameraTrack: MediaStreamTrack | null = null;
  private statsTimer: number | null = null;
  private disconnectTimer: number | null = null;
  private pendingIce: RTCIceCandidateInit[] = [];

  getLocalStream(): MediaStream | null {
    return this.localStream;
  }

  getRemoteStream(): MediaStream | null {
    return this.remoteStream;
  }

  needsNewPeerConnection(): boolean {
    if (!this.pc || !this.remoteStream) return true;
    const st = this.pc.connectionState;
    const ice = this.pc.iceConnectionState;
    return st === 'failed' || st === 'closed' || ice === 'failed' || ice === 'closed';
  }

  async startLocalMedia(video: boolean) {
    this.stopLocalMedia();
    const stream = await navigator.mediaDevices.getUserMedia({
      audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
      video: video ? { width: { ideal: 1280 }, height: { ideal: 720 }, facingMode: 'user' } : false,
    });
    this.localStream = stream;
    this.cameraTrack = stream.getVideoTracks()[0] || null;
    store.dispatch(bumpMediaRev());
    return stream;
  }

  createPeerConnection(onIceCandidate: (candidate: RTCIceCandidateInit) => void, onIceRestartNeeded?: () => void, relayOnly = false) {
    this.closePeerOnly();
    const iceServers = store.getState().settings.iceServers;
    const pc = new RTCPeerConnection({ iceServers, iceTransportPolicy: relayOnly ? 'relay' : 'all' });
    store.dispatch(addDevLog(`RTC mode: ${relayOnly ? 'RELAY' : 'ALL'} (ICE=${iceServers.length})`));
    this.pc = pc;
    this.remoteStream = new MediaStream();

    if (this.localStream) {
      this.localStream.getTracks().forEach((track) => {
        pc.addTrack(track, this.localStream!);
      });
    }

    pc.onicecandidate = (ev) => {
      if (ev.candidate) {
        onIceCandidate(ev.candidate.toJSON());
      }
    };

    pc.onicecandidateerror = (ev) => {
      const e = ev as RTCPeerConnectionIceErrorEvent;
      if (e.errorCode) {
        const shortUrl = (e.url || '').split('?')[0];
        store.dispatch(addDevLog(`ICE ERR ${e.errorCode}: ${e.errorText} (${shortUrl})`));
      }
    };

    pc.ontrack = (ev) => {
      if (!this.remoteStream) this.remoteStream = new MediaStream();
      ev.streams[0]?.getTracks().forEach((t) => {
        if (!this.remoteStream!.getTracks().some((existing) => existing.id === t.id)) {
          this.remoteStream!.addTrack(t);
        }
      });
      if (ev.track && !this.remoteStream.getTracks().some((existing) => existing.id === ev.track.id)) {
        this.remoteStream.addTrack(ev.track);
      }
      store.dispatch(bumpMediaRev());
    };

    pc.onconnectionstatechange = () => {
      const st = pc.connectionState;
      store.dispatch(setCallConnectionState(st));
      store.dispatch(addDevLog(`RTC state: ${st}`));

      if (st === 'disconnected') {
        if (this.disconnectTimer !== null) window.clearTimeout(this.disconnectTimer);
        this.disconnectTimer = window.setTimeout(() => {
          if (this.pc?.connectionState === 'disconnected' && onIceRestartNeeded) {
            onIceRestartNeeded();
          }
        }, 12000);
      } else if (st === 'connected') {
        this.connectedAt = Date.now();
        if (this.disconnectTimer !== null) {
          window.clearTimeout(this.disconnectTimer);
          this.disconnectTimer = null;
        }
      }
    };

    pc.oniceconnectionstatechange = () => {
      const iceSt = pc.iceConnectionState;
      store.dispatch(addDevLog(`ICE state: ${iceSt}`));
      if (iceSt === 'connected' || iceSt === 'completed') {
        store.dispatch(setCallConnectionState('connected'));
      } else if (iceSt === 'checking') {
        store.dispatch(setCallConnectionState('connecting'));
      } else if (iceSt === 'failed') {
        store.dispatch(setCallConnectionState('failed'));
      }
    };

    this.startStatsLoop();
    return pc;
  }

  async createOffer(): Promise<RTCSessionDescriptionInit> {
    if (!this.pc) throw new Error('PeerConnection yo‘q');
    const rawOffer = await this.pc.createOffer();
    const offer: RTCSessionDescriptionInit = { type: rawOffer.type, sdp: patchOpusSdp(rawOffer.sdp) };
    await this.pc.setLocalDescription(offer);
    return this.pc.localDescription || offer;
  }

  async createIceRestartOffer(): Promise<RTCSessionDescriptionInit | null> {
    if (!this.pc) return null;
    const rawOffer = await this.pc.createOffer({ iceRestart: true });
    const offer: RTCSessionDescriptionInit = { type: rawOffer.type, sdp: patchOpusSdp(rawOffer.sdp) };
    await this.pc.setLocalDescription(offer);
    return this.pc.localDescription || offer;
  }

  async handleOffer(sdp: RTCSessionDescriptionInit): Promise<RTCSessionDescriptionInit> {
    if (!this.pc) throw new Error('PeerConnection yo‘q');
    await this.pc.setRemoteDescription(new RTCSessionDescription(sdp));
    await this.flushPendingIce();
    const rawAnswer = await this.pc.createAnswer();
    const answer: RTCSessionDescriptionInit = { type: rawAnswer.type, sdp: patchOpusSdp(rawAnswer.sdp) };
    await this.pc.setLocalDescription(answer);
    return this.pc.localDescription || answer;
  }

  async handleAnswer(sdp: RTCSessionDescriptionInit) {
    if (!this.pc) return;
    await this.pc.setRemoteDescription(new RTCSessionDescription(sdp));
    await this.flushPendingIce();
  }

  async addIceCandidate(candidate: RTCIceCandidateInit) {
    if (!this.pc || !this.pc.remoteDescription) {
      this.pendingIce.push(candidate);
      return;
    }
    try {
      await this.pc.addIceCandidate(new RTCIceCandidate(candidate));
    } catch {
      // ignore stale candidate
    }
  }

  private async flushPendingIce() {
    if (!this.pc) return;
    const items = [...this.pendingIce];
    this.pendingIce = [];
    for (const c of items) {
      try {
        await this.pc.addIceCandidate(new RTCIceCandidate(c));
      } catch {
        // ignore
      }
    }
  }

  toggleMic() {
    const next = !store.getState().call.micMuted;
    store.dispatch(setMicMuted(next));
    this.localStream?.getAudioTracks().forEach((t) => {
      t.enabled = !next;
    });
  }

  toggleCamera() {
    const next = !store.getState().call.cameraOff;
    store.dispatch(setCameraOff(next));
    this.localStream?.getVideoTracks().forEach((t) => {
      t.enabled = !next;
    });
  }

  setHold(hold: boolean) {
    this.localStream?.getTracks().forEach((t) => {
      t.enabled = !hold;
    });
  }

  setMicEnabled(enabled: boolean) {
    this.localStream?.getAudioTracks().forEach((t) => {
      t.enabled = enabled;
    });
  }

  async toggleScreenShare() {
    if (!this.pc || !this.localStream) return;
    const isSharing = store.getState().call.screenSharing;
    const videoSender = this.pc.getSenders().find((s) => s.track?.kind === 'video');

    if (!isSharing) {
      const displayStream = await navigator.mediaDevices.getDisplayMedia({ video: true });
      const screenTrack = displayStream.getVideoTracks()[0];
      if (!screenTrack) return;
      if (videoSender) {
        await videoSender.replaceTrack(screenTrack);
      } else {
        this.pc.addTrack(screenTrack, this.localStream);
      }
      if (this.cameraTrack) {
        this.localStream.removeTrack(this.cameraTrack);
      }
      this.localStream.addTrack(screenTrack);
      store.dispatch(setScreenSharing(true));
      store.dispatch(bumpMediaRev());
      screenTrack.onended = () => {
        if (store.getState().call.screenSharing) {
          this.stopScreenShare().catch(() => {});
        }
      };
    } else {
      await this.stopScreenShare();
    }
  }

  private async stopScreenShare() {
    if (!this.pc || !this.localStream) return;
    const currentVideo = this.localStream.getVideoTracks()[0];
    if (currentVideo && currentVideo !== this.cameraTrack) {
      currentVideo.stop();
      this.localStream.removeTrack(currentVideo);
    }
    if (this.cameraTrack) {
      this.localStream.addTrack(this.cameraTrack);
      const videoSender = this.pc.getSenders().find((s) => s.track?.kind === 'video');
      if (videoSender) await videoSender.replaceTrack(this.cameraTrack);
    }
    store.dispatch(setScreenSharing(false));
    store.dispatch(bumpMediaRev());
  }

  async setQuality(mode: QualityMode) {
    this.currentQuality = mode;
    store.dispatch(setQuality(mode));
    if (!this.pc) return;
    const videoProfiles: Record<QualityMode, { bitrate: number; fps: number; scale: number; audioBitrate: number }> = {
      HD: { bitrate: 1_500_000, fps: 30, scale: 1, audioBitrate: 48_000 },
      SD: { bitrate: 450_000, fps: 20, scale: 2, audioBitrate: 28_000 },
      LOW: { bitrate: 150_000, fps: 12, scale: 4, audioBitrate: 18_000 },
    };
    const prof = videoProfiles[mode];
    const videoSender = this.pc.getSenders().find((s) => s.track?.kind === 'video');
    if (videoSender) {
      const params = videoSender.getParameters();
      if (!params.encodings || params.encodings.length === 0) params.encodings = [{}];
      params.encodings[0].maxBitrate = prof.bitrate;
      params.encodings[0].maxFramerate = prof.fps;
      params.encodings[0].scaleResolutionDownBy = prof.scale;
      await videoSender.setParameters(params).catch(() => {});
    }
    const audioSender = this.pc.getSenders().find((s) => s.track?.kind === 'audio');
    if (audioSender) {
      const aParams = audioSender.getParameters();
      if (!aParams.encodings || aParams.encodings.length === 0) aParams.encodings = [{}];
      aParams.encodings[0].maxBitrate = prof.audioBitrate;
      await audioSender.setParameters(aParams).catch(() => {});
    }
  }

  private startStatsLoop() {
    if (this.statsTimer !== null) window.clearInterval(this.statsTimer);
    this.goodTicks = 0;
    this.statsTimer = window.setInterval(async () => {
      if (!this.pc) return;
      try {
        const stats = await this.pc.getStats();
        let rttMs: number | null = null;
        let lossPct = 0;
        stats.forEach((report) => {
          if (report.type === 'candidate-pair' && report.state === 'succeeded' && typeof report.currentRoundTripTime === 'number') {
            rttMs = Math.round(report.currentRoundTripTime * 1000);
          }
          if (report.type === 'remote-inbound-rtp' && typeof report.fractionLost === 'number') {
            lossPct = Math.max(lossPct, report.fractionLost * 100);
          }
        });
        if (rttMs !== null) {
          store.dispatch(setRttMs(rttMs));
          if (this.connectedAt > 0 && Date.now() - this.connectedAt < 5000) return;
          const cur = this.currentQuality;
          if (rttMs > 650 || lossPct > 12) {
            this.goodTicks = 0;
            if (cur !== 'LOW') {
              store.dispatch(addDevLog(`ADAPT: ${cur} -> LOW (rtt=${rttMs}ms loss=${Math.round(lossPct)}%)`));
              this.setQuality('LOW').catch(() => {});
            }
          } else if (rttMs > 300 || lossPct > 5) {
            this.goodTicks = 0;
            if (cur !== 'SD') {
              store.dispatch(addDevLog(`ADAPT: ${cur} -> SD (rtt=${rttMs}ms loss=${Math.round(lossPct)}%)`));
              this.setQuality('SD').catch(() => {});
            }
          } else if (rttMs < 200 && lossPct < 2) {
            this.goodTicks += 1;
            if (this.goodTicks >= 2 && cur !== 'HD') {
              const next: QualityMode = cur === 'LOW' ? 'SD' : 'HD';
              this.goodTicks = 0;
              store.dispatch(addDevLog(`ADAPT: ${cur} -> ${next} (rtt=${rttMs}ms loss=${Math.round(lossPct)}%)`));
              this.setQuality(next).catch(() => {});
            }
          } else {
            this.goodTicks = 0;
          }
        }
      } catch {
        // ignore
      }
    }, 2500);
  }

  private closePeerOnly() {
    if (this.statsTimer !== null) {
      window.clearInterval(this.statsTimer);
      this.statsTimer = null;
    }
    if (this.disconnectTimer !== null) {
      window.clearTimeout(this.disconnectTimer);
      this.disconnectTimer = null;
    }
    if (this.pc) {
      this.pc.close();
      this.pc = null;
    }
    this.remoteStream = null;
    this.pendingIce = [];
  }

  private stopLocalMedia() {
    if (this.localStream) {
      this.localStream.getTracks().forEach((t) => t.stop());
      this.localStream = null;
    }
    this.cameraTrack = null;
  }

  close() {
    this.closePeerOnly();
    this.stopLocalMedia();
    store.dispatch(bumpMediaRev());
  }
}

export const WebRtcController = new WebRtcManager();
