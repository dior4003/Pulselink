import { store } from '../store/store';
import {
  logout,
  setAuthError,
  setAuthLoading,
  setModToken,
  setSession,
  setUser,
} from '../store/slices/authSlice';
import {
  setCalls,
  setChats,
  setFriendData,
  setPeerMessages,
  setUsers,
} from '../store/slices/chatSlice';
import { addDevLog, setServerConfig, setIceServers } from '../store/slices/settingsSlice';
import {
  CallRecord,
  ChatMessage,
  ChatSummary,
  FriendItem,
  ModLogItem,
  ModStats,
  ReportItem,
  SearchResultItem,
  ServerConfig,
  UserProfile,
} from '../models/types';

function getBaseUrl(): string {
  return store.getState().settings.serverUrl;
}

async function request<T>(
  path: string,
  options: RequestInit = {},
  customToken?: string | null
): Promise<T> {
  const token = customToken !== undefined ? customToken : store.getState().auth.token;
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...((options.headers as Record<string, string>) || {}),
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const url = `${getBaseUrl()}${path}`;
  store.dispatch(addDevLog(`${options.method || 'GET'} ${path}`));

  const res = await fetch(url, { ...options, headers });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    if (res.status === 401 && customToken === undefined && token) {
      store.dispatch(logout());
    }
    throw new Error(data.error || `HTTP ${res.status}`);
  }
  return data as T;
}

export const ApiController = {
  async fetchConfig(): Promise<ServerConfig | null> {
    try {
      const cfg = await request<ServerConfig>('/api/config', {}, null);
      store.dispatch(setServerConfig(cfg));
      if (store.getState().auth.token) {
        this.fetchIceServers().catch(() => {});
      }
      return cfg;
    } catch {
      return null;
    }
  },

  async fetchIceServers(): Promise<void> {
    try {
      const data = await request<{ iceServers?: ServerConfig['iceServers'] }>('/api/ice-servers');
      if (Array.isArray(data.iceServers) && data.iceServers.length > 0) {
        store.dispatch(setIceServers(data.iceServers));
      }
    } catch {
      // Keep default STUN fallback if unavailable
    }
  },

  async restoreSession() {
    const token = store.getState().auth.token;
    if (!token) return false;
    try {
      const data = await request<{ user?: UserProfile } & Partial<UserProfile>>('/api/me');
      const me = data.user || (data as UserProfile);
      if (!me || !me.id) {
        store.dispatch(logout());
        return false;
      }
      store.dispatch(setUser(me));
      await Promise.all([this.refreshLists(), this.fetchIceServers()]);
      return true;
    } catch {
      store.dispatch(logout());
      return false;
    }
  },

  async register(payload: {
    email: string;
    phone?: string;
    username: string;
    displayName: string;
    password: string;
  }) {
    store.dispatch(setAuthLoading(true));
    try {
      const data = await request<{ token: string; user: UserProfile }>(
        '/api/auth/register',
        { method: 'POST', body: JSON.stringify(payload) },
        null
      );
      store.dispatch(setSession(data));
      this.fetchIceServers().catch(() => {});
      this.refreshLists().catch(() => {});
    } catch (err: unknown) {
      store.dispatch(setAuthError(err instanceof Error ? err.message : 'Xatolik'));
    }
  },

  async login(identifier: string, password: string) {
    store.dispatch(setAuthLoading(true));
    try {
      const data = await request<{ token: string; user: UserProfile }>(
        '/api/auth/login',
        { method: 'POST', body: JSON.stringify({ identifier, password }) },
        null
      );
      store.dispatch(setSession(data));
      this.fetchIceServers().catch(() => {});
      this.refreshLists().catch(() => {});
    } catch (err: unknown) {
      store.dispatch(setAuthError(err instanceof Error ? err.message : 'Xatolik'));
    }
  },

  async googleLogin(idToken: string) {
    store.dispatch(setAuthLoading(true));
    try {
      const data = await request<{ token: string; user: UserProfile }>(
        '/api/auth/google',
        { method: 'POST', body: JSON.stringify({ idToken }) },
        null
      );
      store.dispatch(setSession(data));
      this.fetchIceServers().catch(() => {});
      this.refreshLists().catch(() => {});
    } catch (err: unknown) {
      store.dispatch(setAuthError(err instanceof Error ? err.message : 'Google Auth xatolik'));
    }
  },

  async forgotPassword(identifier: string): Promise<{ ok: boolean; devCode?: string; message?: string }> {
    return request('/api/auth/forgot-password', {
      method: 'POST',
      body: JSON.stringify({ identifier }),
    }, null);
  },

  async resetPassword(identifier: string, code: string, newPassword: string): Promise<{ ok: boolean }> {
    return request('/api/auth/reset-password', {
      method: 'POST',
      body: JSON.stringify({ identifier, code, newPassword }),
    }, null);
  },

  async updateProfile(payload: { displayName?: string; bio?: string; phone?: string; avatarUrl?: string }) {
    const data = await request<{ user?: UserProfile } & Partial<UserProfile>>('/api/me', {
      method: 'PUT',
      body: JSON.stringify(payload),
    });
    const updated = data.user || (data as UserProfile);
    store.dispatch(setUser(updated));
    return updated;
  },

  async refreshLists() {
    const [chatsRes, usersRes, friendsRes, callsRes] = await Promise.all([
      request<{ chats?: ChatSummary[] } | ChatSummary[]>('/api/chats'),
      request<{ users?: UserProfile[] } | UserProfile[]>('/api/users'),
      request<{
        friends?: FriendItem[];
        incomingRequests?: FriendItem[];
        outgoingRequests?: FriendItem[];
        incoming?: FriendItem[];
        outgoing?: FriendItem[];
      }>('/api/friends'),
      request<{ calls?: CallRecord[] } | CallRecord[]>('/api/calls'),
    ]);

    const chats = Array.isArray(chatsRes) ? chatsRes : chatsRes?.chats || [];
    const users = Array.isArray(usersRes) ? usersRes : usersRes?.users || [];
    const calls = Array.isArray(callsRes) ? callsRes : callsRes?.calls || [];
    const friends = Array.isArray(friendsRes?.friends) ? friendsRes.friends : [];
    const incoming = Array.isArray(friendsRes?.incomingRequests)
      ? friendsRes.incomingRequests
      : Array.isArray(friendsRes?.incoming)
      ? friendsRes.incoming
      : [];
    const outgoing = Array.isArray(friendsRes?.outgoingRequests)
      ? friendsRes.outgoingRequests
      : Array.isArray(friendsRes?.outgoing)
      ? friendsRes.outgoing
      : [];

    store.dispatch(setChats(chats));
    store.dispatch(setUsers(users));
    store.dispatch(setFriendData({ friends, incoming, outgoing }));
    store.dispatch(setCalls(calls));
  },

  async loadMessages(peerId: string) {
    const data = await request<{ messages?: ChatMessage[] } | ChatMessage[]>(
      `/api/chats/${peerId}/messages`
    );
    const msgs = Array.isArray(data) ? data : data?.messages || [];
    store.dispatch(setPeerMessages({ peerId, messages: msgs }));
    return msgs;
  },

  async searchMessages(q: string): Promise<SearchResultItem[]> {
    const data = await request<{ results?: SearchResultItem[] } | SearchResultItem[]>(
      `/api/chats/search?q=${encodeURIComponent(q)}`
    );
    return Array.isArray(data) ? data : data?.results || [];
  },

  async sendFriendRequest(payload: { targetUserId?: string; username?: string; inviteCode?: string }) {
    const res = await request<{ ok: boolean; status: string }>('/api/friends/request', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
    await this.refreshLists();
    return res;
  },

  async acceptFriend(relationId: string) {
    await request('/api/friends/' + relationId + '/accept', { method: 'POST' });
    await this.refreshLists();
  },

  async removeFriend(peerId: string) {
    await request('/api/friends/' + peerId, { method: 'DELETE' });
    await this.refreshLists();
  },

  async uploadFile(file: File): Promise<{ url: string; fileName: string }> {
    const base64 = await new Promise<string>((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => resolve(String(reader.result || ''));
      reader.onerror = () => reject(new Error('Faylni o‘qishda xatolik'));
      reader.readAsDataURL(file);
    });
    return request<{ url: string; fileName: string }>('/api/media', {
      method: 'POST',
      body: JSON.stringify({ fileName: file.name, base64 }),
    });
  },

  async submitReport(targetUserId: string, reason: string) {
    return request('/api/reports', {
      method: 'POST',
      body: JSON.stringify({ targetUserId, reason }),
    });
  },

  // Hidden Moderator Mode
  async modLogin(identifier: string, password: string, modPasskey: string) {
    const data = await request<{ modToken: string }>(
      '/api/mod/login',
      {
        method: 'POST',
        body: JSON.stringify({ identifier, password, modPasskey }),
      },
      null
    );
    store.dispatch(setModToken(data.modToken));
    return data.modToken;
  },

  async modDashboard() {
    const modToken = store.getState().auth.modToken;
    const [statsRes, usersRes, reportsRes, messagesRes, callsRes, logsRes] = await Promise.all([
      request<{ stats?: ModStats } & Partial<ModStats>>('/api/mod/stats', {}, modToken),
      request<{ users?: UserProfile[] } | UserProfile[]>('/api/mod/users', {}, modToken),
      request<{ reports?: ReportItem[] } | ReportItem[]>('/api/mod/reports', {}, modToken),
      request<{ messages?: ChatMessage[] } | ChatMessage[]>('/api/mod/messages', {}, modToken),
      request<{ calls?: CallRecord[] } | CallRecord[]>('/api/mod/calls', {}, modToken),
      request<{ logs?: ModLogItem[] } | ModLogItem[]>('/api/mod/logs', {}, modToken),
    ]);
    return {
      stats: statsRes?.stats || (statsRes as ModStats),
      users: Array.isArray(usersRes) ? usersRes : usersRes?.users || [],
      reports: Array.isArray(reportsRes) ? reportsRes : reportsRes?.reports || [],
      messages: Array.isArray(messagesRes) ? messagesRes : messagesRes?.messages || [],
      calls: Array.isArray(callsRes) ? callsRes : callsRes?.calls || [],
      logs: Array.isArray(logsRes) ? logsRes : logsRes?.logs || [],
    };
  },

  async modToggleBan(userId: string, isBanned: boolean) {
    const modToken = store.getState().auth.modToken;
    return request(
      `/api/mod/users/${userId}/ban`,
      { method: 'POST', body: JSON.stringify({ isBanned }) },
      modToken
    );
  },

  async modWarnUser(userId: string, reason: string) {
    const modToken = store.getState().auth.modToken;
    return request(
      `/api/mod/users/${userId}/warn`,
      { method: 'POST', body: JSON.stringify({ reason }) },
      modToken
    );
  },

  async modDeleteMessage(msgId: string) {
    const modToken = store.getState().auth.modToken;
    return request(`/api/mod/messages/${msgId}`, { method: 'DELETE' }, modToken);
  },

  async modTerminateCall(callId: string) {
    const modToken = store.getState().auth.modToken;
    return request(`/api/mod/calls/${callId}/terminate`, { method: 'POST' }, modToken);
  },

  async modBroadcast(text: string) {
    const modToken = store.getState().auth.modToken;
    return request(
      '/api/mod/broadcast',
      { method: 'POST', body: JSON.stringify({ text }) },
      modToken
    );
  },

  async modResolveReport(reportId: string) {
    const modToken = store.getState().auth.modToken;
    return request(`/api/mod/reports/${reportId}/resolve`, { method: 'POST' }, modToken);
  },

  resolveMediaUrl(relativePath?: string | null): string | null {
    if (!relativePath) return null;
    if (relativePath.startsWith('http://') || relativePath.startsWith('https://')) {
      return relativePath;
    }
    const token = store.getState().auth.token;
    const sep = relativePath.includes('?') ? '&' : '?';
    return `${getBaseUrl()}${relativePath}${token ? `${sep}token=${encodeURIComponent(token)}` : ''}`;
  },
};
