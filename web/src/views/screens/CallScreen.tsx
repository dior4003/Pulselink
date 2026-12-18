import React, { useEffect, useRef, useState } from 'react';
import { useSelector } from 'react-redux';
import { RootState } from '../../store/store';
import { QualityMode } from '../../store/slices/callSlice';
import { SocketController } from '../../controllers/SocketController';
import { WebRtcController } from '../../controllers/WebRtcController';
import { UserAvatar } from '../components/UserAvatar';

function formatDurationTimer(totalSec: number): string {
  const h = Math.floor(totalSec / 3600);
  const m = Math.floor((totalSec % 3600) / 60);
  const s = totalSec % 60;
  const pad = (n: number) => String(n).padStart(2, '0');
  return h > 0 ? `${h}:${pad(m)}:${pad(s)}` : `${pad(m)}:${pad(s)}`;
}

export const CallScreen: React.FC = () => {
  const call = useSelector((s: RootState) => s.call);
  const localRef = useRef<HTMLVideoElement | null>(null);
  const remoteRef = useRef<HTMLVideoElement | null>(null);
  const remoteAudioRef = useRef<HTMLAudioElement | null>(null);
  const [elapsedSec, setElapsedSec] = useState(0);

  useEffect(() => {
    setElapsedSec(0);
  }, [call.activeCall?.callId]);

  useEffect(() => {
    if (call.connectionState !== 'connected') return;
    const timer = window.setInterval(() => setElapsedSec((prev) => prev + 1), 1000);
    return () => window.clearInterval(timer);
  }, [call.connectionState, call.activeCall?.callId]);

  useEffect(() => {
    if (localRef.current) {
      localRef.current.srcObject = WebRtcController.getLocalStream();
    }
    const remote = WebRtcController.getRemoteStream();
    if (remoteRef.current) {
      remoteRef.current.srcObject = remote;
    }
    if (remoteAudioRef.current) {
      remoteAudioRef.current.srcObject = remote;
    }
  }, [call.mediaRev, call.activeCall?.callId]);

  if (!call.activeCall) return null;

  const { peer, callType } = call.activeCall;

  return (
    <div className="call-overlay">
      <div className="call-topbar">
        <div>
          <div style={{ fontWeight: 700, fontSize: 16 }}>{peer.displayName}</div>
          <div style={{ fontSize: 12, color: '#94a3b8' }}>
            {callType === 'video' ? 'Video' : 'Audio'} • {call.connectionState}{(call.connectionState === 'connected' || elapsedSec > 0) ? ` • ${formatDurationTimer(elapsedSec)}` : ''}
            {call.rttMs !== null && ` • ${call.rttMs} ms`}
            {call.onHold && ' • KUTISHDA'}
            {call.peerOnHold && ' • Suhbatdosh kutishda'}
          </div>
        </div>
        <div className="call-quality-pills">
          {(['HD', 'SD', 'LOW'] as QualityMode[]).map((q) => (
            <button
              key={q}
              className={`call-q-btn ${call.quality === q ? 'active' : ''}`}
              onClick={() => WebRtcController.setQuality(q)}
            >
              {q}
            </button>
          ))}
        </div>
      </div>

      <div className="call-stage">
        <video
          ref={remoteRef}
          autoPlay
          playsInline
          className="remote-video"
          style={{ display: callType === 'video' || call.screenSharing ? 'block' : 'none' }}
        />
        <audio ref={remoteAudioRef} autoPlay playsInline />
        {callType === 'audio' && !call.screenSharing && (
          <div style={{ textAlign: 'center' }}>
            <UserAvatar
              name={peer.displayName}
              color={peer.avatarColor}
              avatarUrl={peer.avatarUrl}
              size={112}
            />
            <div style={{ marginTop: 14, fontSize: 22, fontWeight: 700 }}>{peer.displayName}</div>
            <div style={{ color: '#94a3b8', marginTop: 4, fontSize: 14, fontWeight: 600 }}>{call.connectionState}{(call.connectionState === 'connected' || elapsedSec > 0) ? ` • ${formatDurationTimer(elapsedSec)}` : ''}</div>
          </div>
        )}
        <video
          ref={localRef}
          autoPlay
          muted
          playsInline
          className="local-video"
          style={{ display: callType === 'video' || call.screenSharing ? 'block' : 'none' }}
        />
      </div>

      <div className="call-controls-modern">
        <button
          className={`call-icon-btn ${call.micMuted ? 'danger' : ''}`}
          onClick={() => WebRtcController.toggleMic()}
          title={call.micMuted ? 'Mikrofonni yoqish' : 'Mikrofonni o‘chirish'}
        >
          <span>{call.micMuted ? '🔇' : '🎤'}</span>
          <small>{call.micMuted ? 'O‘chiq' : 'Mic'}</small>
        </button>

        {callType === 'video' && (
          <button
            className={`call-icon-btn ${call.cameraOff ? 'danger' : ''}`}
            onClick={() => WebRtcController.toggleCamera()}
            title={call.cameraOff ? 'Kamerani yoqish' : 'Kamerani o‘chirish'}
          >
            <span>{call.cameraOff ? '🚫' : '📹'}</span>
            <small>{call.cameraOff ? 'O‘chiq' : 'Cam'}</small>
          </button>
        )}

        <button
          className={`call-icon-btn ${call.screenSharing ? 'active' : ''}`}
          onClick={() => WebRtcController.toggleScreenShare().catch((err) => alert(err.message))}
          title="Ekran ulashish"
        >
          <span>🖥</span>
          <small>Ekran</small>
        </button>

        <button
          className="call-icon-btn"
          onClick={() => SocketController.activateWssAudioRelay()}
          title="WSS Audio (VPN)"
        >
          <span>🛡</span>
          <small>WSS</small>
        </button>

        <button
          className={`call-icon-btn ${call.onHold ? 'active' : ''}`}
          onClick={() => SocketController.toggleHold()}
          title={call.onHold ? 'Davom etish' : 'Kutish'}
        >
          <span>{call.onHold ? '▶' : '⏸'}</span>
          <small>{call.onHold ? 'Davom' : 'Hold'}</small>
        </button>

        <button
          className="call-icon-btn"
          onClick={() => SocketController.restartIce()}
          title="ICE qayta ulash"
        >
          <span>🔄</span>
          <small>ICE</small>
        </button>

        <button
          className="call-icon-btn hangup"
          onClick={() => SocketController.hangupActiveCall()}
          title="Yakunlash"
        >
          <span>📵</span>
          <small>Tugatish</small>
        </button>
      </div>
    </div>
  );
};
