import assert from 'node:assert/strict'
import test from 'node:test'
import { visitDate } from '../src/features/visits/visitDate.js'

test('visits use the local calendar date on both sides of midnight', () => {
  assert.equal(visitDate(new Date(2026, 11, 31, 23, 59)), '2026-12-31')
  assert.equal(visitDate(new Date(2027, 0, 1, 0, 1)), '2027-01-01')
})
