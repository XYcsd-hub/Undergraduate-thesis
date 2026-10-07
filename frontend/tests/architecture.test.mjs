import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync, readdirSync } from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { routes, homePaths, menuFor } from '../src/app/navigation.js'
import client, { configureSessionAdapter } from '../src/shared/http/client.js'

const root = fileURLToPath(new URL('../src/', import.meta.url))
function files(directory) {
  return readdirSync(directory, { withFileTypes: true }).flatMap(item => item.isDirectory() ? files(path.join(directory, item.name)) : [path.join(directory, item.name)])
}

test('shared capabilities have no imports from business features or legacy facades', () => {
  for (const file of files(path.join(root, 'shared'))) {
    const source = readFileSync(file, 'utf8')
    const dependencies = [...source.matchAll(/(?:from\s+|import\s*\()(['"])([^'"]+)\1/g)].map(match => match[2])
    assert.ok(!dependencies.some(name => /features|@\/api|@\/store|@\/utils/.test(name)), path.relative(root, file))
  }
})

test('pages depend on explicit feature APIs and shared capabilities', () => {
  for (const file of files(path.join(root, 'views'))) {
    assert.ok(!/from ['"]@\/(?:api|utils\/forms|utils\/map|store\/session)['"]/.test(readFileSync(file, 'utf8')), path.relative(root, file))
  }
})

test('module route metadata owns the complete navigation and permission matrix', () => {
  assert.equal(new Set(routes.map(route => route.path)).size, routes.length)
  assert.equal(routes.length, 13)
  assert.deepEqual(homePaths, { admin: '/', user: '/user-dashboard' })
  assert.deepEqual(menuFor('admin').map(item => item.path), ['/', '/vehicles', '/tracking', '/parking', '/stations', '/workorders', '/personnel', '/incidents', '/maintenance', '/accounts'])
  assert.deepEqual(menuFor('user').map(item => item.path), ['/', '/vehicles', '/tracking', '/parking', '/user-incidents'])
  for (const item of menuFor('admin').concat(menuFor('user'))) assert.ok(routes.some(route => route.path === item.path))
  assert.equal(routes.find(route => route.path === '/workorders').meta.role, 'admin')
  assert.equal(routes.find(route => route.path === '/user-incidents').meta.role, 'user')
})

test('HTTP session adapter attaches the current token and stale 401 cannot clear a replacement session', async () => {
  const oldAdapter = client.defaults.adapter
  let token = 'old-test-session', cleared = 0
  configureSessionAdapter({ getToken: () => token, clearSession: () => { cleared++; token = null } })
  client.defaults.adapter = async config => {
    assert.equal(config.headers.Authorization, 'Bearer old-test-session')
    token = 'replacement-test-session'
    const error = new Error('HTTP failure')
    error.config = config
    error.response = { status: 401, data: { message: '旧会话失效' }, config }
    throw error
  }
  try {
    await assert.rejects(client.get('/vehicles'), /旧会话失效/)
    assert.equal(cleared, 0)
    assert.equal(token, 'replacement-test-session')
  } finally {
    client.defaults.adapter = oldAdapter
    configureSessionAdapter({ getToken: () => null, clearSession() {} })
  }
})
