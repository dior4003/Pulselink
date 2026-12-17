import React, { useEffect, useRef, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { RootState } from '../../store/store';
import { setActivePeer } from '../../store/slices/chatSlice';
import { ApiController } from '../../controllers/ApiController';
import { SocketController } from '../../controllers/SocketController';
import { UserAvatar } from '../components/UserAvatar';
import { PeerProfileModal } from '../components/PeerProfileModal';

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
  const [profileOpen, setProfileOpen] = useState(false);

  // Voice recording state
  const [recording, setRecording] = useState(false);
  const [recordSec, setRecordSec] = useState(0);
  const recorderRef = useRef<MediaRecorder | null>(null);
  const chunksRef = useRef<Blob[]>([]);
  const recordTimerRef = useRef<number | null>(null);
  const cancelVoiceRef = useRef(false);

  const endRef = useRef<HTMLDivElement | null>(null);
  const fileRef = useRef<HTMLInputElement | null>(null);
  const typingTimerRef = useRef<number | null>(null);

  useEffect(() => {
    if (!peer) return;
    ApiController.loadMessages(peer.id).catch(() => {});
    SocketController.send('chat:read', { peerId: peer.id });
    setProfileOpen(false);
  }, [peer?.id]);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages.length, isTyping]);

  useEffect(() => {
    return () => {
      if (recordTimerRef.current !== null) window.clearInterval(recordTimerRef.current);
      if (recorderRef.current && recorderRef.current.state !== 'inactive') {
        cancelVoiceRef.current = true;
        recorderRef.current.stop();
      }
    };
  }, []);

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
    SocketController.send('chat:typing', { receiverId: peer.id, isTyping: false });
    setText('');
  };

  const handleTyping = (val: string) => {
    setText(val);
    SocketController.send('chat:typing', { receiverId: peer.id, isTyping: val.length > 0 });
    if (typingTimerRef.current !== null) window.clearTimeout(typingTimerRef.current);
    typingTimerRef.current = window.setTimeout(() => {
      SocketController.send('chat:typing', { receiverId: peer.id, isTyping: false });
    }, 2000);
  };

  const handleFilePick = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploading(true);
    try {
      const uploaded = await ApiController.uploadFile(file);
      const isImage = file.type.startsWith('image/');
      const isAudio = file.type.startsWith('audio/');
      SocketController.send('chat:send', {
        receiverId: peer.id,
        text: isImage ? '' : uploaded.fileName,
        type: isImage ? 'image' : isAudio ? 'audio' : 'file',
        mediaUrl: uploaded.url,
      });
    } catch (err: unknown) {
      alert(err instanceof Error ? err.message : 'Fayl yuklashda xatolik');
    } finally {
      setUploading(false);
      e.target.value = '';
    }
  };

  const startVoiceRecording = async () => {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const mimeType = MediaRecorder.isTypeSupported('audio/webm')
        ? 'audio/webm'
        : MediaRecorder.isTypeSupported('audio/ogg')
        ? 'audio/ogg'
        : '';
      const recorder = mimeType ? new MediaRecorder(stream, { mimeType }) : new MediaRecorder(stream);
      recorderRef.current = recorder;
      chunksRef.current = [];
      cancelVoiceRef.current = false;
      setRecordSec(0);
      setRecording(true);

      recordTimerRef.current = window.setInterval(() => {
        setRecordSec((s) => s + 1);
      }, 1000);

      recorder.ondataavailable = (ev) => {
        if (ev.data.size > 0) chunksRef.current.push(ev.data);
      };

      recorder.onstop = async () => {
        stream.getTracks().forEach((t) => t.stop());
        if (recordTimerRef.current !== null) {
          window.clearInterval(recordTimerRef.current);
          recordTimerRef.current = null;
        }
        setRecording(false);
        if (cancelVoiceRef.current || chunksRef.current.length === 0) return;

        const ext = mimeType.includes('ogg') ? 'ogg' : 'webm';
        const blob = new Blob(chunksRef.current, { type: mimeType || 'audio/webm' });
        const file = new File([blob], `voice-${Date.now()}.${ext}`, { type: blob.type });

        setUploading(true);
        try {
          const uploaded = await ApiController.uploadFile(file);
          SocketController.send('chat:send', {
            receiverId: peer.id,
            text: `Ovozli xabar (${recordSec || 1}s)`,
            type: 'audio',
            mediaUrl: uploaded.url,
          });
        } catch (err: unknown) {
          alert(err instanceof Error ? err.message : 'Ovozli xabar yuklanmadi');
        } finally {
          setUploading(false);
        }
      };

      recorder.start();
    } catch {
      alert('Mikrofonga ruxsat berilmadi.');
    }
  };

  const stopVoiceRecording = (cancel: boolean) => {
    cancelVoiceRef.current = cancel;
    if (recorderRef.current && recorderRef.current.state !== 'inactive') {
      recorderRef.current.stop();
    }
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
          <div
            onClick={() => setProfileOpen(true)}
            title="Profilni ko‘rish"
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: 10,
              cursor: 'pointer',
              padding: '4px 8px 4px 4px',
              borderRadius: 12,
            }}
          >
            <UserAvatar
              name={peer.displayName}
              color={peer.avatarColor}
              avatarUrl={peer.avatarUrl}
              online={peer.online}
              size={40}
            />
            <div>
              <div style={{ fontWeight: 700, fontSize: 15 }}>{peer.displayName}</div>
              <div style={{ fontSize: 12, color: isTyping ? 'var(--primary)' : 'var(--muted)' }}>
                {isTyping ? 'yozmoqda...' : peer.online ? 'Onlayn' : `@${peer.username}`}
              </div>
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
                  <a href={mediaSrc} target="_blank" rel="noreferrer" className="msg-img-link">
                    <img className="msg-img" src={mediaSrc} alt={m.text || 'Rasm'} loading="lazy" />
                  </a>
                )}
                {m.type === 'audio' && mediaSrc && (
                  <div className="audio-msg">
                    <audio controls src={mediaSrc} style={{ width: 215, height: 32 }} />
                    {m.text && <div style={{ fontSize: 10.5, opacity: 0.8, marginTop: 2 }}>{m.text}</div>}
                  </div>
                )}
                {m.type === 'file' && mediaSrc && (
                  <a
                    href={mediaSrc}
                    target="_blank"
                    rel="noreferrer"
                    className={`file-card ${mine ? 'mine' : ''}`}
                  >
                    <span className="file-card-icon">📄</span>
                    <span className="file-card-meta">
                      <b>{m.text || 'Fayl'}</b>
                      <small>Yuklab olish / Ochish</small>
                    </span>
                  </a>
                )}
                {m.text && m.type !== 'file' && m.type !== 'audio' && <div>{m.text}</div>}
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

      {recording ? (
        <div className="chat-composer" style={{ justifyContent: 'space-between' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 10, color: 'var(--danger)', fontWeight: 700 }}>
            <span className="rec-dot" /> Yozilmoqda... {recordSec}s
          </div>
          <div style={{ display: 'flex', gap: 8 }}>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => stopVoiceRecording(true)}>
              Bekor
            </button>
            <button type="button" className="btn btn-primary btn-sm" onClick={() => stopVoiceRecording(false)}>
              Yuborish 🎙
            </button>
          </div>
        </div>
      ) : (
        <form onSubmit={sendText} className="chat-composer">
          <input ref={fileRef} type="file" style={{ display: 'none' }} onChange={handleFilePick} />
          <button
            type="button"
            className="btn btn-secondary"
            disabled={uploading}
            onClick={() => fileRef.current?.click()}
            title="Fayl yoki rasm yuborish"
          >
            {uploading ? '...' : '📎'}
          </button>
          <button
            type="button"
            className="btn btn-secondary"
            disabled={uploading}
            onClick={startVoiceRecording}
            title="Ovozli xabar yozish"
          >
            🎙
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
      )}

      <PeerProfileModal user={profileOpen ? peer : null} onClose={() => setProfileOpen(false)} />
    </div>
  );
};
