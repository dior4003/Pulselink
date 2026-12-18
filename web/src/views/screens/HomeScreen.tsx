import React, { useRef, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { RootState } from '../../store/store';
import { logout } from '../../store/slices/authSlice';
import { resetChatState, setActivePeer } from '../../store/slices/chatSlice';
import { resetCallState } from '../../store/slices/callSlice';
import { APP_VERSION, setServerUrl, toggleDevMode, toggleTheme } from '../../store/slices/settingsSlice';
import { ApiController } from '../../controllers/ApiController';
import { SocketController } from '../../controllers/SocketController';
import { SearchResultItem } from '../../models/types';
import { UserAvatar } from '../components/UserAvatar';
import { ModeratorModal } from '../components/ModeratorModal';
import { NotificationManagerModal } from '../components/NotificationManagerModal';
import { ChatScreen } from './ChatScreen';

type Tab = 'chats' | 'friends' | 'users' | 'calls' | 'search' | 'profile';

export const HomeScreen: React.FC = () => {
  const dispatch = useDispatch();
  const me = useSelector((s: RootState) => s.auth.user);
  const { chats, users, friends, incomingRequests, outgoingRequests, calls, activePeer } =
    useSelector((s: RootState) => s.chat);
  const settings = useSelector((s: RootState) => s.settings);

  const [tab, setTab] = useState<Tab>('chats');
  const [searchQ, setSearchQ] = useState('');
  const [searchResults, setSearchResults] = useState<SearchResultItem[]>([]);
  const [searchLoading, setSearchLoading] = useState(false);
  const [searchError, setSearchError] = useState('');
  const [hasSearched, setHasSearched] = useState(false);
  const [inviteInput, setInviteInput] = useState('');
  const [displayName, setDisplayName] = useState(me?.displayName || '');
  const [bio, setBio] = useState(me?.bio || '');
  const [phone, setPhone] = useState(me?.phone || '');
  const [uploadingAvatar, setUploadingAvatar] = useState(false);
  const [tapCount, setTapCount] = useState(0);
  const [modOpen, setModOpen] = useState(false);
  const [notifOpen, setNotifOpen] = useState(false);
  const avatarInputRef = useRef<HTMLInputElement | null>(null);

  const unreadNotifCount = settings.notifications.filter((n) => !n.read).length;

  const handleLogoTap = () => {
    const next = tapCount + 1;
    if (next >= 5) {
      setTapCount(0);
      setModOpen(true);
    } else {
      setTapCount(next);
    }
  };

  const handleAvatarUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploadingAvatar(true);
    try {
      const uploaded = await ApiController.uploadFile(file);
      await ApiController.updateProfile({ avatarUrl: uploaded.url });
      alert('Profil rasmi yangilandi!');
    } catch (err: unknown) {
      alert(err instanceof Error ? err.message : 'Rasm yuklashda xatolik');
    } finally {
      setUploadingAvatar(false);
      e.target.value = '';
    }
  };

  const handleSearch = async (e: React.FormEvent) => {
    e.preventDefault();
    const q = searchQ.trim();
    if (!q) return;
    setSearchLoading(true);
    setSearchError('');
    setHasSearched(true);
    try {
      const res = await ApiController.searchMessages(q);
      setSearchResults(res);
    } catch (err: unknown) {
      setSearchError(err instanceof Error ? err.message : 'Qidirishda xatolik');
      setSearchResults([]);
    } finally {
      setSearchLoading(false);
    }
  };

  const matchedUsers = searchQ.trim()
    ? users.filter((u) => {
        const q = searchQ.trim().toLowerCase();
        return (
          u.displayName.toLowerCase().includes(q) ||
          u.username.toLowerCase().includes(q) ||
          (u.email || '').toLowerCase().includes(q)
        );
      })
    : [];

  const pingColor = !settings.wsConnected
    ? '#ef4444'
    : settings.pingMs === null
    ? '#22c55e'
    : settings.pingMs < 150
    ? '#22c55e'
    : settings.pingMs < 350
    ? '#f59e0b'
    : '#ef4444';

  const handleLogout = () => {
    SocketController.disconnect();
    dispatch(resetCallState());
    dispatch(resetChatState());
    dispatch(logout());
  };

  return (
    <div className="app-shell">
      <div className="topbar">
        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
          <span
            className="brand-title"
            onClick={handleLogoTap}
            title="PulseLink"
            style={{ display: 'inline-flex', alignItems: 'center', gap: 7, fontSize: 17 }}
          >
            <img
              src={settings.darkTheme ? '/logo.png' : '/logo-light.png'}
              alt="PulseLink"
              style={{ width: 26, height: 26, borderRadius: 7 }}
            />
            PulseLink
          </span>
          <span
            className="ping-text"
            style={{ color: pingColor, fontWeight: 700, fontSize: 12, fontVariantNumeric: 'tabular-nums' }}
            title={settings.wsConnected ? 'Ulangan' : 'Uzilgan'}
          >
            {settings.wsConnected ? (settings.pingMs !== null ? `${settings.pingMs} ms` : 'Online') : 'Offline'}
          </span>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
          <button
            className="topbar-icon-btn"
            onClick={() => setNotifOpen(true)}
            style={{ position: 'relative' }}
            title="Bildirishnomalar"
          >
            🔔
            {unreadNotifCount > 0 && <span className="notif-badge">{unreadNotifCount}</span>}
          </button>
          {(me?.role === 'moderator' || me?.role === 'admin') && (
            <button className="topbar-icon-btn" onClick={() => setModOpen(true)} title="Moderator">
              🛡
            </button>
          )}
          <button
            className="topbar-icon-btn"
            onClick={() => dispatch(toggleTheme())}
            title={settings.darkTheme ? 'Yorug‘ rejim' : 'Tungi rejim'}
          >
            {settings.darkTheme ? '☀' : '🌙'}
          </button>
        </div>
      </div>

      {settings.versionMismatch && (
        <div className="version-banner">
          <span>
            ⚠️ Versiya farqi: Web <b>v{APP_VERSION}</b> — Server <b>v{settings.serverVersion}</b> (Min Android: v{settings.minAndroidVersion})
          </span>
          <a href={settings.latestApkUrl} target="_blank" rel="noreferrer" className="btn btn-primary btn-sm">
            Yangilash
          </a>
        </div>
      )}

      <div className="workspace">
        <div className={`sidebar ${activePeer ? 'hidden-mobile' : ''}`}>
          <div className="nav-tabs">
            {(
              [
                ['chats', 'Chatlar'],
                ['friends', `Do‘stlar${incomingRequests.length ? ` (${incomingRequests.length})` : ''}`],
                ['users', 'Barcha'],
                ['calls', 'Qo‘ng‘iroq'],
                ['search', 'Qidiruv'],
                ['profile', 'Profil'],
              ] as [Tab, string][]
            ).map(([key, label]) => (
              <button
                key={key}
                className={`nav-tab ${tab === key ? 'active' : ''}`}
                onClick={() => setTab(key)}
              >
                {label}
              </button>
            ))}
          </div>

          <div className="sidebar-body">
            {tab === 'chats' && (
              <>
                {chats.length === 0 && (
                  <div style={{ color: 'var(--muted)', fontSize: 13, padding: 12 }}>
                    Hali suhbatlar yo‘q. «Barcha» bo‘limidan foydalanuvchi tanlang.
                  </div>
                )}
                {chats.map((c) => (
                  <div
                    key={c.peer.id}
                    className={`list-item ${activePeer?.id === c.peer.id ? 'active' : ''}`}
                    onClick={() => dispatch(setActivePeer(c.peer))}
                  >
                    <UserAvatar
                      name={c.peer.displayName}
                      color={c.peer.avatarColor}
                      avatarUrl={c.peer.avatarUrl}
                      online={c.peer.online}
                    />
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                        <b style={{ fontSize: 14 }}>{c.peer.displayName}</b>
                        {c.unreadCount > 0 && <span className="unread-pill">{c.unreadCount}</span>}
                      </div>
                      <div
                        style={{
                          fontSize: 12,
                          color: 'var(--muted)',
                          whiteSpace: 'nowrap',
                          overflow: 'hidden',
                          textOverflow: 'ellipsis',
                        }}
                      >
                        {c.lastMessage?.type === 'audio'
                          ? '🎙 Ovozli xabar'
                          : c.lastMessage?.text || (c.lastMessage ? `[${c.lastMessage.type}]` : `@${c.peer.username}`)}
                      </div>
                    </div>
                  </div>
                ))}
              </>
            )}

            {tab === 'friends' && (
              <div className="form-stack">
                <div style={{ display: 'flex', gap: 6 }}>
                  <input
                    className="input"
                    placeholder="@username yoki invite kod"
                    value={inviteInput}
                    onChange={(e) => setInviteInput(e.target.value)}
                  />
                  <button
                    className="btn btn-primary btn-sm"
                    onClick={async () => {
                      const val = inviteInput.trim();
                      if (!val) return;
                      try {
                        await ApiController.sendFriendRequest(
                          val.startsWith('@') ? { username: val.slice(1) } : { inviteCode: val }
                        );
                        setInviteInput('');
                      } catch (err: unknown) {
                        alert(err instanceof Error ? err.message : 'Xatolik');
                      }
                    }}
                  >
                    Qo‘shish
                  </button>
                </div>

                {incomingRequests.length > 0 && (
                  <div className="form-stack">
                    <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--muted)' }}>
                      KIRUVCHI SO‘ROVLAR
                    </div>
                    {incomingRequests.map((req) => (
                      <div key={req.relationId} className="card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                        <div>
                          <b>{req.peer.displayName}</b>
                          <div style={{ fontSize: 12, color: 'var(--muted)' }}>@{req.peer.username}</div>
                        </div>
                        <button
                          className="btn btn-success btn-sm"
                          onClick={() => ApiController.acceptFriend(req.relationId)}
                        >
                          Qabul
                        </button>
                      </div>
                    ))}
                  </div>
                )}

                {outgoingRequests.length > 0 && (
                  <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                    Yuborilgan so‘rovlar: {outgoingRequests.map((o) => `@${o.peer.username}`).join(', ')}
                  </div>
                )}

                <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--muted)' }}>
                  DO‘STLAR ({friends.length})
                </div>
                {friends.map((f) => (
                  <div key={f.relationId} className="list-item" onClick={() => dispatch(setActivePeer(f.peer))}>
                    <UserAvatar
                      name={f.peer.displayName}
                      color={f.peer.avatarColor}
                      avatarUrl={f.peer.avatarUrl}
                      online={f.peer.online}
                    />
                    <div style={{ flex: 1 }}>
                      <div style={{ fontWeight: 600 }}>{f.peer.displayName}</div>
                      <div style={{ fontSize: 12, color: 'var(--muted)' }}>@{f.peer.username}</div>
                    </div>
                    <button
                      className="btn btn-secondary btn-sm"
                      onClick={(e) => {
                        e.stopPropagation();
                        ApiController.removeFriend(f.peer.id);
                      }}
                    >
                      O‘chirish
                    </button>
                  </div>
                ))}
              </div>
            )}

            {tab === 'users' &&
              users.map((u) => (
                <div key={u.id} className="list-item" onClick={() => dispatch(setActivePeer(u))}>
                  <UserAvatar
                    name={u.displayName}
                    color={u.avatarColor}
                    avatarUrl={u.avatarUrl}
                    online={u.online}
                  />
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <div style={{ fontWeight: 600 }}>{u.displayName}</div>
                    <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                      @{u.username} {u.bio ? `• ${u.bio}` : ''}
                    </div>
                  </div>
                  <button
                    className="btn btn-secondary btn-sm"
                    onClick={(e) => {
                      e.stopPropagation();
                      ApiController.sendFriendRequest({ targetUserId: u.id }).catch((err) =>
                        alert(err.message)
                      );
                    }}
                  >
                    + Do‘st
                  </button>
                </div>
              ))}

            {tab === 'calls' && (
              <div className="form-stack">
                {calls.length === 0 && (
                  <div style={{ color: 'var(--muted)', fontSize: 13, padding: 12 }}>
                    Qo‘ng‘iroqlar tarixi bo‘sh.
                  </div>
                )}
                {calls.map((c) => (
                  <div key={c.id} className="card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <div>
                      <div style={{ fontWeight: 600 }}>
                        {c.callType === 'video' ? '📹' : '📞'} {c.peer?.displayName || 'Noma’lum'}
                      </div>
                      <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                        {c.direction === 'outgoing' ? 'Chiquvchi' : 'Kiruvchi'} • {c.callType === 'video' ? 'Video' : 'Audio'}
                        {c.durationSec > 0
                          ? ` • ${Math.floor(c.durationSec / 60).toString().padStart(2, '0')}:${(c.durationSec % 60).toString().padStart(2, '0')}`
                          : ` • ${c.status === 'ended' ? 'Yakunlandi' : c.status === 'rejected' ? 'Rad etildi' : c.status === 'missed' || c.status === 'timeout' ? 'Javobsiz' : c.status}`}
                        {c.startedAt && ` • ${new Date(c.startedAt).toLocaleString('uz-UZ', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })}`}
                      </div>
                    </div>
                    {c.peer && (
                      <button
                        className="btn btn-primary btn-sm"
                        onClick={() => SocketController.initiateCall(c.peer!, c.callType)}
                      >
                        Qayta
                      </button>
                    )}
                  </div>
                ))}
              </div>
            )}

            {tab === 'search' && (
              <div className="form-stack">
                <form onSubmit={handleSearch} style={{ display: 'flex', gap: 6 }}>
                  <input
                    className="input"
                    placeholder="Foydalanuvchi yoki xabar qidirish..."
                    value={searchQ}
                    onChange={(e) => {
                      setSearchQ(e.target.value);
                      if (!e.target.value.trim()) {
                        setSearchResults([]);
                        setHasSearched(false);
                        setSearchError('');
                      }
                    }}
                  />
                  <button className="btn btn-primary btn-sm" type="submit" disabled={searchLoading}>
                    {searchLoading ? '...' : 'Izlash'}
                  </button>
                </form>
                {searchError && <div className="error-box" style={{ fontSize: 12 }}>{searchError}</div>}
                {matchedUsers.length > 0 && (
                  <div className="form-stack" style={{ gap: 6 }}>
                    <div style={{ fontSize: 11, fontWeight: 700, color: 'var(--muted)' }}>
                      FOYDALANUVCHILAR ({matchedUsers.length})
                    </div>
                    {matchedUsers.map((u) => (
                      <div key={u.id} className="list-item" onClick={() => dispatch(setActivePeer(u))}>
                        <UserAvatar
                          name={u.displayName}
                          color={u.avatarColor}
                          avatarUrl={u.avatarUrl}
                          online={u.online}
                          size={38}
                        />
                        <div>
                          <div style={{ fontWeight: 600, fontSize: 13.5 }}>{u.displayName}</div>
                          <div style={{ fontSize: 11.5, color: 'var(--muted)' }}>@{u.username}</div>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
                {searchResults.length > 0 && (
                  <div className="form-stack" style={{ gap: 6 }}>
                    <div style={{ fontSize: 11, fontWeight: 700, color: 'var(--muted)' }}>
                      XABARLAR ({searchResults.length})
                    </div>
                    {searchResults.map((item) => (
                      <div
                        key={item.message.id}
                        className="card"
                        style={{ cursor: 'pointer', padding: '10px 12px' }}
                        onClick={() => dispatch(setActivePeer(item.peer))}
                      >
                        <div style={{ fontWeight: 700, fontSize: 12.5 }}>{item.peer.displayName}</div>
                        <div style={{ fontSize: 13, marginTop: 3 }}>{item.message.text}</div>
                      </div>
                    ))}
                  </div>
                )}
                {hasSearched && !searchLoading && matchedUsers.length === 0 && searchResults.length === 0 && !searchError && (
                  <div style={{ color: 'var(--muted)', fontSize: 13, padding: 12, textAlign: 'center' }}>
                    Hech narsa topilmadi.
                  </div>
                )}
              </div>
            )}

            {tab === 'profile' && me && (
              <div className="form-stack">
                <div className="card form-stack" style={{ alignItems: 'center' }}>
                  <UserAvatar
                    name={me.displayName}
                    color={me.avatarColor}
                    avatarUrl={me.avatarUrl}
                    online={true}
                    size={76}
                  />
                  <input
                    ref={avatarInputRef}
                    type="file"
                    accept="image/*"
                    style={{ display: 'none' }}
                    onChange={handleAvatarUpload}
                  />
                  <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', justifyContent: 'center' }}>
                    <button
                      className="btn btn-secondary btn-sm"
                      disabled={uploadingAvatar}
                      onClick={() => avatarInputRef.current?.click()}
                    >
                      {uploadingAvatar ? 'Yuklanmoqda...' : me.avatarUrl ? '📷 Yangilash' : '📷 Rasm yuklash'}
                    </button>
                    {me.avatarUrl && (
                      <button
                        className="btn btn-danger btn-sm"
                        disabled={uploadingAvatar}
                        onClick={async () => {
                          await ApiController.updateProfile({ avatarUrl: '' });
                          alert('Profil rasmi o‘chirildi!');
                        }}
                      >
                        🗑 O‘chirish
                      </button>
                    )}
                  </div>
                  <div style={{ fontWeight: 700 }}>@{me.username} ({me.email})</div>
                  <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                    Taklif kodi: <b>{me.inviteCode || '—'}</b> • Versiya: <b>v{APP_VERSION}</b>
                  </div>
                </div>

                <div className="card form-stack">
                  <input
                    className="input"
                    placeholder="Ism"
                    value={displayName}
                    onChange={(e) => setDisplayName(e.target.value)}
                  />
                  <input
                    className="input"
                    placeholder="Telefon"
                    value={phone}
                    onChange={(e) => setPhone(e.target.value)}
                  />
                  <textarea
                    className="input"
                    placeholder="Bio (o‘zingiz haqingizda)"
                    value={bio}
                    onChange={(e) => setBio(e.target.value)}
                    rows={3}
                  />
                  <button
                    className="btn btn-primary"
                    onClick={async () => {
                      await ApiController.updateProfile({ displayName, bio, phone });
                      alert('Profil saqlandi!');
                    }}
                  >
                    Saqlash
                  </button>
                </div>

                <div className="card form-stack">
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <span style={{ fontWeight: 600, fontSize: 13 }}>Developer Mode</span>
                    <button
                      className="btn btn-secondary btn-sm"
                      onClick={() => dispatch(toggleDevMode())}
                    >
                      {settings.devMode ? 'Yoqilgan' : 'O‘chiq'}
                    </button>
                  </div>
                  {settings.devMode && (
                    <div className="form-stack">
                      <input
                        className="input"
                        value={settings.serverUrl}
                        onChange={(e) => dispatch(setServerUrl(e.target.value))}
                        placeholder="Server URL"
                      />
                      <div style={{ fontSize: 11, color: 'var(--muted)' }}>
                        DB: {settings.dbEngine} | ICE: {settings.iceServers.length} | Server: v{settings.serverVersion}
                      </div>
                      <div
                        style={{
                          maxHeight: 160,
                          overflowY: 'auto',
                          background: 'var(--bg)',
                          padding: 8,
                          borderRadius: 8,
                          fontSize: 11,
                          fontFamily: 'monospace',
                        }}
                      >
                        {settings.devLogs.map((l, i) => (
                          <div key={i}>{l}</div>
                        ))}
                      </div>
                    </div>
                  )}
                </div>

                <button
                  className="btn btn-danger"
                  style={{ width: '100%', padding: '12px', fontWeight: 700, borderRadius: 12 }}
                  onClick={handleLogout}
                >
                  Hisobdan chiqish
                </button>
              </div>
            )}
          </div>
        </div>

        <div className={`main-pane ${!activePeer ? 'hidden-mobile' : ''}`}>
          {activePeer ? (
            <ChatScreen />
          ) : (
            <div className="empty-pane">
              <img
                src={settings.darkTheme ? '/logo.png' : '/logo-light.png'}
                alt="PulseLink"
                style={{ width: 64, height: 64, borderRadius: 16, marginBottom: 14 }}
              />
              <h2 style={{ margin: '0 0 8px' }}>PulseLink Web v{APP_VERSION}</h2>
              <div>Suhbatni boshlash uchun chap paneldan foydalanuvchini tanlang.</div>
            </div>
          )}
        </div>
      </div>

      <ModeratorModal open={modOpen} onClose={() => setModOpen(false)} />
      <NotificationManagerModal open={notifOpen} onClose={() => setNotifOpen(false)} />
    </div>
  );
};
