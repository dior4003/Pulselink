const { UserModel } = require('../models/UserModel');
const { MessageModel } = require('../models/MessageModel');
const { CallModel } = require('../models/CallModel');
const { isOnline, sendToUser } = require('./SocketController');

function toPublicPeer(peer) {
  if (!peer) return null;
  return {
    id: peer.id,
    username: peer.username || '',
    displayName: peer.displayName,
    bio: peer.bio || '',
    avatarColor: peer.avatarColor || '#6366F1',
    avatarUrl: peer.avatarUrl || null,
    lastSeen: peer.lastSeen,
    online: isOnline(peer.id),
  };
}

const ChatController = {
  async listChats(req, res) {
    const chats = (await MessageModel.getChatsForUser(req.user.id)).map((c) => ({
      ...c,
      peer: toPublicPeer(c.peer),
    }));
    res.json({ chats });
  },

  async getMessages(req, res) {
    const peer = await UserModel.findById(req.params.peerId);
    if (!peer) return res.status(404).json({ error: 'Suhbatdosh topilmadi' });
    const messages = await MessageModel.getConversation(req.user.id, peer.id);
    sendToUser(peer.id, 'chat:read', { byUserId: req.user.id });
    res.json({
      peer: toPublicPeer(peer),
      messages,
    });
  },

  async searchMessages(req, res) {
    const q = String(req.query.q || '').trim();
    if (!q) return res.json({ results: [] });
    const results = await MessageModel.searchMessages(req.user.id, q);
    res.json({ results });
  },


  async editMessage(req, res) {
    const updated = await MessageModel.editMessage(req.params.id, req.user.id, req.body?.text);
    if (!updated) return res.status(404).json({ error: 'Xabar topilmadi yoki tahrirlash huquqi yo‘q' });
    sendToUser(updated.senderId, 'chat:edit', updated);
    sendToUser(updated.receiverId, 'chat:edit', updated);
    res.json({ message: updated });
  },

  async deleteMessage(req, res) {
    const deleted = await MessageModel.deleteMessage(req.params.id, req.user.id);
    if (!deleted) return res.status(404).json({ error: 'Xabar topilmadi yoki o‘chirish huquqi yo‘q' });
    sendToUser(deleted.sender_id, 'chat:delete', { id: deleted.id });
    sendToUser(deleted.receiver_id, 'chat:delete', { id: deleted.id });
    res.json({ ok: true, id: deleted.id });
  },

  async reactMessage(req, res) {
    const reactions = await MessageModel.toggleReaction(req.params.id, req.user.id, req.body?.emoji);
    res.json({ messageId: req.params.id, reactions });
  },

  async listCalls(req, res) {
    const calls = (await CallModel.listForUser(req.user.id)).map((c) => ({
      ...c,
      peer: toPublicPeer(c.peer),
    }));
    res.json({ calls });
  },
};

module.exports = { ChatController };
