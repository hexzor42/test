const Database = require('better-sqlite3');
const path = require('path');

const db = new Database(path.join(__dirname, '..', 'data.db'));
db.pragma('journal_mode = WAL');
db.pragma('foreign_keys = ON');

db.exec(`
CREATE TABLE IF NOT EXISTS users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  username TEXT UNIQUE NOT NULL,
  display_name TEXT NOT NULL,
  password_hash TEXT NOT NULL,
  avatar_url TEXT,
  public_key TEXT,
  last_seen INTEGER,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS chats (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  type TEXT NOT NULL CHECK (type IN ('direct', 'group', 'channel')),
  title TEXT,
  avatar_url TEXT,
  owner_id INTEGER NOT NULL REFERENCES users(id),
  is_encrypted INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS chat_members (
  chat_id INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  role TEXT NOT NULL DEFAULT 'member',
  last_read_at INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (chat_id, user_id)
);

CREATE TABLE IF NOT EXISTS messages (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  chat_id INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  sender_id INTEGER NOT NULL REFERENCES users(id),
  type TEXT NOT NULL DEFAULT 'text',
  text TEXT,
  file_url TEXT,
  duration INTEGER,
  reply_to INTEGER REFERENCES messages(id),
  forward_from INTEGER REFERENCES messages(id),
  is_encrypted INTEGER NOT NULL DEFAULT 0,
  edited_at INTEGER,
  deleted INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS reactions (
  message_id INTEGER NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  emoji TEXT NOT NULL,
  PRIMARY KEY (message_id, user_id, emoji)
);

CREATE TABLE IF NOT EXISTS push_tokens (
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  PRIMARY KEY (user_id, token)
);

CREATE TABLE IF NOT EXISTS pinned_messages (
  chat_id INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  message_id INTEGER NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
  pinned_by INTEGER NOT NULL REFERENCES users(id),
  pinned_at INTEGER NOT NULL,
  PRIMARY KEY (chat_id, message_id)
);

CREATE TABLE IF NOT EXISTS poll_options (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  message_id INTEGER NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
  text TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS poll_votes (
  option_id INTEGER NOT NULL REFERENCES poll_options(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  PRIMARY KEY (option_id, user_id)
);

CREATE TABLE IF NOT EXISTS stories (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  file_url TEXT NOT NULL,
  type TEXT NOT NULL DEFAULT 'image',
  caption TEXT,
  views INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS story_views (
  story_id INTEGER NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
  viewer_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  viewed_at INTEGER NOT NULL,
  PRIMARY KEY (story_id, viewer_id)
);

CREATE TABLE IF NOT EXISTS folders (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  owner_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  title TEXT NOT NULL,
  icon TEXT NOT NULL DEFAULT '📁',
  created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS folder_chats (
  folder_id INTEGER NOT NULL REFERENCES folders(id) ON DELETE CASCADE,
  chat_id INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  PRIMARY KEY (folder_id, chat_id)
);

CREATE TABLE IF NOT EXISTS bots (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  owner_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  username TEXT UNIQUE NOT NULL,
  display_name TEXT NOT NULL,
  description TEXT,
  token TEXT UNIQUE NOT NULL,
  webhook_url TEXT,
  created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS bot_commands (
  bot_id INTEGER NOT NULL REFERENCES bots(id) ON DELETE CASCADE,
  command TEXT NOT NULL,
  description TEXT NOT NULL,
  PRIMARY KEY (bot_id, command)
);

CREATE TABLE IF NOT EXISTS calls (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  chat_id INTEGER REFERENCES chats(id) ON DELETE SET NULL,
  caller_id INTEGER NOT NULL REFERENCES users(id),
  callee_id INTEGER NOT NULL REFERENCES users(id),
  type TEXT NOT NULL DEFAULT 'voice',
  status TEXT NOT NULL DEFAULT 'ringing',
  started_at INTEGER NOT NULL,
  ended_at INTEGER,
  duration INTEGER
);

-- 3.0: Stories ответы
CREATE TABLE IF NOT EXISTS story_replies (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  story_id INTEGER NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  text TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS story_reactions (
  story_id INTEGER NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  emoji TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  PRIMARY KEY (story_id, user_id)
);

-- 3.0: Bot inline-кнопки и callback
CREATE TABLE IF NOT EXISTS messages_meta (
  message_id INTEGER PRIMARY KEY REFERENCES messages(id) ON DELETE CASCADE,
  reply_markup TEXT,
  is_bot_message INTEGER NOT NULL DEFAULT 0,
  bot_id INTEGER REFERENCES bots(id) ON DELETE SET NULL
);
CREATE TABLE IF NOT EXISTS bot_callback_queries (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  bot_id INTEGER NOT NULL REFERENCES bots(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id),
  message_id INTEGER NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
  data TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

-- 3.0: Group calls SFU
CREATE TABLE IF NOT EXISTS sfu_rooms (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  chat_id INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  title TEXT,
  created_by INTEGER NOT NULL REFERENCES users(id),
  status TEXT NOT NULL DEFAULT 'active',
  created_at INTEGER NOT NULL,
  ended_at INTEGER
);
CREATE TABLE IF NOT EXISTS sfu_participants (
  room_id INTEGER NOT NULL REFERENCES sfu_rooms(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  is_muted INTEGER NOT NULL DEFAULT 0,
  is_video_on INTEGER NOT NULL DEFAULT 0,
  is_screen_share INTEGER NOT NULL DEFAULT 0,
  role TEXT NOT NULL DEFAULT 'member',
  joined_at INTEGER NOT NULL,
  PRIMARY KEY (room_id, user_id)
);
`);

// миграция для старых БД — добавим колонки если их нет
try { db.exec(`ALTER TABLE messages ADD COLUMN edited_at INTEGER`); } catch {}
try { db.exec(`ALTER TABLE messages ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0`); } catch {}
try { db.exec(`ALTER TABLE messages ADD COLUMN forward_from INTEGER REFERENCES messages(id)`); } catch {}
try { db.exec(`ALTER TABLE messages ADD COLUMN is_encrypted INTEGER NOT NULL DEFAULT 0`); } catch {}
try { db.exec(`ALTER TABLE chats ADD COLUMN is_encrypted INTEGER NOT NULL DEFAULT 0`); } catch {}
try { db.exec(`ALTER TABLE users ADD COLUMN public_key TEXT`); } catch {}

const now = () => Date.now();

// ---------------- users ----------------
const insertUser = db.prepare('INSERT INTO users (username, display_name, password_hash, created_at) VALUES (?, ?, ?, ?)');
const userByUsername = db.prepare('SELECT * FROM users WHERE username = ?');
const userById = db.prepare('SELECT * FROM users WHERE id = ?');
const updateProfile = db.prepare('UPDATE users SET display_name = ?, avatar_url = ? WHERE id = ?');
const updatePublicKey = db.prepare('UPDATE users SET public_key = ? WHERE id = ?');
const updateLastSeen = db.prepare('UPDATE users SET last_seen = ? WHERE id = ?');
const searchUsers = db.prepare(`
  SELECT id, username, display_name, avatar_url, last_seen, public_key
  FROM users WHERE id != ? AND (username LIKE ? OR display_name LIKE ?)
  ORDER BY display_name LIMIT 20
`);
function publicUser(row, onlineSet) {
  if (!row) return null;
  return {
    id: row.id, username: row.username, displayName: row.display_name,
    avatarUrl: row.avatar_url || null, lastSeen: row.last_seen || null,
    publicKey: row.public_key || null,
    online: onlineSet ? onlineSet.has(row.id) : false,
  };
}

// ---------------- chats ----------------
const insertChat = db.prepare('INSERT INTO chats (type, title, avatar_url, owner_id, is_encrypted, created_at) VALUES (?, ?, ?, ?, ?, ?)');
const addMember = db.prepare('INSERT OR IGNORE INTO chat_members (chat_id, user_id, role) VALUES (?, ?, ?)');
const chatById = db.prepare('SELECT * FROM chats WHERE id = ?');
const memberOf = db.prepare('SELECT * FROM chat_members WHERE chat_id = ? AND user_id = ?');
const membersOf = db.prepare(`SELECT u.id, u.username, u.display_name, u.avatar_url, u.last_seen, u.public_key, cm.role FROM chat_members cm JOIN users u ON u.id = cm.user_id WHERE cm.chat_id = ?`);
const findDirectChat = db.prepare(`SELECT c.id FROM chats c JOIN chat_members m1 ON m1.chat_id = c.id AND m1.user_id = ? JOIN chat_members m2 ON m2.chat_id = c.id AND m2.user_id = ? WHERE c.type = 'direct' LIMIT 1`);
const setEncryptedChat = db.prepare('UPDATE chats SET is_encrypted = ? WHERE id = ?');
const chatListRows = db.prepare(`
  SELECT c.id, c.type, c.title, c.avatar_url, c.owner_id, c.is_encrypted, c.created_at,
    (SELECT text FROM messages m WHERE m.chat_id = c.id AND m.deleted = 0 ORDER BY m.id DESC LIMIT 1) AS last_text,
    (SELECT type FROM messages m WHERE m.chat_id = c.id AND m.deleted = 0 ORDER BY m.id DESC LIMIT 1) AS last_type,
    (SELECT created_at FROM messages m WHERE m.chat_id = c.id ORDER BY m.id DESC LIMIT 1) AS last_at,
    (SELECT COUNT(*) FROM messages m WHERE m.chat_id = c.id AND m.id > cm.last_read_at AND m.sender_id != ? AND m.deleted = 0) AS unread,
    (SELECT COUNT(*) FROM pinned_messages pm WHERE pm.chat_id = c.id) AS pinned_count
  FROM chats c JOIN chat_members cm ON cm.chat_id = c.id AND cm.user_id = ?
  ORDER BY COALESCE(last_at, c.created_at) DESC
`);
const setLastRead = db.prepare('UPDATE chat_members SET last_read_at = MAX(last_read_at, ?) WHERE chat_id = ? AND user_id = ?');

function chatList(userId, onlineSet) {
  const rows = chatListRows.all(userId, userId);
  return rows.map((r) => {
    let title = r.title; let otherUser = null;
    if (r.type === 'direct') {
      const other = membersOf.all(r.id).find((m) => m.id !== userId);
      if (other) { title = other.display_name; otherUser = publicUser(other, onlineSet); }
    }
    return {
      id: r.id, type: r.type, title, avatarUrl: r.avatar_url || null,
      isEncrypted: !!r.is_encrypted, lastText: r.last_text || null, lastType: r.last_type || null,
      lastAt: r.last_at || r.created_at, unread: r.unread, pinnedCount: r.pinned_count, otherUser,
    };
  });
}
function chatDetail(chatId, onlineSet) {
  const c = chatById.get(chatId);
  if (!c) return null;
  const members = membersOf.all(chatId).map((m) => ({ ...publicUser(m, onlineSet), role: m.role }));
  const pinned = db.prepare('SELECT message_id FROM pinned_messages WHERE chat_id = ? ORDER BY pinned_at DESC').all(chatId).map(r=>r.message_id);
  return {
    id: c.id, type: c.type, title: c.title, avatarUrl: c.avatar_url || null,
    ownerId: c.owner_id, isEncrypted: !!c.is_encrypted, createdAt: c.created_at, members, pinnedMessageIds: pinned,
  };
}

// ---------------- messages ----------------
const insertMessage = db.prepare(`INSERT INTO messages (chat_id, sender_id, type, text, file_url, duration, reply_to, forward_from, is_encrypted, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`);
const messageById = db.prepare('SELECT * FROM messages WHERE id = ?');
const messagesPage = db.prepare(`SELECT * FROM messages WHERE chat_id = ? AND (? IS NULL OR id < ?) ORDER BY id DESC LIMIT ?`);
const reactionsForChat = db.prepare(`SELECT r.message_id, r.emoji, r.user_id FROM reactions r JOIN messages m ON m.id = r.message_id WHERE m.chat_id = ?`);
const getPinForMessage = db.prepare('SELECT 1 FROM pinned_messages WHERE chat_id = ? AND message_id = ?');

function withReactions(rows, viewerId) {
  if (rows.length === 0) return [];
  const byMsg = new Map();
  for (const r of reactionsForChat.all(rows[0].chat_id)) {
    if (!byMsg.has(r.message_id)) byMsg.set(r.message_id, new Map());
    const em = byMsg.get(r.message_id);
    if (!em.has(r.emoji)) em.set(r.emoji, { emoji: r.emoji, count: 0, mine: false });
    const entry = em.get(r.emoji);
    entry.count += 1;
    if (r.user_id === viewerId) entry.mine = true;
  }
  return rows.map((m) => ({
    id: m.id, chatId: m.chat_id, senderId: m.sender_id, type: m.type,
    text: m.deleted ? null : m.text, fileUrl: m.deleted ? null : m.file_url,
    duration: m.duration, replyTo: m.reply_to, forwardFrom: m.forward_from || null,
    isEncrypted: !!m.is_encrypted, editedAt: m.edited_at || null, deleted: !!m.deleted,
    isPinned: !!getPinForMessage.get(m.chat_id, m.id),
    createdAt: m.created_at,
    reactions: [...(byMsg.get(m.id)?.values() || [])],
  }));
}
function getMessages(chatId, viewerId, limit = 50, before = null) {
  const rows = messagesPage.all(chatId, before, before, limit).reverse();
  return withReactions(rows, viewerId);
}
function addMessage({ chatId, senderId, type = 'text', text = null, fileUrl = null, duration = null, replyTo = null, forwardFrom = null, isEncrypted = false }) {
  const info = insertMessage.run(chatId, senderId, type, text, fileUrl, duration, replyTo, forwardFrom, isEncrypted ? 1 : 0, now());
  return withReactions([messageById.get(info.lastInsertRowid)], senderId)[0];
}
const hasReaction = db.prepare('SELECT 1 FROM reactions WHERE message_id = ? AND user_id = ? AND emoji = ?');
const insertReaction = db.prepare('INSERT INTO reactions (message_id, user_id, emoji) VALUES (?, ?, ?)');
const deleteReaction = db.prepare('DELETE FROM reactions WHERE message_id = ? AND user_id = ? AND emoji = ?');
function toggleReaction(messageId, userId, emoji) {
  if (hasReaction.get(messageId, userId, emoji)) deleteReaction.run(messageId, userId, emoji);
  else insertReaction.run(messageId, userId, emoji);
  return withReactions([messageById.get(messageId)], userId)[0];
}
const updateMessageText = db.prepare('UPDATE messages SET text = ?, edited_at = ? WHERE id = ?');
function editMessage(messageId, newText) {
  updateMessageText.run(newText, now(), messageId);
  const m = messageById.get(messageId);
  return withReactions([m], m.sender_id)[0];
}
const softDelete = db.prepare('UPDATE messages SET deleted = 1, text = NULL, file_url = NULL WHERE id = ?');
function deleteMessage(messageId) {
  softDelete.run(messageId);
  const m = messageById.get(messageId);
  return withReactions([m], m.sender_id)[0];
}
const pinStmt = db.prepare('INSERT OR IGNORE INTO pinned_messages (chat_id, message_id, pinned_by, pinned_at) VALUES (?, ?, ?, ?)');
const unpinStmt = db.prepare('DELETE FROM pinned_messages WHERE chat_id = ? AND message_id = ?');
function togglePin(chatId, messageId, userId) {
  if (getPinForMessage.get(chatId, messageId)) { unpinStmt.run(chatId, messageId); return false; }
  else { pinStmt.run(chatId, messageId, userId, now()); return true; }
}
const searchInChat = db.prepare(`SELECT * FROM messages WHERE chat_id = ? AND deleted = 0 AND (text LIKE ? OR file_url LIKE ?) ORDER BY id DESC LIMIT ?`);
function searchMessages(chatId, q, viewerId, limit=50) {
  const like = `%${q}%`;
  const rows = searchInChat.all(chatId, like, like, limit).reverse();
  return withReactions(rows, viewerId);
}

// poll helpers
const insertPollOption = db.prepare('INSERT INTO poll_options (message_id, text) VALUES (?, ?)');
const votesForMessage = db.prepare(`SELECT po.id as optionId, po.text, COUNT(pv.user_id) as votes, GROUP_CONCAT(pv.user_id) as voters FROM poll_options po LEFT JOIN poll_votes pv ON pv.option_id = po.id WHERE po.message_id = ? GROUP BY po.id`);
const addVote = db.prepare('INSERT OR IGNORE INTO poll_votes (option_id, user_id) VALUES (?, ?)');
const removeVotesForUser = db.prepare('DELETE FROM poll_votes WHERE option_id IN (SELECT id FROM poll_options WHERE message_id = ?) AND user_id = ?');

// stories
const insertStory = db.prepare('INSERT INTO stories (user_id, file_url, type, caption, created_at, expires_at) VALUES (?, ?, ?, ?, ?, ?)');
const storyById = db.prepare('SELECT * FROM stories WHERE id = ?');
const storiesFeed = db.prepare(`SELECT s.*, u.username, u.display_name, u.avatar_url FROM stories s JOIN users u ON u.id = s.user_id WHERE s.expires_at > ? ORDER BY s.created_at DESC LIMIT 50`);
const storiesByUser = db.prepare('SELECT * FROM stories WHERE user_id = ? AND expires_at > ? ORDER BY created_at DESC');
const viewStoryStmt = db.prepare('INSERT OR IGNORE INTO story_views (story_id, viewer_id, viewed_at) VALUES (?, ?, ?)');
const incStoryViews = db.prepare('UPDATE stories SET views = views + 1 WHERE id = ?');
const deleteExpiredStories = db.prepare('DELETE FROM stories WHERE expires_at <= ?');
setInterval(()=>{ try{ deleteExpiredStories.run(now()) } catch{} }, 60*1000);

// folders
const insertFolder = db.prepare('INSERT INTO folders (owner_id, title, icon, created_at) VALUES (?, ?, ?, ?)');
const foldersByOwner = db.prepare('SELECT * FROM folders WHERE owner_id = ? ORDER BY created_at ASC');
const folderById = db.prepare('SELECT * FROM folders WHERE id = ?');
const deleteFolderStmt = db.prepare('DELETE FROM folders WHERE id = ? AND owner_id = ?');
const addChatToFolder = db.prepare('INSERT OR IGNORE INTO folder_chats (folder_id, chat_id) VALUES (?, ?)');
const removeChatFromFolder = db.prepare('DELETE FROM folder_chats WHERE folder_id = ? AND chat_id = ?');
const chatsInFolder = db.prepare('SELECT chat_id FROM folder_chats WHERE folder_id = ?');
const foldersForChat = db.prepare('SELECT folder_id FROM folder_chats WHERE chat_id = ?');

// bots
const insertBot = db.prepare('INSERT INTO bots (owner_id, username, display_name, description, token, created_at) VALUES (?, ?, ?, ?, ?, ?)');
const botByToken = db.prepare('SELECT * FROM bots WHERE token = ?');
const botByUsername = db.prepare('SELECT * FROM bots WHERE username = ?');
const botById = db.prepare('SELECT * FROM bots WHERE id = ?');
const botsByOwner = db.prepare('SELECT * FROM bots WHERE owner_id = ?');
const updateBotWebhook = db.prepare('UPDATE bots SET webhook_url = ? WHERE id = ?');
const insertBotCommand = db.prepare('INSERT OR REPLACE INTO bot_commands (bot_id, command, description) VALUES (?, ?, ?)');
const botCommands = db.prepare('SELECT command, description FROM bot_commands WHERE bot_id = ?');

// calls
const insertCall = db.prepare('INSERT INTO calls (chat_id, caller_id, callee_id, type, status, started_at) VALUES (?, ?, ?, ?, ?, ?)');
const callById = db.prepare('SELECT * FROM calls WHERE id = ?');
const updateCallStatus = db.prepare('UPDATE calls SET status = ?, ended_at = ?, duration = ? WHERE id = ?');
const callsForUser = db.prepare('SELECT * FROM calls WHERE caller_id = ? OR callee_id = ? ORDER BY started_at DESC LIMIT 20');

// 3.0 stories replies
const insertStoryReply = db.prepare('INSERT INTO story_replies (story_id, user_id, text, created_at) VALUES (?, ?, ?, ?)');
const repliesForStory = db.prepare('SELECT r.*, u.username, u.display_name, u.avatar_url FROM story_replies r JOIN users u ON u.id = r.user_id WHERE r.story_id = ? ORDER BY r.created_at ASC');
const insertStoryReaction = db.prepare('INSERT OR REPLACE INTO story_reactions (story_id, user_id, emoji, created_at) VALUES (?, ?, ?, ?)');
const reactionsForStory = db.prepare('SELECT emoji, COUNT(*) as cnt FROM story_reactions WHERE story_id = ? GROUP BY emoji');
const storyReactionByUser = db.prepare('SELECT emoji FROM story_reactions WHERE story_id = ? AND user_id = ?');

// 3.0 bot inline
const setMessageMeta = db.prepare('INSERT OR REPLACE INTO messages_meta (message_id, reply_markup, is_bot_message, bot_id) VALUES (?, ?, ?, ?)');
const getMessageMeta = db.prepare('SELECT * FROM messages_meta WHERE message_id = ?');
const insertCallbackQuery = db.prepare('INSERT INTO bot_callback_queries (bot_id, message_id, user_id, data, created_at) VALUES (?, ?, ?, ?, ?)');
const callbacksForBot = db.prepare('SELECT * FROM bot_callback_queries WHERE bot_id = ? ORDER BY created_at DESC LIMIT 20');

// 3.0 SFU
const insertSfuRoom = db.prepare('INSERT INTO sfu_rooms (chat_id, title, created_by, status, created_at) VALUES (?, ?, ?, ?, ?)');
const sfuRoomById = db.prepare('SELECT * FROM sfu_rooms WHERE id = ?');
const sfuRoomsForChat = db.prepare('SELECT * FROM sfu_rooms WHERE chat_id = ? AND status = ? ORDER BY created_at DESC');
const updateSfuRoomStatus = db.prepare('UPDATE sfu_rooms SET status = ?, ended_at = ? WHERE id = ?');
const joinSfuRoom = db.prepare('INSERT OR REPLACE INTO sfu_participants (room_id, user_id, is_muted, is_video_on, joined_at) VALUES (?, ?, ?, ?, ?)');
const leaveSfuRoom = db.prepare('DELETE FROM sfu_participants WHERE room_id = ? AND user_id = ?');
const participantsForRoom = db.prepare('SELECT p.*, u.username, u.display_name, u.avatar_url FROM sfu_participants p JOIN users u ON u.id = p.user_id WHERE p.room_id = ?');
const isParticipant = db.prepare('SELECT 1 FROM sfu_participants WHERE room_id = ? AND user_id = ?');
const updateParticipantMedia = db.prepare('UPDATE sfu_participants SET is_muted = ?, is_video_on = ?, is_screen_share = ? WHERE room_id = ? AND user_id = ?');

// push tokens
const upsertPushToken = db.prepare('INSERT OR IGNORE INTO push_tokens (user_id, token, created_at) VALUES (?, ?, ?)');
const tokensForChat = db.prepare(`SELECT pt.token FROM push_tokens pt WHERE pt.user_id IN (SELECT user_id FROM chat_members WHERE chat_id = ? AND user_id != ?)`);
const deletePushToken = db.prepare('DELETE FROM push_tokens WHERE token = ?');

module.exports = {
  db, now, publicUser, userById, userByUsername, insertUser, updateProfile, updatePublicKey, updateLastSeen, searchUsers,
  insertChat, addMember, chatById, memberOf, membersOf, findDirectChat, chatList, chatDetail, setLastRead, setEncryptedChat,
  getMessages, addMessage, toggleReaction, messageById, editMessage, deleteMessage, togglePin, searchMessages,
  insertPollOption, votesForMessage, addVote, removeVotesForUser,
  insertStory, storyById, storiesFeed, storiesByUser, viewStoryStmt, incStoryViews,
  insertFolder, foldersByOwner, folderById, deleteFolderStmt, addChatToFolder, removeChatFromFolder, chatsInFolder, foldersForChat,
  insertBot, botByToken, botByUsername, botById, botsByOwner, updateBotWebhook, insertBotCommand, botCommands,
  insertCall, callById, updateCallStatus, callsForUser,
  insertStoryReply, repliesForStory, insertStoryReaction, reactionsForStory, storyReactionByUser,
  setMessageMeta, getMessageMeta, insertCallbackQuery, callbacksForBot,
  insertSfuRoom, sfuRoomById, sfuRoomsForChat, updateSfuRoomStatus, joinSfuRoom, leaveSfuRoom, participantsForRoom, isParticipant, updateParticipantMedia,
  upsertPushToken, tokensForChat, deletePushToken,
};
