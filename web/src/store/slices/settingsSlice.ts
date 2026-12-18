import { createSlice, PayloadAction } from '@reduxjs/toolkit';
import { IceServerConfig, NotificationItem } from '../../models/types';

export const APP_VERSION = '2.3.1';
export const PRODUCTION_SERVER_URL = 'https://pulselink.up.railway.app';

function defaultServerUrl(): string {
  if (typeof window !== 'undefined') {
    const origin = window.location.origin;
    if (origin.includes(':5173') || origin.includes(':4173')) {
      return 'http://localhost:3000';
    }
    return origin;
  }
  return PRODUCTION_SERVER_URL;
}

export interface ToastNotice {
  title: string;
  body: string;
  peerId?: string;
}

interface SettingsState {
  serverUrl: string;
  darkTheme: boolean;
  language: 'uz' | 'ru' | 'en';
  devMode: boolean;
  wsConnected: boolean;
  pingMs: number | null;
  dbEngine: string;
  serverVersion: string;
  minAndroidVersion: string;
  latestApkUrl: string;
  versionMismatch: boolean;
  googleClientId: string;
  iceServers: IceServerConfig[];
  devLogs: string[];
  toast: ToastNotice | null;
  notifications: NotificationItem[];
  soundEnabled: boolean;
  browserAlertsEnabled: boolean;
}

const savedTheme =
  typeof localStorage !== 'undefined' ? localStorage.getItem('pulselink_theme') : null;
const savedSound =
  typeof localStorage !== 'undefined' ? localStorage.getItem('pulselink_sound') : null;
const savedBrowserAlerts =
  typeof localStorage !== 'undefined' ? localStorage.getItem('pulselink_browser_alerts') : null;

const initialState: SettingsState = {
  serverUrl: defaultServerUrl(),
  darkTheme: savedTheme !== 'light',
  language: (typeof localStorage !== 'undefined' && (localStorage.getItem('pulselink_lang') === 'ru' || localStorage.getItem('pulselink_lang') === 'en')) ? (localStorage.getItem('pulselink_lang') as 'ru' | 'en') : 'uz',
  devMode: false,
  wsConnected: false,
  pingMs: null,
  dbEngine: 'MySQL/MariaDB',
  serverVersion: APP_VERSION,
  minAndroidVersion: APP_VERSION,
  latestApkUrl: 'https://github.com/dior4003/Pulselink/releases/latest',
  versionMismatch: false,
  googleClientId: '',
  iceServers: [{ urls: 'stun:stun.l.google.com:19302' }],
  devLogs: [],
  toast: null,
  notifications: [],
  soundEnabled: savedSound !== 'false',
  browserAlertsEnabled: savedBrowserAlerts !== 'false',
};

const settingsSlice = createSlice({
  name: 'settings',
  initialState,
  reducers: {
    setServerUrl(state, action: PayloadAction<string>) {
      state.serverUrl = action.payload.trim().replace(/\/+$/, '');
    },
    setLanguage(state, action: PayloadAction<'uz' | 'ru' | 'en'>) {
      state.language = action.payload;
      localStorage.setItem('pulselink_lang', action.payload);
    },
    toggleTheme(state) {
      state.darkTheme = !state.darkTheme;
      if (typeof localStorage !== 'undefined') {
        localStorage.setItem('pulselink_theme', state.darkTheme ? 'dark' : 'light');
      }
    },
    toggleDevMode(state) {
      state.devMode = !state.devMode;
    },
    toggleSound(state) {
      state.soundEnabled = !state.soundEnabled;
      if (typeof localStorage !== 'undefined') {
        localStorage.setItem('pulselink_sound', String(state.soundEnabled));
      }
    },
    toggleBrowserAlerts(state) {
      state.browserAlertsEnabled = !state.browserAlertsEnabled;
      if (typeof localStorage !== 'undefined') {
        localStorage.setItem('pulselink_browser_alerts', String(state.browserAlertsEnabled));
      }
    },
    setWsConnected(state, action: PayloadAction<boolean>) {
      state.wsConnected = action.payload;
    },
    setPingMs(state, action: PayloadAction<number | null>) {
      state.pingMs = action.payload;
    },
    setServerConfig(
      state,
      action: PayloadAction<{
        version?: string;
        minAndroidVersion?: string;
        latestApkUrl?: string;
        googleClientId: string;
        database: string;
        iceServers?: IceServerConfig[];
      }>
    ) {
      state.googleClientId = action.payload.googleClientId;
      state.dbEngine = action.payload.database;
      if (Array.isArray(action.payload.iceServers) && action.payload.iceServers.length > 0) {
        state.iceServers = action.payload.iceServers;
      }
      if (action.payload.version) {
        state.serverVersion = action.payload.version;
        state.versionMismatch = action.payload.version !== APP_VERSION;
      }
      if (action.payload.minAndroidVersion) {
        state.minAndroidVersion = action.payload.minAndroidVersion;
      }
      if (action.payload.latestApkUrl) {
        state.latestApkUrl = action.payload.latestApkUrl;
      }
    },
    setIceServers(state, action: PayloadAction<IceServerConfig[]>) {
      if (Array.isArray(action.payload) && action.payload.length > 0) {
        state.iceServers = action.payload;
      }
    },
    addDevLog(state, action: PayloadAction<string>) {
      const ts = new Date().toLocaleTimeString();
      state.devLogs = [`[${ts}] ${action.payload}`, ...state.devLogs].slice(0, 60);
    },
    showToast(state, action: PayloadAction<ToastNotice | null>) {
      state.toast = action.payload;
    },
    addNotification(state, action: PayloadAction<NotificationItem>) {
      state.notifications = [action.payload, ...state.notifications].slice(0, 60);
    },
    markAllNotificationsRead(state) {
      state.notifications = state.notifications.map((n) => ({ ...n, read: true }));
    },
    clearNotifications(state) {
      state.notifications = [];
    },
  },
});

export const {
  setServerUrl,
  toggleTheme,
  setLanguage,
  toggleDevMode,
  toggleSound,
  toggleBrowserAlerts,
  setWsConnected,
  setPingMs,
  setServerConfig,
  setIceServers,
  addDevLog,
  showToast,
  addNotification,
  markAllNotificationsRead,
  clearNotifications,
} = settingsSlice.actions;
export default settingsSlice.reducer;
