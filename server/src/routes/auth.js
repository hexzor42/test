const express = require('express');
const bcrypt = require('bcryptjs');
const { sign, authRequired } = require('../auth');
const { userByUsername, userByEmail, insertUser, userById, publicUser, now } = require('../db');

const router = express.Router();

function isValidEmail(e){ return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(e||''); }

// POST /api/auth/register { username, displayName, email?, password }
router.post('/register', (req, res) => {
  const { username, displayName, email, password } = req.body || {};
  if (!username || !displayName || !password)
    return res.status(400).json({ error: 'username, displayName, password required' });
  if (username.length < 3 || password.length < 6)
    return res.status(400).json({ error: 'username≥3, password≥6' });
  if (email && !isValidEmail(email))
    return res.status(400).json({ error: 'Некорректный email' });
  if (userByUsername.get(username))
    return res.status(409).json({ error: 'Username already taken' });
  if (email && userByEmail.get(email.toLowerCase()))
    return res.status(409).json({ error: 'Email уже зарегистрирован' });

  const hash = bcrypt.hashSync(password, 10);
  const normalizedEmail = email ? email.toLowerCase().trim() : null;
  const r = insertUser.run(username, displayName, normalizedEmail, hash, now());
  const user = userById.get(r.lastInsertRowid);
  res.json({ token: sign(user.id), user: publicUser(user) });
});

// POST /api/auth/login { username|email, password } — поддержка email
router.post('/login', (req, res) => {
  const { username, email, login, password } = req.body || {};
  const identifier = username || email || login; // login = универсальное поле
  if (!identifier || !password)
    return res.status(400).json({ error: 'Укажите email/username и пароль' });
  let u = null;
  if (isValidEmail(identifier)) {
    u = userByEmail.get(identifier.toLowerCase());
  } else {
    u = userByUsername.get(identifier);
    // fallback: поиск по email если username не найден
    if (!u) u = userByEmail.get(identifier.toLowerCase());
  }
  if (!u || !bcrypt.compareSync(password, u.password_hash))
    return res.status(401).json({ error: 'Неверный логин или пароль' });
  res.json({ token: sign(u.id), user: publicUser(u) });
});

// GET /api/auth/me
router.get('/me', authRequired, (req, res) => {
  const u = userById.get(req.userId);
  const onlineSet = new Set(req.app.locals.onlineUsers.keys());
  res.json(publicUser(u, onlineSet));
});

module.exports = router;
