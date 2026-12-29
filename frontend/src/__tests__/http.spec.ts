import { describe, expect, it } from 'vitest'

import { getErrorMessage } from '@/api/http'

function axiosError(response?: { status: number; statusText?: string; data: unknown }, extra = {}) {
  return {
    isAxiosError: true,
    message: 'Request failed',
    ...extra,
    response,
  }
}

describe('getErrorMessage', () => {
  it('keeps full backend validation message and request metadata', () => {
    const message = getErrorMessage(
      axiosError({
        status: 400,
        statusText: 'Bad Request',
        data: {
          code: 40001,
          message: '参数校验失败：boundary：边界至少需要 3 个顶点',
          details: { boundary: '边界至少需要 3 个顶点' },
          requestId: 'req-123',
        },
      }),
    )
    expect(message).toContain('参数校验失败：boundary：边界至少需要 3 个顶点')
    expect(message.match(/boundary：边界至少需要 3 个顶点/g)?.length).toBe(1)
    expect(message).toContain('错误码：40001')
    expect(message).toContain('请求 ID：req-123')
  })

  it('appends field details when the backend only sends a generic message', () => {
    const message = getErrorMessage(
      axiosError({
        status: 400,
        data: {
          code: 40001,
          message: '参数校验失败',
          details: { username: '用户名不能为空', password: '密码不能为空' },
        },
      }),
    )
    expect(message).toContain('username：用户名不能为空')
    expect(message).toContain('password：密码不能为空')
  })

  it('explains network and timeout failures instead of returning a vague message', () => {
    expect(
      getErrorMessage(axiosError(undefined, { message: 'Network Error', code: 'ERR_NETWORK' })),
    ).toContain('无法连接服务器')
    expect(
      getErrorMessage(
        axiosError(undefined, { code: 'ECONNABORTED', message: 'timeout of 10000ms exceeded' }),
      ),
    ).toContain('请求超时')
    expect(
      getErrorMessage(
        axiosError({ status: 502, statusText: 'Bad Gateway', data: '<html></html>' }),
      ),
    ).toContain('HTTP 502')
  })
})
