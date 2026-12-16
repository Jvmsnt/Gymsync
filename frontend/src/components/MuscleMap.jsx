import { Card } from '@/components/ui/card'
import { exerciseDemo, muscleLabels } from '@/lib/demos'
import { ExerciseDemo } from './ExerciseDemo'

const front = {
  chest: 'M49 37 Q36 31 30 41 L33 51 Q40 55 49 51Z',
  abs: 'M49 54 L43 54 Q41 67 45 81 L49 83Z',
  obliques: 'M33 54 L41 55 L42 78 L35 73Z',
  hipFlexors: 'M34 77 L45 84 L40 98 L32 86Z',
  frontDelts: 'M39 34 Q26 31 25 47 L30 46Z',
  sideDelts: 'M31 34 Q20 36 21 52 L26 47Z',
  biceps: 'M24 50 Q19 55 18 66 Q27 67 30 48Z',
  forearms: 'M17 68 Q11 70 10 92 L15 92 Q20 80 23 68Z',
  quads: 'M32 89 Q27 101 33 130 L41 132 Q47 113 47 99 L41 102Z',
}
const back = {
  traps: 'M49 23 L43 26 L32 33 L49 40Z',
  upperBack: 'M49 42 L34 36 L31 46 L49 59Z',
  lats: 'M31 48 Q33 66 44 74 L48 61Z',
  rearDelts: 'M32 34 Q20 35 21 51 L31 46Z',
  triceps: 'M22 52 L29 48 Q28 62 23 67 L18 65Z',
  forearms: front.forearms,
  glutes: 'M34 77 Q27 97 35 99 Q43 101 49 96 L49 81Z',
  hamstrings: 'M32 101 Q28 111 34 133 L41 133 L47 100Z',
  calves: 'M34 137 Q26 150 35 164 L39 164 Q47 146 40 137Z',
}
const groups = {
  Chest: ['chest'], Back: ['upperBack', 'lats'], Arms: ['biceps', 'triceps'],
  Shoulders: ['frontDelts', 'sideDelts', 'rearDelts'], Core: ['abs', 'obliques'],
  Legs: ['quads', 'hamstrings', 'calves', 'glutes'],
}

function Anatomy({ primary, secondary, muscles }) {
  return (
    <svg viewBox="0 0 100 193" aria-hidden="true" className="h-32 max-w-full">
      <ellipse cx="50" cy="14" rx="10" ry="13" fill="#b6bdc5" />
      {[false, true].map(mirror => (
        <g key={String(mirror)} transform={mirror ? 'translate(100 0) scale(-1 1)' : undefined}>
          <path fill="#c8cdd3" d="M50 21 H44 L42 28 L27 33 Q19 36 20 50 L16 66 Q11 70 9 92 L5 100 L7 109 L12 105 L16 93 L25 69 L31 55 L34 72 Q25 96 33 134 Q26 147 34 167 L33 178 L27 185 Q23 192 41 188 L42 160 Q46 152 43 132 L50 97Z" />
          {Object.entries(muscles).map(([key, path]) => (
            <path key={key} d={path} stroke="#f8fafc" strokeWidth=".85"
              fill={primary.includes(key) ? '#c81d32' : secondary.includes(key) ? '#ff979c' : '#aab3bf'} />
          ))}
        </g>
      ))}
    </svg>
  )
}

export function MusclePreviewCard({ exercise }) {
  if (!exercise) {
    return <Card className="p-5 text-sm text-muted-foreground">Select an exercise to see its demonstration and form notes.</Card>
  }
  const demo = exerciseDemo(exercise)
  const labels = muscleLabels(exercise)
  const targets = demo || { primary: groups[exercise.muscleGroup] || [], secondary: [] }
  return (
    <Card className="min-w-0 gap-4 p-4 shadow-none wrap-anywhere">
      <div>
        <h2 className="text-lg font-semibold">{exercise.name}</h2>
        <p className="text-sm text-muted-foreground">{(exercise.equipment || "").replace('Machine: ', '')} · {exercise.difficulty}</p>
      </div>
      {demo ? <ExerciseDemo key={demo.file} demo={demo} /> :
        <p className="text-sm text-muted-foreground">No matching demonstration. Use the form notes below.</p>}
      <div className="flex flex-wrap items-center gap-3">
        <div className="grid grid-cols-2 rounded-lg bg-slate-50 p-1">
          <Anatomy {...targets} muscles={front} />
          <Anatomy {...targets} muscles={back} />
        </div>
        <dl className="min-w-32 flex-1 space-y-2 text-sm">
          {['primary', 'secondary'].map(role => labels[role] && (
            <div key={role}>
              <dt className="flex items-center gap-2 text-xs font-medium capitalize text-muted-foreground">
                <span className="size-3 rounded-sm" style={{ background: role === 'primary' ? '#c81d32' : '#ff979c' }} />{role}
              </dt>
              <dd className="font-medium">{labels[role]}</dd>
            </div>
          ))}
        </dl>
      </div>
      <div className="border-t pt-3">
        <h3 className="text-sm font-semibold">Form notes</h3>
        <p className="mt-1 text-sm leading-relaxed text-muted-foreground">{exercise.description}</p>
      </div>
    </Card>
  )
}
