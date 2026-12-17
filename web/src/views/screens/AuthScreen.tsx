import React, { useEffect, useRef, useState } from 'react';
import { useSelector } from 'react-redux';
import { RootState } from '../../store/store';
import { ApiController } from '../../controllers/ApiController';

declare global {
  interface Window {
    google?: {
      accounts: {
        id: {
          initialize: (cfg: { client_id: string; callback: (res: { credential: string }) => void }) => void;
          renderButton: (el: HTMLElement, opts: Record<string, unknown>) => void;
        };
      };
    };
  }
}

export const AuthScreen: React.FC = () => {
  const { loading, error } = useSelector((s: RootState) => s.auth);
  const googleClientId = useSelector((s: RootState) => s.settings.googleClientId);
  const darkTheme = useSelector((s: RootState) => s.settings.darkTheme);

  const [mode, setMode] = useState<'login' | 'register' | 'reset'>('login');
  const [identifier, setIdentifier] = useState('');
  const [password, setPassword] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [username, setUsername] = useState('');
  const [displayName, setDisplayName] = useState('');

  const [resetStep, setResetStep] = useState<1 | 2>(1);
  const [resetCode, setResetCode] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [resetMsg, setResetMsg] = useState('');

  const googleBtnRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    ApiController.fetchConfig().catch(() => {});
  }, []);

  useEffect(() => {
    if (!googleClientId || mode === 'reset') return;
    let cancelled = false;
    let timer: number | undefined;

    const mountGoogleButton = () => {
      if (cancelled || !googleBtnRef.current) return;
      if (!window.google?.accounts?.id) {
        timer = window.setTimeout(mountGoogleButton, 250);
        return;
      }
      window.google.accounts.id.initialize({
        client_id: googleClientId,
        callback: (res) => {
          if (res.credential) {
            ApiController.googleLogin(res.credential).catch(() => {});
          }
        },
      });
      googleBtnRef.current.innerHTML = '';
      const btnWidth = Math.max(220, Math.min(360, window.innerWidth - 96));
      window.google.accounts.id.renderButton(googleBtnRef.current, {
        theme: darkTheme ? 'filled_black' : 'outline',
        size: 'large',
        width: btnWidth,
        text: 'continue_with',
      });
    };

    mountGoogleButton();
    return () => {
      cancelled = true;
      if (timer !== undefined) window.clearTimeout(timer);
    };
  }, [googleClientId, mode, darkTheme]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (mode === 'login') {
      await ApiController.login(identifier.trim(), password);
    } else if (mode === 'register') {
      await ApiController.register({
        email: email.trim(),
        phone: phone.trim(),
        username: username.trim(),
        displayName: displayName.trim(),
        password,
      });
    }
  };

  const handleRequestOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const res = await ApiController.forgotPassword(identifier.trim());
      setResetMsg(
        res.devCode
          ? `Tasdiqlash kodi: ${res.devCode}`
          : res.message || 'Kod yuborildi'
      );
      setResetStep(2);
    } catch (err: unknown) {
      setResetMsg(err instanceof Error ? err.message : 'Xatolik');
    }
  };

  const handleConfirmReset = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await ApiController.resetPassword(identifier.trim(), resetCode.trim(), newPassword);
      setResetMsg('Parol yangilandi! Endi tizimga kiring.');
      setMode('login');
      setResetStep(1);
    } catch (err: unknown) {
      setResetMsg(err instanceof Error ? err.message : 'Xatolik');
    }
  };

  return (
    <div className="auth-page">
      <div className="auth-card">
        <div style={{ display: "flex", alignItems: "center", gap: 10, marginBottom: 6 }}>
          <img src={darkTheme ? "/logo.png" : "/logo-light.png"} alt="PulseLink" style={{ width: 38, height: 38, borderRadius: 10 }} />
          <div className="auth-logo" style={{ marginBottom: 0 }}>PulseLink</div>
        </div>
        <div style={{ fontSize: 13, color: 'var(--muted)' }}>
          Chat, Audio/Video qo‘ng‘iroqlar va Ekran ulashish — Web Client
        </div>

        <div className="auth-tabs">
          <button
            className={`auth-tab ${mode === 'login' ? 'active' : ''}`}
            onClick={() => setMode('login')}
            type="button"
          >
            Kirish
          </button>
          <button
            className={`auth-tab ${mode === 'register' ? 'active' : ''}`}
            onClick={() => setMode('register')}
            type="button"
          >
            Ro‘yxatdan o‘tish
          </button>
          <button
            className={`auth-tab ${mode === 'reset' ? 'active' : ''}`}
            onClick={() => setMode('reset')}
            type="button"
          >
            Tiklash
          </button>
        </div>

        {error && <div className="error-box" style={{ marginBottom: 12 }}>{error}</div>}
        {resetMsg && mode === 'reset' && (
          <div className="info-box" style={{ marginBottom: 12 }}>{resetMsg}</div>
        )}

        {mode === 'login' && (
          <form onSubmit={handleSubmit} className="form-stack">
            <input
              className="input"
              placeholder="Email, telefon yoki @username"
              value={identifier}
              onChange={(e) => setIdentifier(e.target.value)}
              required
            />
            <input
              className="input"
              type="password"
              placeholder="Parol"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
            <button className="btn btn-primary" type="submit" disabled={loading}>
              {loading ? 'Yuklanmoqda...' : 'Kirish'}
            </button>
          </form>
        )}

        {mode === 'register' && (
          <form onSubmit={handleSubmit} className="form-stack">
            <input
              className="input"
              placeholder="To‘liq ism"
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
              required
            />
            <input
              className="input"
              placeholder="Username (masalan: alisher)"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              required
            />
            <input
              className="input"
              type="email"
              placeholder="Email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
            />
            <input
              className="input"
              placeholder="Telefon (+998...)"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
            />
            <input
              className="input"
              type="password"
              placeholder="Parol (kamida 6 belgi)"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
            <button className="btn btn-primary" type="submit" disabled={loading}>
              {loading ? 'Yaratilmoqda...' : 'Hisob yaratish'}
            </button>
          </form>
        )}

        {mode === 'reset' && (
          resetStep === 1 ? (
            <form onSubmit={handleRequestOtp} className="form-stack">
              <input
                className="input"
                placeholder="Email, telefon yoki username"
                value={identifier}
                onChange={(e) => setIdentifier(e.target.value)}
                required
              />
              <button className="btn btn-primary" type="submit">
                6 xonali kod olish
              </button>
            </form>
          ) : (
            <form onSubmit={handleConfirmReset} className="form-stack">
              <input
                className="input"
                placeholder="6 xonali kod"
                value={resetCode}
                onChange={(e) => setResetCode(e.target.value)}
                required
              />
              <input
                className="input"
                type="password"
                placeholder="Yangi parol"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                required
              />
              <button className="btn btn-primary" type="submit">
                Parolni yangilash
              </button>
            </form>
          )
        )}

        {mode !== 'reset' && (
          <div style={{ marginTop: 16, display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 6 }}>
            {googleClientId ? (
              <div ref={googleBtnRef} />
            ) : (
              <div style={{ fontSize: 12, color: 'var(--muted)', textAlign: 'center' }}>
                Google Sign-In uchun serverda <code>GOOGLE_CLIENT_ID</code> sozlanishi kerak.
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
};
