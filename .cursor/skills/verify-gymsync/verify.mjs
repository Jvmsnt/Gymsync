#!/usr/bin/env node
import assert from 'node:assert/strict'
import { spawn, execFileSync } from 'node:child_process'
import { createHash, randomUUID } from 'node:crypto'
import { existsSync, mkdtempSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { delimiter, join, resolve } from 'node:path'
import { createInterface } from 'node:readline'
import { DatabaseSync } from 'node:sqlite'
import { once } from 'node:events'
import { chromium } from 'playwright'
import { drive } from './desk.mjs'

const root = resolve(import.meta.dirname, '../../..')
const driver = resolve(process.env.SQLITE_JAR || join(root, 'lib/sqlite-jdbc.jar'))
assert.equal(createHash('sha256').update(readFileSync(driver)).digest('hex'),
  '5c8609d2ca341deb8c6f71778974b5ba4995c7d32d7c7c89d9392a3e72c39291', 'Expected SQLite JDBC 3.49.1.0')
const proof = mkdtempSync(join(tmpdir(), 'gymsync-proof-'))
console.log('Evidence', proof)
const scratch = mkdtempSync(join(tmpdir(), 'gymsync-run-'))
const dbFile = join(scratch, 'desk.db')
const dist = join(scratch, 'dist')
const classes = join(scratch, 'classes')
const password = randomUUID()
let server, browser, page, db

async function launch() {
  execFileSync('node', ['node_modules/vite/bin/vite.js', 'build', '--outDir', dist],
    { cwd: join(root, 'frontend'), stdio: 'inherit' })
  const lib = join(root, 'lib/*')
  const sources = existsSync(join(root, 'sources.txt'))
    ? ['@sources.txt']
    : readdirSync(root).filter(file => file.endsWith('.java') && file !== 'GymsyncTest.java')
  execFileSync('javac', ['--release', '17', '-encoding', 'UTF-8', '-d', classes, '-cp', lib,
    ...sources], { cwd: root })
  server = spawn('java', ['-Dgymsync.port=0', '-Dgymsync.store.file=desk.dat',
    '-Dgymsync.db.url=jdbc:sqlite:' + dbFile, '-Dgymsync.dist=' + dist,
    '-cp', [classes, driver, lib].join(delimiter), 'GymsyncServer', '--headless'],
    { cwd: scratch, env: { ...process.env, GYMSYNC_INITIAL_ADMIN_PASSWORD: password },
      stdio: ['ignore', 'pipe', 'inherit'] })
  const timeout = setTimeout(() => server.kill(), 30000)
  try {
    for await (const line of createInterface({ input: server.stdout })) {
      const url = line.match(/running \((http:\/\/127\.0\.0\.1:\d+)\)/)
      if (url) return url[1]
    }
    throw Error('GymSync exited before reporting its port')
  } finally {
    clearTimeout(timeout)
  }
}

async function doctor(url) {
  assert.equal(server.exitCode, null)
  const get = async path => {
    const response = await page.request.get(url + path, { timeout: 5000 })
    assert.equal(response.status(), 200, path)
    return response
  }
  assert.equal(await (await get('/')).text(), readFileSync(join(dist, 'index.html'), 'utf8'))
  assert.equal((await (await get('/api/health')).json()).dbLabel, 'SQLite Live')
  assert.equal((await (await get('/api/me')).json()).user.username, 'admin')
  assert.ok(db.prepare('SELECT count(*) n FROM Exercise').get().n > 0)
  console.log('Doctor passed', server.pid, url)
}

try {
  const url = await launch()
  db = new DatabaseSync(dbFile, { readOnly: true })
  browser = await chromium.launch()
  page = await browser.newPage({ viewport: { width: 1440, height: 960 }, reducedMotion: 'reduce' })
  page.setDefaultTimeout(8000)
  await page.route('**/*', route => new URL(route.request().url()).origin === url
    ? route.continue() : route.abort())
  await page.goto(url, { waitUntil: 'domcontentloaded', timeout: 30000 })
  await page.getByPlaceholder('admin or staff').fill('admin')
  await page.getByPlaceholder('Enter password').fill(password)
  await page.getByRole('button', { name: 'Open Desk Console' }).click()
  await page.locator('aside').getByRole('button', { name: /^Members\b/ }).waitFor()
  await doctor(url)
  if (!process.argv.includes('--doctor')) await drive(page, db, proof)
  writeFileSync(join(proof, 'passed.txt'), process.argv.includes('--doctor') ? 'doctor' : 'desk')
} catch (error) {
  if (page) await page.screenshot({ path: join(proof, 'failure.png') }).catch(() => {})
  throw error
} finally {
  try {
    await browser?.close()
    db?.close()
  } finally {
    if (server?.pid && server.exitCode === null && !server.signalCode) {
      const stopped = once(server, 'exit')
      server.kill()
      await stopped
    }
    rmSync(scratch, { recursive: true, force: true })
  }
}
