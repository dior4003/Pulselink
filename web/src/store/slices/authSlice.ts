import { createSlice, PayloadAction } from '@reduxjs/toolkit';
import { UserProfile } from '../../models/types';

interface AuthState {
  token: string | null;
  user: UserProfile | null;
  modToken: string | null;
  loading: boolean;
  error: string | null;
}

const initialState: AuthState = {
  token: typeof localStorage !== 'undefined' ? localStorage.getItem('pulselink_token') : null,
  user: null,
  modToken: null,
  loading: false,
  error: null,
};

const authSlice = createSlice({
  name: 'auth',
  initialState,
  reducers: {
    setAuthLoading(state, action: PayloadAction<boolean>) {
      state.loading = action.payload;
      if (action.payload) state.error = null;
    },
    setAuthError(state, action: PayloadAction<string | null>) {
      state.error = action.payload;
      state.loading = false;
    },
    setSession(state, action: PayloadAction<{ token: string; user: UserProfile }>) {
      state.token = action.payload.token;
      state.user = action.payload.user;
      state.loading = false;
      state.error = null;
      if (typeof localStorage !== 'undefined') {
        localStorage.setItem('pulselink_token', action.payload.token);
      }
    },
    setUser(state, action: PayloadAction<UserProfile>) {
      state.user = action.payload;
    },
    setModToken(state, action: PayloadAction<string | null>) {
      state.modToken = action.payload;
    },
    logout(state) {
      state.token = null;
      state.user = null;
      state.modToken = null;
      state.loading = false;
      state.error = null;
      if (typeof localStorage !== 'undefined') {
        localStorage.removeItem('pulselink_token');
      }
    },
  },
});

export const { setAuthLoading, setAuthError, setSession, setUser, setModToken, logout } = authSlice.actions;
export default authSlice.reducer;
