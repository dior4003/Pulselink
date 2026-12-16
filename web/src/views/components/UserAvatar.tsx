import React from 'react';
import { ApiController } from '../../controllers/ApiController';

interface Props {
  name: string;
  color?: string;
  avatarUrl?: string | null;
  online?: boolean;
  size?: number;
}

export const UserAvatar: React.FC<Props> = ({
  name,
  color = '#3b82f6',
  avatarUrl,
  online,
  size = 42,
}) => {
  const initials = (name || '?')
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() || '')
    .join('');

  const resolved = ApiController.resolveMediaUrl(avatarUrl);

  return (
    <div style={{ position: 'relative', width: size, height: size, flexShrink: 0 }}>
      {resolved ? (
        <img
          src={resolved}
          alt={name}
          style={{
            width: size,
            height: size,
            borderRadius: '50%',
            objectFit: 'cover',
          }}
        />
      ) : (
        <div
          style={{
            width: size,
            height: size,
            borderRadius: '50%',
            background: color,
            color: '#fff',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            fontWeight: 700,
            fontSize: Math.round(size * 0.38),
          }}
        >
          {initials}
        </div>
      )}
      {online !== undefined && (
        <span
          style={{
            position: 'absolute',
            right: 0,
            bottom: 0,
            width: Math.max(10, Math.round(size * 0.26)),
            height: Math.max(10, Math.round(size * 0.26)),
            borderRadius: '50%',
            background: online ? '#22c55e' : '#64748b',
            border: '2px solid var(--surface)',
          }}
        />
      )}
    </div>
  );
};
