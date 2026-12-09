const express = require('express');
const { authRequired } = require('../auth');
const { userById, updatePublicKey } = require('../db');

const router = express.Router();
router.use(authRequired);

// PUT /api/keys/me  { publicKey: "base64..." }
router.put('/keys/me', (req, res) => {
  const { publicKey } = req.body || {};
  if (!publicKey) return res.status(400).json({ error: 'publicKey required' });
  updatePublicKey.run(publicKey, req.userId);
  res.json({ ok: true });
});

// GET /api/keys/:userId
router.get('/keys/:userId', (req, res) => {
  const u = userById.get(Number(req.params.userId));
  if (!u) return res.status(404).json({ error: 'Not found' });
  res.json({ userId: u.id, publicKey: u.public_key || null });
});

// POST /api/chats/:id/encrypted { enabled: bool }
router.post('/chats/:id/encrypted', (req, res) => {
  const chatId = Number(req.params.id);
  const { enabled } = req.body || {};
  const { memberOf, setEncryptedChat } = require('../db');
  if (!memberOf.get(chatId, req.userId)) return res.status(403).json({ error: 'Not a member' });
  setEncryptedChat.run(enabled ? 1 : 0, chatId);
  req.app.locals.io.to(`chat:${chatId}`).emit('chat:encrypted', { chatId, enabled: !!enabled });
  res.json({ ok: true, enabled: !!enabled });
});

module.exports = router;
