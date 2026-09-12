import request from '@/utils/request'

export const statsApi = {
  overview: () => request.get('/stats/overview')
}

export const orderApi = {
  all: (params) => request.get('/orders/all', { params }),
  detail: (id) => request.get(`/orders/${id}`)
}
