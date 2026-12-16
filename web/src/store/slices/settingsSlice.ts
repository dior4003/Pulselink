import { createSlice, PayloadAction } from '@reduxjs/toolkit';
import { IceServerConfig } from '../../models/types';

export const PRODUCTION_SERVER_URL = 'https://phoneagent.uz';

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
  devMode: boolean;
  wsConnected: boolean;
  pingMs: number | null;
  dbEngine: string;
  googleClientId: string;
  iceServers: IceServerConfig[];
  devLogs: string[];
  toast: ToastNotice | null;
}

const savedTheme =
  typeof localStorage !== 'undefined' ? localStorage.getItem('pulselink_theme') : null;

const initialState: SettingsState = {
  serverUrl: defaultServerUrl(),
  darkTheme: savedTheme !== 'light',
  devMode: false,
  wsConnected: false,
  pingMs: null,
  dbEngine: 'MySQL/MariaDB',
  googleClientId: '',
  iceServers: [{ urls: 'stun:stun.l.google.com:19302' }],
  devLogs: [],
  toast: null,
};

const settingsSlice = createSlice({
  name: 'settings',
  initialState,
  reducers: {
    setServerUrl(state, action: PayloadAction<string>) {
      state.serverUrl = action.payload.trim().replace(/\/+$/, '');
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
    setWsConnected(state, action: PayloadAction<boolean>) {
      state.wsConnected = action.payload;
    },
    setPingMs(state, action: PayloadAction<number | null>) {
      state.pingMs = action.payload;
    },
    setServerConfig(
      state,
      action: PayloadAction<{
        googleClientId: string;
        database: string;
        iceServers: IceServerConfig[];
      }>
    ) {
      state.googleClientId = action.payload.googleClientId;
      state.dbEngine = action.payload.database;
      state.iceServers = action.payload.iceServers;
    },
    addDevLog(state, action: PayloadAction<string>) {
      const ts = new Date().toLocaleTimeString();
      state.devLogs = [`[${ts}] ${action.payload}`, ...state.devLogs].slice(0, 60);
    },
    showToast(state, action: PayloadAction<ToastNotice | null>) {
      state.toast = action.payload;
    },
  },
});

export const {
  setServerUrl,
  toggleTheme,
  toggleDevMode,
  setWsConnected,
  setPingMs,
  setServerConfig,
  addDevLog,
  showToast,
} = settingsSlice.actions;
export default settingsSlice.reducer;
