// api/index.js
const { request } = require('../utils/request');

module.exports = {
  // 用户
  getCurrentUser() {
    return request({ url: '/api/auth/me' });
  },
  wxLogin(code, nickname) {
    return request({ url: '/api/auth/wx-login', method: 'POST', data: { code, nickname }, needAuth: false });
  },
  health() {
    return request({ url: '/api/health', needAuth: false });
  },

  // 食材库
  ingredientPage({ page = 1, size = 20, keyword, category, systemOnly, auditStatus } = {}) {
    return request({
      url: '/api/ingredients',
      data: { page, size, keyword, category, systemOnly, auditStatus }
    });
  },
  ingredientDetail(id) {
    return request({ url: `/api/ingredients/${id}` });
  },
  ingredientCreate(data) {
    return request({ url: '/api/ingredients', method: 'POST', data });
  },
  ingredientUpdate(id, data) {
    return request({ url: `/api/ingredients/${id}`, method: 'PUT', data });
  },
  ingredientDelete(id) {
    return request({ url: `/api/ingredients/${id}`, method: 'DELETE' });
  },

  // 食谱
  recipeRandom(limit = 12) {
    return request({ url: '/api/recipes/random', data: { limit } });
  },
  recipePage({ page = 1, size = 20, keyword, visibility, auditStatus } = {}) {
    return request({
      url: '/api/recipes',
      data: { page, size, keyword, visibility, auditStatus }
    });
  },
  recipeDetail(id) {
    return request({ url: `/api/recipes/${id}` });
  },
  recipeScale(id, servings) {
    return request({ url: `/api/recipes/${id}/scale`, data: { servings } });
  },
  recipeCreate(data) {
    return request({ url: '/api/recipes', method: 'POST', data });
  },
  recipeUpdate(id, data) {
    return request({ url: `/api/recipes/${id}`, method: 'PUT', data });
  },
  recipeDelete(id) {
    return request({ url: `/api/recipes/${id}`, method: 'DELETE' });
  },
  recipeCopy(id) {
    return request({ url: `/api/recipes/${id}/copy`, method: 'POST' });
  },

  // === 标签 ===
  tagList() {
    return request({ url: '/api/recipe-tags' });
  },
  tagCreatePrivate(name) {
    return request({ url: '/api/recipe-tags/private', method: 'POST', data: { name } });
  },

  // === 社交 ===
  likeToggle(recipeId) {
    return request({ url: `/api/social/likes/${recipeId}`, method: 'POST' });
  },
  favoriteToggle(recipeId, groupId) {
    const qs = groupId ? `?groupId=${groupId}` : '';
    return request({ url: `/api/social/favorites/${recipeId}${qs}`, method: 'POST' });
  },
  favGroups() {
    return request({ url: '/api/social/fav-groups' });
  },
  favGroupCreate(name) {
    return request({ url: '/api/social/fav-groups', method: 'POST', data: { name } });
  },
  favGroupRename(id, name) {
    return request({ url: `/api/social/fav-groups/${id}`, method: 'PUT', data: { name } });
  },
  favGroupDelete(id) {
    return request({ url: `/api/social/fav-groups/${id}`, method: 'DELETE' });
  },
  myFavorites(groupId) {
    return request({ url: '/api/social/favorites', data: { groupId } });
  },
  followToggle(userId) {
    return request({ url: `/api/social/follows/${userId}`, method: 'POST' });
  },
  reportCreate(targetType, targetId, reason) {
    return request({ url: '/api/social/reports', method: 'POST', data: { targetType, targetId, reason } });
  },

  // === 版本 ===
  recipeVersions(id) {
    return request({ url: `/api/recipes/${id}/versions` });
  },
  recipeVersionDetail(id, version) {
    return request({ url: `/api/recipes/${id}/versions/${version}` });
  },
  recipeRollback(id, version) {
    return request({ url: `/api/recipes/${id}/rollback/${version}`, method: 'POST' });
  },

  // === 账号 ===
  deactivate() {
    return request({ url: '/api/users/deactivate', method: 'POST' });
  },

  // === 采购单并入 ===
  orderMergeItems(orderId, items) {
    return request({ url: `/api/orders/${orderId}/merge-items`, method: 'POST', data: { items } });
  },

  // === 上传 ===
  uploadImage(filePath) {
    return new Promise((resolve, reject) => {
      wx.uploadFile({
        url: getApp().globalData.baseUrl + '/api/upload/image',
        filePath,
        name: 'file',
        header: getApp().globalData.token ? { Authorization: 'Bearer ' + getApp().globalData.token } : {},
        success: (res) => {
          try {
            const body = JSON.parse(res.data || '{}');
            if (body.code === 0) resolve(body.data.url);
            else reject(body);
          } catch (e) { reject(e); }
        },
        fail: reject
      });
    });
  },

  // === 采购单 ===
  orderCreate(title) {
    return request({ url: '/api/orders', method: 'POST', data: { title } });
  },
  orderGenerate(sessionId) {
    return request({ url: '/api/orders/generate', method: 'POST', data: { sessionId } });
  },
  orderMy({ page = 1, size = 20 } = {}) {
    return request({ url: '/api/orders/my', data: { page, size } });
  },
  orderDetail(id) {
    return request({ url: `/api/orders/${id}` });
  },
  orderUpdateItem(orderId, itemId, data) {
    return request({ url: `/api/orders/${orderId}/items/${itemId}`, method: 'PUT', data });
  },
  orderStatus(orderId, status) {
    return request({ url: `/api/orders/${orderId}/status`, method: 'PUT', data: { status } });
  },

  // === 协同会话 ===
  sessionCreate(data) {
    return request({ url: '/api/sessions', method: 'POST', data });
  },
  sessionJoin(data) {
    return request({ url: '/api/sessions/join', method: 'POST', data });
  },
  sessionLeave(id) {
    return request({ url: `/api/sessions/${id}/leave`, method: 'POST' });
  },
  sessionClose(id) {
    return request({ url: `/api/sessions/${id}/close`, method: 'POST' });
  },
  sessionGet(id) {
    return request({ url: `/api/sessions/${id}` });
  },
  sessionMyList() {
    return request({ url: '/api/sessions/my' });
  },
  sessionMembers(id) {
    return request({ url: `/api/sessions/${id}/members` });
  },
  draftSave(sessionId, payload) {
    return request({ url: `/api/sessions/${sessionId}/draft`, method: 'POST', data: { draftPayload: payload } });
  },
  draftCommit(sessionId, payload) {
    return request({ url: `/api/sessions/${sessionId}/draft/commit`, method: 'POST', data: { draftPayload: payload } });
  },
  draftGet(sessionId) {
    return request({ url: `/api/sessions/${sessionId}/draft` });
  },
  draftDelete(sessionId) {
    return request({ url: `/api/sessions/${sessionId}/draft`, method: 'DELETE' });
  },

  // === 会话菜品忌口备注（V1.1 7.4）===
  dishNotes(sessionId, recipeId) {
    const qs = recipeId ? `?recipeId=${recipeId}` : '';
    return request({ url: `/api/sessions/${sessionId}/dish-notes${qs}` });
  },
  dishNoteAdd(sessionId, data) {
    return request({ url: `/api/sessions/${sessionId}/dish-notes`, method: 'POST', data });
  },
  dishNoteUpdate(noteId, content) {
    return request({ url: `/api/sessions/dish-notes/${noteId}`, method: 'PUT', data: { content } });
  },
  dishNoteDelete(noteId) {
    return request({ url: `/api/sessions/dish-notes/${noteId}`, method: 'DELETE' });
  }
};
