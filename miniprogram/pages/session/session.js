// pages/session/session.js
const api = require('../../api/index');
const app = getApp();

Page({
  data: {
    sessions: [],
    mySessions: [],
    joinToken: '',
    creating: false,
    joining: false,
    // 创建表单
    createForm: {
      recipeId: '',
      title: ''
    },
    recipes: [],
    recipeIndex: -1
  },

  onLoad() {
    this.loadMySessions();
  },

  onShow() {
    this.loadMySessions();
  },

  async loadMySessions() {
    const user = app.globalData.user;
    if (!user) {
      this.setData({ mySessions: [] });
      return;
    }
    try {
      const r = await api.sessionMyList();
      this.setData({ mySessions: r.data || [] });
    } catch (e) {
      console.error('load sessions failed', e);
    }
  },

  // 发起会话 - 打开创建弹窗
  onCreate() {
    const user = app.globalData.user;
    if (!user) {
      wx.showToast({ title: '请先登录', icon: 'none' });
      return;
    }
    this.setData({ creating: true });
    this.loadRecipesForCreate();
  },

  async loadRecipesForCreate() {
    try {
      const r = await api.recipePage({ page: 1, size: 200 });
      const list = (r.data && r.data.records) || [];
      this.setData({ recipes: list });
    } catch (e) {
      console.error('load recipes failed', e);
    }
  },

  onCreateFormField(e) {
    const { key } = e.currentTarget.dataset;
    this.setData({ [`createForm.${key}`]: e.detail.value });
  },

  onPickRecipe(e) {
    const idx = Number(e.detail.value);
    const recipe = this.data.recipes[idx];
    this.setData({
      recipeIndex: idx,
      'createForm.recipeId': recipe ? String(recipe.id) : ''
    });
  },

  async onCreateSubmit() {
    const { createForm } = this.data;
    if (!createForm.title.trim()) {
      wx.showToast({ title: '请输入会话标题', icon: 'none' });
      return;
    }
    wx.showLoading({ title: '创建中...' });
    try {
      const r = await api.sessionCreate({
        recipeId: createForm.recipeId ? Number(createForm.recipeId) : null,
        title: createForm.title.trim()
      });
      wx.hideLoading();
      this.setData({ creating: false, recipeIndex: -1, 'createForm.title': '', 'createForm.recipeId': '' });
      this.loadMySessions();
      // 跳转到会话编辑页
      const session = r.data;
      wx.navigateTo({
        url: `/pages/session-edit/session-edit?id=${session.id}&shareToken=${session.shareToken}&isOwner=1`
      });
    } catch (e) {
      wx.hideLoading();
      wx.showToast({ title: e.message || '创建失败', icon: 'none' });
    }
  },

  onCancelCreate() {
    this.setData({ creating: false, recipeIndex: -1 });
  },

  // 加入会话 - 打开加入弹窗
  onJoin() {
    this.setData({ joining: true, joinToken: '' });
  },

  onJoinTokenInput(e) {
    this.setData({ joinToken: e.detail.value });
  },

  async onJoinSubmit() {
    const token = this.data.joinToken.trim();
    if (!token) {
      wx.showToast({ title: '请输入分享码', icon: 'none' });
      return;
    }
    wx.showLoading({ title: '加入中...' });
    try {
      const r = await api.sessionJoin({ shareToken: token });
      wx.hideLoading();
      this.setData({ joining: false, joinToken: '' });
      this.loadMySessions();
      const session = r.data;
      // 判断是否创建者
      const user = app.globalData.user;
      const isOwner = user && session.ownerId === user.id;
      wx.navigateTo({
        url: `/pages/session-edit/session-edit?id=${session.id}&shareToken=${session.shareToken}&isOwner=${isOwner ? 1 : 0}`
      });
    } catch (e) {
      wx.hideLoading();
      wx.showToast({ title: e.message || '加入失败', icon: 'none' });
    }
  },

  onCancelJoin() {
    this.setData({ joining: false, joinToken: '' });
  },

  // 进入已有会话
  onEnterSession(e) {
    const { id, token, ownerId } = e.currentTarget.dataset;
    const user = app.globalData.user;
    const isOwner = user && ownerId === user.id;
    wx.navigateTo({
      url: `/pages/session-edit/session-edit?id=${id}&shareToken=${token}&isOwner=${isOwner ? 1 : 0}`
    });
  },

  // 复制分享码
  onShareToken(e) {
    const { token } = e.currentTarget.dataset;
    wx.setClipboardData({
      data: token,
      success: () => wx.showToast({ title: '已复制', icon: 'none' })
    });
  },

  // 格式化时间
  formatTime(str) {
    if (!str) return '';
    return str.replace('T', ' ').substring(0, 16);
  },

  // 状态标签
  statusText(status) {
    const map = { ACTIVE: '进行中', CLOSED: '已结束', EXPIRED: '已过期' };
    return map[status] || status;
  }
});
