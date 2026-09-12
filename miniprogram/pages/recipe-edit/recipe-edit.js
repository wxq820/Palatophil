// pages/recipe-edit/recipe-edit.js
const api = require('../../api/index');

let tmpCounter = 1;
const nextTmp = () => `t${tmpCounter++}`;

Page({
  data: {
    recipeId: null,
    form: {
      name: '',
      description: '',
      visibility: 'PRIVATE',
      servings: 2,
      blocks: [
        { tmpId: nextTmp(), name: '主料', blockType: 'SINGLE', sortOrder: 0, ingredients: [] }
      ]
    },
    ingredientOptions: [],
    visibilityOptions: ['私有', '公开'],
    visibilityIndex: 0,
    pickerVisible: false,
    pickerKeyword: '',
    pickerFiltered: [],
    pickerTarget: null,
    tags: [],
    selectedTagIds: []
  },

  onLoad(query) {
    if (query.id) {
      this.setData({ recipeId: Number(query.id) });
      wx.setNavigationBarTitle({ title: '编辑食谱' });
      this.loadDetail(query.id);
    } else {
      wx.setNavigationBarTitle({ title: '新建食谱' });
    }
    this.loadIngredients();
    this.loadTags();
  },

  async loadTags() {
    try {
      this.setData({ tags: await api.tagList() || [] });
    } catch (e) { console.error('load tags failed', e); }
  },

  onToggleTag(e) {
    const id = Number(e.currentTarget.dataset.id);
    const sel = this.data.selectedTagIds;
    const next = sel.includes(id) ? sel.filter(x => x !== id) : [...sel, id];
    this.setData({ selectedTagIds: next });
  },

  async onAddPrivateTag() {
    wx.showModal({
      title: '新建私人标签',
      editable: true,
      placeholderText: '标签名(仅私有食谱可用)',
      success: async res => {
        if (!res.confirm || !res.content || !res.content.trim()) return;
        try {
          const t = await api.tagCreatePrivate(res.content.trim());
          this.setData({
            tags: [...this.data.tags, t],
            selectedTagIds: [...this.data.selectedTagIds, t.id]
          });
          wx.showToast({ title: '已创建并选中', icon: 'none' });
        } catch (e) { /* request 层已 toast */ }
      }
    });
  },

  async loadDetail(id) {
    try {
      const r = await api.recipeDetail(id);
      const blocks = (r.blocks || []).map((b) => ({
        tmpId: nextTmp(),
        id: b.id,
        name: b.name,
        blockType: b.blockType,
        sortOrder: b.sortOrder,
        ingredients: (b.ingredients || []).map((i) => ({
          tmpId: nextTmp(),
          id: i.id,
          ingredientId: i.ingredientId,
          ingredientName: i.ingredientName,
          category: i.category,
          amountG: i.amountG == null ? '' : String(i.amountG),
          note: i.note || ''
        }))
      }));
      this.setData({
        form: {
          name: r.name || '',
          description: r.description || '',
          coverImage: r.coverImage || '',
          visibility: r.visibility || 'PRIVATE',
          servings: r.servings || 2,
          blocks: blocks.length ? blocks : [{ tmpId: nextTmp(), name: '主料', blockType: 'SINGLE', sortOrder: 0, ingredients: [] }]
        },
        visibilityIndex: r.visibility === 'PUBLIC' ? 1 : 0
      });
      this.setData({ selectedTagIds: (r.tags || []).map(t => t.id) });
    } catch (e) {
      console.error('load recipe failed', e);
    }
  },

  async loadIngredients() {
    try {
      const data = await api.ingredientPage({ page: 1, size: 200, auditStatus: 1 });
      const list = Array.isArray(data) ? data : (data.records || []);
      // 统一把 aliases 兜底成数组
      list.forEach((o) => { if (!Array.isArray(o.aliases)) o.aliases = []; });
      console.log('[recipe-edit] ingredients loaded:', list.length, list.slice(0, 3));
      if (!list.length) {
        console.warn('[recipe-edit] empty ingredients - raw data:', JSON.stringify(data).slice(0, 200));
      }
      this.setData({ ingredientOptions: list });
    } catch (e) {
      console.error('[recipe-edit] loadIngredients failed', e);
      wx.showToast({ title: '加载食材失败', icon: 'none', duration: 2000 });
    }
  },

  onField(e) {
    const { key } = e.currentTarget.dataset;
    this.setData({ [`form.${key}`]: e.detail.value });
  },

  onPickVisibility(e) {
    const idx = Number(e.detail.value);
    this.setData({
      visibilityIndex: idx,
      'form.visibility': idx === 1 ? 'PUBLIC' : 'PRIVATE'
    });
  },

  onPickServings() {
    wx.showModal({
      title: '份数',
      editable: true,
      placeholderText: '请输入份数',
      success: (res) => {
        if (res.confirm && res.content) {
          const n = parseInt(res.content, 10);
          if (!Number.isNaN(n) && n > 0) {
            this.setData({ 'form.servings': n });
          }
        }
      }
    });
  },

  onBlockField(e) {
    const { tmp, key } = e.currentTarget.dataset;
    const blocks = this.data.form.blocks.map((b) =>
      b.tmpId === tmp ? { ...b, [key]: e.detail.value } : b
    );
    this.setData({ 'form.blocks': blocks });
  },

  onAddBlock() {
    const blocks = [...this.data.form.blocks, {
      tmpId: nextTmp(),
      name: '辅料',
      blockType: 'SINGLE',
      sortOrder: this.data.form.blocks.length,
      ingredients: []
    }];
    this.setData({ 'form.blocks': blocks });
  },

  onRemoveBlock(e) {
    const { tmp } = e.currentTarget.dataset;
    const blocks = this.data.form.blocks.filter((b) => b.tmpId !== tmp);
    this.setData({ 'form.blocks': blocks.length ? blocks : [{ tmpId: nextTmp(), name: '主料', blockType: 'SINGLE', sortOrder: 0, ingredients: [] }] });
  },

  onAddIngredient(e) {
    const { tmp } = e.currentTarget.dataset;
    const blocks = this.data.form.blocks.map((b) =>
      b.tmpId === tmp
        ? { ...b, ingredients: [...b.ingredients, { tmpId: nextTmp(), ingredientId: null, ingredientName: '', amountG: '', note: '' }] }
        : b
    );
    this.setData({ 'form.blocks': blocks });
  },

  onRemoveIngredient(e) {
    const { btmp, itmp } = e.currentTarget.dataset;
    const blocks = this.data.form.blocks.map((b) =>
      b.tmpId === btmp ? { ...b, ingredients: b.ingredients.filter((i) => i.tmpId !== itmp) } : b
    );
    this.setData({ 'form.blocks': blocks });
  },

  onIngredientField(e) {
    const { btmp, itmp, key } = e.currentTarget.dataset;
    const blocks = this.data.form.blocks.map((b) => {
      if (b.tmpId !== btmp) return b;
      return {
        ...b,
        ingredients: b.ingredients.map((i) =>
          i.tmpId === itmp ? { ...i, [key]: e.detail.value } : i
        )
      };
    });
    this.setData({ 'form.blocks': blocks });
  },

  onPickIngredient(e) {
    const { btmp, itmp } = e.currentTarget.dataset;
    console.log('[recipe-edit] onPickIngredient', { btmp, itmp, optsLen: this.data.ingredientOptions.length });
    const open = () => {
      const filtered = this.data.ingredientOptions;
      this.setData({
        pickerVisible: true,
        pickerKeyword: '',
        pickerFiltered: filtered,
        pickerTarget: { btmp, itmp }
      });
    };
    if (!this.data.ingredientOptions.length) {
      wx.showLoading({ title: '加载食材…', mask: true });
      this.loadIngredients().finally(() => {
        wx.hideLoading();
        if (!this.data.ingredientOptions.length) {
          wx.showToast({ title: '暂无食材可选择', icon: 'none' });
          return;
        }
        open();
      });
      return;
    }
    open();
  },

  onPickerInput(e) {
    const q = (e.detail.value || '').trim().toLowerCase();
    const list = this.data.ingredientOptions;
    let filtered = list;
    if (q) {
      filtered = list.filter((o) => {
        if (o.name && o.name.toLowerCase().includes(q)) return true;
        if (Array.isArray(o.aliases) && o.aliases.some((a) => a.toLowerCase().includes(q))) return true;
        return false;
      });
    }
    this.setData({ pickerKeyword: e.detail.value, pickerFiltered: filtered });
  },

  onPickerSelect(e) {
    const id = Number(e.currentTarget.dataset.id);
    const opts = this.data.ingredientOptions;
    const ing = opts.find((o) => o.id === id);
    const target = this.data.pickerTarget;
    if (!ing || !target) {
      this.setData({ pickerVisible: false, pickerTarget: null });
      return;
    }
    const { btmp, itmp } = target;
    const blocks = this.data.form.blocks.map((b) => {
      if (b.tmpId !== btmp) return b;
      return {
        ...b,
        ingredients: b.ingredients.map((i) =>
          i.tmpId === itmp ? { ...i, ingredientId: ing.id, ingredientName: ing.name, category: ing.category } : i
        )
      };
    });
    this.setData({ 'form.blocks': blocks, pickerVisible: false, pickerKeyword: '', pickerTarget: null });
  },

  onPickerCancel() {
    this.setData({ pickerVisible: false, pickerKeyword: '', pickerTarget: null });
  },

  onPickerMaskTap() {
    this.onPickerCancel();
  },

  noop() {},

  buildPayload() {
    const { form, recipeId } = this.data;
    return {
      name: form.name.trim(),
      description: form.description || '',
      coverImage: form.coverImage || '',
      visibility: form.visibility,
      servings: Number(form.servings) || 1,
      blocks: form.blocks.map((b, idx) => ({
        name: b.name || '主料',
        blockType: b.blockType || 'SINGLE',
        sortOrder: b.sortOrder == null ? idx : b.sortOrder,
        ingredients: b.ingredients
          .filter((i) => i.ingredientId && i.amountG)
          .map((i) => ({
            ingredientId: i.ingredientId,
            amountG: Number(i.amountG),
            note: i.note || ''
          }))
      })),
      tagIds: this.data.selectedTagIds
    };
  },

  async onSave() {
    const payload = this.buildPayload();
    if (!payload.name) {
      wx.showToast({ title: '请输入食谱名', icon: 'none' });
      return;
    }
    const allIngredients = payload.blocks.flatMap((b) => b.ingredients);
    if (allIngredients.length === 0) {
      wx.showToast({ title: '请至少添加 1 个食材', icon: 'none' });
      return;
    }
    try {
      if (this.data.recipeId) {
        // 有 recipeId 说明是从已有食谱进来，保存 = 另存为新食谱，不改原版
        await api.recipeCreate(payload);
        wx.showToast({ title: '已另存' });
      } else {
        await api.recipeCreate(payload);
        wx.showToast({ title: '已创建' });
      }
      setTimeout(() => wx.navigateBack(), 600);
    } catch (e) {
      console.error('save recipe failed', e);
      const msg = (e && (e.message || e.errMsg)) || '';
      wx.showToast({ title: msg.includes('bad SQL') ? '后端 SQL 错误' : '保存失败', icon: 'none' });
    }
  },

  // === 封面上传(压缩,≤2MB) ===
  onChooseCover() {
    wx.chooseMedia({
      count: 1,
      mediaType: ['image'],
      sizeType: ['compressed'],
      success: async res => {
        const file = res.tempFiles[0];
        if (file.size > 2 * 1024 * 1024) {
          wx.showToast({ title: '压缩后仍超过 2MB,请换图', icon: 'none' });
          return;
        }
        wx.showLoading({ title: '上传中' });
        try {
          const url = await api.uploadImage(file.tempFilePath);
          this.setData({ 'form.coverImage': url });
          wx.hideLoading();
          wx.showToast({ title: '已上传', icon: 'success' });
        } catch (e) {
          wx.hideLoading();
          wx.showToast({ title: '上传失败', icon: 'none' });
        }
      }
    });
  },

  // === 分享给朋友(落到烹饪换算页) ===
  onShareAppMessage() {
    if (!this.data.recipeId) {
      return { title: this.data.form.name || '无定珍食谱', path: '/pages/home/home' };
    }
    return {
      title: this.data.form.name || '来看这道菜',
      path: `/pages/cook/cook?id=${this.data.recipeId}`
    };
  },

  // === 添加到采购单(标准用量并入 OPEN 采购单) ===
  async onAddToOrder() {
    const items = [];
    for (const b of this.data.form.blocks) {
      for (const i of b.ingredients) {
        if (i.ingredientId && Number(i.amountG) > 0) {
          items.push({ ingredientId: i.ingredientId, amountG: Number(i.amountG) });
        }
      }
    }
    if (items.length === 0) {
      wx.showToast({ title: '先添加食材再并入', icon: 'none' });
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
            const created = await api.orderCreate(this.data.form.name ? this.data.form.name + ' · 采购单' : '我的采购单');
            orderId = created.id;
          } else {
            orderId = orders[res.tapIndex - 1].id;
          }
          await api.orderMergeItems(orderId, items);
          wx.showModal({ title: '已并入采购单', content: items.length + ' 种食材已并入', showCancel: false });
        } catch (e) { /* request 层已 toast */ }
      }
    });
  },

  // === 历史版本 ===
  async onShowVersions() {
    if (!this.data.recipeId) {
      wx.showToast({ title: '先保存才有历史版本', icon: 'none' });
      return;
    }
    let versions = [];
    try { versions = await api.recipeVersions(this.data.recipeId) || []; } catch (e) { return; }
    if (versions.length === 0) {
      wx.showToast({ title: '暂无历史版本', icon: 'none' });
      return;
    }
    wx.showActionSheet({
      itemList: versions.slice(0, 6).map(v => `v${v.version} · ${v.createdAt || ''}`),
      success: async res => {
        const v = versions[res.tapIndex];
        wx.showModal({
          title: `回滚到 v${v.version}`,
          content: '回滚会把该版本内容另存为一个新版本,当前版本不受影响',
          success: async r2 => {
            if (!r2.confirm) return;
            try {
              await api.recipeRollback(this.data.recipeId, v.version);
              wx.showToast({ title: '已回滚', icon: 'success' });
              this.loadDetail(this.data.recipeId);
            } catch (e) { /* request 层已 toast */ }
          }
        });
      }
    });
  },

  onDelete() {
    wx.showModal({
      title: '确认删除',
      content: '删除后不可恢复',
      success: async (res) => {
        if (res.confirm && this.data.recipeId) {
          try {
            await api.recipeDelete(this.data.recipeId);
            wx.showToast({ title: '已删除' });
            setTimeout(() => wx.navigateBack(), 600);
          } catch (e) { /* ignore */ }
        }
      }
    });
  }
});
