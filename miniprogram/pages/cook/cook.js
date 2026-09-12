// pages/cook/cook.js
// 需求基线:docs/K系数换算需求说明.md
// 模型:M(份数倍数,粗调) + 块级 K(主料有限,辅料自由,细调,块间独立)
const api = require('../../api/index');
const units = require('../../utils/units');

// 与后端 AmountFormatter 规则一致:1 位小数;>0 但 <0.1g 按 0.1g;<=0 不展示
function fmtG(x) {
  if (!isFinite(x) || x <= 0) return '';
  const r = Math.round(x * 10) / 10;
  return r === 0 ? '0.1' : String(r);
}

function fmtK(k) {
  const r = Math.round(k * 100) / 100;
  return String(r);
}

Page({
  data: {
    recipeId: 0,
    loading: true,
    name: '',
    standardServings: 1,
    actualServings: 1,
    ownerNickname: '',
    ownerId: null,
    following: false,
    favorited: false,
    blocks: []
  },

  onLoad(options) {
    this.setData({ recipeId: Number(options.id || 0) });
    this.loadRecipe();
  },

  async loadRecipe() {
    if (!this.data.recipeId) return;
    this.setData({ loading: true });
    try {
      const d = await api.recipeDetail(this.data.recipeId) || {};
      const stdServings = d.servings > 0 ? d.servings : 1;
      this._std = d; // 保留原始数据
      this.setData({
        loading: false,
        name: d.name || '',
        standardServings: stdServings,
        actualServings: stdServings,
        ownerNickname: d.ownerNickname || '匿名',
        ownerId: d.ownerId || null,
        following: !!d.following,
        favorited: !!d.favorited
      }, () => this.rebuild());
    } catch (e) {
      this.setData({ loading: false });
      wx.showToast({ title: e.message || '加载失败', icon: 'none' });
    }
  },

  // 从原始数据重建块状态(主辅标记/输入在重置时才清空)
  rebuild() {
    const d = this._std || {};
    const blocks = (d.blocks || []).map(b => ({
      id: b.id,
      name: b.name,
      sortOrder: b.sortOrder,
      unit: 'g',
      ingredients: (b.ingredients || []).map(i => ({
        ingredientId: i.ingredientId,
        ingredientName: i.ingredientName || '自定义食材',
        note: i.note || '',
        stdAmount: i.amountG || 0, // 原标准量(克)
        isMain: false,
        input: ''
      }))
    }));
    this.setData({ blocks }, () => this.recalc());
  },

  // 核心计算:M 粗调 + 每块主料 K 细调
  recalc() {
    const { actualServings, standardServings, blocks } = this.data;
    const M = (actualServings || standardServings) / (standardServings || 1);
    const next = blocks.map(block => {
      const unitKey = block.unit || 'g';
      const ings = block.ingredients.map(i => {
        const effStd = i.stdAmount * M;
        const raw = parseFloat(i.input);
        const g = i.isMain && isFinite(raw) && raw > 0 ? units.toGrams(raw, unitKey) : 0;
        return { ...i, effStd, inputNum: g };
      });

      const mains = ings.filter(i => i.inputNum > 0);
      const isMainMode = mains.length > 0;
      let k = M;
      if (isMainMode) {
        const actualSum = mains.reduce((s, i) => s + i.inputNum, 0);
        const stdSum = mains.reduce((s, i) => s + i.effStd, 0);
        k = stdSum > 0 ? actualSum / stdSum : M;
      }

      const outIngs = ings.map(i => ({
        ...i,
        stdDisp: units.fromGrams(i.stdAmount, unitKey),
        // 主料模式:辅料 = effStd × K;纯份数模式:输出 = effStd(避免 M 双重放大)
        actualG: i.inputNum > 0 ? i.inputNum : (isMainMode ? i.effStd * k : i.effStd),
        actualStr: i.inputNum > 0
          ? units.fromGrams(i.inputNum, unitKey)
          : units.fromGrams(isMainMode ? i.effStd * k : i.effStd, unitKey)
      }));

      return { ...block, unit: unitKey, unitLabel: units.label(unitKey), isMainMode, kStr: fmtK(k), ingredients: outIngs };
    });
    this.setData({ blocks: next });
  },

  // === 份数步进器(整数倍粗调) ===
  onServingsInput(e) {
    const v = parseInt(e.detail.value, 10);
    this.setData({ actualServings: isNaN(v) || v < 1 ? 1 : v }, () => this.recalc());
  },

  onMinus() {
    if (this.data.actualServings <= 1) return;
    this.setData({ actualServings: this.data.actualServings - 1 }, () => this.recalc());
  },

  onPlus() {
    this.setData({ actualServings: this.data.actualServings + 1 }, () => this.recalc());
  },

  // === 主/辅开关 ===
  onToggleMain(e) {
    const b = e.currentTarget.dataset.b;
    const i = e.currentTarget.dataset.i;
    const key = `blocks[${b}].ingredients[${i}].isMain`;
    const cur = this.data.blocks[b].ingredients[i].isMain;
    const patch = { [key]: !cur };
    // 退回辅料时清掉输入
    if (cur) patch[`blocks[${b}].ingredients[${i}].input`] = '';
    this.setData(patch, () => this.recalc());
  },

  // === 块级单位切换(循环 g→两→斤→kg;输入/展示按该单位解释,内部始终克) ===
  onUnitTap(e) {
    const b = e.currentTarget.dataset.b;
    const block = this.data.blocks[b];
    const oldUnit = block.unit || 'g';
    const newUnit = units.nextKey(oldUnit);
    const patch = { [`blocks[${b}].unit`]: newUnit };
    block.ingredients.forEach((i, idx) => {
      const raw = parseFloat(i.input);
      if (isFinite(raw) && raw > 0) {
        patch[`blocks[${b}].ingredients[${idx}].input`] = units.fromGrams(units.toGrams(raw, oldUnit), newUnit);
      }
    });
    this.setData(patch, () => this.recalc());
  },

  // === 添加到采购单(当前换算结果并入 OPEN 采购单) ===
  async onAddToOrder() {
    const items = [];
    for (const block of this.data.blocks) {
      for (const i of block.ingredients) {
        const g = Number(i.actualG);
        if (g > 0) items.push({ ingredientId: i.ingredientId, amountG: g });
      }
    }
    if (items.length === 0) {
      wx.showToast({ title: '没有可并入的用量', icon: 'none' });
      return;
    }
    let orders = [];
    try {
      const page = await api.orderMy({ page: 1, size: 50 });
      orders = (page.records || []).filter(o => o.status === 'OPEN');
    } catch (e) {}
    const names = ['🆕 新建一张采购单', ...orders.slice(0, 5).map(o => o.title + ' (#' + o.id + ')')];
    wx.showActionSheet({
      itemList: names,
      success: async res => {
        try {
          let orderId;
          if (res.tapIndex === 0) {
            const created = await api.orderCreate(this.data.name ? this.data.name + ' · 采购单' : '我的采购单');
            orderId = created.id;
          } else {
            orderId = orders[res.tapIndex - 1].id;
          }
          await api.orderMergeItems(orderId, items);
          wx.showModal({
            title: '已并入采购单',
            content: items.length + ' 种食材已并入,去「清单」查看或继续添加',
            showCancel: false
          });
        } catch (e) { /* request 层已 toast */ }
      }
    });
  },

  // === 主料输入(输入即算) ===
  onMainInput(e) {
    const b = e.currentTarget.dataset.b;
    const i = e.currentTarget.dataset.i;
    this.setData({ [`blocks[${b}].ingredients[${i}].input`]: e.detail.value }, () => this.recalc());
  },

  // === 重置:清空所有标记和输入,回纯份数模式 ===
  onReset() {
    const blocks = this.data.blocks.map(block => ({
      ...block,
      ingredients: block.ingredients.map(i => ({ ...i, isMain: false, input: '' }))
    }));
    this.setData({ blocks }, () => this.recalc());
    wx.showToast({ title: '已重置', icon: 'none' });
  },

  onEditRecipe() {
    wx.navigateTo({ url: `/pages/recipe-edit/recipe-edit?id=${this.data.recipeId}` });
  },

  // === 关注作者 ===
  async onFollowTap() {
    if (!this.data.ownerId) return;
    try {
      const r = await api.followToggle(this.data.ownerId);
      this.setData({ following: r.following });
      wx.showToast({ title: r.following ? '已关注' : '已取消关注', icon: 'none' });
    } catch (e) { /* request 层已 toast */ }
  },

  // === 收藏(弹分组选择) ===
  async onFavoriteTap() {
    let groups = [];
    try { groups = await api.favGroups() || []; } catch (e) {}
    const names = ['默认收藏', ...groups.map(g => g.name + (this.data.favorited ? ' (移动)' : ''))];
    wx.showActionSheet({
      itemList: names.slice(0, 6),
      success: async res => {
        const groupId = res.tapIndex === 0 ? null : groups[res.tapIndex - 1].id;
        try {
          const r = await api.favoriteToggle(this.data.recipeId, groupId);
          this.setData({ favorited: r.favorited });
          wx.showToast({ title: r.favorited ? '已收藏' : '已取消收藏', icon: 'none' });
        } catch (e) { /* request 层已 toast */ }
      }
    });
  },

  // === 更多菜单(举报) ===
  onMoreTap() {
    wx.showActionSheet({
      itemList: ['举报此食谱'],
      success: () => this.onReport()
    });
  },

  onReport() {
    wx.showModal({
      title: '举报食谱',
      editable: true,
      placeholderText: '请填写举报理由',
      success: async res => {
        if (!res.confirm) return;
        if (!res.content || !res.content.trim()) {
          wx.showToast({ title: '请填写理由', icon: 'none' });
          return;
        }
        try {
          await api.reportCreate('RECIPE', this.data.recipeId, res.content.trim());
          wx.showToast({ title: '已提交举报', icon: 'success' });
        } catch (e) { /* request 层已 toast */ }
      }
    });
  }
});
