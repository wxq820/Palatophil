// pages/index/index.js
const api = require('../../api/index');

Page({
  data: {
    recipes: [],
    loading: false
  },

  onShow() {
    if (getApp().globalData.token) {
      this.loadRecipes();
    } else {
      const { wxLogin } = require('../../utils/auth');
      wxLogin().then(() => this.loadRecipes()).catch(() => {});
    }
  },

  onPullDownRefresh() {
    this.loadRecipes().then(() => wx.stopPullDownRefresh());
  },

  async loadRecipes() {
    if (!getApp().globalData.token) return;
    this.setData({ loading: true });
    try {
      const page = await api.recipePage({ page: 1, size: 50 });
      this.setData({ recipes: page.records || [], loading: false });
    } catch (e) {
      this.setData({ loading: false });
    }
  },

  onCookTap(e) {
    const id = e.currentTarget.dataset.id;
    wx.navigateTo({ url: `/pages/cook/cook?id=${id}` });
  }
});
