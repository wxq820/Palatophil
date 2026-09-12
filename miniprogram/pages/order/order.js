// pages/order/order.js
const { wxLogin } = require('../../utils/auth');
const api = require('../../api/index');

Page({
  data: {
    orders: [],
    loading: false,
    generating: false
  },

  onShow() {
    if (getApp().globalData.token) {
      this.loadOrders();
    } else {
      wxLogin().then(() => this.loadOrders()).catch(() => {});
    }
  },

  onPullDownRefresh() {
    this.loadOrders().then(() => wx.stopPullDownRefresh());
  },

  async loadOrders() {
    if (!getApp().globalData.token) return;
    this.setData({ loading: true });
    try {
      const page = await api.orderMy({ page: 1, size: 50 });
      this.setData({ orders: page.records || [], loading: false });
    } catch (e) {
      this.setData({ loading: false });
    }
  },

  onOrderTap(e) {
    const id = e.currentTarget.dataset.id;
    wx.navigateTo({ url: `/pages/order-detail/order-detail?id=${id}` });
  },

  // 从已关闭的会话生成采购单
  async onGenerate() {
    if (this.data.generating) return;
    this.setData({ generating: true });
    try {
      const sessions = await api.sessionMyList() || [];
      const closed = sessions.filter(s => s.status === 'CLOSED');
      if (closed.length === 0) {
        wx.showToast({ title: '暂无已关闭会话，先去创建会话并关闭', icon: 'none' });
        return;
      }
      const names = closed.slice(0, 6).map(s => `${s.title || '会话'} (#${s.id})`);
      wx.showActionSheet({
        itemList: names,
        success: async (res) => {
          const s = closed[res.tapIndex];
          try {
            const order = await api.orderGenerate(s.id);
            wx.showToast({ title: '已生成', icon: 'success' });
            wx.navigateTo({ url: `/pages/order-detail/order-detail?id=${order.id}` });
          } catch (e) { /* request 层已 toast */ }
        }
      });
    } finally {
      this.setData({ generating: false });
    }
  }
});
