import React, { useMemo, useState } from 'react'
import NumberFlow from '@number-flow/react'
import { toast } from 'sonner'
import { ArrowUpRight, Clock, IdCard, LogOut, Search, Trash2, UserCheck, UserPlus } from 'lucide-react'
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

const WALKIN_RATES = [
  { id: 'Regular', label: 'Regular', fee: 100, needsId: false },
  { id: 'Student', label: 'Student (15% Off)', fee: 85, needsId: true, idLabel: 'Student ID No. *', idPlaceholder: 'e.g., 2024-00418-IC-0' },
  { id: 'Senior', label: 'Senior Citizen (20% Off)', fee: 80, needsId: true, idLabel: 'Senior Citizen ID No. *', idPlaceholder: 'e.g., OSCA-44102' },
  { id: 'PWD', label: 'PWD (20% Off)', fee: 80, needsId: true, idLabel: 'PWD ID No. *', idPlaceholder: 'e.g., PWD-0421-883' },
]

async function postJson(path, body) {
  const res = await fetch(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body || {}),
  })
  const data = await res.json().catch(() => ({}))
  if (!res.ok) {throw new Error(data.error || `Request failed (${res.status})`)}
  return data
}

export function WalkInsView({ walkIns, stats, isAdmin, onRefresh, onUpgradeToMonthly }) {
  const [fullName, setFullName] = useState('')
  const [contactNo, setContactNo] = useState('')
  const [notes, setNotes] = useState('')
  const [rateType, setRateType] = useState('Regular')
  const [discountIdNo, setDiscountIdNo] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const [filter, setFilter] = useState('today')
  const [search, setSearch] = useState('')
  const [visitToDelete, setVisitToDelete] = useState(null)

  const selectedRate = WALKIN_RATES.find((r) => r.id === rateType) || WALKIN_RATES[0]

  const d = new Date()
  const todayIso = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase()
    return (walkIns || []).filter((w) => {
      if (filter === 'today' && w.visitDate !== todayIso) {return false}
      if (filter === 'inside' && !w.checkedIn) {return false}
      if (!q) {return true}
      return (
        (w.fullName || '').toLowerCase().includes(q) ||
        (w.contactNo || '').toLowerCase().includes(q) ||
        (w.notes || '').toLowerCase().includes(q) ||
        (w.discountType || '').toLowerCase().includes(q) ||
        (w.discountIdNo || '').toLowerCase().includes(q)
      )
    })
  }, [walkIns, filter, search, todayIso])

  const checkInGuest = async (e) => {
    e.preventDefault()
    if (!fullName.trim()) {
      return toast.error('Guest name is required.')
    }
    if (selectedRate.needsId && !discountIdNo.trim()) {
      return toast.error(`ID number is required for ${selectedRate.id} rate.`)
    }
    setSubmitting(true)
    try {
      const res = await postJson('/api/walkins', {
        fullName: fullName.trim(),
        contactNo: contactNo.trim(),
        notes: notes.trim(),
        discountType: selectedRate.id,
        discountIdNo: selectedRate.needsId ? discountIdNo.trim() : '',
        feePaid: String(selectedRate.fee),
      })
      toast.success(`Checked in ${res.walkIn.fullName} (${res.walkIn.discountType})`, {
        description: `Day pass ₱${Number(res.walkIn.feePaid).toFixed(0)} logged at ${res.walkIn.timeIn}`,
      })
      setFullName('')
      setContactNo('')
      setNotes('')
      setDiscountIdNo('')
      setRateType('Regular')
      await onRefresh()
    } catch (error) {
      toast.error(error.message)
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
    } catch (error) {
      toast.error(error.message)
    }
  }

  const deleteVisit = async (w) => {
    try {
      const res = await fetch(`/api/walkins/${w.walkinId}`, { method: 'DELETE' })
      const data = await res.json().catch(() => ({}))
      if (!res.ok) {throw new Error(data.error || `Request failed (${res.status})`)}
      toast.success(`Removed walk-in #${w.walkinId}`)
      await onRefresh()
    } catch (error) {
      toast.error(error.message)
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-xs font-mono font-semibold uppercase tracking-[0.12em] text-[#38BDF8]">
            Walk-In Day Pass
          </p>
          <h1 className="font-display mt-1 text-3xl font-bold tracking-tight">Walk-In Guests</h1>
          <p className="text-sm text-muted-foreground mt-1">
            Name-only check-in without account registration. ID required for Student, Senior Citizen, and PWD rates.
          </p>
        </div>
      </div>

      {/* Summary strip */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <Card className="py-5 px-5 gap-2 border-border bg-card shadow-none">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-[0.08em] text-muted-foreground">
              Walk-Ins Today
            </span>
            <span className="h-3 w-3 rounded-full bg-[#38BDF8]" />
          </div>
          <div className="font-display text-4xl font-bold tracking-tight tabular-nums leading-none text-[#38BDF8]">
            <NumberFlow value={stats?.todayCount ?? 0} />
          </div>
          <p className="text-xs text-muted-foreground">Single-session guests logged today</p>
        </Card>

        <Card className="py-5 px-5 gap-2 border-border bg-card shadow-none">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-[0.08em] text-muted-foreground">
              Inside Now
            </span>
            <span className="h-3 w-3 rounded-full bg-[#22C55E]" />
          </div>
          <div className="font-display text-4xl font-bold tracking-tight tabular-nums leading-none text-[#22C55E]">
            <NumberFlow value={stats?.insideCount ?? 0} />
          </div>
          <p className="text-xs text-muted-foreground">Guests currently timed in</p>
        </Card>

        <Card className="py-5 px-5 gap-2 border-border bg-card shadow-none">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-[0.08em] text-muted-foreground">
              Today&apos;s Walk-In Fees
            </span>
            <span className="h-3 w-3 rounded-full bg-[#F59E0B]" />
          </div>
          <div className="font-display text-4xl font-bold tracking-tight tabular-nums leading-none">
            ₱<NumberFlow value={Math.round(stats?.todayRevenue ?? 0)} />
          </div>
          <p className="text-xs text-muted-foreground">
            All walk-ins total: ₱{Number(stats?.totalRevenue ?? 0).toFixed(2)}
          </p>
        </Card>
      </div>

      {/* Name-only Quick Walk-In Form */}
      <Card className="py-5 px-6 border-border bg-card shadow-none space-y-4">
        <div className="flex items-center gap-2.5">
          <UserCheck className="h-5 w-5 text-[#38BDF8]" />
          <h2 className="text-base font-semibold">Quick Walk-In Check-In</h2>
          <span className="text-sm text-muted-foreground">(Name only — no account required)</span>
        </div>

        <form onSubmit={checkInGuest} className="space-y-4">
          <div className="flex flex-wrap gap-2">
            {WALKIN_RATES.map((rate) => {
              const active = rateType === rate.id
              return (
                <button
                  key={rate.id}
                  type="button"
                  onClick={() => {
                    setRateType(rate.id)
                    if (!rate.needsId) {setDiscountIdNo('')}
                  }}
                  className={cn(
                    'rounded-lg border px-4 py-2 text-sm font-semibold transition-colors cursor-pointer',
                    active
                      ? 'border-volt bg-volt text-[#0A0B0D]'
                      : 'border-input bg-surface-2 text-foreground hover:bg-surface-3'
                  )}
                >
                  {rate.label} · ₱{rate.fee}
                </button>
              )
            })}
          </div>

          <div className="grid grid-cols-1 md:grid-cols-12 gap-3.5 items-end">
            <div className={cn('space-y-1.5', selectedRate.needsId ? 'md:col-span-5' : 'md:col-span-9')}>
              <Label htmlFor="walkin-name" className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                Guest Name *
              </Label>
              <Input
                id="walkin-name"
                placeholder="Type full name..."
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                className="h-11 text-base bg-surface-2 border-input"
              />
            </div>

            {selectedRate.needsId && (
              <div className="md:col-span-4 space-y-1.5">
                <Label htmlFor="walkin-id-no" className="text-xs font-semibold uppercase tracking-wider text-[#F59E0B] flex items-center gap-1.5">
                  <IdCard className="h-3.5 w-3.5" />
                  {selectedRate.idLabel}
                </Label>
                <Input
                  id="walkin-id-no"
                  placeholder={selectedRate.idPlaceholder}
                  value={discountIdNo}
                  onChange={(e) => setDiscountIdNo(e.target.value)}
                  className="h-11 text-base font-mono bg-surface-2 border-input"
                />
              </div>
            )}

            <div className="md:col-span-3">
              <Button type="submit" size="lg" disabled={submitting} className="w-full h-11 text-sm font-semibold cursor-pointer active:scale-[0.97]">
                <UserPlus className="h-4 w-4" />
                {submitting ? 'Checking In...' : `Check In · ₱${selectedRate.fee}`}
              </Button>
            </div>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-12 gap-3.5">
            <div className="md:col-span-5 space-y-1.5">
              <Label htmlFor="walkin-contact" className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                Contact No. (optional)
              </Label>
              <Input
                id="walkin-contact"
                placeholder="e.g., 0917-555-0100"
                value={contactNo}
                onChange={(e) => setContactNo(e.target.value)}
                className="h-10 text-sm bg-surface-2 border-input"
              />
            </div>
            <div className="md:col-span-7 space-y-1.5">
              <Label htmlFor="walkin-notes" className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
                Visit Notes (optional)
              </Label>
              <Input
                id="walkin-notes"
                placeholder="e.g., Day pass trial, interested in monthly plan"
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                className="h-10 text-sm bg-surface-2 border-input"
              />
            </div>
          </div>
        </form>
      </Card>

      {/* Filter and search */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="relative w-80 max-w-full">
          <Search className="h-4 w-4 text-muted-foreground absolute left-3 top-3" />
          <Input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search guest name, rate, or ID..."
            className="h-10 pl-9 text-sm bg-card border-input"
          />
        </div>

        <Tabs value={filter} onValueChange={setFilter}>
          <TabsList className="bg-card border border-border h-10">
            <TabsTrigger value="today" className="text-sm px-3">Today</TabsTrigger>
            <TabsTrigger value="inside" className="text-sm px-3">Inside Now ({stats?.insideCount ?? 0})</TabsTrigger>
            <TabsTrigger value="all" className="text-sm px-3">All Visits ({(walkIns || []).length})</TabsTrigger>
          </TabsList>
        </Tabs>
      </div>

      {/* Table */}
      <Card className="p-0 overflow-hidden border-border bg-card shadow-none">
        <Table>
          <TableHeader>
            <TableRow className="bg-surface-2 hover:bg-surface-2">
              <TableHead className="w-16 font-mono text-xs uppercase tracking-wider">ID</TableHead>
              <TableHead className="font-mono text-xs uppercase tracking-wider">Guest Name</TableHead>
              <TableHead className="font-mono text-xs uppercase tracking-wider">Rate &amp; ID</TableHead>
              <TableHead className="font-mono text-xs uppercase tracking-wider">Time In / Out</TableHead>
              <TableHead className="font-mono text-xs uppercase tracking-wider">Fee</TableHead>
              <TableHead className="font-mono text-xs uppercase tracking-wider">Status</TableHead>
              <TableHead className="text-right font-mono text-xs uppercase tracking-wider">Actions</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {filtered.map((w) => {
              const rType = w.discountType || 'Regular'
              return (
                <TableRow key={w.walkinId} className="hover:bg-surface-2/60">
                  <TableCell className="font-mono text-xs text-muted-foreground tabular-nums">
                    #{String(w.walkinId).padStart(3, '0')}
                  </TableCell>
                  <TableCell>
                    <p className="font-semibold text-sm leading-none">{w.fullName}</p>
                  </TableCell>
                  <TableCell>
                    <div className="flex flex-col gap-1">
                      <span
                        className={cn(
                          'inline-flex w-fit items-center rounded-md px-2.5 py-0.5 font-mono text-xs font-semibold',
                          rType === 'Regular' && 'bg-surface-3 text-foreground',
                          rType === 'Student' && 'bg-[#38BDF8]/15 text-[#38BDF8]',
                          rType === 'Senior' && 'bg-[#F59E0B]/15 text-[#F59E0B]',
                          rType === 'PWD' && 'bg-[#A78BFA]/15 text-[#A78BFA]'
                        )}
                      >
                        {rType}
                      </span>
                      {w.discountIdNo && (
                        <span className="font-mono text-xs text-muted-foreground">ID: {w.discountIdNo}</span>
                      )}
                    </div>
                  </TableCell>
                  <TableCell className="font-mono text-xs tabular-nums text-muted-foreground">
                    <div className="flex items-center gap-1.5 text-foreground">
                      <Clock className="h-3.5 w-3.5 shrink-0 text-[#38BDF8]" />
                      <span>
                        {w.timeIn} {w.timeOut ? `to ${w.timeOut}` : '(inside)'}
                      </span>
                    </div>
                    <div className="text-xs text-muted-foreground/80 mt-0.5">{w.visitDate}</div>
                  </TableCell>
                  <TableCell className="font-mono text-sm font-semibold tabular-nums">
                    ₱{Number(w.feePaid || 0).toFixed(0)}
                  </TableCell>
                  <TableCell>
                    <span
                      className={cn(
                        'inline-flex items-center gap-2 rounded-full px-3 py-1 font-mono text-xs font-semibold',
                        w.upgraded && 'bg-[#38BDF8]/15 text-[#38BDF8]',
                        !w.upgraded && w.checkedIn && 'bg-[#22C55E]/15 text-[#22C55E]',
                        !w.upgraded && !w.checkedIn && 'bg-surface-3 text-muted-foreground'
                      )}
                    >
                      <span
                        className={cn(
                          'h-2 w-2 rounded-full',
                          w.upgraded ? 'bg-[#38BDF8]' : w.checkedIn ? 'bg-[#22C55E]' : 'bg-muted-foreground'
                        )}
                      />
                      {w.upgraded ? 'Upgraded' : w.checkedIn ? 'Inside' : 'Checked Out'}
                    </span>
                  </TableCell>
                  <TableCell className="text-right">
                    <div className="inline-flex items-center justify-end gap-2">
                      {w.checkedIn && (
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={() => timeOutGuest(w)}
                          className="border-input bg-surface-2 hover:bg-surface-3 cursor-pointer text-xs"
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
                          className="border-input bg-surface-2 hover:bg-surface-3 text-volt cursor-pointer text-xs"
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
                          className="text-[#F43F5E] hover:bg-[#F43F5E]/12 cursor-pointer"
                        >
                          <Trash2 className="h-4 w-4" />
                        </Button>
                      )}
                    </div>
                  </TableCell>
                </TableRow>
              )
            })}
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
