import { createSlice, PayloadAction } from '@reduxjs/toolkit';
import { CallRecord, ChatMessage, ChatSummary, FriendItem, UserProfile } from '../../models/types';

interface ChatState {
  chats: ChatSummary[];
  users: UserProfile[];
  friends: FriendItem[];
  incomingRequests: FriendItem[];
  outgoingRequests: FriendItem[];
  calls: CallRecord[];
  activePeer: UserProfile | null;
  messagesByPeer: Record<string, ChatMessage[]>;
  typingByPeer: Record<string, boolean>;
}

const initialState: ChatState = {
  chats: [],
  users: [],
  friends: [],
  incomingRequests: [],
  outgoingRequests: [],
  calls: [],
  activePeer: null,
  messagesByPeer: {},
  typingByPeer: {},
};

const chatSlice = createSlice({
  name: 'chat',
  initialState,
  reducers: {
    setChats(state, action: PayloadAction<ChatSummary[]>) {
      state.chats = action.payload;
    },
    setUsers(state, action: PayloadAction<UserProfile[]>) {
      state.users = action.payload;
    },
    setFriendData(
      state,
      action: PayloadAction<{
        friends: FriendItem[];
        incoming: FriendItem[];
        outgoing: FriendItem[];
      }>
    ) {
      state.friends = action.payload.friends;
      state.incomingRequests = action.payload.incoming;
      state.outgoingRequests = action.payload.outgoing;
    },
    setCalls(state, action: PayloadAction<CallRecord[]>) {
      state.calls = action.payload;
    },
    setActivePeer(state, action: PayloadAction<UserProfile | null>) {
      state.activePeer = action.payload;
    },
    setPeerMessages(state, action: PayloadAction<{ peerId: string; messages: ChatMessage[] }>) {
      state.messagesByPeer[action.payload.peerId] = action.payload.messages;
    },
    appendMessage(state, action: PayloadAction<ChatMessage>) {
      const msg = action.payload;
      const peerId = state.activePeer?.id === msg.senderId || state.activePeer?.id === msg.receiverId
        ? state.activePeer.id
        : undefined;
      const keys = new Set([msg.senderId, msg.receiverId]);
      if (peerId) keys.add(peerId);
      for (const k of keys) {
        const list = state.messagesByPeer[k] || [];
        if (!list.some((m) => m.id === msg.id)) {
          state.messagesByPeer[k] = [...list, msg];
        }
      }
    },
    setPeerTyping(state, action: PayloadAction<{ userId: string; typing: boolean }>) {
      state.typingByPeer[action.payload.userId] = action.payload.typing;
    },
    markOutgoingRead(state, action: PayloadAction<string>) {
      const list = state.messagesByPeer[action.payload];
      if (!list) return;
      state.messagesByPeer[action.payload] = list.map((m) =>
        m.receiverId === action.payload ? { ...m, status: 'read' } : m
      );
    },
    updatePresence(state, action: PayloadAction<{ userId: string; online: boolean }>) {
      const { userId, online } = action.payload;
      state.users = state.users.map((u) => (u.id === userId ? { ...u, online } : u));
      state.chats = state.chats.map((c) =>
        c.peer.id === userId ? { ...c, peer: { ...c.peer, online } } : c
      );
      state.friends = state.friends.map((f) =>
        f.peer.id === userId ? { ...f, peer: { ...f.peer, online } } : f
      );
      if (state.activePeer?.id === userId) {
        state.activePeer = { ...state.activePeer, online };
      }
    },
    resetChatState() {
      return initialState;
    },
  },
});

export const {
  setChats,
  setUsers,
  setFriendData,
  setCalls,
  setActivePeer,
  setPeerMessages,
  appendMessage,
  setPeerTyping,
  markOutgoingRead,
  updatePresence,
  resetChatState,
} = chatSlice.actions;
export default chatSlice.reducer;
