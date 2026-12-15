const { wxLogin } = require('../../utils/auth');
const api = require('../../api/index');

Page({
  data: {
    user: {},
    recipes: [],
    keyword: '',
    loading: false
  },

  onShow() {
    this.setData({ user: getApp().globalData.user || {} });
    if (getApp().globalData.token) {
      this.loadMyRecipes();
    }
  },

  async onRefresh() {
    if (!getApp().globalData.token) {
      try { await wxLogin(); } catch (e) { return; }
    }
    try {
      const user = await api.getCurrentUser();
      getApp().setLogin(getApp().globalData.token, user);
      this.setData({ user });
      this.loadMyRecipes();
      wx.showToast({ title: '已刷新', icon: 'success' });
    } catch (e) {}
  },

  onLogout() {
    getApp().logout();
    wx.showToast({ title: '已退出', icon: 'success' });
    this.setData({ user: {}, recipes: [] });
  },

  // === 我的食谱管理 ===
  async loadMyRecipes() {
    if (!getApp().globalData.token) return;
    this.setData({ loading: true });
    try {
      const page = await api.recipePage({ page: 1, size: 100, keyword: this.data.keyword });
      this.setData({ recipes: page.records || [], loading: false });
    } catch (e) {
      this.setData({ loading: false });
    }
  },

  onSearchInput(e) {
    this.setData({ keyword: e.detail.value });
  },

  onSearchConfirm() {
    this.loadMyRecipes();
  },

  onCreateRecipe() {
    wx.navigateTo({ url: '/pages/recipe-edit/recipe-edit' });
  },

  onFavorites() {
    wx.navigateTo({ url: '/pages/favorites/favorites' });
  },

  // 清除本地缓存(协同草稿/WS 重连计数等临时数据,保留 token/user 登录态)
  onClearCache() {
    wx.showModal({
      title: '清除本地缓存',
      content: '将清除本地暂存的草稿等缓存数据,不影响账号登录',
      success: res => {
        if (!res.confirm) return;
        const KEEP = ['token', 'user']; // app.js 登录态
        let cleared = 0;
        wx.getStorageInfoSync().keys.forEach(k => {
          if (KEEP.indexOf(k) >= 0) return;
          wx.removeStorageSync(k);
          cleared++;
        });
        wx.showToast({ title: cleared ? `已清除 ${cleared} 项` : '缓存已干净', icon: 'none' });
      }
    });
  },

  // 注销账号(级联清理,不可恢复)
  onDeactivate() {
    wx.showModal({
      title: '注销账号',
      content: '注销后:私有食谱将删除;公开食谱将转为孤儿食谱由平台管理;收藏/关注/采购单等数据一并清除。此操作不可恢复!',
      confirmText: '仍要注销',
      confirmColor: '#e64340',
      success: async res => {
        if (!res.confirm) return;
        try {
          await api.deactivate();
          getApp().logout();
          wx.showToast({ title: '已注销', icon: 'success' });
          this.setData({ user: {}, recipes: [] });
        } catch (e) { /* request 层已 toast */ }
      }
    });
  },

  onRecipeTap(e) {
    const id = e.currentTarget.dataset.id;
    wx.navigateTo({ url: `/pages/recipe-edit/recipe-edit?id=${id}` });
  }
});
