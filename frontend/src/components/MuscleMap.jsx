import React from 'react'
import { Cpu, Dumbbell } from 'lucide-react'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Separator } from '@/components/ui/separator'

function computeMuscleHighlights(exercise) {
  const prim = `${exercise.primaryMuscles || ''} ${exercise.name || ''} ${exercise.muscleGroup || ''}`.toLowerCase()
  const sec = `${exercise.secondaryMuscles || ''}`.toLowerCase()

  const hit = (keywords) => {
    if (keywords.some((k) => prim.includes(k))) {
      return 'primary'
    }
    if (keywords.some((k) => sec.includes(k))) {
      return 'secondary'
    }
    return 'none'
  }

  const isFullBody = (exercise.muscleGroup || '').toLowerCase() === 'full body'

  return {
    chest: isFullBody ? 'secondary' : hit(['pectoral', 'chest', 'bench', 'push-up', 'pec deck']),
    abs: isFullBody ? 'secondary' : hit(['abdominis', 'oblique', 'core', 'plank', 'crunch', 'chair']),
    biceps: hit(['biceps', 'brachialis', 'curl']),
    triceps: hit(['triceps', 'pushdown', 'dip']),
    frontDelts: isFullBody ? 'secondary' : hit(['anterior', 'shoulder press', 'deltoid', 'lateral']),
    rearDelts: hit(['rear delt', 'posterior deltoid', 'reverse fly']),
    lats: isFullBody ? 'secondary' : hit(['latissimus', 'lats', 'rhomboid', 'trap', 'pulldown', 'pull-up', 'row']),
    quads: isFullBody ? 'primary' : hit(['quadriceps', 'quads', 'leg press', 'leg extension', 'squat', 'lunge']),
    hamstrings: isFullBody ? 'primary' : hit(['hamstring', 'glute', 'leg curl', 'lunge', 'squat', 'romanian']),
    calves: isFullBody ? 'secondary' : hit(['gastrocnemius', 'soleus', 'calves', 'calf']),
    forearms: hit(['forearm']),
  }
}

export function MusclePreviewCard({ exercise }) {
  if (!exercise) {
    return (
      <Card className="border-border bg-card shadow-none min-h-[460px] items-center justify-center text-center p-6">
        <div className="h-12 w-12 rounded-full bg-surface-2 border border-border flex items-center justify-center mb-3">
          <Dumbbell className="h-6 w-6 text-muted-foreground" />
        </div>
        <CardTitle className="text-base">No Exercise Selected</CardTitle>
        <CardDescription className="text-sm max-w-[260px] mt-1.5">
          Click any exercise row to inspect specific primary and secondary muscles worked, equipment station, and form cues.
        </CardDescription>
      </Card>
    )
  }

  const isMachine = exercise.isMachine ?? (exercise.equipment || '').toLowerCase().includes('machine')
  const hl = computeMuscleHighlights(exercise)

  const primaryFill = 'var(--volt)'
  const secondaryFill = '#38BDF8'
  const baseFill = 'var(--surface-3)'
  const baseStroke = 'var(--border)'

  const fillFor = (state) =>
    state === 'primary' ? primaryFill : state === 'secondary' ? secondaryFill : baseFill

  const primaryLabel = exercise.primaryMuscles || exercise.muscleGroup || 'Target Muscle'
  const secondaryLabel = exercise.secondaryMuscles || 'Core Stabilizers'

  return (
    <Card className="border-border bg-card shadow-none py-5 gap-4">
      <CardHeader className="px-5 flex flex-row items-start justify-between gap-3 space-y-0">
        <div>
          <p className="text-xs font-mono font-semibold uppercase tracking-[0.1em] text-volt">
            {exercise.muscleGroup} · {exercise.difficulty} · {isMachine ? 'Machine' : 'Free / Body'}
          </p>
          <CardTitle className="text-lg mt-1">{exercise.name}</CardTitle>
        </div>
        <span className="shrink-0 inline-flex items-center gap-1.5 rounded-full bg-[#38BDF8]/15 px-3 py-1 font-mono text-xs font-semibold text-[#38BDF8]">
          {isMachine ? <Cpu className="h-3.5 w-3.5" /> : <Dumbbell className="h-3.5 w-3.5" />}
          {isMachine ? 'Machine' : 'Free'}
        </span>
      </CardHeader>

      <Separator />

      <CardContent className="px-5 space-y-4">
        {/* Explicit Primary vs Secondary Legend */}
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-border bg-surface-2 px-3.5 py-2 text-xs font-semibold">
          <span className="inline-flex items-center gap-2 text-foreground">
            <span className="h-3 w-3 rounded-sm bg-volt shrink-0" />
            Primary Muscle
          </span>
          <span className="inline-flex items-center gap-2 text-foreground">
            <span className="h-3 w-3 rounded-sm bg-[#38BDF8] shrink-0" />
            Secondary Muscle
          </span>
        </div>

        {/* Enlarged Front + Back Anatomical Muscle Diagram */}
        <div className="rounded-xl border border-border bg-background p-4 grid grid-cols-2 gap-4 items-center">
          {/* FRONT VIEW */}
          <div className="flex flex-col items-center">
            <span className="text-[11px] font-mono uppercase tracking-wider text-muted-foreground mb-1">
              Front View
            </span>
            <svg viewBox="0 0 144 214" className="w-28 h-40">
              <circle cx="72" cy="22" r="13" fill={baseFill} stroke={baseStroke} strokeWidth="1.5" />
              <rect x="46" y="42" width="52" height="68" rx="13" fill={baseFill} stroke={baseStroke} strokeWidth="1.5" />
              {/* Chest (Pectorals) */}
              <path d="M51 46 H70 V72 H54 L51 46 Z" fill={fillFor(hl.chest)} stroke={baseStroke} strokeWidth="0.8" />
              <path d="M74 46 H93 L90 72 H74 V46 Z" fill={fillFor(hl.chest)} stroke={baseStroke} strokeWidth="0.8" />
              {/* Abs / Core */}
              <rect x="57" y="76" width="30" height="30" rx="5" fill={fillFor(hl.abs)} stroke={baseStroke} strokeWidth="0.8" />
              {/* Front & Side Deltoids */}
              <circle cx="42" cy="51" r="9" fill={fillFor(hl.frontDelts)} stroke={baseStroke} strokeWidth="1" />
              <circle cx="102" cy="51" r="9" fill={fillFor(hl.frontDelts)} stroke={baseStroke} strokeWidth="1" />
              {/* Biceps */}
              <rect x="27" y="55" width="12" height="27" rx="5" fill={fillFor(hl.biceps)} stroke={baseStroke} strokeWidth="1" />
              <rect x="105" y="55" width="12" height="27" rx="5" fill={fillFor(hl.biceps)} stroke={baseStroke} strokeWidth="1" />
              {/* Forearms */}
              <rect x="25" y="84" width="11" height="26" rx="5" fill={fillFor(hl.forearms)} stroke={baseStroke} strokeWidth="1" />
              <rect x="108" y="84" width="11" height="26" rx="5" fill={fillFor(hl.forearms)} stroke={baseStroke} strokeWidth="1" />
              {/* Quadriceps */}
              <rect x="50" y="114" width="19" height="50" rx="7" fill={fillFor(hl.quads)} stroke={baseStroke} strokeWidth="1" />
              <rect x="75" y="114" width="19" height="50" rx="7" fill={fillFor(hl.quads)} stroke={baseStroke} strokeWidth="1" />
              {/* Shins / Ankles */}
              <rect x="52" y="166" width="16" height="38" rx="6" fill={baseFill} stroke={baseStroke} strokeWidth="1" />
              <rect x="76" y="166" width="16" height="38" rx="6" fill={baseFill} stroke={baseStroke} strokeWidth="1" />
            </svg>
          </div>

          {/* BACK VIEW */}
          <div className="flex flex-col items-center">
            <span className="text-[11px] font-mono uppercase tracking-wider text-muted-foreground mb-1">
              Back View
            </span>
            <svg viewBox="0 0 144 214" className="w-28 h-40">
              <circle cx="72" cy="22" r="13" fill={baseFill} stroke={baseStroke} strokeWidth="1.5" />
              <rect x="46" y="42" width="52" height="68" rx="13" fill={baseFill} stroke={baseStroke} strokeWidth="1.5" />
              {/* Upper Back / Lats / Traps */}
              <path d="M50 45 H94 L85 84 H59 L50 45 Z" fill={fillFor(hl.lats)} stroke={baseStroke} strokeWidth="0.8" />
              {/* Lower Back / Core Stabilizers */}
              <rect x="58" y="86" width="28" height="20" rx="5" fill={fillFor(hl.abs)} stroke={baseStroke} strokeWidth="0.8" />
              {/* Rear Delts */}
              <circle cx="42" cy="51" r="9" fill={fillFor(hl.rearDelts)} stroke={baseStroke} strokeWidth="1" />
              <circle cx="102" cy="51" r="9" fill={fillFor(hl.rearDelts)} stroke={baseStroke} strokeWidth="1" />
              {/* Triceps */}
              <rect x="27" y="55" width="12" height="27" rx="5" fill={fillFor(hl.triceps)} stroke={baseStroke} strokeWidth="1" />
              <rect x="105" y="55" width="12" height="27" rx="5" fill={fillFor(hl.triceps)} stroke={baseStroke} strokeWidth="1" />
              {/* Forearms */}
              <rect x="25" y="84" width="11" height="26" rx="5" fill={fillFor(hl.forearms)} stroke={baseStroke} strokeWidth="1" />
              <rect x="108" y="84" width="11" height="26" rx="5" fill={fillFor(hl.forearms)} stroke={baseStroke} strokeWidth="1" />
              {/* Glutes & Hamstrings */}
              <rect x="50" y="114" width="19" height="50" rx="7" fill={fillFor(hl.hamstrings)} stroke={baseStroke} strokeWidth="1" />
              <rect x="75" y="114" width="19" height="50" rx="7" fill={fillFor(hl.hamstrings)} stroke={baseStroke} strokeWidth="1" />
              {/* Calves */}
              <rect x="52" y="166" width="16" height="38" rx="6" fill={fillFor(hl.calves)} stroke={baseStroke} strokeWidth="1" />
              <rect x="76" y="166" width="16" height="38" rx="6" fill={fillFor(hl.calves)} stroke={baseStroke} strokeWidth="1" />
            </svg>
          </div>
        </div>

        {/* Specific Primary & Secondary Muscles Readout */}
        <div className="space-y-3 rounded-xl border border-border bg-surface-2 p-4">
          <div>
            <span className="text-xs font-semibold uppercase tracking-[0.08em] text-volt">
              Primary Target Muscles
            </span>
            <p className="font-semibold text-sm mt-1 text-foreground">{primaryLabel}</p>
          </div>
          <Separator />
          <div>
            <span className="text-xs font-semibold uppercase tracking-[0.08em] text-[#38BDF8]">
              Secondary Assisted Muscles
            </span>
            <p className="font-medium text-sm mt-1 text-foreground">{secondaryLabel}</p>
          </div>
          <Separator />
          <div className="grid grid-cols-2 gap-3">
            <div>
              <span className="text-xs font-semibold uppercase tracking-[0.08em] text-muted-foreground">
                Station
              </span>
              <p className="font-medium text-xs mt-1 text-foreground break-words">
                {(exercise.equipment || '').replace('Machine: ', '')}
              </p>
            </div>
            <div>
              <span className="text-xs font-semibold uppercase tracking-[0.08em] text-muted-foreground">
                Difficulty
              </span>
              <p className="font-mono text-xs mt-1 font-semibold text-[#22C55E]">{exercise.difficulty}</p>
            </div>
          </div>
        </div>

        {/* Form Notes */}
        <div className="rounded-xl border border-border bg-surface-2 p-4 space-y-1.5">
          <span className="text-xs font-semibold uppercase tracking-[0.08em] text-muted-foreground">
            Form Notes
          </span>
          <p className="text-sm leading-relaxed text-muted-foreground">{exercise.description}</p>
        </div>
      </CardContent>
    </Card>
  )
}
