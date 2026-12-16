import React, { useEffect, useRef, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { RootState } from '../../store/store';
import { setActivePeer } from '../../store/slices/chatSlice';
import { ApiController } from '../../controllers/ApiController';
import { SocketController } from '../../controllers/SocketController';
import { UserAvatar } from '../components/UserAvatar';

export const ChatScreen: React.FC = () => {
  const dispatch = useDispatch();
  const me = useSelector((s: RootState) => s.auth.user);
  const peer = useSelector((s: RootState) => s.chat.activePeer);
  const messages = useSelector((s: RootState) =>
    peer ? s.chat.messagesByPeer[peer.id] || [] : []
  );
  const isTyping = useSelector((s: RootState) =>
    peer ? Boolean(s.chat.typingByPeer[peer.id]) : false
  );

  const [text, setText] = useState('');
  const [uploading, setUploading] = useState(false);
  const endRef = useRef<HTMLDivElement | null>(null);
  const fileRef = useRef<HTMLInputElement | null>(null);
  const typingTimerRef = useRef<number | null>(null);

  useEffect(() => {
    if (!peer) return;
    ApiController.loadMessages(peer.id).catch(() => {});
    SocketController.send('chat:read', { peerId: peer.id });
  }, [peer?.id]);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages.length, isTyping]);

  if (!peer || !me) return null;

  const sendText = (e: React.FormEvent) => {
    e.preventDefault();
    const clean = text.trim();
    if (!clean) return;
    SocketController.send('chat:send', {
      receiverId: peer.id,
      text: clean,
      type: 'text',
    });
    SocketController.send('chat:typing', { receiverId: peer.id, typing: false });
    setText('');
  };

  const handleTyping = (val: string) => {
    setText(val);
    SocketController.send('chat:typing', { receiverId: peer.id, typing: val.length > 0 });
    if (typingTimerRef.current !== null) window.clearTimeout(typingTimerRef.current);
    typingTimerRef.current = window.setTimeout(() => {
      SocketController.send('chat:typing', { receiverId: peer.id, typing: false });
    }, 2000);
  };

  const handleFilePick = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploading(true);
    try {
      const uploaded = await ApiController.uploadFile(file);
      const isImage = file.type.startsWith('image/');
      SocketController.send('chat:send', {
        receiverId: peer.id,
        text: isImage ? '' : uploaded.fileName,
        type: isImage ? 'image' : 'file',
        mediaUrl: uploaded.url,
      });
    } catch (err: unknown) {
      alert(err instanceof Error ? err.message : 'Fayl yuklashda xatolik');
    } finally {
      setUploading(false);
      e.target.value = '';
    }
  };

  const handleReport = async () => {
    const reason = window.prompt(`${peer.displayName} ustidan shikoyat sababi:`);
    if (!reason || !reason.trim()) return;
    await ApiController.submitReport(peer.id, reason.trim());
    alert('Shikoyat yuborildi.');
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
      <div className="chat-header">
        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
          <button
            className="btn btn-secondary btn-sm mobile-only"
            onClick={() => dispatch(setActivePeer(null))}
          >
            ←
          </button>
          <UserAvatar
            name={peer.displayName}
            color={peer.avatarColor}
            avatarUrl={peer.avatarUrl}
            online={peer.online}
            size={38}
          />
          <div>
            <div style={{ fontWeight: 700, fontSize: 15 }}>{peer.displayName}</div>
            <div style={{ fontSize: 12, color: 'var(--muted)' }}>
              {isTyping ? 'yozmoqda...' : peer.online ? 'Onlayn' : `@${peer.username}`}
            </div>
          </div>
        </div>
        <div style={{ display: 'flex', gap: 8 }}>
          <button
            className="btn btn-secondary btn-sm"
            onClick={() => SocketController.initiateCall(peer, 'audio').catch((err) => alert(err.message))}
          >
            📞 Audio
          </button>
          <button
            className="btn btn-primary btn-sm"
            onClick={() => SocketController.initiateCall(peer, 'video').catch((err) => alert(err.message))}
          >
            📹 Video
          </button>
          <button className="btn btn-secondary btn-sm" onClick={handleReport} title="Shikoyat">
            ⚠
          </button>
        </div>
      </div>

      <div className="chat-messages">
        {messages.map((m) => {
          const mine = m.senderId === me.id;
          const mediaSrc = ApiController.resolveMediaUrl(m.mediaUrl);
          return (
            <div key={m.id} className={`msg-row ${mine ? 'mine' : 'theirs'}`}>
              <div className="msg-bubble">
                {m.type === 'image' && mediaSrc && (
                  <img className="msg-img" src={mediaSrc} alt="Media" />
                )}
                {m.type === 'file' && mediaSrc && (
                  <a
                    href={mediaSrc}
                    target="_blank"
                    rel="noreferrer"
                    style={{ color: mine ? '#fff' : 'var(--primary)', fontWeight: 600 }}
                  >
                    📎 {m.text || 'Faylni ochish'}
                  </a>
                )}
                {m.text && m.type !== 'file' && <div>{m.text}</div>}
              </div>
              <div className="msg-meta">
                {new Date(m.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                {mine && ` • ${m.status === 'read' ? '✓✓' : '✓'}`}
              </div>
            </div>
          );
        })}
        <div ref={endRef} />
      </div>

      <form onSubmit={sendText} className="chat-composer">
        <input
          ref={fileRef}
          type="file"
          style={{ display: 'none' }}
          onChange={handleFilePick}
        />
        <button
          type="button"
          className="btn btn-secondary"
          disabled={uploading}
          onClick={() => fileRef.current?.click()}
        >
          {uploading ? '...' : '📎'}
        </button>
        <input
          className="input"
          placeholder="Xabar yozing..."
          value={text}
          onChange={(e) => handleTyping(e.target.value)}
        />
        <button type="submit" className="btn btn-primary">
          Yuborish
        </button>
      </form>
    </div>
  );
};
