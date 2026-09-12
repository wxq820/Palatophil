// utils/request.js
// 统一请求封装：自动注入 JWT
const app = getApp();

function clean(data) {
  if (!data) return {};
  const out = {};
  for (const k of Object.keys(data)) {
    if (data[k] !== undefined && data[k] !== null && data[k] !== '') {
      out[k] = data[k];
    }
  }
  return out;
}

function request({ url, method = 'GET', data, header = {}, needAuth = true }) {
  return new Promise((resolve, reject) => {
    if (needAuth && app.globalData.token) {
      header.Authorization = 'Bearer ' + app.globalData.token;
    }
    wx.request({
      url: app.globalData.baseUrl + url,
      method,
      data: clean(data),
      header,
      success: (res) => {
        const body = res.data || {};
        if (res.statusCode === 200 && body.code === 0) {
          resolve(body.data);
        } else if (res.statusCode === 401) {
          app.logout();
          wx.showToast({ title: '请重新登录', icon: 'none' });
          reject(body);
        } else {
          wx.showToast({ title: body.message || '请求失败', icon: 'none' });
          reject(body);
        }
      },
      fail: (err) => {
        // 网络失效 → 统一错误页(页面级;防抖避免并发请求重复跳转)
        if (!getApp()._errPageShown) {
          getApp()._errPageShown = true;
          setTimeout(() => { getApp()._errPageShown = false; }, 3000);
          wx.navigateTo({ url: '/pages/error/error?type=network', fail: () => {} });
        }
        reject(err);
      }
    });
  });
}

module.exports = { request };
