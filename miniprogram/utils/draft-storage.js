// utils/draft-storage.js
// 草稿本地存储：切前台自动恢复

const KEY_PREFIX = 'coop_draft_';

/**
 * 保存草稿到本地（每次自动暂存 + 手动提交都调用）
 * @param {number} sessionId
 * @param {object} payload  { blocks: [...] }
 */
function save(sessionId, payload) {
  const key = KEY_PREFIX + sessionId;
  const data = {
    payload,
    savedAt: Date.now()
  };
  try {
    wx.setStorageSync(key, data);
  } catch (e) {
    console.error('draft save error', e);
  }
}

/**
 * 读取本地草稿
 */
function load(sessionId) {
  const key = KEY_PREFIX + sessionId;
  try {
    return wx.getStorageSync(key);
  } catch {
    return null;
  }
}

/**
 * 删除本地草稿
 */
function remove(sessionId) {
  const key = KEY_PREFIX + sessionId;
  try {
    wx.removeStorageSync(key);
  } catch {}
}

/**
 * 页面切前台时，检查草稿是否过期（> 30 天则丢弃，对齐 V1.1 9.2）
 */
function validate(sessionId) {
  const d = load(sessionId);
  if (!d) return null;
  const age = Date.now() - d.savedAt;
  const THIRTY_DAYS = 30 * 24 * 60 * 60 * 1000;
  if (age > THIRTY_DAYS) {
    remove(sessionId);
    return null;
  }
  return d.payload;
}

module.exports = { save, load, remove, validate };
