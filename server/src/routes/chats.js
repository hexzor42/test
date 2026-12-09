const express = require('express');
const { authRequired } = require('../auth');
const {
  chatList, chatDetail, insertChat, addMember, findDirectChat,
  memberOf, membersOf, now, chatById
} = require('../db');

const router = express.Router();
router.use(authRequired);

// GET /api/chats
router.get('/chats', (req, res) => {
  const online = new Set(req.app.locals.onlineUsers.keys());
  res.json(chatList(req.userId, online));
});

// GET /api/chats/:id
router.get('/chats/:id', (req, res) => {
  const id = Number(req.params.id);
  if (!memberOf.get(id, req.userId)) return res.status(403).json({ error: 'Not a member' });
  const detail = chatDetail(id, new Set(req.app.locals.onlineUsers.keys()));
  res.json(detail);
});

// POST /api/chats/direct  { userId }
router.post('/chats/direct', (req, res) => {
  const otherId = Number(req.body?.userId);
  if (!otherId || otherId === req.userId) return res.status(400).json({ error: 'Bad userId' });
  const existing = findDirectChat.get(req.userId, otherId);
  if (existing) return res.json({ id: existing.id });
  const r = insertChat.run('direct', null, null, req.userId, 0, now());
  const chatId = r.lastInsertRowid;
  addMember.run(chatId, req.userId, 'owner');
  addMember.run(chatId, otherId, 'member');
  for (const uid of [req.userId, otherId]) req.app.locals.io.to(`user:${uid}`).emit('chat:updated', { chatId });
  res.status(201).json({ id: chatId });
});

// POST /api/chats/group  { title, memberIds: number[] }
// POST /api/channels      { title }
function createChat(type, req, res) {
  const { title, memberIds } = req.body || {};
  if (!title || title.trim().length < 2) return res.status(400).json({ error: 'Title required' });
  const r = insertChat.run(type, title.trim(), null, req.userId, 0, now());
  const chatId = r.lastInsertRowid;
  addMember.run(chatId, req.userId, 'owner');
  for (const mid of (memberIds || [])) addMember.run(chatId, Number(mid), 'member');
  // broadcast
  const members = membersOf.all(chatId);
  for (const m of members) req.app.locals.io.to(`user:${m.id}`).emit('chat:updated', { chatId });
  res.status(201).json({ id: chatId });
}
router.post('/chats/group', (req, res) => createChat('group', req, res));
router.post('/chats/channel', (req, res) => createChat('channel', req, res));

// POST /api/chats/:id/members  { userId }
router.post('/chats/:id/members', (req, res) => {
  const chatId = Number(req.params.id);
  const userId = Number(req.body?.userId);
  if (!memberOf.get(chatId, req.userId)) return res.status(403).json({ error: 'Not a member' });
  if (!userId) return res.status(400).json({ error: 'userId required' });
  addMember.run(chatId, userId, 'member');
  req.app.locals.io.to(`chat:${chatId}`).emit('chat:member_added', { chatId, userId });
  res.json({ ok: true });
});

module.exports = router;
