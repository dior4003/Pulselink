import { store } from '../store/store';
import { addNotification, showToast } from '../store/slices/settingsSlice';
import { NotificationItem } from '../models/types';

let toastTimer: number | null = null;
let sharedAudioCtx: AudioContext | null = null;
let ringtoneTimer: number | null = null;
let ringbackTimer: number | null = null;

function getAudioContext(): AudioContext | null {
  if (typeof window === 'undefined') return null;
  const AudioCtx =
    window.AudioContext ||
    (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
  if (!AudioCtx) return null;
  if (!sharedAudioCtx || sharedAudioCtx.state === 'closed') {
    sharedAudioCtx = new AudioCtx();
  }
  if (sharedAudioCtx.state === 'suspended') {
    sharedAudioCtx.resume().catch(() => {});
  }
  return sharedAudioCtx;
}

if (typeof window !== 'undefined') {
  const unlock = () => {
    getAudioContext();
    window.removeEventListener('pointerdown', unlock);
    window.removeEventListener('keydown', unlock);
  };
  window.addEventListener('pointerdown', unlock, { once: true });
  window.addEventListener('keydown', unlock, { once: true });
}

function playTone(freq: number, startOffset: number, duration: number, volume = 0.08, type: OscillatorType = 'sine') {
  const ctx = getAudioContext();
  if (!ctx) return;
  try {
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = type;
    const t0 = ctx.currentTime + startOffset;
    osc.frequency.setValueAtTime(freq, t0);
    gain.gain.setValueAtTime(0.001, t0);
    gain.gain.exponentialRampToValueAtTime(volume, t0 + 0.02);
    gain.gain.exponentialRampToValueAtTime(0.001, t0 + duration);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(t0);
    osc.stop(t0 + duration + 0.02);
  } catch {
    // ignore autoplay block
  }
}

export const NotificationController = {
  async requestPermissions() {
    if (typeof window !== 'undefined' && 'Notification' in window) {
      if (Notification.permission === 'default') {
        await Notification.requestPermission().catch(() => {});
      }
    }
  },

  playChime(kind: NotificationItem['kind'] = 'message') {
    if (typeof window === 'undefined' || !store.getState().settings.soundEnabled) return;
    if (kind === 'message') {
      playTone(659.25, 0, 0.14, 0.075, 'sine');
      playTone(880, 0.1, 0.22, 0.07, 'sine');
    } else if (kind === 'call') {
      playTone(523.25, 0, 0.2, 0.09, 'triangle');
      playTone(659.25, 0.14, 0.24, 0.085, 'triangle');
    } else {
      playTone(587.33, 0, 0.16, 0.065, 'sine');
      playTone(783.99, 0.12, 0.2, 0.06, 'sine');
    }
  },

  startRingtone() {
    this.stopCallSounds();
    if (typeof window === 'undefined' || !store.getState().settings.soundEnabled) return;
    const playRingPattern = () => {
      if (!store.getState().settings.soundEnabled) return;
      // Modern pleasant dual-ring PulseLink ringtone
      playTone(587.33, 0.0, 0.18, 0.11, 'triangle');
      playTone(739.99, 0.19, 0.18, 0.11, 'triangle');
      playTone(880.0, 0.38, 0.32, 0.12, 'triangle');
      playTone(739.99, 0.85, 0.18, 0.1, 'triangle');
      playTone(880.0, 1.04, 0.36, 0.11, 'triangle');
    };
    playRingPattern();
    ringtoneTimer = window.setInterval(playRingPattern, 2600);
  },

  startRingback() {
    this.stopCallSounds();
    if (typeof window === 'undefined' || !store.getState().settings.soundEnabled) return;
    const playBeep = () => {
      if (!store.getState().settings.soundEnabled) return;
      playTone(440, 0.0, 0.9, 0.045, 'sine');
    };
    playBeep();
    ringbackTimer = window.setInterval(playBeep, 3200);
  },

  stopCallSounds() {
    if (ringtoneTimer !== null) {
      window.clearInterval(ringtoneTimer);
      ringtoneTimer = null;
    }
    if (ringbackTimer !== null) {
      window.clearInterval(ringbackTimer);
      ringbackTimer = null;
    }
  },

  notify(
    title: string,
    body: string,
    peerId?: string,
    kind: NotificationItem['kind'] = 'message'
  ) {
    store.dispatch(
      addNotification({
        id: `${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
        title,
        body,
        kind,
        read: false,
        peerId,
        createdAt: new Date().toISOString(),
      })
    );

    store.dispatch(showToast({ title, body, peerId }));
    if (toastTimer !== null) window.clearTimeout(toastTimer);
    toastTimer = window.setTimeout(() => {
      store.dispatch(showToast(null));
    }, 4500);

    if (kind !== 'call') {
      this.playChime(kind);
    }

    if (
      store.getState().settings.browserAlertsEnabled &&
      typeof window !== 'undefined' &&
      'Notification' in window &&
      Notification.permission === 'granted' &&
      document.hidden
    ) {
      try {
        new Notification(title, { body, icon: '/logo.png' });
      } catch {
        // ignore
      }
    }
  },
};
