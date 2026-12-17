import React from 'react';

interface LoadingScreenProps {
  statusText?: string;
}

export const LoadingScreen: React.FC<LoadingScreenProps> = ({
  statusText = 'Hisobingiz tekshirilmoqda...',
}) => {
  return (
    <div className="pl-loading-page">
      <div className="pl-loading-bg-orb pl-loading-orb-1" />
      <div className="pl-loading-bg-orb pl-loading-orb-2" />

      <div className="pl-loading-center">
        <div className="pl-radar">
          <span className="pl-radar-ring pl-ring-1" />
          <span className="pl-radar-ring pl-ring-2" />
          <span className="pl-radar-ring pl-ring-3" />
          <div className="pl-radar-core">
            <svg width="36" height="36" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path
                d="M12 2L4 6v6c0 5 3.4 9.7 8 11 4.6-1.3 8-6 8-11V6l-8-4z"
                fill="rgba(255,255,255,0.16)"
                stroke="#ffffff"
                strokeWidth="1.6"
                strokeLinejoin="round"
              />
              <path
                d="M6.5 12h2.4l1.6-3.2 2.2 6.4 1.7-3.2h3.1"
                stroke="#22d3ee"
                strokeWidth="2"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </svg>
          </div>
        </div>

        <h1 className="pl-loading-title">PulseLink</h1>
        <p className="pl-loading-sub">{statusText}</p>
        <div className="pl-loading-dots" aria-hidden="true">
          <span />
          <span />
          <span />
        </div>
      </div>
    </div>
  );
};
