import React from 'react';
import { UserProfile } from '../../models/types';
import { ApiController } from '../../controllers/ApiController';
import { SocketController } from '../../controllers/SocketController';
import { UserAvatar } from './UserAvatar';

interface Props {
  user: UserProfile | null;
  onClose: () => void;
}

export const PeerProfileModal: React.FC<Props> = ({ user, onClose }) => {
  if (!user) return null;

  const handleReport = async () => {
    const reason = window.prompt(`${user.displayName} ustidan shikoyat sababi:`);
    if (!reason || !reason.trim()) return;
    await ApiController.submitReport(user.id, reason.trim());
    alert('Shikoyat yuborildi.');
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div
        className="modal-card"
        onClick={(e) => e.stopPropagation()}
        style={{ maxWidth: 400, textAlign: 'center' }}
      >
        <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
          <button className="btn btn-secondary btn-sm" onClick={onClose}>
            ✕
          </button>
        </div>
        <div style={{ display: 'flex', justifyContent: 'center', marginBottom: 12 }}>
          <UserAvatar
            name={user.displayName}
            color={user.avatarColor}
            avatarUrl={user.avatarUrl}
            online={user.online}
            size={88}
          />
        </div>
        <h3 style={{ margin: '0 0 4px' }}>{user.displayName}</h3>
        <div style={{ fontSize: 13, color: 'var(--muted)', marginBottom: 10 }}>
          @{user.username || 'user'} • {user.online ? '🟢 Onlayn' : 'Oflayn'}
        </div>
        <div className="card" style={{ textAlign: 'left', marginBottom: 14, padding: 12 }}>
          <div style={{ fontSize: 11, color: 'var(--muted)', fontWeight: 700, marginBottom: 4 }}>
            BIO
          </div>
          <div style={{ fontSize: 13 }}>{user.bio || 'Bio kiritilmagan'}</div>
          {user.phone && (
            <>
              <div style={{ fontSize: 11, color: 'var(--muted)', fontWeight: 700, margin: '10px 0 3px' }}>
                TELEFON
              </div>
              <div style={{ fontSize: 13 }}>{user.phone}</div>
            </>
          )}
        </div>
        <div style={{ display: 'flex', gap: 8, justifyContent: 'center', flexWrap: 'wrap' }}>
          <button
            className="btn btn-secondary btn-sm"
            onClick={() => {
              onClose();
              SocketController.initiateCall(user, 'audio').catch((e) => alert(e.message));
            }}
          >
            📞 Audio
          </button>
          <button
            className="btn btn-primary btn-sm"
            onClick={() => {
              onClose();
              SocketController.initiateCall(user, 'video').catch((e) => alert(e.message));
            }}
          >
            📹 Video
          </button>
          <button
            className="btn btn-secondary btn-sm"
            onClick={() => {
              ApiController.sendFriendRequest({ targetUserId: user.id })
                .then(() => alert('Do‘stlik so‘rovi yuborildi!'))
                .catch((e) => alert(e.message));
            }}
          >
            + Do‘st
          </button>
          <button className="btn btn-secondary btn-sm" onClick={handleReport}>
            ⚠ Shikoyat
          </button>
        </div>
      </div>
    </div>
  );
};
