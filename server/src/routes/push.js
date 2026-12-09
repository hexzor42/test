const express = require('express');
const { authRequired } = require('../auth');
const { upsertPushToken, now, db } = require('../db');

const router = express.Router();

// POST /api/push/token { token }
router.post('/push/token', authRequired, (req, res) => {
  const { token } = req.body || {};
  if (!token) return res.status(400).json({ error: 'token required' });
  upsertPushToken.run(req.userId, token, now());
  res.json({ ok: true });
});

// DELETE /api/push/token { token }
router.delete('/push/token', authRequired, (req, res) => {
  const { token } = req.body || {};
  if (token) db.prepare('DELETE FROM push_tokens WHERE token = ? AND user_id = ?').run(token, req.userId);
  res.json({ ok: true });
});

module.exports = router;
