// pages/error/error.js
const TYPES = {
  network: { icon: '📡', title: '网络失效', tip: '网络似乎不太顺畅，检查后再试试' },
  notfound: { icon: '🔍', title: '内容不存在', tip: '你要找的内容可能已被删除' },
  expired: { icon: '⏰', title: '会话已过期', tip: '这个会话已经结束或过期了' },
  load: { icon: '😵', title: '加载失败', tip: '页面加载出了点问题' }
};

Page({
  data: {
    icon: '😵',
    title: '加载失败',
    tip: '页面加载出了点问题'
  },

  onLoad(query) {
    const t = TYPES[query.type] || TYPES.load;
    this.setData({ icon: t.icon, title: t.title, tip: t.tip });
  },

  onRetry() {
    const pages = getCurrentPages();
    if (pages.length > 1) {
      wx.navigateBack();
    } else {
      wx.switchTab({ url: '/pages/home/home' });
    }
  },

  onHome() {
    wx.switchTab({ url: '/pages/home/home' });
  }
});
