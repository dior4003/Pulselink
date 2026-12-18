import { store } from '../store/store';
import {
  appendMessage,
  markOutgoingRead,
  setPeerTyping,
  updatePresence,
} from '../store/slices/chatSlice';
import {
  resetCallState,
  setActiveCallId,
  setCallConnectionState,
  setIncomingCall,
  setOnHold,
  setPeerOnHold,
  startActiveCall,
} from '../store/slices/callSlice';
import { addDevLog, setPingMs, setWsConnected } from '../store/slices/settingsSlice';
import { ApiController } from './ApiController';
import { WebRtcController } from './WebRtcController';
import { WssAudioRelay } from './WssAudioRelay';
import { NotificationController } from './NotificationController';
import { UserProfile } from '../models/types';

class SocketManager {
  private ws: WebSocket | null = null;
  private reconnectTimer: number | null = null;
  private lastIceRestartAt = 0;
  private pingTimer: number | null = null;

  connect() {
    this.disconnect();
    const { auth, settings } = store.getState();
    if (!auth.token) return;

    NotificationController.requestPermissions().catch(() => {});

    const wsBase = settings.serverUrl
      .replace(/^https:\/\//, 'wss://')
      .replace(/^http:\/\//, 'ws://');

    const ws = new WebSocket(`${wsBase}?token=${encodeURIComponent(auth.token)}`);
    this.ws = ws;

    ws.onopen = () => {
      store.dispatch(setWsConnected(true));
      store.dispatch(addDevLog('WS connected'));
      this.send('ping', { ts: Date.now() });
      if (this.pingTimer !== null) window.clearInterval(this.pingTimer);
      this.pingTimer = window.setInterval(() => {
        if (this.ws && this.ws.readyState === WebSocket.OPEN) {
          this.send('ping', { ts: Date.now() });
        }
      }, 10000);
    };

    ws.onclose = () => {
      if (this.pingTimer !== null) {
        window.clearInterval(this.pingTimer);
        this.pingTimer = null;
      }
      store.dispatch(setWsConnected(false));
      store.dispatch(addDevLog('WS disconnected'));
      if (this.reconnectTimer !== null) window.clearTimeout(this.reconnectTimer);
      this.reconnectTimer = window.setTimeout(() => {
        if (store.getState().auth.token) this.connect();
      }, 3000);
    };

    ws.onmessage = async (ev) => {
      let parsed: { event: string; data: Record<string, unknown> };
      try {
        parsed = JSON.parse(String(ev.data));
      } catch {
        return;
      }
      const { event, data } = parsed;
      if (event !== 'pong' && event !== 'call:audio-chunk') store.dispatch(addDevLog(`WS <- ${event}`));

      switch (event) {
        case 'pong':
          store.dispatch(setPingMs(Date.now() - (Number(data.ts) || Date.now())));
          break;
        case 'presence:update':
          store.dispatch(updatePresence(data as { userId: string; online: boolean }));
          break;
        case 'friend:update':
          ApiController.refreshLists().catch(() => {});
          NotificationController.notify('Yangi do‘stlik so‘rovi', 'Sizga yangi do‘stlik so‘rovi keldi');
          break;
        case 'mod:notice':
          NotificationController.notify('Moderator xabari', String(data.message || ''));
          break;
        case 'system:announcement':
          NotificationController.notify(
            `E’lon (${String(data.fromName || 'Admin')})`,
            String(data.text || '')
          );
          break;
        case 'chat:message': {
          const msg = data as unknown as {
            id: string;
            senderId: string;
            receiverId: string;
            text: string;
            type: 'text' | 'image' | 'file';
            mediaUrl?: string | null;
            status: 'sent' | 'delivered' | 'read';
            createdAt: string;
          };
          store.dispatch(appendMessage(msg));
          const { auth: authState, chat } = store.getState();
          const isFromMe = msg.senderId === authState.user?.id;
          const isOpenChat = chat.activePeer?.id === msg.senderId;

          if (!isFromMe && isOpenChat) {
            this.send('chat:read', { peerId: msg.senderId });
          } else if (!isFromMe) {
            const sender = chat.users.find((u) => u.id === msg.senderId);
            NotificationController.notify(
              sender?.displayName || 'Yangi xabar',
              msg.text || 'Media fayl',
              msg.senderId
            );
          }
          ApiController.refreshLists().catch(() => {});
          break;
        }
        case 'chat:typing':
          store.dispatch(setPeerTyping({ userId: String(data.userId), typing: Boolean(data.isTyping ?? data.typing) }));
          break;
        case 'chat:read':
          store.dispatch(markOutgoingRead(String(data.byUserId)));
          break;
        case 'call:created':
          store.dispatch(setActiveCallId(String(data.callId)));
          break;
        case 'call:incoming': {
          const inc = data as unknown as {
            callId: string;
            callType: 'audio' | 'video';
            caller: UserProfile;
          };
          store.dispatch(setIncomingCall(inc));
          NotificationController.startRingtone();
          NotificationController.notify(
            inc.callType === 'video' ? 'Video qo‘ng‘iroq' : 'Audio qo‘ng‘iroq',
            `${inc.caller?.displayName || 'Foydalanuvchi'} qo‘ng‘iroq qilmoqda`,
            inc.caller?.id,
            'call'
          );
          break;
        }
        case 'call:wss-relay': {
          const active = store.getState().call.activeCall;
          if (!active || !active.callId) return;
          if (Boolean(data.active)) {
            store.dispatch(addDevLog('WSS Audio Relay: qarshi tomon yoqdi -> ulanilmoqda'));
            store.dispatch(setCallConnectionState('connected'));
            WssAudioRelay.setLogger((m) => store.dispatch(addDevLog(m)));
            WebRtcController.setMicEnabled(false);
            WssAudioRelay.start((pcm, sr) => {
              this.send('call:audio-chunk', {
                targetId: active.peer.id,
                callId: active.callId,
                pcm,
                sampleRate: sr,
              });
            }).catch(() => {});
          } else {
            WssAudioRelay.stop();
          }
          break;
        }
        case 'call:audio-chunk': {
          if (data.pcm) {
            WssAudioRelay.playChunk(String(data.pcm), Number(data.sampleRate) || 8000);
          }
          break;
        }
        case 'call:hold':
          store.dispatch(setPeerOnHold(Boolean(data.onHold)));
          break;
        case 'call:accepted': {
          NotificationController.stopCallSounds();
          const callId = String(data.callId);
          store.dispatch(setActiveCallId(callId));
          const active = store.getState().call.activeCall;
          if (!active) return;
          WebRtcController.createPeerConnection(
            (candidate) => {
              this.send('call:ice', { targetId: active.peer.id, callId, candidate });
            },
            () => {
              this.restartIce().catch(() => {});
            },
            false
          );
          const offer = await WebRtcController.createOffer();
          this.send('call:offer', { targetId: active.peer.id, callId, sdp: offer });
          // Auto-switch to TURN Relay after 6s if still not connected (e.g. VPN/strict NAT)
          window.setTimeout(async () => {
            const st = store.getState().call;
            if (!st.activeCall || st.activeCall.callId !== callId) return;
            if (st.connectionState === 'connected') return;
            store.dispatch(addDevLog('AUTO RELAY: 10s ichida ulanmadi -> RELAY rejimiga o‘tilmoqda'));
            WebRtcController.createPeerConnection(
              (candidate) => {
                this.send('call:ice', { targetId: active.peer.id, callId, candidate });
              },
              () => {
                this.restartIce().catch(() => {});
              },
              true
            );
            const relayOffer = await WebRtcController.createOffer();
            this.send('call:offer', { targetId: active.peer.id, callId, reset: true, relayOnly: true, sdp: relayOffer });
          }, 10000);
          break;
        }
        case 'call:offer': {
          const active = store.getState().call.activeCall;
          if (!active) return;
          const callId = String(data.callId);
          const fromId = String(data.fromId);
          const forceRelay = Boolean(data.relayOnly);
          if (Boolean(data.reset) || forceRelay || WebRtcController.needsNewPeerConnection()) {
            WebRtcController.createPeerConnection(
              (candidate) => {
                this.send('call:ice', { targetId: fromId, callId, candidate });
              },
              () => {
                this.restartIce().catch(() => {});
              },
              forceRelay
            );
          }
          const answer = await WebRtcController.handleOffer(data.sdp as RTCSessionDescriptionInit);
          this.send('call:answer', { targetId: fromId, callId, sdp: answer });
          break;
        }
        case 'call:answer':
          await WebRtcController.handleAnswer(data.sdp as RTCSessionDescriptionInit);
          break;
        case 'call:ice':
          await WebRtcController.addIceCandidate(data.candidate as RTCIceCandidateInit);
          break;
        case 'call:rejected':
        case 'call:timeout':
        case 'call:unavailable':
        case 'call:hangup':
          NotificationController.stopCallSounds();
          if (data.reason) {
            NotificationController.notify('Qo‘ng‘iroq yakunlandi', String(data.reason));
          }
          WssAudioRelay.stop();
    WebRtcController.close();
          store.dispatch(resetCallState());
          ApiController.refreshLists().catch(() => {});
          break;
      }
    };
  }

  send(event: string, data: unknown) {
    if (this.ws && this.ws.readyState === WebSocket.OPEN) {
      if (event !== 'ping' && event !== 'call:audio-chunk') store.dispatch(addDevLog(`WS -> ${event}`));
      this.ws.send(JSON.stringify({ event, data }));
    }
  }

  async initiateCall(peer: UserProfile, callType: 'audio' | 'video') {
    await WebRtcController.startLocalMedia(callType === 'video');
    store.dispatch(startActiveCall({ callId: null, callType, peer }));
    NotificationController.startRingback();
    this.send('call:invite', { receiverId: peer.id, callType });
  }

  async acceptIncomingCall() {
    NotificationController.stopCallSounds();
    const incoming = store.getState().call.incomingCall;
    if (!incoming) return;
    await WebRtcController.startLocalMedia(incoming.callType === 'video');
    store.dispatch(
      startActiveCall({
        callId: incoming.callId,
        callType: incoming.callType,
        peer: incoming.caller,
      })
    );
    this.send('call:accept', { callId: incoming.callId });
  }

  toggleHold() {
    const { activeCall, onHold } = store.getState().call;
    if (!activeCall || !activeCall.callId) return;
    const next = !onHold;
    store.dispatch(setOnHold(next));
    WebRtcController.setHold(next);
    this.send('call:hold', { callId: activeCall.callId, targetId: activeCall.peer.id, onHold: next });
  }

  async activateWssAudioRelay() {
    const { activeCall } = store.getState().call;
    if (!activeCall || !activeCall.callId) return;
    store.dispatch(addDevLog('WSS Audio Relay (VPN): yoqildi (TCP/TLS 443)'));
    store.dispatch(setCallConnectionState('connected'));
    this.send('call:wss-relay', {
      targetId: activeCall.peer.id,
      callId: activeCall.callId,
      active: true,
    });
    WssAudioRelay.setLogger((m) => store.dispatch(addDevLog(m)));
    WebRtcController.setMicEnabled(false);
    await WssAudioRelay.start((pcm, sr) => {
      this.send('call:audio-chunk', {
        targetId: activeCall.peer.id,
        callId: activeCall.callId,
        pcm,
        sampleRate: sr,
      });
    }).catch((err) => {
      store.dispatch(addDevLog(`WSS Audio ERR: ${err instanceof Error ? err.message : 'err'}`));
    });
  }

  async restartIce() {
    const now = Date.now();
    if (now - this.lastIceRestartAt < 5000) return;
    this.lastIceRestartAt = now;
    const { activeCall } = store.getState().call;
    if (!activeCall || !activeCall.callId) return;
    const offer = await WebRtcController.createIceRestartOffer();
    if (offer) {
      this.send('call:offer', { targetId: activeCall.peer.id, callId: activeCall.callId, iceRestart: true, sdp: offer });
    }
  }

  rejectIncomingCall() {
    NotificationController.stopCallSounds();
    const incoming = store.getState().call.incomingCall;
    if (!incoming) return;
    this.send('call:reject', { callId: incoming.callId });
    store.dispatch(resetCallState());
  }

  hangupActiveCall() {
    NotificationController.stopCallSounds();
    const active = store.getState().call.activeCall;
    if (active) {
      this.send('call:hangup', { callId: active.callId, targetId: active.peer.id });
    }
    WssAudioRelay.stop();
    WebRtcController.close();
    store.dispatch(resetCallState());
    ApiController.refreshLists().catch(() => {});
  }

  disconnect() {
    if (this.pingTimer !== null) {
      window.clearInterval(this.pingTimer);
      this.pingTimer = null;
    }
    if (this.reconnectTimer !== null) {
      window.clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
    if (this.ws) {
      this.ws.close();
      this.ws = null;
    }
  }
}

export const SocketController = new SocketManager();
