import assert from 'node:assert/strict'
import { writeFileSync } from 'node:fs'
import { join } from 'node:path'

export async function drive(page, db, proof) {
  const button = name => page.getByRole('button', { name })
  const navigate = name => page.locator('aside').getByRole('button', { name }).click()
  const capture = async name => {
    console.log(name)
    await page.screenshot({ path: join(proof, name + '.png'), animations: 'disabled' })
    writeFileSync(join(proof, name + '.txt'), await page.locator('body').ariaSnapshot())
  }
  const form = page.getByRole('dialog')
  const field = name => form.getByText(name + ' *', { exact: true }).locator('..')
  await navigate(/^Members\b/)
  await page.getByRole('main').getByRole('button', { name: 'Register Member', exact: true }).click()
  for (const [name, value] of Object.entries({
    Username: 'qa_river', Password: 'SyntheticPass42', 'First Name': 'River', 'Last Name': 'Vega',
    'Contact No.': '09123456789', 'Emergency Contact Name': 'Sky Vega', 'Emergency Contact No.': '09987654321'
  })) await field(name).locator('input').fill(value)
  await button(/Activate Pass.*1000/).waitFor()
  await field('Membership Rate Tier').getByRole('combobox').click()
  await page.getByRole('option', { name: /Student/ }).click()
  await field('Student ID Number').locator('input').fill('2026-00418-IC-0')
  await capture('01-student-price')
  await button(/Activate Pass.*850/).click()
  const member = page.getByRole('row', { name: /River Vega/ })
  await member.waitFor()
  await capture('02-registration')
  const user = db.prepare("SELECT user_id, discount_type FROM User WHERE username='qa_river'").get()
  assert.equal(user.discount_type, 'Student')
  const passes = () => db.prepare('SELECT start_date, end_date, fee_paid, discount_type FROM Membership WHERE user_id=? ORDER BY membership_id').all(user.user_id)
  assert.deepEqual(passes().map(p => p.fee_paid), [850])

  await member.click()
  const preview = await page.getByText('Next +1 Month Renewal Preview').locator('..').locator('p').last().innerText()
  await capture('03-renewal-preview')
  await button(/Renew \+1 Month/).click()
  await page.getByText(/Cycle #0002/).waitFor()
  const cycles = passes()
  assert.deepEqual(cycles.map(p => p.fee_paid), [850, 850])
  assert.ok(cycles.every(p => p.discount_type === 'Student'))
  assert.equal(cycles[1].start_date + ' to ' + cycles[1].end_date, preview)
  await capture('04-renewal-history')
  await button('Close drawer').click()

  await navigate(/^Check-in\b/)
  await page.getByPlaceholder(/Scan Pass/).fill('@qa_river')
  await capture('05-check-in')
  await button('Check In & Reserve Stations').click()
  await page.getByText(/Program:/).waitFor()
  const visits = db.prepare('SELECT checkin_id, workout_plan_id, split_day_label FROM MemberCheckIn WHERE user_id=? AND time_out IS NULL').all(user.user_id)
  assert.equal(visits.length, 1)
  const visit = visits[0]
  const stations = db.prepare('SELECT station_name, exercise_id FROM StationReservation WHERE checkin_id=? ORDER BY slot_order').all(visit.checkin_id)
  const plan = db.prepare('SELECT e.exercise_id, e.name FROM WorkoutPlan p JOIN WorkoutPlanExercise w USING(workout_plan_id) JOIN Exercise e USING(exercise_id) WHERE p.user_id=? AND p.workout_plan_id=? AND w.day_of_week=?').all(user.user_id, visit.workout_plan_id, visit.split_day_label)
  assert.ok(plan.length > 0)
  assert.deepEqual(stations.map(s => s.exercise_id).sort(), plan.map(e => e.exercise_id).sort())
  for (const exercise of plan) await page.getByText(exercise.name, { exact: true }).first().waitFor()
  for (const station of stations) await page.getByText(station.station_name, { exact: true }).first().waitFor()
  await capture('06-workout-stations')

  await navigate(/^Dashboard$/)
  const dashboard = page.getByRole('main', { name: 'Dashboard' })
  await dashboard.getByRole('button', { name: /Member check-ins 1 1 on the floor now/ }).waitFor()
  await dashboard.getByRole('searchbox').fill('qa_river')
  const renew = dashboard.getByRole('button', { name: 'Renew River Vega' })
  await renew.click()
  const confirm = page.getByRole('dialog', { name: 'Renew for one month?' })
  const dates = (await confirm.innerText()).match(/(\d{4}-\d{2}-\d{2}) – (\d{4}-\d{2}-\d{2})/)
  assert.ok(dates, 'Expected the renewal date range in the confirmation')
  await capture('07-dashboard-preview')
  await page.keyboard.press('Escape')
  await confirm.waitFor({ state: 'hidden' })
  await renew.and(page.locator(':focus')).waitFor()
  assert.deepEqual(passes(), cycles)

  await renew.click()
  await confirm.getByRole('button', { name: 'Renew pass' }).click()
  await dashboard.locator(`time[datetime="${dates[2]}"]`).waitFor()
  const saved = passes()
  assert.equal(saved.length, 3)
  assert.deepEqual(saved.slice(0, 2), cycles)
  const last = saved.at(-1)
  assert.deepEqual([last.start_date, last.end_date, last.fee_paid, last.discount_type],
    [dates[1], dates[2], 850, 'Student'])
  await capture('08-dashboard-renewed')
  writeFileSync(join(proof, 'sqlite.json'), JSON.stringify({ user, cycles: saved, visit, stations, plan }, null, 2))
}
