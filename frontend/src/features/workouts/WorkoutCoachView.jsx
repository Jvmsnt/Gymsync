import { muscleLabels } from '@/lib/demos'
import { useEffect, useState } from 'react'
import { toast } from 'sonner'
import { Plus, Trash2, Zap } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Badge } from '@/components/ui/badge'
import { ScrollArea } from '@/components/ui/scroll-area'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { MusclePreviewCard } from '@/features/workouts/MuscleMap'
import { cn } from '@/lib/utils'
import { api } from '@/lib/api'

export function WorkoutCoachView({ members }) {
  const [memberId, setMemberId] = useState(members[0]?.userId ? String(members[0].userId) : '')
  const [plans, setPlans] = useState([])
  const [planId, setPlanId] = useState('')
  const [exercises, setExercises] = useState([])
  const [selectedIndex, setSelectedIndex] = useState(null)

  const [goal, setGoal] = useState(members[0]?.fitnessGoal || 'Bulk')
  const [level, setLevel] = useState(members[0]?.fitnessLevel || 'Beginner')
  const [daysPerWeek, setDaysPerWeek] = useState('3')
  const [zone, setZone] = useState('Full Gym')
  const [generating, setGenerating] = useState(false)
  const [customOpen, setCustomOpen] = useState(false)
  const [deleteDialogOpen, setDeleteDialogOpen] = useState(false)

  useEffect(() => {
    api('/api/exercises')
      .then((res) => setExercises(res.exercises || []))
      .catch(/** @param {unknown} error */ (error) => toast.error(error instanceof Error ? error.message : String(error)))
  }, [])

  const selectedMember = members.find((m) => String(m.userId) === String(memberId)) || null

  const loadPlans = async (uid) => {
    if (!uid) {
      return
    }
    try {
      const res = await api(`/api/workout-plans?userId=${uid}`)
      const list = res.plans || []
      setPlans(list)
      setPlanId(list[0] ? String(list[0].workoutPlanId) : '')
      setSelectedIndex(null)
    } catch (error) {
      toast.error(error.message)
    }
  }

  useEffect(() => {
    // oxlint-disable-next-line react/set-state-in-effect -- Reload plans when the selected member changes.
    void loadPlans(memberId)
  }, [memberId])

  const activePlan = plans.find((p) => String(p.workoutPlanId) === String(planId)) || plans[0] || null

  const generate = async () => {
    if (!memberId) {
      return toast.error('Select a member first.')
    }
    setGenerating(true)
    try {
      const res = await api('/api/workout-plans/generate', {
        method: 'POST',
        body: JSON.stringify({
          userId: Number(memberId),
          goal,
          fitnessLevel: level,
          daysPerWeek: Number(daysPerWeek),
          equipmentPref: zone,
          includeMachines: zone === 'Full Gym' || zone === 'Gym Machines Only',
        }),
      })
      toast.success('Generated training split', { description: res.plan.goal })
      await loadPlans(memberId)
      setPlanId(String(res.plan.workoutPlanId))
    } catch (error) {
      toast.error(error.message)
    } finally {
      setGenerating(false)
    }
  }

  const deletePlan = async () => {
    if (!activePlan) {
      return
    }
    try {
      await api(`/api/workout-plans/${activePlan.workoutPlanId}`, { method: 'DELETE' })
      toast.success(`Removed Plan #${activePlan.workoutPlanId}`)
      setDeleteDialogOpen(false)
      await loadPlans(memberId)
    } catch (error) {
      toast.error(error.message)
    }
  }

  const selection = activePlan?.exercises[selectedIndex ?? 0]
  const selectedExercise = selection && exercises.find(ex =>
    ex.exerciseId === selection.exerciseId && ex.name === selection.exerciseName && ex.equipment === selection.equipment && ex.muscleGroup === selection.muscleGroup)

  return (
    <div className="space-y-5">
      <Card className="py-4 px-5 border-border bg-card shadow-none">
        <div className="flex flex-wrap gap-3 items-end">
          <div className="min-w-[180px] flex-[1.3] space-y-1">
            <Label className="text-[10px] font-mono uppercase tracking-wider text-muted-foreground">Member</Label>
            <Select
              value={memberId}
              onValueChange={(uid) => {
                setMemberId(uid)
                const next = members.find((m) => String(m.userId) === String(uid))
                if (next?.fitnessLevel) {
                  setLevel(next.fitnessLevel)
                }
                if (next?.fitnessGoal) {
                  setGoal(next.fitnessGoal)
                }
              }}
            >
              <SelectTrigger className="w-full bg-surface-2 border-input"><SelectValue placeholder="Choose member" /></SelectTrigger>
              <SelectContent>
                {members.map((m) => (
                  <SelectItem key={m.userId} value={String(m.userId)}>
                    #{m.userId} - {m.fullName}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          <div className="min-w-[155px] flex-1 space-y-1">
            <Label className="text-xs font-mono uppercase tracking-wider text-muted-foreground">Goal</Label>
            <Select value={goal} onValueChange={setGoal}>
              <SelectTrigger className="w-full bg-surface-2 border-input"><SelectValue /></SelectTrigger>
              <SelectContent>
                {['Bulk', 'Cutting', 'General Fitness', 'Strength Foundation'].map((g) => (
                  <SelectItem key={g} value={g}>{g}</SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          <div className="min-w-[125px] flex-[0.8] space-y-1">
            <Label className="text-[10px] font-mono uppercase tracking-wider text-muted-foreground">Level</Label>
            <Select value={level} onValueChange={setLevel}>
              <SelectTrigger className="w-full bg-surface-2 border-input"><SelectValue /></SelectTrigger>
              <SelectContent>
                {['Beginner', 'Intermediate', 'Advanced'].map((l) => (
                  <SelectItem key={l} value={l}>{l}</SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          <div className="min-w-[90px] w-24 space-y-1">
            <Label className="text-[10px] font-mono uppercase tracking-wider text-muted-foreground">Split</Label>
            <Select value={daysPerWeek} onValueChange={setDaysPerWeek}>
              <SelectTrigger className="w-full bg-surface-2 border-input"><SelectValue /></SelectTrigger>
              <SelectContent>
                {['2', '3', '4', '5'].map((d) => (
                  <SelectItem key={d} value={d}>{d}d/wk</SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          <div className="min-w-[140px] flex-1 space-y-1">
            <Label className="text-[10px] font-mono uppercase tracking-wider text-muted-foreground">Equipment Zone</Label>
            <Select value={zone} onValueChange={setZone}>
              <SelectTrigger className="w-full bg-surface-2 border-input"><SelectValue /></SelectTrigger>
              <SelectContent>
                {['Full Gym', 'Gym Machines Only', 'Dumbbells', 'Bodyweight'].map((z) => (
                  <SelectItem key={z} value={z}>{z}</SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          <div className="flex gap-2 shrink-0">
            <Button onClick={generate} disabled={generating || !memberId} className="cursor-pointer active:scale-[0.97]">
              <Zap className="h-3.5 w-3.5" />
              {generating ? 'Saving...' : 'Generate'}
            </Button>
            <Button
              type="button"
              variant="outline"
              disabled={!memberId || exercises.length === 0}
              onClick={() => setCustomOpen(true)}
              className="border-input bg-surface-2 hover:bg-surface-3 cursor-pointer active:scale-[0.97]"
            >
              Custom
            </Button>
          </div>
        </div>
      </Card>

      <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,1fr)_minmax(19rem,38%)] gap-4 items-start">
        <div className="min-w-0 space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex-1 min-w-[240px]">
              <Select value={planId || 'none'} onValueChange={(v) => { setPlanId(v); setSelectedIndex(null) }}>
                <SelectTrigger className="w-full bg-card border-input">
                  <SelectValue placeholder="No saved plans" />
                </SelectTrigger>
                <SelectContent>
                  {plans.length === 0 && <SelectItem value="none">No saved plans yet</SelectItem>}
                  {plans.map((p) => (
                    <SelectItem key={p.workoutPlanId} value={String(p.workoutPlanId)}>
                      Plan #{p.workoutPlanId} [{p.planType}] - {p.goal}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            {activePlan && (
              <div className="flex items-center gap-2">
                <Badge variant={activePlan.planType === 'custom' ? 'default' : 'secondary'} className="capitalize">
                  {activePlan.planType}
                </Badge>
                {activePlan.dateCreated && (
                  <span className="font-mono text-xs text-muted-foreground tabular-nums">
                    {activePlan.dateCreated}
                  </span>
                )}
              </div>
            )}
            <Button
              variant="ghost"
              size="sm"
              disabled={!activePlan}
              onClick={() => setDeleteDialogOpen(true)}
              className="bg-[#FF5C7A]/10 text-[#FF5C7A] hover:bg-[#FF5C7A]/20 hover:text-[#FF5C7A] cursor-pointer active:scale-[0.97]"
            >
              <Trash2 className="h-3.5 w-3.5" />
              Delete Plan
            </Button>
          </div>

          <Card className="p-0 overflow-hidden border-border bg-card shadow-none">
            <Table className="table-fixed [&_td]:whitespace-normal [&_td]:wrap-anywhere [&_th]:whitespace-normal">
              <TableHeader>
                <TableRow className="bg-surface-2 hover:bg-surface-2">
                  <TableHead className="font-mono text-xs uppercase tracking-wider">Day</TableHead>
                  <TableHead className="font-mono text-xs uppercase tracking-wider">Exercise</TableHead>
                  <TableHead className="font-mono text-xs uppercase tracking-wider">Primary &amp; Secondary Muscles</TableHead>
                  <TableHead className="font-mono text-xs uppercase tracking-wider">Station</TableHead>
                  <TableHead className="text-right font-mono text-xs uppercase tracking-wider">Sets × Reps</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {(activePlan?.exercises || []).map((item, idx) => {
                  const labels = muscleLabels({ ...item, name: item.exerciseName })
                  const isRowSelected = idx === (selectedIndex ?? 0)
                  const isMach = item.isMachine ?? (item.equipment || '').toLowerCase().includes('machine')
                  return (
                    <TableRow
                      key={idx}
                      onClick={() => setSelectedIndex(idx)}
                      className={cn(
                        'cursor-pointer transition-colors',
                        isRowSelected ? 'bg-[#D4FF3F]/10 hover:bg-[#D4FF3F]/15' : 'hover:bg-surface-2/70'
                      )}
                    >
                      <TableCell className={cn('font-mono text-xs', isRowSelected ? 'text-volt font-semibold' : 'text-muted-foreground')}>
                        {item.dayOfWeek}
                      </TableCell>
                      <TableCell className={cn('font-semibold text-sm', isRowSelected && 'text-volt')}>
                        <button type="button" aria-pressed={isRowSelected} className="min-h-8 text-start hover:underline">{item.exerciseName}</button>
                      </TableCell>
                      <TableCell>
                        <div className="text-xs leading-snug">
                          <span className="font-semibold text-volt">{labels.primary}</span>
                          {labels.secondary && (
                            <p className="text-muted-foreground mt-0.5">+ {labels.secondary}</p>
                          )}
                        </div>
                      </TableCell>
                      <TableCell>
                        <span
                          className={cn(
                            'inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 font-mono text-xs font-semibold max-w-full',
                            isMach ? 'bg-[#38BDF8]/15 text-[#38BDF8]' : 'bg-[#22C55E]/15 text-[#22C55E]'
                          )}
                        >
                          <span className={cn('h-2 w-2 rounded-full shrink-0', isMach ? 'bg-[#38BDF8]' : 'bg-[#22C55E]')} />
                          <span className="wrap-anywhere">{(item.equipment || '').replace('Machine: ', '')}</span>
                        </span>
                      </TableCell>
                      <TableCell className="text-right font-mono text-xs font-semibold tabular-nums whitespace-nowrap">
                        {item.sets} × {item.reps}
                      </TableCell>
                    </TableRow>
                  )
                })}
                {(!activePlan || activePlan.exercises.length === 0) && (
                  <TableRow>
                    <TableCell colSpan={5} className="py-10 text-center text-sm text-muted-foreground">
                      Generate a workout plan or build a custom split above to view member exercises.
                    </TableCell>
                  </TableRow>
                )}
              </TableBody>
            </Table>
          </Card>
        </div>

        <div className="min-w-0">
          <MusclePreviewCard exercise={selectedExercise || (selection && { ...selection, name: selection.exerciseName })} />
        </div>
      </div>

      <CustomPlanModal
        key={customOpen}
        open={customOpen}
        member={selectedMember}
        exercises={exercises}
        onClose={() => setCustomOpen(false)}
        onSaved={async (created) => {
          setCustomOpen(false)
          await loadPlans(memberId)
          if (created?.workoutPlanId) {
            setPlanId(String(created.workoutPlanId))
          }
        }}
      />

      <ConfirmDialog
        open={deleteDialogOpen}
        onOpenChange={setDeleteDialogOpen}
        title="Delete Workout Plan"
        description={`Remove Plan #${activePlan?.workoutPlanId} (${activePlan?.goal}) from ${selectedMember?.fullName || 'this member'}? This cannot be undone.`}
        confirmLabel="Delete Plan"
        onConfirm={deletePlan}
      />
    </div>
  )
}

function CustomPlanModal({ open, member, exercises, onClose, onSaved }) {
  const DAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday']
  const [goal, setGoal] = useState('')
  const [dayOfWeek, setDayOfWeek] = useState('Monday')
  const [selection, setExerciseId] = useState('')
  const exerciseId = selection || (exercises[0] ? String(exercises[0].exerciseId) : '')
  const [sets, setSets] = useState('3')
  const [reps, setReps] = useState('10-12')
  const [items, setItems] = useState([])
  const [saving, setSaving] = useState(false)

  const addDraftExercise = () => {
    const matched = exercises.find((e) => String(e.exerciseId) === String(exerciseId))
    if (!matched) {
      return toast.error('Select an exercise to add.')
    }
    const parsedSets = Number.parseInt(sets, 10)
    if (!Number.isInteger(parsedSets) || parsedSets < 1 || parsedSets > 20) {
      return toast.error('Sets must be a number between 1 and 20.')
    }
    const cleanReps = reps.trim()
    if (!cleanReps || cleanReps.length > 25) {
      return toast.error('Enter target reps (1–25 characters, e.g., 10-12 or 30 sec).')
    }
    setItems((prev) => [
      ...prev,
      {
        key: `${Date.now()}-${Math.random()}`,
        exerciseId: matched.exerciseId,
        exerciseName: matched.name,
        muscleGroup: matched.muscleGroup,
        dayOfWeek,
        sets: parsedSets,
        reps: cleanReps,
      },
    ])
  }

  const removeDraftExercise = (key) => {
    setItems((prev) => prev.filter((item) => item.key !== key))
  }

  const submit = async (e) => {
    e.preventDefault()
    if (!member?.userId) {
      return toast.error('No member selected.')
    }
    const cleanGoal = goal.trim()
    if (!cleanGoal) {
      return toast.error('Enter a routine title.')
    }
    if (items.length === 0) {
      return toast.error('Add at least one exercise to the routine.')
    }

    setSaving(true)
    try {
      const res = await api('/api/workout-plans', {
        method: 'POST',
        body: JSON.stringify({
          userId: member.userId,
          goal: cleanGoal,
          exercises: items.map((item) => ({
            exerciseId: item.exerciseId,
            dayOfWeek: item.dayOfWeek,
            sets: item.sets,
            reps: item.reps,
          })),
        }),
      })
      toast.success('Saved custom workout plan', { description: res.plan.goal })
      onSaved(res.plan)
    } catch (error) {
      toast.error(error.message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <Dialog open={open} onOpenChange={(v) => !v && onClose()}>
      <DialogContent className="sm:max-w-3xl bg-card border-input">
        <DialogHeader>
          <DialogTitle>Build Custom Workout Plan</DialogTitle>
          <DialogDescription>
            Compose a custom day-by-day training routine for {member?.fullName || 'selected member'} ({member?.fitnessLevel || 'Member'}).
          </DialogDescription>
        </DialogHeader>

        <form onSubmit={submit} className="space-y-4">
          <div className="space-y-1.5">
            <Label htmlFor="custom-plan-goal">Routine Title *</Label>
            <Input
              id="custom-plan-goal"
              placeholder="e.g., Upper / Lower Hypertrophy Split"
              maxLength={120}
              value={goal}
              onChange={(e) => setGoal(e.target.value)}
            />
          </div>

          <div className="rounded-xl border border-border bg-surface-2 p-3.5 space-y-3">
            <p className="text-[11px] font-mono font-semibold uppercase tracking-wider text-muted-foreground">
              Add Exercise Row
            </p>
            <div className="grid grid-cols-1 sm:grid-cols-12 gap-2.5 items-end">
              <div className="sm:col-span-3 space-y-1">
                <Label className="text-xs">Day</Label>
                <Select value={dayOfWeek} onValueChange={setDayOfWeek}>
                  <SelectTrigger className="w-full"><SelectValue /></SelectTrigger>
                  <SelectContent>
                    {DAYS.map((d) => (
                      <SelectItem key={d} value={d}>{d}</SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
              <div className="sm:col-span-4 space-y-1">
                <Label className="text-xs">Exercise</Label>
                <Select value={exerciseId} onValueChange={setExerciseId}>
                  <SelectTrigger className="w-full"><SelectValue placeholder="Choose exercise" /></SelectTrigger>
                  <SelectContent>
                    {exercises.map((ex) => (
                      <SelectItem key={ex.exerciseId} value={String(ex.exerciseId)}>
                        {ex.name} ({ex.muscleGroup})
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>
              <div className="sm:col-span-2 space-y-1">
                <Label className="text-xs">Sets</Label>
                <Input
                  type="number"
                  min={1}
                  max={20}
                  className="tabular-nums"
                  value={sets}
                  onChange={(e) => setSets(e.target.value)}
                />
              </div>
              <div className="sm:col-span-2 space-y-1">
                <Label className="text-xs">Reps</Label>
                <Input
                  placeholder="10-12"
                  maxLength={25}
                  value={reps}
                  onChange={(e) => setReps(e.target.value)}
                />
              </div>
              <div className="sm:col-span-1">
                <Button type="button" onClick={addDraftExercise} className="w-full cursor-pointer active:scale-[0.97]">
                  <Plus className="h-4 w-4" />
                </Button>
              </div>
            </div>
          </div>

          <div className="rounded-xl border border-border overflow-hidden">
            <ScrollArea className={items.length > 4 ? 'h-56' : 'max-h-56'}>
              <Table>
                <TableHeader>
                  <TableRow className="bg-surface-2 hover:bg-surface-2">
                    <TableHead>Day</TableHead>
                    <TableHead>Exercise</TableHead>
                    <TableHead>Muscle</TableHead>
                    <TableHead className="text-right">Sets × Reps</TableHead>
                    <TableHead className="w-12" />
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {items.map((item) => (
                    <TableRow key={item.key}>
                      <TableCell className="font-medium">{item.dayOfWeek}</TableCell>
                      <TableCell className="font-medium">{item.exerciseName}</TableCell>
                      <TableCell className="text-muted-foreground">{item.muscleGroup}</TableCell>
                      <TableCell className="text-right font-mono text-xs tabular-nums">
                        {item.sets} × {item.reps}
                      </TableCell>
                      <TableCell className="text-right">
                        <Button
                          type="button"
                          variant="ghost"
                          size="icon-sm"
                          onClick={() => removeDraftExercise(item.key)}
                          className="text-[#FF5C7A] cursor-pointer"
                          aria-label={`Remove ${item.exerciseName}`}
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))}
                  {items.length === 0 && (
                    <TableRow>
                      <TableCell colSpan={5} className="py-8 text-center text-xs text-muted-foreground">
                        No exercises added yet. Use the row builder above to compose the routine.
                      </TableCell>
                    </TableRow>
                  )}
                </TableBody>
              </Table>
            </ScrollArea>
          </div>

          <DialogFooter>
            <Button type="button" variant="outline" onClick={onClose}>Cancel</Button>
            <Button type="submit" disabled={saving || items.length === 0} className="cursor-pointer active:scale-[0.97]">
              {saving ? 'Saving Plan...' : `Save Custom Plan (${items.length})`}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
