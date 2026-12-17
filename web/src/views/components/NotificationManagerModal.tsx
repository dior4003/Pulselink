import React from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { RootState } from '../../store/store';
import {
  APP_VERSION,
  clearNotifications,
  markAllNotificationsRead,
  toggleBrowserAlerts,
  toggleSound,
} from '../../store/slices/settingsSlice';
import { setActivePeer } from '../../store/slices/chatSlice';

interface Props {
  open: boolean;
  onClose: () => void;
}

export const NotificationManagerModal: React.FC<Props> = ({ open, onClose }) => {
  const dispatch = useDispatch();
  const {
    notifications,
    soundEnabled,
    browserAlertsEnabled,
    serverVersion,
    minAndroidVersion,
    latestApkUrl,
    versionMismatch,
  } = useSelector((s: RootState) => s.settings);
  const users = useSelector((s: RootState) => s.chat.users);

  if (!open) return null;

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card" onClick={(e) => e.stopPropagation()} style={{ maxWidth: 500 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14 }}>
          <h3 style={{ margin: 0 }}>🔔 Bildirishnomalar markazi</h3>
          <button className="btn btn-secondary btn-sm" onClick={onClose}>
            Yopish
          </button>
        </div>

        <div className="card form-stack" style={{ marginBottom: 12, padding: 12 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: 13 }}>Ovozli signal (chime)</span>
            <button className={`btn btn-sm ${soundEnabled ? 'btn-primary' : 'btn-secondary'}`} onClick={() => dispatch(toggleSound())}>
              {soundEnabled ? 'Yoqilgan' : 'O‘chiq'}
            </button>
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: 13 }}>Brauzer bildirishnomalari</span>
            <button
              className={`btn btn-sm ${browserAlertsEnabled ? 'btn-primary' : 'btn-secondary'}`}
              onClick={() => dispatch(toggleBrowserAlerts())}
            >
              {browserAlertsEnabled ? 'Yoqilgan' : 'O‘chiq'}
            </button>
          </div>
          <div style={{ fontSize: 12, color: versionMismatch ? 'var(--warning)' : 'var(--muted)' }}>
            Web: <b>v{APP_VERSION}</b> • Server: <b>v{serverVersion}</b> • Min Android: <b>v{minAndroidVersion}</b>{' '}
            {versionMismatch && (
              <a href={latestApkUrl} target="_blank" rel="noreferrer" style={{ color: 'var(--primary)' }}>
                Yangilash
              </a>
            )}
          </div>
        </div>

        <div style={{ display: 'flex', gap: 8, marginBottom: 10 }}>
          <button className="btn btn-secondary btn-sm" onClick={() => dispatch(markAllNotificationsRead())}>
            Barchasini o‘qilgan
          </button>
          <button className="btn btn-secondary btn-sm" onClick={() => dispatch(clearNotifications())}>
            Tozalash
          </button>
        </div>

        <div className="form-stack" style={{ maxHeight: 300, overflowY: 'auto' }}>
          {notifications.length === 0 && (
            <div style={{ color: 'var(--muted)', fontSize: 13, textAlign: 'center', padding: 18 }}>
              Hozircha bildirishnomalar yo‘q
            </div>
          )}
          {notifications.map((n) => (
            <div
              key={n.id}
              className="card"
              style={{
                padding: 10,
                cursor: n.peerId ? 'pointer' : 'default',
                borderColor: n.read ? 'var(--border)' : 'var(--primary)',
              }}
              onClick={() => {
                if (n.peerId) {
                  const p = users.find((u) => u.id === n.peerId);
                  if (p) dispatch(setActivePeer(p));
                  onClose();
                }
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 13 }}>
                <b>{n.title}</b>
                <span style={{ fontSize: 11, color: 'var(--muted)' }}>
                  {new Date(n.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                </span>
              </div>
              <div style={{ fontSize: 12, color: 'var(--muted)', marginTop: 3 }}>{n.body}</div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};
