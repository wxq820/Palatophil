// utils/ws.js
// WebSocket 连接管理：自动重连、心跳、事件分发

let socket = null;
let reconnectTimer = null;
let heartbeatTimer = null;
let currentUrl = null;
const MAX_RECONNECT = 5;

const listeners = {};

function on(type, cb) {
  if (!listeners[type]) listeners[type] = [];
  listeners[type].push(cb);
}

function off(type, cb) {
  if (!listeners[type]) return;
  if (cb) {
    listeners[type] = listeners[type].filter(f => f !== cb);
  } else {
    listeners[type] = [];
  }
  if (!listeners[type].length) delete listeners[type];
}

function emit(type, data) {
  (listeners[type] || []).forEach(cb => {
    try { cb(data); } catch (e) { console.error('WS emit error', e); }
  });
}

function connect(url) {
  if (socket && socket.readyState === 1) return;
  currentUrl = url;

  socket = wx.connectSocket({ url });

  socket.onOpen(() => {
    console.log('[WS] connected:', url);
    emit('open', {});
    startHeartbeat();
    // 重连计数清零
    wx.removeStorageSync('ws_reconnect_count');
  });

  socket.onMessage(res => {
    let msg;
    try { msg = JSON.parse(res.data); } catch { return; }
    emit('message', msg);
    emit('msg_' + msg.type, msg);
  });

  socket.onClose(() => {
    console.log('[WS] closed');
    stopHeartbeat();
    emit('close', {});
    scheduleReconnect();
  });

  socket.onError(err => {
    console.error('[WS] error', err);
    emit('error', err);
  });
}

function send(data) {
  if (socket && socket.readyState === 1) {
    socket.send({ data: JSON.stringify(data) });
  }
}

function close() {
  stopHeartbeat();
  if (reconnectTimer) { clearTimeout(reconnectTimer); reconnectTimer = null; }
  if (socket) { socket.close(); socket = null; }
  currentUrl = null;
}

function scheduleReconnect() {
  if (!currentUrl) return;
  let count = wx.getStorageSync('ws_reconnect_count') || 0;
  if (count >= MAX_RECONNECT) {
    console.warn('[WS] max reconnect reached');
    emit('max_reconnect', {});
    return;
  }
  count++;
  wx.setStorageSync('ws_reconnect_count', count);
  const delay = Math.min(1000 * count, 10000);
  reconnectTimer = setTimeout(() => {
    console.log('[WS] reconnecting...', count);
    connect(currentUrl);
  }, delay);
}

function startHeartbeat() {
  stopHeartbeat();
  heartbeatTimer = setInterval(() => {
    send({ type: 'ping' });
  }, 25000);
}

function stopHeartbeat() {
  if (heartbeatTimer) { clearInterval(heartbeatTimer); heartbeatTimer = null; }
}

module.exports = { connect, send, close, on, off, emit };
