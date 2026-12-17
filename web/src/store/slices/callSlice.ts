import { createSlice, PayloadAction } from '@reduxjs/toolkit';
import { UserProfile } from '../../models/types';

export type QualityMode = 'HD' | 'SD' | 'LOW';

interface CallState {
  incomingCall: {
    callId: string;
    callType: 'audio' | 'video';
    caller: UserProfile;
  } | null;
  activeCall: {
    callId: string | null;
    callType: 'audio' | 'video';
    peer: UserProfile;
  } | null;
  connectionState: string;
  micMuted: boolean;
  cameraOff: boolean;
  screenSharing: boolean;
  onHold: boolean;
  peerOnHold: boolean;
  quality: QualityMode;
  rttMs: number | null;
  mediaRev: number;
}

const initialState: CallState = {
  incomingCall: null,
  activeCall: null,
  connectionState: 'idle',
  micMuted: false,
  cameraOff: false,
  screenSharing: false,
  onHold: false,
  peerOnHold: false,
  quality: 'HD',
  rttMs: null,
  mediaRev: 0,
};

const callSlice = createSlice({
  name: 'call',
  initialState,
  reducers: {
    setIncomingCall(state, action: PayloadAction<CallState['incomingCall']>) {
      state.incomingCall = action.payload;
    },
    startActiveCall(state, action: PayloadAction<CallState['activeCall']>) {
      state.activeCall = action.payload;
      state.incomingCall = null;
      state.connectionState = 'connecting';
      state.micMuted = false;
      state.cameraOff = false;
      state.screenSharing = false;
      state.onHold = false;
      state.peerOnHold = false;
    },
    setActiveCallId(state, action: PayloadAction<string>) {
      if (state.activeCall) state.activeCall.callId = action.payload;
    },
    setCallConnectionState(state, action: PayloadAction<string>) {
      state.connectionState = action.payload;
    },
    setMicMuted(state, action: PayloadAction<boolean>) {
      state.micMuted = action.payload;
    },
    setCameraOff(state, action: PayloadAction<boolean>) {
      state.cameraOff = action.payload;
    },
    setScreenSharing(state, action: PayloadAction<boolean>) {
      state.screenSharing = action.payload;
    },
    setOnHold(state, action: PayloadAction<boolean>) {
      state.onHold = action.payload;
    },
    setPeerOnHold(state, action: PayloadAction<boolean>) {
      state.peerOnHold = action.payload;
    },
    setQuality(state, action: PayloadAction<QualityMode>) {
      state.quality = action.payload;
    },
    setRttMs(state, action: PayloadAction<number | null>) {
      state.rttMs = action.payload;
    },
    bumpMediaRev(state) {
      state.mediaRev += 1;
    },
    resetCallState() {
      return initialState;
    },
  },
});

export const {
  setIncomingCall,
  startActiveCall,
  setActiveCallId,
  setCallConnectionState,
  setMicMuted,
  setCameraOff,
  setScreenSharing,
  setOnHold,
  setPeerOnHold,
  setQuality,
  setRttMs,
  bumpMediaRev,
  resetCallState,
} = callSlice.actions;
export default callSlice.reducer;
