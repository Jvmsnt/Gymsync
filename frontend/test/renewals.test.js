import assert from 'node:assert/strict'
import test from 'node:test'
import { isExpiring, needsRenewal } from '../src/features/members/renewals.js'

test('the renewal queue includes expired and missing passes alongside expiring passes', () => {
  const missing = { status: 'Expired', daysRemaining: -999 }
  const expired = { status: 'Expired', daysRemaining: -1 }
  const today = { status: 'Active', daysRemaining: 0 }
  const nextWeek = { status: 'Active', daysRemaining: 7 }
  const later = { status: 'Active', daysRemaining: 8 }
  const members = [missing, expired, today, nextWeek, later]
  assert.deepEqual(members.filter(isExpiring), [today, nextWeek])
  assert.deepEqual(members.filter(needsRenewal), [missing, expired, today, nextWeek])
})
