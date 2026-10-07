import test from 'node:test'
import assert from 'node:assert/strict'

const values = new Map()
globalThis.localStorage = { getItem: key => values.get(key) ?? null, setItem: (key, value) => values.set(key, String(value)), removeItem: key => values.delete(key) }
const { clearSession, currentUser, getToken, saveSession, validateSession } = await import('../src/features/accounts/session.js')
const user = { id: 1, username: 'user1', name: '使用者', role: 'user' }

test('a replaced token is revalidated and privileged checks can bypass the short cache', async () => {
  clearSession()
  let called = 0
  const fetch = async () => { called++; return { data: user } }
  saveSession('first-token', user)
  await validateSession(fetch)
  await validateSession(fetch)
  assert.equal(called, 1)
  await validateSession(fetch, { force: true })
  assert.equal(called, 2)
  saveSession('second-token', user)
  await validateSession(fetch)
  assert.equal(called, 3)
})

test('pending authentication from a logged-out session cannot restore the user', async () => {
  clearSession()
  saveSession('old-token', user)
  let finish
  const pending = validateSession(() => new Promise(resolve => { finish = resolve }))
  clearSession()
  finish({ data: user })
  assert.equal(await pending, null)
  assert.equal(currentUser.value, null)
  assert.equal(getToken(), null)
})

test('401 clears the active session, while temporary connection failures preserve its token', async () => {
  saveSession('network-token', user)
  await assert.rejects(validateSession(async () => { throw new Error('network') }), /network/)
  assert.equal(getToken(), 'network-token')
  await assert.rejects(validateSession(async () => { throw Object.assign(new Error('expired'), { response: { status: 401 } }) }), /expired/)
  assert.equal(getToken(), null)
})

test('account roles are refreshed and sensitive fields never enter cached user data', async () => {
  saveSession('role-token', user)
  await validateSession(async () => ({ data: { ...user, role: 'admin', passwordHash: 'hidden' } }))
  assert.equal(currentUser.value.role, 'admin')
  assert.equal('passwordHash' in currentUser.value, false)
  assert.equal(localStorage.getItem('user').includes('hidden'), false)
})
