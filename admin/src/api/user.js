import request from '@/utils/request'

export const userApi = {
  list: () => request.get('/users')
}
