import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createWorkspace } from '../src/lib/workspace.js'

test('a report failure cannot discard the roster', async () => {
  let data
  const errors = []
  const roster = [{ userId: 4 }]
  const read = async (path) => {
    if (path === '/api/reports') {
      throw new Error('offline')
    }
    return { members: roster }
  }
  const desk = createWorkspace(read, (state) => { data = state }, (message) => errors.push(message))
  await desk.refresh()
  assert.equal(data.members[0].userId, 4)
  assert.equal(errors.length, 1)
  assert.match(errors[0], /reports/)
})

test('confirmed creates, renewals and deletes survive a failed or late roster read', async () => {
  let data
  const earlier = Promise.withResolvers()
  let initial = true
  const read = async (path) => {
    if (path !== '/api/members') {
      return {}
    }
    if (initial) {
      initial = false
      return earlier.promise
    }
    throw new Error('offline')
  }
  const desk = createWorkspace(read, (state) => { data = state }, () => {})
  const pending = desk.refresh()
  await desk.saved({ userId: 1, endDate: '2027-01-31' })
  await desk.saved({ userId: 1, endDate: '2027-02-28' })
  earlier.resolve({ members: [] })
  await pending
  assert.deepEqual(data.members, [{ userId: 1, endDate: '2027-02-28' }])
  await desk.removed(1)
  assert.deepEqual(data.members, [])
})

test('signing out discards pending reads and warnings', async () => {
  const events = []
  const desk = createWorkspace(async (path) => {
    if (path === '/api/reports') {
      throw new Error('offline')
    }
    return {}
  }, (state) => events.push(state), (warning) => events.push(warning))
  const pending = desk.refresh()
  desk.cancel()
  await pending
  assert.deepEqual(events, [])
})
