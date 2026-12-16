import catalog from './exercises.json' with { type: 'json' }

const names = {
  abs: 'Abdominals', obliques: 'Obliques', hipFlexors: 'Hip flexors',
  quads: 'Quadriceps', glutes: 'Glutes', calves: 'Calves', hamstrings: 'Hamstrings',
  chest: 'Chest', lats: 'Lats', upperBack: 'Mid back', traps: 'Upper trapezius',
  biceps: 'Biceps', triceps: 'Triceps', forearms: 'Forearms',
  frontDelts: 'Front deltoids', sideDelts: 'Side deltoids', rearDelts: 'Rear deltoids',
}

export function exerciseDemo(exercise) {
  return catalog.exercises.find(demo => demo.name === exercise.name &&
    demo.equipment === exercise.equipment && demo.group === exercise.muscleGroup)
}

export function muscleLabels(exercise) {
  const demo = exerciseDemo(exercise)
  if (!demo) {
    return { primary: exercise.muscleGroup, secondary: '' }
  }
  return {
    primary: demo.primary.map(key => names[key]).join(', '),
    secondary: demo.secondary.map(key => names[key]).join(', '),
  }
}

export const credits = catalog.sources
