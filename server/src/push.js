/**
 * Push via Firebase Cloud Messaging (FCM).
 * Если нет firebase-service-account.json — пуши просто логируются (сервер всё равно работает).
 */
let admin = null;
let enabled = false;
try {
  const serviceAccount = require('../firebase-service-account.json');
  admin = require('firebase-admin');
  admin.initializeApp({ credential: admin.credential.cert(serviceAccount) });
  enabled = true;
  console.log('FCM enabled');
} catch (e) {
  console.log('FCM disabled — положите firebase-service-account.json в messenger/server/ чтобы включить пуши');
}

const { tokensForChat } = require('./db');

async function notifyChat(chatId, senderId, previewText, chatTitle) {
  if (!enabled) {
    console.log(`[push:mock] chat=${chatId} from=${senderId} "${previewText}" -> would push to tokens`);
    return;
  }
  const rows = tokensForChat.all(chatId, senderId);
  const tokens = rows.map(r => r.token);
  if (tokens.length === 0) return;
  const title = chatTitle || 'Новое сообщение';
  const body = previewText || '📎 Файл';
  try {
    await admin.messaging().sendEachForMulticast({
      tokens,
      notification: { title, body },
      data: { chatId: String(chatId), senderId: String(senderId) },
      android: { priority: 'high' },
      apns: { payload: { aps: { sound: 'default' } } }
    });
    console.log(`[push] sent to ${tokens.length} devices for chat ${chatId}`);
  } catch (e) {
    console.error('[push] error', e.message);
  }
}

module.exports = { notifyChat, fcmEnabled: () => enabled };
