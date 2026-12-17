import React, { Component, ErrorInfo, ReactNode, useEffect } from 'react';
import { useSelector } from 'react-redux';
import { RootState } from './store/store';
import { ApiController } from './controllers/ApiController';
import { SocketController } from './controllers/SocketController';
import { AuthScreen } from './views/screens/AuthScreen';
import { LoadingScreen } from './views/screens/LoadingScreen';
import { HomeScreen } from './views/screens/HomeScreen';
import { CallScreen } from './views/screens/CallScreen';
import { ToastBanner } from './views/components/ToastBanner';
import { UserAvatar } from './views/components/UserAvatar';

class ErrorBoundary extends Component<{ children: ReactNode }, { error: Error | null }> {
  state: { error: Error | null } = { error: null };

  static getDerivedStateFromError(error: Error) {
    return { error };
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('PulseLink UI error:', error, info);
  }

  render() {
    if (this.state.error) {
      return (
        <div className="auth-page">
          <div className="auth-card" style={{ textAlign: 'center' }}>
            <h3 style={{ marginTop: 0, color: 'var(--danger)' }}>Xatolik yuz berdi</h3>
            <div className="error-box" style={{ marginBottom: 14, textAlign: 'left', fontSize: 12 }}>
              {this.state.error.message}
            </div>
            <button
              className="btn btn-primary"
              onClick={() => {
                localStorage.removeItem('pulselink_token');
                window.location.reload();
              }}
            >
              Qayta yuklash
            </button>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}

export const App: React.FC = () => {
  const { token, user } = useSelector((s: RootState) => s.auth);
  const darkTheme = useSelector((s: RootState) => s.settings.darkTheme);
  const incomingCall = useSelector((s: RootState) => s.call.incomingCall);
  const activeCall = useSelector((s: RootState) => s.call.activeCall);

  useEffect(() => {
    document.body.classList.toggle('light-theme', !darkTheme);
  }, [darkTheme]);

  useEffect(() => {
    ApiController.fetchConfig().catch(() => {});
    if (token && !user) {
      ApiController.restoreSession().catch(() => {});
    }
  }, [token, user]);

  useEffect(() => {
    if (token && user) {
      SocketController.connect();
    } else {
      SocketController.disconnect();
    }
    return () => {
      SocketController.disconnect();
    };
  }, [token, user?.id]);

  return (
    <ErrorBoundary>
      <ToastBanner />
      {token && !user ? <LoadingScreen /> : token && user ? <HomeScreen /> : <AuthScreen />}

      {incomingCall && !activeCall && (
        <div className="incoming-modal">
          <div className="auth-card" style={{ textAlign: 'center', maxWidth: 340 }}>
            <div style={{ display: 'flex', justifyContent: 'center', marginBottom: 12 }}>
              <UserAvatar
                name={incomingCall.caller.displayName}
                color={incomingCall.caller.avatarColor}
                size={72}
              />
            </div>
            <h3 style={{ margin: '0 0 6px' }}>{incomingCall.caller.displayName}</h3>
            <div style={{ color: 'var(--muted)', marginBottom: 18 }}>
              {incomingCall.callType === 'video' ? '📹 Video qo‘ng‘iroq...' : '📞 Audio qo‘ng‘iroq...'}
            </div>
            <div style={{ display: 'flex', gap: 10, justifyContent: 'center' }}>
              <button
                className="btn btn-danger"
                onClick={() => SocketController.rejectIncomingCall()}
              >
                Rad etish
              </button>
              <button
                className="btn btn-success"
                onClick={() => SocketController.acceptIncomingCall().catch((err) => alert(err.message))}
              >
                Javob berish
              </button>
            </div>
          </div>
        </div>
      )}

      {activeCall && <CallScreen />}
    </ErrorBoundary>
  );
};
export default App;
