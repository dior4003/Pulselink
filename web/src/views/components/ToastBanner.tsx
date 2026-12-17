import React from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { RootState } from '../../store/store';
import { showToast } from '../../store/slices/settingsSlice';
import { setActivePeer } from '../../store/slices/chatSlice';
import { ApiController } from '../../controllers/ApiController';

export const ToastBanner: React.FC = () => {
  const dispatch = useDispatch();
  const toast = useSelector((s: RootState) => s.settings.toast);
  const users = useSelector((s: RootState) => s.chat.users);

  if (!toast) return null;

  const handleClick = () => {
    if (toast.peerId) {
      const peer = users.find((u) => u.id === toast.peerId);
      if (peer) {
        dispatch(setActivePeer(peer));
        ApiController.loadMessages(peer.id).catch(() => {});
      }
    }
    dispatch(showToast(null));
  };

  return (
    <div className="toast-banner" onClick={handleClick}>
      <div style={{ fontWeight: 700, fontSize: 13, marginBottom: 3 }}>{toast.title}</div>
      <div style={{ fontSize: 12, color: 'var(--muted)' }}>{toast.body}</div>
    </div>
  );
};
