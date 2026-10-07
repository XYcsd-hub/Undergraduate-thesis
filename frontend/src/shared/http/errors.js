export function apiErrorMessage(error) {
  const body = error?.response?.data
  if (typeof body?.message === 'string' && body.message) return body.message
  if (typeof body?.detail === 'string' && body.detail) return body.detail
  if (error?.code === 'ECONNABORTED' || error?.code === 'ETIMEDOUT') return '请求超时，请稍后重试'
  if (!error?.response && error?.code === 'ERR_NETWORK') return '无法连接服务，请检查后端是否已启动'
  return error?.message || '请求失败'
}
