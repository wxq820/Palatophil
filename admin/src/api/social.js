import request from '@/utils/request'

export const tagApi = {
  list: () => request.get('/recipe-tags'),
  createPublic: (name) => request.post('/recipe-tags', { name }),
  rename: (id, name) => request.put(`/recipe-tags/${id}`, { name }),
  remove: (id) => request.delete(`/recipe-tags/${id}`)
}

export const reportApi = {
  list: (status) => request.get('/social/reports', { params: status ? { status } : {} }),
  handle: (id, action) => request.put(`/social/reports/${id}`, { action })
}
