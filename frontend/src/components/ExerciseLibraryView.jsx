import { useEffect, useState } from 'react'
import { toast } from 'sonner'
import { Pencil, Plus, Trash2 } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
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
import { StudioSwitch } from '@/components/BaseControls'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { MusclePreviewCard } from '@/components/MuscleMap'
import { cn } from '@/lib/utils'
import { api } from '@/lib/api'

export function ExerciseLibraryView() {
  const [exercises, setExercises] = useState([])
  const [showMachines, setShowMachines] = useState(true)
  const [showFree, setShowFree] = useState(true)
  const [selectedId, setSelectedId] = useState(null)
  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState(null)
  const [exerciseToDelete, setExerciseToDelete] = useState(null)

  const load = async () => {
    try {
      const data = await api('/api/exercises')
      setExercises(data.exercises || [])
      setSelectedId((id) => id || data.exercises?.[0]?.exerciseId || null)
    } catch (error) {
      toast.error(error.message)
    }
  }

  useEffect(() => {
    // oxlint-disable-next-line react/set-state-in-effect -- Fetch the exercise catalog on mount.
    void load()
  }, [])

  const filtered = exercises.filter((ex) => {
    const isMach = ex.isMachine ?? (ex.equipment || '').toLowerCase().includes('machine')
    if (isMach && !showMachines) {
      return false
    }
    if (!isMach && !showFree) {
      return false
    }
    return true
  })

  const selected = filtered.find((e) => e.exerciseId === selectedId) || filtered[0] || null

  const remove = async (ex) => {
    try {
      await api(`/api/exercises/${ex.exerciseId}`, { method: 'DELETE' })
      toast.success(`Deleted ${ex.name}`)
      void load()
    } catch (error) {
      toast.error(error.message)
    }
  }

  return (
    <div className="space-y-4">
      <Card className="py-3 px-4 flex flex-row flex-wrap items-center justify-between gap-4 border-border bg-card shadow-none">
        <div className="flex flex-wrap items-center gap-6">
          <StudioSwitch
            id="filter-machines"
            checked={showMachines}
            onCheckedChange={setShowMachines}
            label="Gym Machines"
          />
          <StudioSwitch
            id="filter-freeweights"
            checked={showFree}
            onCheckedChange={setShowFree}
            label="Free Weights & Bodyweight"
          />
        </div>
        <div className="flex gap-2">
          <Button variant="outline" size="sm" disabled={!selected} onClick={() => { setEditing(selected); setModalOpen(true) }}>
            <Pencil className="h-3.5 w-3.5" />
            Edit
          </Button>
          <Button
            variant="ghost"
            size="sm"
            disabled={!selected}
            onClick={() => selected && setExerciseToDelete(selected)}
            className="bg-[#FF5C7A]/10 text-[#FF5C7A] hover:bg-[#FF5C7A]/20 hover:text-[#FF5C7A]"
          >
            <Trash2 className="h-3.5 w-3.5" />
            Delete
          </Button>
          <Button size="sm" onClick={() => { setEditing(null); setModalOpen(true) }}>
            <Plus className="h-3.5 w-3.5" />
            Add Exercise
          </Button>
        </div>
      </Card>

      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-start">
        <Card className="xl:col-span-8 p-0 overflow-hidden border-border bg-card shadow-none">
          <Table>
            <TableHeader>
              <TableRow className="bg-surface-2 hover:bg-surface-2">
                <TableHead className="w-12 font-mono text-xs uppercase tracking-wider">ID</TableHead>
                <TableHead className="font-mono text-xs uppercase tracking-wider">Workout</TableHead>
                <TableHead className="font-mono text-xs uppercase tracking-wider">Primary &amp; Secondary</TableHead>
                <TableHead className="font-mono text-xs uppercase tracking-wider">Difficulty</TableHead>
                <TableHead className="font-mono text-xs uppercase tracking-wider">Station</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {filtered.map((ex) => {
                const isSelected = selected?.exerciseId === ex.exerciseId
                const isMach = ex.isMachine ?? (ex.equipment || '').toLowerCase().includes('machine')
                return (
                  <TableRow
                    key={ex.exerciseId}
                    onClick={() => setSelectedId(ex.exerciseId)}
                    className={cn(
                      'cursor-pointer transition-colors',
                      isSelected ? 'bg-[#D4FF3F]/10 hover:bg-[#D4FF3F]/15' : 'hover:bg-surface-2/70'
                    )}
                  >
                    <TableCell className={cn('font-mono text-xs', isSelected ? 'text-volt' : 'text-muted-foreground')}>
                      #{ex.exerciseId}
                    </TableCell>
                    <TableCell className={cn('font-semibold text-sm', isSelected && 'text-volt')}>{ex.name}</TableCell>
                    <TableCell>
                      <div className="text-xs leading-snug">
                        <span className="font-semibold text-volt">{ex.primaryMuscles || ex.muscleGroup}</span>
                        {ex.secondaryMuscles && (
                          <p className="text-[#38BDF8] mt-0.5">+ {ex.secondaryMuscles}</p>
                        )}
                      </div>
                    </TableCell>
                    <TableCell className="text-xs font-medium text-muted-foreground">{ex.difficulty}</TableCell>
                    <TableCell>
                      <span
                        className={cn(
                          'inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 font-mono text-xs font-semibold max-w-[155px]',
                          isMach ? 'bg-[#38BDF8]/15 text-[#38BDF8]' : 'bg-[#22C55E]/15 text-[#22C55E]'
                        )}
                      >
                        <span className={cn('h-2 w-2 rounded-full shrink-0', isMach ? 'bg-[#38BDF8]' : 'bg-[#22C55E]')} />
                        <span className="truncate">{ex.equipment.replace('Machine: ', '')}</span>
                      </span>
                    </TableCell>
                  </TableRow>
                )
              })}
            </TableBody>
          </Table>
        </Card>
        <div className="xl:col-span-4">
          <MusclePreviewCard exercise={selected} />
        </div>
      </div>

      <ExerciseModal key={modalOpen} open={modalOpen} exercise={editing} onClose={() => setModalOpen(false)} onSaved={() => { setModalOpen(false); void load() }} />

      <ConfirmDialog
        open={!!exerciseToDelete}
        onOpenChange={(open) => !open && setExerciseToDelete(null)}
        title="Delete Exercise"
        description={
          exerciseToDelete
            ? `Remove '${exerciseToDelete.name}' from the exercise library? Exercises currently used in workout plans cannot be deleted.`
            : ''
        }
        confirmLabel="Delete Exercise"
        onConfirm={() => exerciseToDelete && remove(exerciseToDelete)}
      />
    </div>
  )
}

function ExerciseModal({ open, exercise, onClose, onSaved }) {
  const isEdit = !!exercise
  const [form, setForm] = useState(() =>
    exercise
      ? { ...exercise }
      : { name: '', muscleGroup: 'Chest', difficulty: 'Beginner', equipment: 'Machine: Lat Pulldown Station', description: '' }
  )

  const submit = async (e) => {
    e.preventDefault()
    try {
      if (isEdit) {
        await api(`/api/exercises/${exercise.exerciseId}`, { method: 'PUT', body: JSON.stringify(form) })
        toast.success(`Updated ${form.name}`)
      } else {
        await api('/api/exercises', { method: 'POST', body: JSON.stringify(form) })
        toast.success(`Added ${form.name}`)
      }
      onSaved()
    } catch (error) {
      toast.error(error.message)
    }
  }

  return (
    <Dialog open={open} onOpenChange={(v) => !v && onClose()}>
      <DialogContent className="bg-card border-input">
        <DialogHeader>
          <DialogTitle>{isEdit ? 'Edit Exercise' : 'Add New Exercise'}</DialogTitle>
          <DialogDescription>Configure station requirements and target muscle group.</DialogDescription>
        </DialogHeader>
        <form onSubmit={submit} className="space-y-3.5">
          <div className="space-y-1">
            <Label>Workout Name *</Label>
            <Input value={form.name || ''} onChange={(e) => setForm({ ...form, name: e.target.value })} />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-1">
              <Label>Muscle Group</Label>
              <Select value={form.muscleGroup || 'Chest'} onValueChange={(v) => setForm({ ...form, muscleGroup: v })}>
                <SelectTrigger className="w-full"><SelectValue /></SelectTrigger>
                <SelectContent>
                  {['Chest', 'Back', 'Legs', 'Shoulders', 'Arms', 'Core', 'Full Body'].map((g) => (
                    <SelectItem key={g} value={g}>{g}</SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1">
              <Label>Difficulty</Label>
              <Select value={form.difficulty || 'Beginner'} onValueChange={(v) => setForm({ ...form, difficulty: v })}>
                <SelectTrigger className="w-full"><SelectValue /></SelectTrigger>
                <SelectContent>
                  {['Beginner', 'Intermediate', 'Advanced'].map((d) => (
                    <SelectItem key={d} value={d}>{d}</SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          </div>
          <div className="space-y-1">
            <Label>Equipment</Label>
            <Input value={form.equipment || ''} onChange={(e) => setForm({ ...form, equipment: e.target.value })} />
          </div>
          <div className="space-y-1">
            <Label>Execution Cues *</Label>
            <textarea
              rows={3}
              className="w-full rounded-md border border-input bg-surface-2 px-3 py-2 text-sm shadow-xs focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50"
              value={form.description || ''}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
            />
          </div>
          <DialogFooter>
            <Button type="button" variant="outline" onClick={onClose}>Cancel</Button>
            <Button type="submit">Save Exercise</Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}

/* Expiring memberships and staff accounts */
