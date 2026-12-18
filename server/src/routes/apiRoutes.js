const express = require('express');
const { AuthController } = require('../controllers/AuthController');
const { UserController } = require('../controllers/UserController');
const { ChatController } = require('../controllers/ChatController');
const { MediaController } = require('../controllers/MediaController');
const { FriendController } = require('../controllers/FriendController');
const { ModeratorController } = require('../controllers/ModeratorController');
const { authMiddleware } = require('../middleware/authMiddleware');
const { moderatorMiddleware } = require('../middleware/moderatorMiddleware');
const { authRateLimit } = require('../middleware/rateLimitMiddleware');

const pkg = require('../../package.json');
const router = express.Router();

function getIceServers() {
  const servers = [
    { urls: 'stun:stun.l.google.com:19302' },
    { urls: 'stun:stun1.l.google.com:19302' },
  ];
  const seen = new Set(servers.map((s) => s.urls));
  const addTurn = (url) => {
    const clean = String(url || '').trim();
    if (!clean || seen.has(clean)) return;
    seen.add(clean);
    const turn = { urls: clean };
    if (process.env.TURN_USERNAME) turn.username = process.env.TURN_USERNAME;
    if (process.env.TURN_CREDENTIAL) turn.credential = process.env.TURN_CREDENTIAL;
    servers.push(turn);
  };
  if (process.env.TURN_URL) {
    const urls = process.env.TURN_URL.split(',').map((u) => u.trim()).filter(Boolean);
    const meteredUrl = urls.find((u) => u.toLowerCase().includes('relay.metered.ca'));
    if (meteredUrl) {
      const host = meteredUrl.replace(/^turns?:/i, '').split(':')[0].split('?')[0];
      // VPN-resilient 3-transport set: UDP/80, TCP/80, and TLS/443 (works across V2Ray, WireGuard, OpenVPN, CGNAT)
      addTurn(`turn:${host}:80`);
      addTurn(`turn:${host}:80?transport=tcp`);
      addTurn(`turns:${host}:443?transport=tcp`);
    } else {
      urls.forEach((url) => addTurn(url));
    }
  }
  return servers;
}

router.get('/health', (_req, res) => {
  res.json({ ok: true, service: 'PulseLink MVC Server', version: pkg.version, database: 'MySQL/MariaDB' });
});

router.get('/config', (_req, res) => {
  res.json({
    version: pkg.version,
    webVersion: pkg.version,
    minAndroidVersion: process.env.MIN_ANDROID_VERSION || pkg.version,
    latestApkUrl:
      process.env.LATEST_APK_URL ||
      `https://github.com/dior4003/Pulselink/releases/download/v${pkg.version}/pulselink-${pkg.version}.apk`,
    googleClientId: process.env.GOOGLE_CLIENT_ID || '',
    database: 'MySQL/MariaDB',
  });
});

// Authenticated ICE/TURN server endpoint (prevents leaking TURN credentials publicly)
router.get('/ice-servers', authMiddleware, (_req, res) => {
  res.json({ iceServers: getIceServers() });
});

// Auth routes (Email, Phone, Google, Password Reset)
router.post('/auth/register', authRateLimit, AuthController.register);
router.post('/auth/login', authRateLimit, AuthController.login);
router.post('/auth/google', authRateLimit, AuthController.googleLogin);
router.post('/auth/forgot-password', authRateLimit, AuthController.forgotPassword);
router.post('/auth/reset-password', authRateLimit, AuthController.resetPassword);

// User & Public Profile / Invite Link routes
router.get('/me', authMiddleware, UserController.getMe);
router.put('/me', authMiddleware, UserController.updateMe);
router.get('/users', authMiddleware, UserController.listUsers);
router.get('/u/:username', FriendController.publicProfileByUsername);
router.get('/invite/:code', FriendController.lookupInvite);

// Friends routes
router.get('/friends', authMiddleware, FriendController.list);
router.post('/friends/request', authMiddleware, FriendController.sendRequest);
router.post('/friends/:id/accept', authMiddleware, FriendController.accept);
router.delete('/friends/:peerId', authMiddleware, FriendController.remove);

// Chat, Search & Call routes
router.get('/chats', authMiddleware, ChatController.listChats);
router.get('/chats/search', authMiddleware, ChatController.searchMessages);
router.get('/chats/:peerId/messages', authMiddleware, ChatController.getMessages);
router.patch('/messages/:id', authMiddleware, ChatController.editMessage);
router.delete('/messages/:id', authMiddleware, ChatController.deleteMessage);
router.post('/messages/:id/react', authMiddleware, ChatController.reactMessage);
router.get('/calls', authMiddleware, ChatController.listCalls);

// Reports & Media
router.post('/reports', authMiddleware, ModeratorController.submitReport);
router.post('/media', authMiddleware, MediaController.upload);

// Hidden Separate Moderator Auth & Expanded Moderation routes
router.post('/mod/login', authRateLimit, ModeratorController.login);
router.get('/mod/stats', moderatorMiddleware, ModeratorController.stats);
router.get('/mod/users', moderatorMiddleware, ModeratorController.listUsers);
router.post('/mod/users/:id/ban', moderatorMiddleware, ModeratorController.toggleBan);
router.post('/mod/users/:id/mute', moderatorMiddleware, ModeratorController.muteUser);
router.post('/mod/users/:id/warn', moderatorMiddleware, ModeratorController.warnUser);
router.post('/mod/users/:id/role', moderatorMiddleware, ModeratorController.setRole);
router.get('/mod/messages', moderatorMiddleware, ModeratorController.listMessages);
router.delete('/mod/messages/:id', moderatorMiddleware, ModeratorController.deleteMessage);
router.get('/mod/calls', moderatorMiddleware, ModeratorController.listActiveCalls);
router.post('/mod/calls/:id/terminate', moderatorMiddleware, ModeratorController.terminateCall);
router.post('/mod/broadcast', moderatorMiddleware, ModeratorController.broadcast);
router.get('/mod/reports', moderatorMiddleware, ModeratorController.listReports);
router.post('/mod/reports/:id/resolve', moderatorMiddleware, ModeratorController.resolveReport);
router.get('/mod/logs', moderatorMiddleware, ModeratorController.listLogs);

module.exports = router;
