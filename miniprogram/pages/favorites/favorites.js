// pages/favorites/favorites.js
const api = require('../../api/index');

Page({
  data: {
    groups: [],
    activeGroupId: null, // null = 未分组之外的全部
    scope: 'all',        // all | group:ID | none
    favorites: [],
    loading: true
  },

  onShow() {
    this.refresh();
  },

  async refresh(keepScope) {
    try {
      const groups = await api.favGroups() || [];
      const scope = keepScope || this.data.scope;
      this.setData({ groups });
      await this.loadFavorites(scope);
    } catch (e) {
      this.setData({ loading: false });
    }
  },

  async loadFavorites(scope) {
    this.setData({ loading: true, scope });
    try {
      let list;
      if (scope.startsWith('group:')) {
        list = await api.myFavorites(Number(scope.split(':')[1]));
      } else {
        list = await api.myFavorites();
        if (scope === 'none') list = list.filter(f => !f.groupId);
      }
      // 拉食谱摘要信息
      const detail = await Promise.all(list.map(f => api.recipeDetail(f.recipeId).catch(() => null)));
      const favorites = list.map((f, i) => ({
        ...f,
        recipe: detail[i] ? { name: detail[i].name, ownerNickname: detail[i].ownerNickname, servings: detail[i].servings } : { name: '(食谱不存在)' }
      }));
      this.setData({ favorites, loading: false });
    } catch (e) {
      this.setData({ loading: false });
    }
  },

  onScopeTap(e) {
    const scope = e.currentTarget.dataset.scope;
    this.loadFavorites(scope);
  },

  onFavTap(e) {
    const id = e.currentTarget.dataset.recipeId;
    wx.navigateTo({ url: `/pages/cook/cook?id=${id}` });
  },

  // 取消收藏
  async onUnfavorite(e) {
    const recipeId = e.currentTarget.dataset.recipeId;
    try {
      await api.favoriteToggle(recipeId);
      wx.showToast({ title: '已取消收藏', icon: 'none' });
      this.refresh();
    } catch (e) { /* request 层已 toast */ }
  },

  // 移动到分组
  onMove(e) {
    const recipeId = e.currentTarget.dataset.recipeId;
    const groups = this.data.groups;
    if (groups.length === 0) {
      wx.showToast({ title: '还没有分组，先新建一个', icon: 'none' });
      return;
    }
    wx.showActionSheet({
      itemList: groups.slice(0, 6).map(g => g.name),
      success: async res => {
        try {
          const r = await api.favoriteToggle(recipeId, groups[res.tapIndex].id);
          if (r.favorited) {
            wx.showToast({ title: '已移动', icon: 'none' });
            this.refresh();
          }
        } catch (err) { /* request 层已 toast */ }
      }
    });
  },

  // 新建分组
  onCreateGroup() {
    wx.showModal({
      title: '新建分组',
      editable: true,
      placeholderText: '分组名',
      success: async res => {
        if (!res.confirm || !res.content || !res.content.trim()) return;
        try {
          await api.favGroupCreate(res.content.trim());
          this.refresh();
          wx.showToast({ title: '已创建', icon: 'success' });
        } catch (e) { /* request 层已 toast */ }
      }
    });
  },

  onManageGroup(e) {
    const id = Number(e.currentTarget.dataset.id);
    const g = this.data.groups.find(x => x.id === id);
    if (!g) return;
    wx.showActionSheet({
      itemList: ['重命名', '删除分组'],
      success: res => {
        if (res.tapIndex === 0) {
          wx.showModal({
            title: '重命名分组',
            editable: true,
            content: g.name,
            success: async r2 => {
              if (r2.confirm && r2.content && r2.content.trim()) {
                await api.favGroupRename(id, r2.content.trim());
                this.refresh();
              }
            }
          });
        } else if (res.tapIndex === 1) {
          wx.showModal({
            title: '删除分组',
            content: '组内收藏将移到"未分组"，确认删除？',
            success: async r2 => {
              if (r2.confirm) {
                await api.favGroupDelete(id);
                if (this.data.scope === `group:${id}`) this.setData({ scope: 'all' });
                this.refresh('all');
                wx.showToast({ title: '已删除', icon: 'none' });
              }
            }
          });
        }
      }
    });
  }
});
