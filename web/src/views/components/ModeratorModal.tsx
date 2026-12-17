import React, { useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { RootState } from '../../store/store';
import { setModToken } from '../../store/slices/authSlice';
import { ApiController } from '../../controllers/ApiController';
import { CallRecord, ChatMessage, ModLogItem, ModStats, ReportItem, UserProfile } from '../../models/types';

interface Props {
  open: boolean;
  onClose: () => void;
}

export const ModeratorModal: React.FC<Props> = ({ open, onClose }) => {
  const dispatch = useDispatch();
  const modToken = useSelector((s: RootState) => s.auth.modToken);

  const [identifier, setIdentifier] = useState('');
  const [password, setPassword] = useState('');
  const [passkey, setPasskey] = useState('');
  const [error, setError] = useState('');
  const [tab, setTab] = useState<'stats' | 'users' | 'reports' | 'messages' | 'calls' | 'logs'>('stats');
  const [stats, setStats] = useState<ModStats | null>(null);
  const [users, setUsers] = useState<UserProfile[]>([]);
  const [reports, setReports] = useState<ReportItem[]>([]);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [calls, setCalls] = useState<CallRecord[]>([]);
  const [logs, setLogs] = useState<ModLogItem[]>([]);
  const [broadcastText, setBroadcastText] = useState('');

  if (!open) return null;

  const loadDashboard = async () => {
    try {
      const data = await ApiController.modDashboard();
      setStats(data.stats);
      setUsers(data.users);
      setReports(data.reports);
      setMessages(data.messages);
      setCalls(data.calls);
      setLogs(data.logs);
      setError('');
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Xatolik');
    }
  };

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await ApiController.modLogin(identifier.trim(), password, passkey.trim());
      setPassword('');
      setPasskey('');
      await loadDashboard();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Noto‘g‘ri ma’lumot');
    }
  };

  return (
    <div className="modal-backdrop">
      <div className="modal-card">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14 }}>
          <h3 style={{ margin: 0 }}>Yashirin Moderator Paneli</h3>
          <div style={{ display: 'flex', gap: 8 }}>
            {modToken && (
              <button
                className="btn btn-secondary btn-sm"
                onClick={() => dispatch(setModToken(null))}
              >
                Chiqish
              </button>
            )}
            <button className="btn btn-secondary btn-sm" onClick={onClose}>
              Yopish
            </button>
          </div>
        </div>

        {error && <div className="error-box" style={{ marginBottom: 12 }}>{error}</div>}

        {!modToken ? (
          <form onSubmit={handleLogin} className="form-stack">
            <input
              className="input"
              placeholder="Moderator email / username"
              value={identifier}
              onChange={(e) => setIdentifier(e.target.value)}
              required
            />
            <input
              className="input"
              type="password"
              placeholder="Hisob paroli"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
            <input
              className="input"
              type="password"
              placeholder="MOD_PASSKEY kiriting..."
              value={passkey}
              onChange={(e) => setPasskey(e.target.value)}
              required
            />
            <button className="btn btn-primary" type="submit">
              Moderator sifatida kirish
            </button>
          </form>
        ) : (
          <div>
            <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', marginBottom: 14 }}>
              {(['stats', 'users', 'reports', 'messages', 'calls', 'logs'] as const).map((t) => (
                <button
                  key={t}
                  className={`btn btn-sm ${tab === t ? 'btn-primary' : 'btn-secondary'}`}
                  onClick={() => {
                    setTab(t);
                    loadDashboard().catch(() => {});
                  }}
                >
                  {t.toUpperCase()}
                </button>
              ))}
            </div>

            {tab === 'stats' && stats && (
              <div className="form-stack">
                <div className="card">
                  <div>Foydalanuvchilar: <b>{stats.totalUsers}</b> (Bloklangan: <b>{stats.bannedUsers}</b>)</div>
                  <div>Xabarlar: <b>{stats.totalMessages}</b> | Qo‘ng‘iroqlar: <b>{stats.totalCalls}</b></div>
                  <div>Ochiq shikoyatlar: <b>{stats.openReports}</b></div>
                </div>
                <div style={{ display: 'flex', gap: 8 }}>
                  <input
                    className="input"
                    placeholder="Barchaga tizim e’loni yuborish..."
                    value={broadcastText}
                    onChange={(e) => setBroadcastText(e.target.value)}
                  />
                  <button
                    className="btn btn-primary"
                    onClick={async () => {
                      if (!broadcastText.trim()) return;
                      await ApiController.modBroadcast(broadcastText.trim());
                      setBroadcastText('');
                      await loadDashboard();
                    }}
                  >
                    Yuborish
                  </button>
                </div>
              </div>
            )}

            {tab === 'users' && (
              <div className="form-stack">
                {users.map((u) => (
                  <div key={u.id} className="card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <div>
                      <b>{u.displayName}</b> (@{u.username}) • {u.role || 'user'}
                      {u.isBanned && <span style={{ color: 'var(--danger)', marginLeft: 8 }}>BANNED</span>}
                    </div>
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button
                        className="btn btn-secondary btn-sm"
                        onClick={async () => {
                          await ApiController.modWarnUser(u.id, 'Qoidalarga rioya qiling!');
                          await loadDashboard();
                        }}
                      >
                        Warn
                      </button>
                      <button
                        className={`btn btn-sm ${u.isBanned ? 'btn-success' : 'btn-danger'}`}
                        onClick={async () => {
                          await ApiController.modToggleBan(u.id, !u.isBanned);
                          await loadDashboard();
                        }}
                      >
                        {u.isBanned ? 'Unban' : 'Ban'}
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}

            {tab === 'reports' && (
              <div className="form-stack">
                {reports.map((r) => (
                  <div key={r.id} className="card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <div>
                      <div><b>{r.reporterName}</b> → <b>{r.targetName}</b></div>
                      <div style={{ fontSize: 12, color: 'var(--muted)' }}>{r.reason} ({r.status})</div>
                    </div>
                    {r.status === 'open' && (
                      <button
                        className="btn btn-success btn-sm"
                        onClick={async () => {
                          await ApiController.modResolveReport(r.id);
                          await loadDashboard();
                        }}
                      >
                        Hal qilish
                      </button>
                    )}
                  </div>
                ))}
              </div>
            )}

            {tab === 'messages' && (
              <div className="form-stack">
                {messages.map((m) => (
                  <div key={m.id} className="card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <div style={{ fontSize: 13 }}>{m.text || `[${m.type}]`}</div>
                    <button
                      className="btn btn-danger btn-sm"
                      onClick={async () => {
                        await ApiController.modDeleteMessage(m.id);
                        await loadDashboard();
                      }}
                    >
                      O‘chirish
                    </button>
                  </div>
                ))}
              </div>
            )}

            {tab === 'calls' && (
              <div className="form-stack">
                {calls.length === 0 && <div style={{ color: 'var(--muted)' }}>Faol qo‘ng‘iroqlar yo‘q</div>}
                {calls.map((c) => (
                  <div key={c.id} className="card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <div>{c.callType} ({c.status})</div>
                    <button
                      className="btn btn-danger btn-sm"
                      onClick={async () => {
                        await ApiController.modTerminateCall(c.id);
                        await loadDashboard();
                      }}
                    >
                      Uzish
                    </button>
                  </div>
                ))}
              </div>
            )}

            {tab === 'logs' && (
              <div className="form-stack">
                {logs.map((l) => (
                  <div key={l.id} className="card" style={{ fontSize: 12 }}>
                    <b>{l.actorName}</b>: {l.action} — {l.details}
                  </div>
                ))}
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
};
