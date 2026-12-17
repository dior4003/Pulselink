import { store } from '../store/store';
import { addNotification, showToast } from '../store/slices/settingsSlice';
import { NotificationItem } from '../models/types';

let toastTimer: number | null = null;

export const NotificationController = {
  async requestPermissions() {
    if (typeof window !== 'undefined' && 'Notification' in window) {
      if (Notification.permission === 'default') {
        await Notification.requestPermission().catch(() => {});
      }
    }
  },

  playChime() {
    if (typeof window === 'undefined' || !store.getState().settings.soundEnabled) return;
    try {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      if (!AudioCtx) return;
      const ctx = new AudioCtx();
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'sine';
      osc.frequency.setValueAtTime(660, ctx.currentTime);
      osc.frequency.exponentialRampToValueAtTime(880, ctx.currentTime + 0.12);
      gain.gain.setValueAtTime(0.08, ctx.currentTime);
      gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.25);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start();
      osc.stop(ctx.currentTime + 0.26);
    } catch {
      // ignore autoplay block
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

    this.playChime();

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
