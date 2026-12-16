import React, { useEffect, useMemo, useState } from 'react'
import { toast } from 'sonner'
import { CheckCircle2, Clock, Cpu, Dumbbell, LogOut, Printer, Repeat, ScanLine, ShieldAlert, UserCheck } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { ScrollArea } from '@/components/ui/scroll-area'
import { Separator } from '@/components/ui/separator'
import { Avatar, AvatarFallback } from '@/components/ui/avatar'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'
import { cn } from '@/lib/utils'

const SPLIT_DAY_OPTIONS = ['Auto', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday']

async function postCheckInApi(path, body) {
  const res = await fetch(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body || {}),
  })
  const data = await res.json().catch(() => ({}))
  if (!res.ok) {throw new Error(data.error || `Request failed (${res.status})`)}
  return data
}

export function MemberCheckInView({
  members,
  checkIns,
  stationOccupancy = [],
  selectedCheckInId,
  onSelectCheckInId,
  onRefresh,
}) {
  const [query, setQuery] = useState('')
  const [splitDay, setSplitDay] = useState('Auto')
  const [checkingIn, setCheckingIn] = useState(false)
  const [now, setNow] = useState(() => new Date())

  useEffect(() => {
    const tickTimer = setInterval(() => setNow(new Date()), 30_000)
    const syncTimer = setInterval(() => {
      onRefresh?.()
    }, 60_000)
    return () => {
      clearInterval(tickTimer)
      clearInterval(syncTimer)
    }
  }, [onRefresh])

  const todayIso = useMemo(() => {
    const y = now.getFullYear()
    const m = String(now.getMonth() + 1).padStart(2, '0')
    const day = String(now.getDate()).padStart(2, '0')
    return `${y}-${m}-${day}`
  }, [now])

  const nowMin = now.getHours() * 60 + now.getMinutes()

  const todaysActive = useMemo(
    () => (checkIns || []).filter((c) => c.visitDate === todayIso && c.checkedIn),
    [checkIns, todayIso]
  )

  const todaysCompleted = useMemo(
    () => (checkIns || []).filter((c) => c.visitDate === todayIso && !c.checkedIn),
    [checkIns, todayIso]
  )

  const busyStationsCount = useMemo(
    () => (stationOccupancy || []).filter((s) => s.status !== 'Open').length,
    [stationOccupancy]
  )

  const activeMembers = useMemo(
    () => (members || []).filter((m) => m.status === 'Active'),
    [members]
  )

  const currentCheckIn = useMemo(() => {
    if (selectedCheckInId) {
      const hit = (checkIns || []).find((c) => c.checkinId === selectedCheckInId)
      if (hit) {return hit}
    }
    return todaysActive[0] || (checkIns || [])[0] || null
  }, [checkIns, selectedCheckInId, todaysActive])

  useEffect(() => {
    if (!selectedCheckInId && currentCheckIn) {
      onSelectCheckInId?.(currentCheckIn.checkinId)
    }
  }, [selectedCheckInId, currentCheckIn, onSelectCheckInId])

  const triggerCheckIn = async (payload, labelHint) => {
    setCheckingIn(true)
    try {
      const requestPayload = splitDay !== 'Auto' ? { ...payload, splitDay } : payload
      const res = await postCheckInApi('/api/checkins', requestPayload)
      onSelectCheckInId?.(res.checkIn.checkinId)
      await onRefresh()
      if (res.alreadyCheckedIn) {
        toast.info(`${res.checkIn.memberName} is already checked in`, {
          description: `Showing reserved stations for ${res.checkIn.splitDayLabel}`,
        })
      } else {
        const rotatedCount = (res.checkIn.reservations || []).filter((r) => r.rotated).length
        toast.success(`Checked in ${res.checkIn.memberName || labelHint}`, {
          description:
            rotatedCount > 0
              ? `Reserved ${(res.checkIn.reservations || []).length} stations (${rotatedCount} reordered to avoid busy machines)`
              : `Reserved ${(res.checkIn.reservations || []).length} zero-wait workout stations`,
        })
      }
      setQuery('')
    } catch (error) {
      toast.error(error.message)
    } finally {
      setCheckingIn(false)
    }
  }

  const handleSearchSubmit = (e) => {
    e.preventDefault()
    if (!query.trim()) {return toast.error('Enter a Pass #ID, @username, or member name.')}
    void triggerCheckIn({ query: query.trim() }, query.trim())
  }

  const handleTimeOut = async (ci) => {
    try {
      await postCheckInApi(`/api/checkins/${ci.checkinId}/checkout`)
      toast.success(`Checked out ${ci.memberName}`, {
        description: 'Reserved stations released for incoming members.',
      })
      if (ci.checkinId === selectedCheckInId) {
        const nextActive = todaysActive.find((x) => x.checkinId !== ci.checkinId)
        onSelectCheckInId?.(nextActive ? nextActive.checkinId : null)
      }
      await onRefresh()
    } catch (error) {
      toast.error(error.message)
    }
  }

  const selectedMember = currentCheckIn
    ? (members || []).find((m) => m.userId === currentCheckIn.userId)
    : null

  return (
    <div className="space-y-6">
      <div className="no-print flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-xs font-mono font-semibold uppercase tracking-[0.12em] text-[#22C55E]">
            Member Arrival &amp; Station Reservation
          </p>
          <h1 className="font-display mt-1 text-3xl font-bold tracking-tight">
            Member Check-In &amp; Program
          </h1>
          <p className="text-sm text-muted-foreground mt-1">
            Scan Pass #ID or tap a member to show today&apos;s workout, automatically reserving open machines so no one waits.
          </p>
        </div>
      </div>

      {/* Desk Scanner + Quick Check-In Chips */}
      <Card className="no-print py-5 px-6 border-border bg-card shadow-none space-y-4">
        <form onSubmit={handleSearchSubmit} className="flex flex-col sm:flex-row gap-3">
          <div className="relative flex-1">
            <ScanLine className="h-5 w-5 text-volt absolute left-3.5 top-3" />
            <Input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Scan Pass #ID, @username, or type member name (e.g., #3, Carlos)..."
              className="h-11 pl-11 text-base bg-surface-2 border-input"
            />
          </div>
          <div className="w-full sm:w-44">
            <Select value={splitDay} onValueChange={setSplitDay}>
              <SelectTrigger className="w-full !h-11 bg-surface-2 border-input text-sm">
                <SelectValue placeholder="Split Day" />
              </SelectTrigger>
              <SelectContent>
                {SPLIT_DAY_OPTIONS.map((d) => (
                  <SelectItem key={d} value={d}>
                    {d === 'Auto' ? 'Auto Split Day' : `${d} Split`}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          <Button type="submit" size="lg" disabled={checkingIn} className="h-11 text-sm font-semibold cursor-pointer active:scale-[0.97]">
            <UserCheck className="h-4 w-4" />
            {checkingIn ? 'Reserving...' : 'Check In & Reserve Stations'}
          </Button>
        </form>

        <div className="flex flex-wrap items-center gap-2">
          <span className="text-xs font-semibold uppercase tracking-wider text-muted-foreground mr-1">
            Quick Check-In (Active Members):
          </span>
          {activeMembers.map((m) => {
            const onFloor = todaysActive.some((c) => c.userId === m.userId)
            return (
              <button
                key={m.userId}
                type="button"
                disabled={checkingIn}
                onClick={() => triggerCheckIn({ userId: String(m.userId) }, m.fullName)}
                className={cn(
                  'inline-flex items-center gap-2 rounded-full border px-3.5 py-1.5 text-xs font-semibold transition-colors cursor-pointer',
                  onFloor
                    ? 'border-[#22C55E]/50 bg-[#22C55E]/15 text-[#22C55E]'
                    : 'border-input bg-surface-2 text-foreground hover:border-volt/60'
                )}
              >
                <span className={cn('h-2 w-2 rounded-full', onFloor ? 'bg-[#22C55E]' : 'bg-volt')} />
                #{String(m.userId).padStart(3, '0')} {m.fullName}
                <span className="font-mono text-[11px] opacity-75">({m.fitnessGoal || 'Bulk'})</span>
              </button>
            )
          })}
        </div>
      </Card>

      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-start">
        {/* Left 8 cols: Printable Today's Workout Program & Reserved Station Schedule */}
        <Card id="printable-workout-slip" className="xl:col-span-8 border-border bg-card shadow-none py-5 gap-4">
          {currentCheckIn ? (
            <>
              <CardHeader className="px-6 flex flex-row flex-wrap items-start justify-between gap-4 space-y-0">
                <div className="space-y-1.5">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="rounded-full bg-[#22C55E]/15 px-3 py-1 font-mono text-xs font-semibold text-[#22C55E]">
                      {currentCheckIn.checkedIn ? `Checked In · ${currentCheckIn.timeIn}` : `Completed · ${currentCheckIn.timeIn} to ${currentCheckIn.timeOut}`}
                    </span>
                    <span className="rounded-full bg-surface-3 px-3 py-1 font-mono text-xs font-semibold text-volt">
                      {currentCheckIn.splitDayLabel} Split
                    </span>
                    {selectedMember && (
                      <span className="rounded-full bg-[#38BDF8]/15 px-3 py-1 font-mono text-xs font-semibold text-[#38BDF8]">
                        {selectedMember.discountType || 'Regular'} Pass
                      </span>
                    )}
                  </div>
                  <CardTitle className="text-2xl pt-1">
                    {currentCheckIn.memberName} — Today&apos;s Workout &amp; Reserved Stations
                  </CardTitle>
                  <CardDescription className="text-sm">
                    Program: <strong className="text-foreground">{currentCheckIn.planGoal || '3-Day Split'}</strong> · Pass #{String(currentCheckIn.userId).padStart(4, '0')}
                  </CardDescription>
                </div>

                <div className="no-print flex items-center gap-2">
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={() => window.print()}
                    className="border-input bg-surface-2 hover:bg-surface-3 cursor-pointer"
                  >
                    <Printer className="h-4 w-4" />
                    Print Slip
                  </Button>
                  {currentCheckIn.checkedIn && (
                    <Button
                      size="sm"
                      variant="outline"
                      onClick={() => handleTimeOut(currentCheckIn)}
                      className="border-[#F59E0B]/40 bg-[#F59E0B]/10 text-[#F59E0B] hover:bg-[#F59E0B]/20 cursor-pointer"
                    >
                      <LogOut className="h-4 w-4" />
                      Time Out
                    </Button>
                  )}
                </div>
              </CardHeader>

              <Separator />

              <CardContent className="px-6 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-surface-2 border border-border px-4 py-2.5 text-xs">
                  <span className="font-semibold text-foreground flex items-center gap-2">
                    <CheckCircle2 className="h-4 w-4 text-[#22C55E]" />
                    Continuous Flow Schedule — move straight from Station 1 to {(currentCheckIn.reservations || []).length} with zero queue wait
                  </span>
                  <span className="font-mono text-muted-foreground">
                    12 min / station · {(currentCheckIn.reservations || []).length * 12} min total
                  </span>
                </div>

                <div className="space-y-3">
                  {(currentCheckIn.reservations || []).map((sr) => (
                    <div
                      key={sr.reservationId}
                      className="rounded-xl border border-border bg-surface-2 p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                    >
                      <div className="space-y-1.5 min-w-0">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="inline-flex h-6 w-6 items-center justify-center rounded-md bg-volt text-[#0A0B0D] font-mono text-xs font-bold">
                            {sr.slotOrder}
                          </span>
                          <span className="font-mono text-xs font-semibold text-[#38BDF8] inline-flex items-center gap-1">
                            <Clock className="h-3.5 w-3.5" />
                            {sr.startTime} - {sr.endTime}
                          </span>
                          <span className="inline-flex items-center gap-1.5 rounded-full bg-[#38BDF8]/15 px-2.5 py-0.5 font-mono text-xs font-semibold text-[#38BDF8]">
                            <Cpu className="h-3 w-3" />
                            {sr.stationName}
                          </span>
                          {sr.rotated && (
                            <span className="inline-flex items-center gap-1 rounded-full bg-[#F59E0B]/15 px-2.5 py-0.5 font-mono text-xs font-semibold text-[#F59E0B]">
                              <Repeat className="h-3 w-3" />
                              Auto-reordered (avoids occupied machine)
                            </span>
                          )}
                        </div>

                        <p className="text-base font-bold text-foreground">{sr.exerciseName}</p>
                        <div className="flex flex-wrap gap-x-5 gap-y-1 text-xs">
                          <span>
                            <strong className="text-volt">Primary:</strong>{' '}
                            <span className="text-foreground">{sr.primaryMuscles || sr.muscleGroup}</span>
                          </span>
                          {sr.secondaryMuscles && (
                            <span>
                              <strong className="text-[#38BDF8]">Secondary:</strong>{' '}
                              <span className="text-muted-foreground">{sr.secondaryMuscles}</span>
                            </span>
                          )}
                        </div>
                      </div>

                      <div className="shrink-0 rounded-lg border border-input bg-card px-4 py-2 text-right">
                        <p className="text-[11px] font-mono uppercase text-muted-foreground">Target Volume</p>
                        <p className="font-mono text-base font-bold text-volt tabular-nums">
                          {sr.sets} × {sr.reps}
                        </p>
                      </div>
                    </div>
                  ))}
                </div>
              </CardContent>
            </>
          ) : (
            <div className="p-12 text-center space-y-2">
              <Dumbbell className="h-8 w-8 mx-auto text-muted-foreground" />
              <p className="text-base font-semibold">No Member Checked In Yet</p>
              <p className="text-sm text-muted-foreground">
                Use the Pass #ID scanner or quick buttons above to check a member in and view their reserved workout stations.
              </p>
            </div>
          )}
        </Card>

        {/* Right 4 cols: Live Floor Roster, Station Board & Completed */}
        <Card className="no-print xl:col-span-4 border-border bg-card shadow-none py-5 gap-4">
          <Tabs defaultValue="floor" className="gap-3">
            <CardHeader className="px-5 space-y-2.5">
              <div className="flex items-center justify-between gap-2">
                <CardTitle className="text-base">Gym Floor Live</CardTitle>
                <Badge
                  variant="outline"
                  className="border-[#22C55E]/40 bg-[#22C55E]/15 font-mono text-xs font-semibold text-[#22C55E]"
                >
                  {todaysActive.length} Active
                </Badge>
              </div>
              <TabsList className="w-full grid grid-cols-3 bg-surface-2 border border-border">
                <TabsTrigger value="floor" className="text-xs">
                  On Floor ({todaysActive.length})
                </TabsTrigger>
                <TabsTrigger value="stations" className="text-xs">
                  Stations ({busyStationsCount})
                </TabsTrigger>
                <TabsTrigger value="completed" className="text-xs">
                  Done ({todaysCompleted.length})
                </TabsTrigger>
              </TabsList>
            </CardHeader>

            <CardContent className="px-5">
              <TabsContent value="floor" className="space-y-2.5 mt-0">
                {todaysActive.map((ci) => {
                  const isSelected = currentCheckIn?.checkinId === ci.checkinId
                  const reservations = ci.reservations || []
                  const nextRes =
                    reservations.find((sr) => sr.endMinute > nowMin) || reservations.at(-1)
                  return (
                    <div
                      key={ci.checkinId}
                      onClick={() => onSelectCheckInId?.(ci.checkinId)}
                      className={cn(
                        'rounded-xl border p-3.5 cursor-pointer transition-colors space-y-2',
                        isSelected
                          ? 'border-volt bg-[#D4FF3F]/10'
                          : 'border-border bg-surface-2 hover:bg-surface-3/80'
                      )}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <div className="flex items-center gap-2.5 min-w-0">
                          <Avatar className="h-8 w-8 border border-input shrink-0">
                            <AvatarFallback className="bg-surface-3 font-mono text-xs font-bold">
                              {(ci.memberName || 'M').slice(0, 2).toUpperCase()}
                            </AvatarFallback>
                          </Avatar>
                          <div className="min-w-0">
                            <p className="truncate text-sm font-semibold text-foreground">{ci.memberName}</p>
                            <p className="font-mono text-xs text-muted-foreground">
                              In {ci.timeIn} · {ci.splitDayLabel}
                            </p>
                          </div>
                        </div>
                        <Button
                          size="xs"
                          variant="outline"
                          onClick={(e) => {
                            e.stopPropagation()
                            void handleTimeOut(ci)
                          }}
                          className="shrink-0 border-input bg-card hover:bg-surface-3 cursor-pointer"
                        >
                          Out
                        </Button>
                      </div>
                      {nextRes && (
                        <p className="font-mono text-xs text-[#38BDF8] truncate">
                          {nextRes.startMinute <= nowMin && nextRes.endMinute > nowMin ? 'Now' : 'Next'}:{' '}
                          {nextRes.stationName} ({nextRes.startTime})
                        </p>
                      )}
                    </div>
                  )
                })}

                {todaysActive.length === 0 && (
                  <div className="py-8 text-center text-sm text-muted-foreground space-y-2">
                    <ShieldAlert className="h-6 w-6 mx-auto opacity-60" />
                    <p>No members currently checked in on the floor.</p>
                  </div>
                )}
              </TabsContent>

              <TabsContent value="stations" className="mt-0">
                <ScrollArea className={stationOccupancy.length > 6 ? 'h-[430px] pr-2' : 'max-h-[430px]'}>
                  <div className="space-y-2">
                    {stationOccupancy.map((st) => {
                      const isOccupied = st.status === 'Occupied'
                      const isInUse = st.status === 'In Use'
                      const isScheduled = st.status === 'Scheduled'
                      return (
                        <div
                          key={st.stationName}
                          className="rounded-xl border border-border bg-surface-2 px-3.5 py-2.5 space-y-1"
                        >
                          <div className="flex items-center justify-between gap-2">
                            <span className="text-xs font-semibold text-foreground truncate">
                              {st.stationName}
                            </span>
                            <Badge
                              variant="outline"
                              className={cn(
                                'font-mono text-[10px] shrink-0',
                                isOccupied && 'border-[#F43F5E]/40 bg-[#F43F5E]/15 text-[#F43F5E]',
                                isInUse && 'border-[#F59E0B]/40 bg-[#F59E0B]/15 text-[#F59E0B]',
                                isScheduled && 'border-[#38BDF8]/40 bg-[#38BDF8]/15 text-[#38BDF8]',
                                !isOccupied && !isInUse && !isScheduled && 'border-[#22C55E]/30 bg-[#22C55E]/10 text-[#22C55E]'
                              )}
                            >
                              {st.status} · {st.activeNow}/{st.capacity}
                            </Badge>
                          </div>
                          {st.currentHolder ? (
                            <div className="flex items-center justify-between gap-2 font-mono text-[11px] text-muted-foreground">
                              <span className="truncate">{st.currentHolder}</span>
                              <span className="shrink-0 text-[#38BDF8]">{st.timeWindow}</span>
                            </div>
                          ) : (
                            <p className="font-mono text-[11px] text-muted-foreground">
                              {st.isMachine ? 'Single-user machine · Available' : `Open zone · ${st.capacity} slots free`}
                            </p>
                          )}
                        </div>
                      )
                    })}
                    {stationOccupancy.length === 0 && (
                      <div className="py-8 text-center text-sm text-muted-foreground">
                        No station data loaded yet.
                      </div>
                    )}
                  </div>
                </ScrollArea>
              </TabsContent>

              <TabsContent value="completed" className="space-y-2.5 mt-0">
                {todaysCompleted.map((ci) => {
                  const isSelected = currentCheckIn?.checkinId === ci.checkinId
                  return (
                    <div
                      key={ci.checkinId}
                      onClick={() => onSelectCheckInId?.(ci.checkinId)}
                      className={cn(
                        'rounded-xl border p-3.5 cursor-pointer transition-colors space-y-1',
                        isSelected
                          ? 'border-volt bg-[#D4FF3F]/10'
                          : 'border-border bg-surface-2 hover:bg-surface-3/80'
                      )}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <p className="truncate text-sm font-semibold text-foreground">{ci.memberName}</p>
                        <Badge variant="secondary" className="font-mono text-[10px]">
                          {ci.splitDayLabel}
                        </Badge>
                      </div>
                      <p className="font-mono text-xs text-muted-foreground">
                        {ci.timeIn} to {ci.timeOut} · {(ci.reservations || []).length} stations
                      </p>
                    </div>
                  )
                })}
                {todaysCompleted.length === 0 && (
                  <div className="py-8 text-center text-sm text-muted-foreground">
                    No completed sessions logged today yet.
                  </div>
                )}
              </TabsContent>
            </CardContent>
          </Tabs>
        </Card>
      </div>
    </div>
  )
}
