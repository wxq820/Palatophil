// pages/session-edit/session-edit.js
const api = require('../../api/index');
const ws = require('../../utils/ws');
const draftStorage = require('../../utils/draft-storage');
const app = getApp();

const AUTO_SAVE_INTERVAL = 20000; // 20s

Page({
  data: {
    sessionId: null,
    shareToken: '',
    isOwner: false,
    session: null,
    members: [],
    recipe: null,
    blocks: [],           // 食材块（本地编辑状态）
    ingredientOptions: [], // 食材下拉选项
    remainingSeconds: 0,  // 剩余秒数
    editing: false,       // 是否正在编辑
    connected: false,     // WS 连接状态
    myUserId: null,
    dishNotes: [],        // 会话菜品忌口备注（多人）
    noteInput: '',
    noteDishKey: ''
  },

  _autoSaveTimer: null,
  _countdownTimer: null,
  _lastPayload: null,

  onLoad(query) {
    const sessionId = Number(query.id);
    const shareToken = query.shareToken || '';
    const isOwner = query.isOwner === '1' || query.isOwner === '1';
    this.setData({ sessionId, shareToken, isOwner });

    // 分享卡片被动入口:未登录先静默登录,再凭 shareToken 自动入会
    const boot = async () => {
      if (query.join === '1' && shareToken) {
        try {
          if (!app.globalData.token) await require('../../utils/auth').wxLogin();
          await api.sessionJoin({ shareToken });
          wx.showToast({ title: '已加入会话', icon: 'success' });
        } catch (e) {
          // 已在会话中/会话已结束等情况,继续尝试加载
          console.warn('auto join failed', e);
        }
      }
      const user = app.globalData.user;
      if (user) this.setData({ myUserId: user.id });
      this.loadSession(sessionId);
      this.loadIngredients();
      this.connectWS();
      this.startAutoSave();
      this.startCountdown();
    };
    boot();
  },

  onUnload() {
    this.cleanup();
  },

  onShow() {
    // 切回前台：恢复本地草稿
    const { sessionId, editing } = this.data;
    if (!editing) return;
    const local = draftStorage.validate(sessionId);
    if (local && local.blocks) {
      // 如果本地草稿比 blocks 新（本地保存过），恢复它
      const current = this.buildPayload();
      if (JSON.stringify(local) !== JSON.stringify(current)) {
        wx.showModal({
          title: '恢复草稿',
          content: '检测到本地有未提交的编辑，是否恢复？',
          success: res => {
            if (res.confirm) {
              this.setData({ blocks: local.blocks });
            }
          }
        });
      }
    }
  },

  async loadSession(id) {
    try {
      const r = await api.sessionGet(id);
      const session = r.data;
      this.setData({ session });

      // 加载关联食谱
      if (session.recipeId) {
        try {
          const recipe = await api.recipeDetail(session.recipeId);
          if (recipe.data) {
            // 初始化编辑 blocks
            this.setData({ recipe: recipe.data });
            const blocks = this.initBlocksFromRecipe(recipe.data);
            this.setData({ blocks });

            // 尝试恢复草稿
            const saved = draftStorage.load(id);
            if (saved && saved.payload && saved.payload.blocks) {
              this.setData({ blocks: saved.payload.blocks });
            }
          }
        } catch (e) {
          console.error('load recipe failed', e);
        }
      }

      // 更新成员列表
      if (session.members) {
        this.setData({ members: session.members });
      }

      // 计算剩余时间
      if (session.expiresAt) {
        const remain = this.calcRemainingSeconds(session.expiresAt);
        this.setData({ remainingSeconds: remain });
      }

      // 加载菜品忌口备注
      this.loadDishNotes();
    } catch (e) {
      console.error('load session failed', e);
    }
  },

  async loadDishNotes() {
    const { sessionId, session } = this.data;
    if (!sessionId) return;
    try {
      const r = await api.dishNotes(sessionId, session && session.recipeId);
      this.setData({ dishNotes: (r && r.data) || [] });
    } catch (e) { /* 忽略：备注是辅助功能 */ }
  },

  onNoteInput(e) {
    this.setData({ noteInput: e.detail.value });
  },

  async onAddNote() {
    const { sessionId, session, noteInput, noteDishKey } = this.data;
    const content = (noteInput || '').trim();
    if (!content) {
      wx.showToast({ title: '请输入备注内容', icon: 'none' });
      return;
    }
    try {
      await api.dishNoteAdd(sessionId, {
        recipeId: session && session.recipeId,
        dishKey: noteDishKey || '',
        content
      });
      this.setData({ noteInput: '' });
      this.loadDishNotes();
      wx.showToast({ title: '已添加备注', icon: 'success' });
    } catch (e) {
      wx.showToast({ title: (e && e.message) || '添加失败', icon: 'none' });
    }
  },

  onEditNote(e) {
    const { id, content } = e.currentTarget.dataset;
    wx.showModal({
      title: '修改备注',
      editable: true,
      placeholderText: '输入新的备注内容',
      content: content || '',
      success: async res => {
        if (!res.confirm || !(res.content || '').trim()) return;
        try {
          await api.dishNoteUpdate(id, res.content.trim());
          this.loadDishNotes();
        } catch (err) {
          wx.showToast({ title: (err && err.message) || '修改失败', icon: 'none' });
        }
      }
    });
  },

  onDeleteNote(e) {
    const id = e.currentTarget.dataset.id;
    wx.showModal({
      title: '删除备注',
      content: '确认删除这条忌口备注？',
      success: async res => {
        if (!res.confirm) return;
        try {
          await api.dishNoteDelete(id);
          this.loadDishNotes();
        } catch (err) {
          wx.showToast({ title: (err && err.message) || '删除失败', icon: 'none' });
        }
      }
    });
  },

  async loadIngredients() {
    try {
      const data = await api.ingredientPage({ page: 1, size: 200 });
      this.setData({ ingredientOptions: Array.isArray(data) ? data : (data.records || []) });
    } catch {}
  },

  initBlocksFromRecipe(recipe) {
    if (!recipe.blocks) return [{ tmpId: 'b1', name: '主料', ingredients: [] }];
    return recipe.blocks.map((b, bi) => ({
      tmpId: 'b' + bi,
      id: b.id,
      name: b.name,
      blockType: b.blockType,
      ingredients: (b.ingredients || []).map((i, ii) => ({
        tmpId: 'i' + bi + '_' + ii,
        ingredientId: i.ingredientId,
        ingredientName: i.ingredientName,
        amountG: i.amountG != null ? String(i.amountG) : '',
        note: i.note || ''
      }))
    }));
  },

  // WebSocket
  connectWS() {
    const app = getApp();
    const baseUrl = (app.globalData.baseUrl || 'http://localhost:8080').replace(/^http/, 'ws');
    const token = app.globalData.token;
    const wsUrl = `${baseUrl}/ws/session${token ? '?token=' + token : ''}`;
    ws.connect(wsUrl);

    ws.on('open', () => {
      this.setData({ connected: true });
      this.sendJoin();
    });

    ws.on('close', () => {
      this.setData({ connected: false });
    });

    ws.on('max_reconnect', () => {
      wx.showToast({ title: '连接断开，请检查网络', icon: 'none' });
    });

    // WS 消息处理
    ws.on('msg_member_list', this.onMemberList.bind(this));
    ws.on('msg_joined', this.onJoined.bind(this));
    ws.on('msg_left', this.onLeft.bind(this));
    ws.on('msg_draft_update', this.onDraftUpdate.bind(this));
    ws.on('msg_draft_commit', this.onDraftCommit.bind(this));
    ws.on('msg_closing', this.onClosing.bind(this));
    ws.on('msg_error', this.onWsError.bind(this));
    ws.on('msg_pong', () => {});
  },

  sendJoin() {
    const { sessionId } = this.data;
    const user = app.globalData.user;
    ws.send({
      type: 'join',
      sessionId,
      nickname: user ? user.nickname : '游客',
      token: app.globalData.token || null
    });
  },

  onMemberList(msg) {
    if (msg.members) this.setData({ members: msg.members });
  },

  onJoined(msg) {
    const user = app.globalData.user;
    if (msg.userId && msg.userId !== '' && Number(msg.userId) !== this.data.myUserId) {
      wx.showToast({ title: `${msg.nickname} 加入了会话`, icon: 'none', duration: 2000 });
    }
    // 刷新成员列表
    api.sessionMembers(this.data.sessionId).then(r => {
      if (r.data) this.setData({ members: r.data });
    });
  },

  onLeft(msg) {
    wx.showToast({ title: `${msg.nickname || '某成员'} 离开了`, icon: 'none', duration: 2000 });
    api.sessionMembers(this.data.sessionId).then(r => {
      if (r.data) this.setData({ members: r.data });
    });
  },

  onDraftUpdate(msg) {
    // 收到其他人的草稿更新，显示到对应行（标记为他人更新）
    // 这里简单展示 Toast，实际可细化到行级高亮
    if (msg.userId && Number(msg.userId) !== this.data.myUserId) {
      wx.showToast({ title: `${msg.nickname} 更新了草稿`, icon: 'none', duration: 1500 });
    }
  },

  onDraftCommit(msg) {
    if (msg.userId && Number(msg.userId) !== this.data.myUserId) {
      wx.showToast({ title: `${msg.nickname} 提交了草稿`, icon: 'none' });
    }
  },

  onClosing(msg) {
    wx.showModal({
      title: '会话已结束',
      content: msg.reason || '会话已被创建者关闭',
      showCancel: false,
      success: () => wx.navigateBack()
    });
  },

  onWsError(msg) {
    console.error('WS error', msg);
  },

  // 自动暂存
  startAutoSave() {
    this._autoSaveTimer = setInterval(() => {
      if (!this.data.editing) return;
      const payload = this.buildPayload();
      const json = JSON.stringify(payload);
      if (json === this._lastPayload) return;
      this._lastPayload = json;
      draftStorage.save(this.data.sessionId, payload);
      // WS 自动暂存
      ws.send({ type: 'draft_update', sessionId: this.data.sessionId, payload: json });
    }, AUTO_SAVE_INTERVAL);
  },

  // 倒计时
  startCountdown() {
    this._countdownTimer = setInterval(() => {
      const { remainingSeconds } = this.data;
      if (remainingSeconds <= 0) {
        clearInterval(this._countdownTimer);
        return;
      }
      this.setData({ remainingSeconds: remainingSeconds - 1 });
    }, 1000);
  },

  formatCountdown(seconds) {
    if (seconds <= 0) return '已过期';
    const h = Math.floor(seconds / 3600);
    const m = Math.floor((seconds % 3600) / 60);
    const s = seconds % 60;
    if (h > 0) return `${h}时${m}分`;
    if (m > 0) return `${m}分${s}秒`;
    return `${s}秒`;
  },

  getInitial(str) {
    const s = String(str || '?');
    return s.trim()[0] || '?';
  },

  calcRemainingSeconds(expiresAt) {
    if (!expiresAt) return 0;
    const exp = new Date(expiresAt.replace(' ', 'T')).getTime();
    return Math.max(0, Math.floor((exp - Date.now()) / 1000));
  },

  // 草稿操作
  onStartEdit() {
    this.setData({ editing: true });
  },

  onCancelEdit() {
    this.setData({ editing: false });
  },

  onAddBlock() {
    const blocks = [...this.data.blocks, {
      tmpId: 'b' + Date.now(),
      name: '辅料',
      blockType: 'SINGLE',
      ingredients: []
    }];
    this.setData({ blocks });
  },

  onRemoveBlock(e) {
    const { tmp } = e.currentTarget.dataset;
    const blocks = this.data.blocks.filter(b => b.tmpId !== tmp);
    this.setData({ blocks: blocks.length ? blocks : [{ tmpId: 'b1', name: '主料', ingredients: [] }] });
  },

  onBlockField(e) {
    const { tmp, key } = e.currentTarget.dataset;
    const blocks = this.data.blocks.map(b => b.tmpId === tmp ? { ...b, [key]: e.detail.value } : b);
    this.setData({ blocks });
  },

  onAddIngredient(e) {
    const { tmp } = e.currentTarget.dataset;
    const blocks = this.data.blocks.map(b =>
      b.tmpId === tmp
        ? { ...b, ingredients: [...b.ingredients, { tmpId: 'i' + Date.now(), ingredientId: null, ingredientName: '', amountG: '', note: '' }] }
        : b
    );
    this.setData({ blocks });
  },

  onRemoveIngredient(e) {
    const { btmp, itmp } = e.currentTarget.dataset;
    const blocks = this.data.blocks.map(b =>
      b.tmpId === btmp ? { ...b, ingredients: b.ingredients.filter(i => i.tmpId !== itmp) } : b
    );
    this.setData({ blocks });
  },

  onIngredientField(e) {
    const { btmp, itmp, key } = e.currentTarget.dataset;
    const blocks = this.data.blocks.map(b => {
      if (b.tmpId !== btmp) return b;
      return { ...b, ingredients: b.ingredients.map(i => i.tmpId === itmp ? { ...i, [key]: e.detail.value } : i) };
    });
    this.setData({ blocks });
  },

  onPickIngredient(e) {
    const { btmp, itmp } = e.currentTarget.dataset;
    const opts = this.data.ingredientOptions;
    if (!opts.length) { wx.showToast({ title: '暂无食材', icon: 'none' }); return; }
    wx.showActionSheet({
      itemList: opts.map(o => `${o.name} (${o.category})`),
      success: res => {
        const ing = opts[res.tapIndex];
        const blocks = this.data.blocks.map(b => {
          if (b.tmpId !== btmp) return b;
          return {
            ...b,
            ingredients: b.ingredients.map(i =>
              i.tmpId === itmp ? { ...i, ingredientId: ing.id, ingredientName: ing.name, category: ing.category } : i
            )
          };
        });
        this.setData({ blocks });
      }
    });
  },

  onRemoveIngredient(e) {
    const { btmp, itmp } = e.currentTarget.dataset;
    const blocks = this.data.blocks.map(b =>
      b.tmpId === btmp ? { ...b, ingredients: b.ingredients.filter(i => i.tmpId !== itmp) } : b
    );
    this.setData({ blocks });
  },

  buildPayload() {
    return {
      blocks: this.data.blocks.map(b => ({
        name: b.name || '主料',
        blockType: b.blockType || 'SINGLE',
        sortOrder: b.sortOrder || 0,
        ingredients: b.ingredients
          .filter(i => i.ingredientId && i.amountG)
          .map(i => ({
            ingredientId: i.ingredientId,
            amountG: Number(i.amountG),
            note: i.note || ''
          }))
      }))
    };
  },

  // 手动提交草稿
  async onCommit() {
    const payload = this.buildPayload();
    const json = JSON.stringify(payload);

    try {
      await api.draftCommit(this.data.sessionId, json);
      draftStorage.remove(this.data.sessionId);
      ws.send({ type: 'draft_commit', sessionId: this.data.sessionId, payload: json });
      this.setData({ editing: false });
      wx.showToast({ title: '已提交', icon: 'none' });
    } catch (e) {
      wx.showToast({ title: e.message || '提交失败', icon: 'none' });
    }
  },

  // 关闭会话（仅创建者）
  async onCloseSession() {
    wx.showModal({
      title: '确认关闭',
      content: '关闭后所有人将被移出会话，可直接生成采购清单',
      success: async res => {
        if (!res.confirm) return;
        try {
          await api.sessionClose(this.data.sessionId);
          ws.send({ type: 'leave', sessionId: this.data.sessionId });
          // 关闭后顺势生成采购清单
          wx.showModal({
            title: '生成采购清单',
            content: '会话已关闭，是否立即合并各成员用量生成采购清单？',
            success: async r2 => {
              if (!r2.confirm) {
                setTimeout(() => wx.navigateBack(), 300);
                return;
              }
              try {
                const order = await api.orderGenerate(this.data.sessionId);
                wx.redirectTo({ url: `/pages/order-detail/order-detail?id=${order.id}` });
              } catch (e) {
                wx.navigateBack();
              }
            }
          });
        } catch (e) {
          wx.showToast({ title: e.message || '关闭失败', icon: 'none' });
        }
      }
    });
  },

  // 分享给朋友(卡片点开直接进会话并自动入会)
  onShareAppMessage() {
    return {
      title: (this.data.session && this.data.session.title || '备菜会话') + ' · 来一起备菜',
      path: `/pages/session-edit/session-edit?id=${this.data.sessionId}&shareToken=${this.data.shareToken}&join=1`
    };
  },

  // 复制分享码
  onShare() {
    wx.showModal({
      title: '分享会话',
      content: '分享码：' + this.data.shareToken + '\n复制后发给朋友即可加入',
      confirmText: '复制',
      success: res => {
        if (res.confirm) {
          wx.setClipboardData({ data: this.data.shareToken, success: () => wx.showToast({ title: '已复制', icon: 'none' }) });
        }
      }
    });
  },

  cleanup() {
    if (this._autoSaveTimer) { clearInterval(this._autoSaveTimer); this._autoSaveTimer = null; }
    if (this._countdownTimer) { clearInterval(this._countdownTimer); this._countdownTimer = null; }
    ws.off('msg_member_list');
    ws.off('msg_joined');
    ws.off('msg_left');
    ws.off('msg_draft_update');
    ws.off('msg_draft_commit');
    ws.off('msg_closing');
    ws.off('msg_error');
    ws.off('msg_pong');
    ws.close();
  }
});
