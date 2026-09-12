// pages/home/home.js
const { wxLogin } = require('../../utils/auth');
const api = require('../../api/index');

// 按 id 生成稳定的渐变配色（封面图缺失时的小红书风占位卡）
const GRADIENTS = [
  ['#ff9a76', '#ff5e62'],
  ['#6a82fb', '#fc5c7d'],
  ['#38ef7d', '#11998e'],
  ['#f7971e', '#ffd200'],
  ['#7f7fd5', '#86a8e7'],
  ['#f953c6', '#b91d73'],
  ['#00c6ff', '#0072ff'],
  ['#f83600', '#f9d423']
];

function cardStyle(id) {
  const [c1, c2] = GRADIENTS[Math.abs(id || 0) % GRADIENTS.length];
  return `background: linear-gradient(135deg, ${c1} 0%, ${c2} 100%);`;
}

Page({
  data: {
    recipes: [],
    loading: false,
    keyword: '',
    searched: false
  },

  onLoad() {
    this.ensureLogin().then(() => this.loadRecommend());
  },

  onPullDownRefresh() {
    this.loadRecommend().then(() => wx.stopPullDownRefresh());
  },

  async ensureLogin() {
    if (!getApp().globalData.token) {
      try { await wxLogin(); } catch (e) { console.warn('登录失败', e); }
    }
  },

  decorate(list) {
    return (list || []).map(r => ({
      ...r,
      cardStyle: cardStyle(r.id),
      initial: (r.name || '菜')[0],
      hasCover: !!r.coverImage
    }));
  },

  // 随机推荐一批公开食谱
  async loadRecommend() {
    if (!getApp().globalData.token) return;
    this.setData({ loading: true });
    try {
      const r = await api.recipeRandom(12);
      this.setData({ recipes: this.decorate(r || []), loading: false, searched: false });
    } catch (e) {
      this.setData({ loading: false });
    }
  },

  // 关键字搜索（命中后固定结果，下拉刷新恢复推荐）
  async onSearchConfirm() {
    const kw = this.data.keyword.trim();
    if (!kw) return this.loadRecommend();
    this.setData({ loading: true });
    try {
      const page = await api.recipePage({ page: 1, size: 50, keyword: kw });
      this.setData({ recipes: this.decorate(page.records || []), loading: false, searched: true });    } catch (e) {
      this.setData({ loading: false });
    }
  },

  onSearchInput(e) {
    this.setData({ keyword: e.detail.value });
    if (!e.detail.value.trim() && this.data.searched) {
      this.loadRecommend();
    }
  },

  onClearSearch() {
    this.setData({ keyword: '', searched: false });
    this.loadRecommend();
  },

  onRecipeTap(e) {
    const id = e.currentTarget.dataset.id;
    wx.navigateTo({ url: `/pages/cook/cook?id=${id}` });
  },

  // 点赞/取消点赞(不跳页)
  async onLikeTap(e) {
    const id = e.currentTarget.dataset.id;
    const idx = this.data.recipes.findIndex(r => r.id === id);
    if (idx < 0) return;
    const item = this.data.recipes[idx];
    try {
      const r = await api.likeToggle(id);
      this.setData({
        [`recipes[${idx}].liked`]: r.liked,
        [`recipes[${idx}].likeCount`]: (item.likeCount || 0) + (r.liked ? 1 : -1)
      });
    } catch (err) { /* request 层已 toast */ }
  }
});
