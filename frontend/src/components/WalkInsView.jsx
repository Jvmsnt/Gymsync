import React, { useMemo, useState } from 'react'
import NumberFlow from '@number-flow/react'
import { toast } from 'sonner'
import { ArrowUpRight, Clock, LogOut, Search, Trash2, UserCheck, UserPlus } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '@/components/ui/table'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { cn } from '@/lib/utils'

async function postJson(path, body) {
  const res = await fetch(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body || {}),
  })
  const data = await res.json().catch(() => ({}))
  if (!res.ok) throw new Error(data.error || `Request failed (${res.status})`)
  return data
}

export function WalkInsView({ walkIns, stats, isAdmin, onRefresh, onUpgradeToMonthly }) {
  const [fullName, setFullName] = useState('')
  const [contactNo, setContactNo] = useState('')
  const [feePaid, setFeePaid] = useState('80')
  const [notes, setNotes] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const [filter, setFilter] = useState('today')
  const [search, setSearch] = useState('')
  const [visitToDelete, setVisitToDelete] = useState(null)

  const todayIso = useMemo(() => {
    const d = new Date()
    const y = d.getFullYear()
    const m = String(d.getMonth() + 1).padStart(2, '0')
    const day = String(d.getDate()).padStart(2, '0')
    return `${y}-${m}-${day}`
  }, [])

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase()
    return (walkIns || []).filter((w) => {
      if (filter === 'today' && w.visitDate !== todayIso) return false
      if (filter === 'inside' && !w.checkedIn) return false
      if (!q) return true
      return (
        (w.fullName || '').toLowerCase().includes(q) ||
        (w.contactNo || '').toLowerCase().includes(q) ||
        (w.notes || '').toLowerCase().includes(q)
      )
    })
  }, [walkIns, filter, search, todayIso])

  const checkInGuest = async (e) => {
    e.preventDefault()
    if (!fullName.trim()) {
      return toast.error('Guest full name is required.')
    }
    setSubmitting(true)
    try {
      const res = await postJson('/api/walkins', {
        fullName: fullName.trim(),
        contactNo: contactNo.trim(),
        feePaid: feePaid.trim() || '80',
        notes: notes.trim(),
      })
      toast.success(`Checked in ${res.walkIn.fullName}`, {
        description: `Day pass recorded at ${res.walkIn.timeIn} (₱${Number(res.walkIn.feePaid).toFixed(2)})`,
      })
      setFullName('')
      setContactNo('')
      setFeePaid('80')
      setNotes('')
      await onRefresh()
    } catch (err) {
      toast.error(err.message)
    } finally {
      setSubmitting(false)
    }
  }

  const timeOutGuest = async (w) => {
    try {
      const res = await postJson(`/api/walkins/${w.walkinId}/checkout`)
      toast.success(`Timed out ${w.fullName}`, {
        description: `Checked out at ${res.walkIn.timeOut}`,
      })
      await onRefresh()
    } catch (err) {
      toast.error(err.message)
    }
  }

  const deleteVisit = async (w) => {
    try {
      const res = await fetch(`/api/walkins/${w.walkinId}`, { method: 'DELETE' })
      const data = await res.json().catch(() => ({}))
      if (!res.ok) throw new Error(data.error || `Request failed (${res.status})`)
      toast.success(`Removed walk-in #${w.walkinId}`)
      await onRefresh()
    } catch (err) {
      toast.error(err.message)
    }
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-[11px] font-mono font-semibold uppercase tracking-[0.12em] text-volt">
            Front Desk
          </p>
          <h1 className="font-display mt-1 text-2xl font-bold tracking-tight">Walk-In Guests</h1>
          <p className="text-xs text-muted-foreground mt-0.5">
            Day-pass check-ins without monthly membership or login account
          </p>
        </div>
      </div>

      {/* Summary strip */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <Card className="py-4 px-5 gap-2 border-border bg-card shadow-none">
          <div className="flex items-center justify-between">
            <span className="text-[11px] font-medium uppercase tracking-[0.08em] text-muted-foreground">
              Walk-Ins Today
            </span>
            <span className="h-2 w-2 rounded-full bg-volt" />
          </div>
          <div className="font-display text-4xl font-bold tracking-tight tabular-nums leading-none">
            <NumberFlow value={stats?.todayCount ?? 0} />
          </div>
          <p className="text-xs text-muted-foreground">Single-session passes logged today</p>
        </Card>

        <Card className="py-4 px-5 gap-2 border-border bg-card shadow-none">
          <div className="flex items-center justify-between">
            <span className="text-[11px] font-medium uppercase tracking-[0.08em] text-muted-foreground">
              Inside Now
            </span>
            <span className="h-2 w-2 rounded-full bg-[#3DDC97]" />
          </div>
          <div className="font-display text-4xl font-bold tracking-tight tabular-nums leading-none text-[#3DDC97]">
            <NumberFlow value={stats?.insideCount ?? 0} />
          </div>
          <p className="text-xs text-muted-foreground">Guests currently timed in</p>
        </Card>

        <Card className="py-4 px-5 gap-2 border-border bg-card shadow-none">
          <div className="flex items-center justify-between">
            <span className="text-[11px] font-medium uppercase tracking-[0.08em] text-muted-foreground">
              Today&apos;s Fees
            </span>
            <span className="h-2 w-2 rounded-full bg-[#FFB547]" />
          </div>
          <div className="font-display text-4xl font-bold tracking-tight tabular-nums leading-none">
            ₱<NumberFlow value={Math.round(stats?.todayRevenue ?? 0)} />
          </div>
          <p className="text-xs text-muted-foreground">
            Total collected: ₱{Number(stats?.totalRevenue ?? 0).toFixed(2)}
          </p>
        </Card>
      </div>

      {/* Quick Walk-In Check-In form */}
      <Card className="py-4 px-5 border-border bg-card shadow-none">
        <div className="flex items-center gap-2 mb-3">
          <UserCheck className="h-4 w-4 text-volt" />
          <h2 className="text-sm font-semibold">Quick Walk-In Check-In</h2>
          <span className="text-xs text-muted-foreground">(No account or password required)</span>
        </div>

        <form onSubmit={checkInGuest} className="grid grid-cols-1 md:grid-cols-12 gap-3 items-end">
          <div className="md:col-span-4 space-y-1">
            <Label htmlFor="walkin-name" className="text-[10px] font-mono uppercase tracking-wider text-muted-foreground">
              Guest Full Name *
            </Label>
            <Input
              id="walkin-name"
              placeholder="e.g., Marco Villanueva"
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              className="bg-surface-2 border-input"
            />
          </div>

          <div className="md:col-span-3 space-y-1">
            <Label htmlFor="walkin-contact" className="text-[10px] font-mono uppercase tracking-wider text-muted-foreground">
              Contact No. (optional)
            </Label>
            <Input
              id="walkin-contact"
              placeholder="09xx-xxx-xxxx"
              value={contactNo}
              onChange={(e) => setContactNo(e.target.value)}
              className="bg-surface-2 border-input"
            />
          </div>

          <div className="md:col-span-2 space-y-1">
            <Label htmlFor="walkin-fee" className="text-[10px] font-mono uppercase tracking-wider text-muted-foreground">
              Day Fee (₱)
            </Label>
            <Input
              id="walkin-fee"
              type="number"
              step="0.01"
              min="0"
              value={feePaid}
              onChange={(e) => setFeePaid(e.target.value)}
              className="bg-surface-2 border-input font-mono tabular-nums"
            />
          </div>

          <div className="md:col-span-3 flex gap-2 items-end">
            <div className="flex-1 space-y-1">
              <Label htmlFor="walkin-notes" className="text-[10px] font-mono uppercase tracking-wider text-muted-foreground">
                Notes (optional)
              </Label>
              <Input
                id="walkin-notes"
                placeholder="Day pass / Locker"
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                className="bg-surface-2 border-input"
              />
            </div>
            <Button type="submit" disabled={submitting} className="shrink-0 cursor-pointer active:scale-[0.97]">
              <UserPlus className="h-3.5 w-3.5" />
              {submitting ? 'Saving...' : 'Check In Guest'}
            </Button>
          </div>
        </form>
      </Card>

      {/* Filter and search */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="relative w-80 max-w-full">
          <Search className="h-4 w-4 text-muted-foreground absolute left-3 top-2.5" />
          <Input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search guest name, contact, or note..."
            className="pl-9 bg-card border-input"
          />
        </div>

        <Tabs value={filter} onValueChange={setFilter}>
          <TabsList className="bg-card border border-border">
            <TabsTrigger value="today">Today</TabsTrigger>
            <TabsTrigger value="inside">Inside Now ({stats?.insideCount ?? 0})</TabsTrigger>
            <TabsTrigger value="all">All Visits ({(walkIns || []).length})</TabsTrigger>
          </TabsList>
        </Tabs>
      </div>

      {/* Table */}
      <Card className="p-0 overflow-hidden border-border bg-card shadow-none">
        <Table>
          <TableHeader>
            <TableRow className="bg-surface-2 hover:bg-surface-2">
              <TableHead className="w-16 font-mono text-[10px] uppercase tracking-wider">ID</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Guest</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Contact</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Time In / Out</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Fee</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Status</TableHead>
              <TableHead className="text-right font-mono text-[10px] uppercase tracking-wider">Actions</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {filtered.map((w) => (
              <TableRow key={w.walkinId} className="hover:bg-surface-2/60">
                <TableCell className="font-mono text-xs text-muted-foreground tabular-nums">
                  #{String(w.walkinId).padStart(3, '0')}
                </TableCell>
                <TableCell>
                  <p className="font-medium text-sm leading-none">{w.fullName}</p>
                  {w.notes && <p className="text-xs text-muted-foreground mt-1">{w.notes}</p>}
                </TableCell>
                <TableCell className="font-mono text-xs tabular-nums text-muted-foreground">
                  {w.contactNo || '-'}
                </TableCell>
                <TableCell className="font-mono text-xs tabular-nums text-muted-foreground">
                  <div className="flex items-center gap-1.5">
                    <Clock className="h-3 w-3 shrink-0" />
                    <span>
                      {w.timeIn} {w.timeOut ? `to ${w.timeOut}` : '(inside)'}
                    </span>
                  </div>
                  <div className="text-[11px] text-muted-foreground/75 mt-0.5">{w.visitDate}</div>
                </TableCell>
                <TableCell className="font-mono text-xs font-medium tabular-nums">
                  ₱{Number(w.feePaid || 0).toFixed(2)}
                </TableCell>
                <TableCell>
                  <span
                    className={cn(
                      'inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 font-mono text-[11px] font-medium',
                      w.upgraded && 'bg-[#6CC6FF]/15 text-[#6CC6FF]',
                      !w.upgraded && w.checkedIn && 'bg-[#3DDC97]/15 text-[#3DDC97]',
                      !w.upgraded && !w.checkedIn && 'bg-surface-3 text-muted-foreground'
                    )}
                  >
                    <span
                      className={cn(
                        'h-1.5 w-1.5 rounded-full',
                        w.upgraded ? 'bg-[#6CC6FF]' : w.checkedIn ? 'bg-[#3DDC97]' : 'bg-muted-foreground'
                      )}
                    />
                    {w.upgraded ? 'Upgraded' : w.checkedIn ? 'Inside' : 'Checked Out'}
                  </span>
                </TableCell>
                <TableCell className="text-right">
                  <div className="inline-flex items-center justify-end gap-1.5">
                    {w.checkedIn && (
                      <Button
                        size="sm"
                        variant="outline"
                        onClick={() => timeOutGuest(w)}
                        className="border-input bg-surface-2 hover:bg-surface-3 cursor-pointer"
                      >
                        <LogOut className="h-3.5 w-3.5" />
                        Time Out
                      </Button>
                    )}
                    {!w.upgraded && (
                      <Button
                        size="sm"
                        variant="outline"
                        onClick={() => onUpgradeToMonthly(w)}
                        className="border-input bg-surface-2 hover:bg-surface-3 text-volt cursor-pointer"
                      >
                        <ArrowUpRight className="h-3.5 w-3.5" />
                        Upgrade
                      </Button>
                    )}
                    {isAdmin && (
                      <Button
                        variant="ghost"
                        size="icon-sm"
                        onClick={() => setVisitToDelete(w)}
                        title={`Delete walk-in #${w.walkinId}`}
                        className="text-[#FF5C7A] hover:bg-[#FF5C7A]/12 cursor-pointer"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </Button>
                    )}
                  </div>
                </TableCell>
              </TableRow>
            ))}
            {filtered.length === 0 && (
              <TableRow>
                <TableCell colSpan={7} className="py-12 text-center text-sm text-muted-foreground">
                  No walk-in visits match the current filter.
                </TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </Card>

      <ConfirmDialog
        open={!!visitToDelete}
        onOpenChange={(open) => !open && setVisitToDelete(null)}
        title="Delete Walk-In Record"
        description={
          visitToDelete
            ? `Remove walk-in visit #${visitToDelete.walkinId} (${visitToDelete.fullName})? This cannot be undone.`
            : ''
        }
        confirmLabel="Delete Visit"
        onConfirm={() => visitToDelete && deleteVisit(visitToDelete)}
      />
    </div>
  )
}
