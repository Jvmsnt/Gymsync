import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import { parseGIF } from 'gifuct-js'
import { credits, exerciseDemo, muscleLabels } from '../src/lib/demos.js'
import catalog from '../src/lib/exercises.json' with { type: 'json' }

test('every seeded exercise maps to a distinct credited guide', () => {
  const java = readFileSync(new URL('../../backend/src/GymsyncDemoSeeds.java', import.meta.url), 'utf8')
  const seeds = [...java.matchAll(/addSeedExercise\(repo, "([^"]+)", "([^"]+)", "[^"]+", "([^"]+)"/g)]
  assert.equal(seeds.length, catalog.exercises.length)
  const files = new Set()
  for (const [, name, muscleGroup, equipment] of seeds) {
    const exercise = { name, muscleGroup, equipment }
    const demo = exerciseDemo(exercise)
    assert.ok(demo, name)
    files.add(demo.file)
    assert.ok(credits[demo.source]?.license)
    if (demo.source !== 'gymsync') {
      assert.match(demo.url, /^https:\/\//)
      assert.match(credits[demo.source].terms, /^https:\/\//)
    }
    assert.ok(muscleLabels(exercise).primary)
    const muscles = [...demo.primary, ...demo.secondary]
    assert.equal(new Set(muscles).size, muscles.length, name)
    const data = readFileSync(new URL('../public/demos/' + demo.file, import.meta.url))
    const gif = parseGIF(data.buffer.slice(data.byteOffset, data.byteOffset + data.length))
    const frames = gif.frames.filter(frame => frame.image)
    assert.ok(demo.file === 'plank.gif' ? frames.length === 1 : frames.length > 1, name)
    assert.ok(gif.lsd.width * gif.lsd.height * frames.length <= 8_000_000)
    for (const { image } of frames) {
      assert.equal(image.descriptor.width, gif.lsd.width, name)
      assert.equal(image.descriptor.height, gif.lsd.height, name)
    }
  }
  assert.equal(files.size, seeds.length)
})

test('reused IDs and changed variants fall back to the recorded group', () => {
  const { name, equipment, group: muscleGroup } = catalog.exercises[0]
  for (const edit of [{ name: 'Custom' }, { equipment: 'Band' }, { muscleGroup: 'Core' }]) {
    const exercise = { exerciseId: 1, name, equipment, muscleGroup, ...edit }
    assert.equal(exerciseDemo(exercise), undefined)
    assert.deepEqual(muscleLabels(exercise), { primary: exercise.muscleGroup, secondary: '' })
  }
})
