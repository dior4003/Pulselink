import React, { useEffect, useRef } from 'react';
import { useSelector } from 'react-redux';
import { RootState } from '../../store/store';
import { QualityMode } from '../../store/slices/callSlice';
import { SocketController } from '../../controllers/SocketController';
import { WebRtcController } from '../../controllers/WebRtcController';
import { UserAvatar } from '../components/UserAvatar';

export const CallScreen: React.FC = () => {
  const call = useSelector((s: RootState) => s.call);
  const localRef = useRef<HTMLVideoElement | null>(null);
  const remoteRef = useRef<HTMLVideoElement | null>(null);
  const remoteAudioRef = useRef<HTMLAudioElement | null>(null);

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
      <div
        style={{
          padding: '12px 18px',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          background: 'rgba(15, 23, 42, 0.85)',
        }}
      >
        <div>
          <div style={{ fontWeight: 700, fontSize: 16 }}>{peer.displayName}</div>
          <div style={{ fontSize: 12, color: '#94a3b8' }}>
            {callType === 'video' ? 'Video' : 'Audio'} • {call.connectionState}
            {call.rttMs !== null && ` • ${call.rttMs} ms`}
            {call.onHold && ' • KUTISHDA (Hold)'}
            {call.peerOnHold && ' • Suhbatdosh kutishda'}
          </div>
        </div>
        <div style={{ display: 'flex', gap: 6 }}>
          {(['HD', 'SD', 'LOW'] as QualityMode[]).map((q) => (
            <button
              key={q}
              className={`btn btn-sm ${call.quality === q ? 'btn-primary' : 'btn-secondary'}`}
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
            <UserAvatar name={peer.displayName} color={peer.avatarColor} size={110} />
            <div style={{ marginTop: 14, fontSize: 20, fontWeight: 700 }}>{peer.displayName}</div>
            <div style={{ color: '#94a3b8', marginTop: 4 }}>{call.connectionState}</div>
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

      <div className="call-controls">
        <button
          className={`btn ${call.micMuted ? 'btn-danger' : 'btn-secondary'}`}
          onClick={() => WebRtcController.toggleMic()}
        >
          {call.micMuted ? '🔇 Mikrofon o‘chiq' : '🎤 Mikrofon'}
        </button>
        {callType === 'video' && (
          <button
            className={`btn ${call.cameraOff ? 'btn-danger' : 'btn-secondary'}`}
            onClick={() => WebRtcController.toggleCamera()}
          >
            {call.cameraOff ? '📷 Kamera o‘chiq' : '📹 Kamera'}
          </button>
        )}
        <button
          className={`btn ${call.screenSharing ? 'btn-primary' : 'btn-secondary'}`}
          onClick={() => WebRtcController.toggleScreenShare().catch((err) => alert(err.message))}
        >
          {call.screenSharing ? '🖥 Ulashish to‘xtatish' : '🖥 Ekran ulashish'}
        </button>
        <button
          className={`btn ${call.onHold ? 'btn-primary' : 'btn-secondary'}`}
          onClick={() => SocketController.toggleHold()}
        >
          {call.onHold ? '▶ Davom etish' : '⏸ Kutish (Hold)'}
        </button>
        <button
          className="btn btn-secondary"
          onClick={() => SocketController.restartIce()}
        >
          🔄 ICE Restart
        </button>
        <button
          className="btn btn-danger"
          onClick={() => SocketController.hangupActiveCall()}
        >
          📵 Yakunlash
        </button>
      </div>
    </div>
  );
};
