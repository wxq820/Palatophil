// pages/order-detail/order-detail.js
const api = require('../../api/index');

Page({
  data: {
    id: 0,
    loading: true,
    order: null,
    isOwner: false,
    saving: false
  },

  onLoad(query) {
    this.setData({ id: Number(query.id || 0) });
  },

  onShow() {
    this.loadDetail();
  },

  async loadDetail() {
    if (!this.data.id) return;
    this.setData({ loading: true });
    try {
      const order = await api.orderDetail(this.data.id);
      const me = getApp().globalData.user;
      this.setData({
        loading: false,
        order,
        isOwner: !!me && me.id === order.ownerId
      });
    } catch (e) {
      this.setData({ loading: false });
    }
  },

  // 录单价(元/500g),失焦保存
  async onPriceBlur(e) {
    const idx = e.currentTarget.dataset.idx;
    const item = this.data.order.items[idx];
    const raw = e.detail.value;
    const price = parseFloat(raw);
    if (isNaN(price) || price < 0 || String(price) === String(item.unitPrice)) return;
    await this.saveItem(item.id, { unitPrice: price });
  },

  // 勾选已采购
  async onTogglePurchased(e) {
    const idx = e.currentTarget.dataset.idx;
    const item = this.data.order.items[idx];
    if (this.data.order.status === 'ARCHIVED') {
      wx.showToast({ title: '已归档只读', icon: 'none' });
      return;
    }
    if (!this.data.isOwner) {
      wx.showToast({ title: '仅创建者可操作', icon: 'none' });
      return;
    }
    await this.saveItem(item.id, { purchased: item.purchased ? 0 : 1 });
  },

  async saveItem(itemId, patch) {
    if (this.data.saving) return;
    this.setData({ saving: true });
    try {
      const order = await api.orderUpdateItem(this.data.id, itemId, patch);
      this.setData({ order });
    } catch (e) { /* request 层已 toast */ }
    this.setData({ saving: false });
  },

  async onConfirm() {
    try {
      const order = await api.orderStatus(this.data.id, 'CONFIRMED');
      this.setData({ order });
      wx.showToast({ title: '已确认', icon: 'success' });
    } catch (e) {}
  },

  async onArchive() {
    try {
      const order = await api.orderStatus(this.data.id, 'ARCHIVED');
      this.setData({ order });
      wx.showToast({ title: '已归档', icon: 'success' });
    } catch (e) {}
  }
});
