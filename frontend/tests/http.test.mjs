import test from 'node:test'
import assert from 'node:assert/strict'
import { apiErrorMessage } from '../src/utils/http.js'

test('HTTP errors expose the wrapped business message and normalize network failures', () => {
  assert.equal(apiErrorMessage({ message: 'Request failed with status code 409', response: { data: { message: '人员已有活动工单' } } }), '人员已有活动工单')
  assert.equal(apiErrorMessage({ code: 'ECONNABORTED' }), '请求超时，请稍后重试')
  assert.equal(apiErrorMessage({ code: 'ERR_NETWORK' }), '无法连接服务，请检查后端是否已启动')
})
