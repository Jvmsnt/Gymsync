import React, { useMemo, useState } from 'react'
import NumberFlow from '@number-flow/react'
import {
  Area,
  AreaChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { ArrowUpRight, Cpu, Dumbbell, RefreshCw, ScanLine, UserCheck, Users } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardTitle } from '@/components/ui/card'
import { Avatar, AvatarFallback } from '@/components/ui/avatar'
import { BlurFade } from '@/components/ui/blur-fade'
import { Progress } from '@/components/ui/progress'
import { cn } from '@/lib/utils'

export function OverviewBento({
  now,
  members,
  report,
  walkInStats,
  checkInStats,
  activeReservations,
  onSelectMember,
  onRenewMember,
  onNavigate,
}) {
  const [scanQuery, setScanQuery] = useState('')

  const activeCount = members.filter((m) => m.status === 'Active').length
  const expiredCount = members.filter((m) => m.status !== 'Active').length
  const expiringList = members.filter((m) => m.status === 'Active' && m.daysRemaining >= 0 && m.daysRemaining <= 7)
  const healthyCount = Math.max(0, activeCount - expiringList.length)

  const urgentQueue = useMemo(() => {
    const q = scanQuery.trim().toLowerCase()
    if (q) {
      const cleanId = q.replace(/^#/, '')
      return members
        .filter(
          (m) =>
            m.fullName.toLowerCase().includes(q) ||
            m.username.toLowerCase().includes(q) ||
            String(m.userId).includes(cleanId) ||
            String(m.userId).padStart(3, '0').includes(cleanId) ||
            String(m.userId).padStart(4, '0').includes(cleanId)
        )
        .slice(0, 6)
    }
    return members
      .filter((m) => m.status !== 'Active' || (m.daysRemaining >= 0 && m.daysRemaining <= 7))
      .slice(0, 5)
  }, [members, scanQuery])

  const totalUrgent = members.filter(
    (m) => m.status !== 'Active' || (m.daysRemaining >= 0 && m.daysRemaining <= 7)
  ).length

  const chartData = [...(report?.monthlyRenewals || [])]
    .reverse()
    .map((item) => ({ month: item.month, renewals: item.count }))

  const activePct = members.length ? Math.round((activeCount / members.length) * 100) : 0
  const todayLabel = now.toLocaleDateString('en-US', {
    weekday: 'long',
    month: 'short',
    day: 'numeric',
  })

  const memberRevTotal = report?.monthlyMemberRevenueTotal ?? 0
  const walkInRevTotal = report?.walkInRevenueTotal ?? walkInStats?.totalRevenue ?? 0
  const combinedRev = Math.max(1, memberRevTotal + walkInRevTotal)
  const memberRevPct = Math.round((memberRevTotal / combinedRev) * 100)
  const walkInRevPct = 100 - memberRevPct

  const memberRates = report?.memberRateCounts || { regular: 0, student: 0, senior: 0, pwd: 0 }
  const walkInRates = report?.walkInRateCounts || { regular: 0, student: 0, senior: 0, pwd: 0 }
  const floorReservations = useMemo(() => {
    const nowMin = now.getHours() * 60 + now.getMinutes()
    const list = [...(activeReservations || [])]
    const live = list.filter((sr) => sr.startMinute <= nowMin && sr.endMinute > nowMin)
    const upcoming = list
      .filter((sr) => sr.startMinute > nowMin)
      .sort((a, b) => a.startMinute - b.startMinute)
    return [...live, ...upcoming].slice(0, 6)
  }, [activeReservations, now])
  const topExercises = (report?.topExercises || []).slice(0, 5)

  return (
    <div className="space-y-6">
      {/* Header + Quick Navigation Pills */}
      <BlurFade delay={0.02}>
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="text-xs font-mono font-semibold uppercase tracking-[0.12em] text-volt">
              Front Desk
            </p>
            <h1 className="font-display mt-1 text-3xl font-bold tracking-tight">
              Dashboard Overview
            </h1>
          </div>
          <div className="flex flex-wrap items-center gap-2.5">
            {checkInStats && (
              <button type="button"
                onClick={() => onNavigate('checkin')}
                className="inline-flex items-center gap-2 rounded-full border border-[#22C55E]/40 bg-[#22C55E]/15 px-3.5 py-1.5 font-mono text-xs font-semibold text-[#22C55E] hover:bg-[#22C55E]/25 transition-colors cursor-pointer"
              >
                <span className="h-2.5 w-2.5 rounded-full bg-[#22C55E]" />
                {checkInStats.activeFloorCount ?? 0} members on floor
                <ArrowUpRight className="h-3.5 w-3.5" />
              </button>
            )}
            {walkInStats && (
              <button type="button"
                onClick={() => onNavigate('walkins')}
                className="inline-flex items-center gap-2 rounded-full border border-[#38BDF8]/40 bg-[#38BDF8]/15 px-3.5 py-1.5 font-mono text-xs font-semibold text-[#38BDF8] hover:bg-[#38BDF8]/25 transition-colors cursor-pointer"
              >
                <span className="h-2.5 w-2.5 rounded-full bg-[#38BDF8]" />
                {walkInStats.todayCount} walk-ins today · ₱{Number(walkInStats.todayRevenue || 0).toFixed(0)}
                <ArrowUpRight className="h-3.5 w-3.5" />
              </button>
            )}
            <p className="font-mono text-xs text-muted-foreground">
              {todayLabel}
            </p>
          </div>
        </div>
      </BlurFade>

      {/* Summary cards */}
      <BlurFade delay={0.05}>
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
          <MetricTile
            label="Total Members"
            value={members.length}
            delta="Monthly Roster"
            footnote="Registered gym accounts"
            dotColor="bg-foreground"
            deltaColor="text-muted-foreground"
          />
          <MetricTile
            label="Active Passes"
            value={activeCount}
            delta={`${activePct}% active`}
            footnote="Entry cleared at desk"
            dotColor="bg-[#22C55E]"
            deltaColor="text-[#22C55E]"
          />
          <MetricTile
            label="Expiring ≤ 7d"
            value={expiringList.length}
            delta="Due soon"
            footnote="Needs renewal callout"
            dotColor="bg-[#F59E0B]"
            deltaColor="text-[#F59E0B]"
          />
          <MetricTile
            label="Expired Passes"
            value={expiredCount}
            delta="Blocked"
            footnote="Requires +1 mo renewal"
            dotColor="bg-[#F43F5E]"
            deltaColor="text-[#F43F5E]"
          />
        </div>
      </BlurFade>

      {/* NEW: Walk-In vs Monthly Members & Today's Floor Workouts Row */}
      <BlurFade delay={0.07}>
        <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-stretch">
          {/* Left 6 cols: Walk-In vs Monthly Members */}
          <Card className="xl:col-span-6 py-5 px-5 gap-4 border-border bg-card shadow-none flex flex-col justify-between">
            <div className="flex items-start justify-between gap-3">
              <div>
                <CardTitle className="text-lg">Walk-In vs Monthly Members</CardTitle>
                <CardDescription className="text-xs mt-1">
                  Comparison of non-monthly day passes and monthly subscriptions across rate tiers
                </CardDescription>
              </div>
              <div className="flex gap-1.5 shrink-0">
                <Button variant="ghost" size="sm" onClick={() => onNavigate('walkins')} className="text-[#38BDF8] cursor-pointer text-xs">
                  Walk-Ins
                </Button>
                <Button variant="ghost" size="sm" onClick={() => onNavigate('directory')} className="text-[#22C55E] cursor-pointer text-xs">
                  Members
                </Button>
              </div>
            </div>

            <div className="grid grid-cols-2 gap-3.5">
              <div className="rounded-xl border border-[#22C55E]/35 bg-[#22C55E]/8 p-4 space-y-1.5">
                <div className="flex items-center justify-between text-xs font-semibold text-[#22C55E]">
                  <span className="inline-flex items-center gap-1.5">
                    <Users className="h-4 w-4" />
                    Monthly Members
                  </span>
                  <span>{activeCount} Active</span>
                </div>
                <p className="font-display text-2xl font-bold tabular-nums text-foreground">
                  ₱{Number(memberRevTotal).toLocaleString()}
                </p>
                <p className="text-xs text-muted-foreground">
                  {checkInStats?.todayMemberCheckIns ?? 0} checked in today · {members.length} total
                </p>
                <p className="font-mono text-xs text-muted-foreground pt-1">
                  Reg {memberRates.regular} · Stu {memberRates.student} · Sen {memberRates.senior} · PWD {memberRates.pwd}
                </p>
              </div>

              <div className="rounded-xl border border-[#38BDF8]/35 bg-[#38BDF8]/8 p-4 space-y-1.5">
                <div className="flex items-center justify-between text-xs font-semibold text-[#38BDF8]">
                  <span className="inline-flex items-center gap-1.5">
                    <UserCheck className="h-4 w-4" />
                    Walk-In Guests
                  </span>
                  <span>{walkInStats?.insideCount ?? 0} Inside</span>
                </div>
                <p className="font-display text-2xl font-bold tabular-nums text-foreground">
                  ₱{Number(walkInRevTotal).toLocaleString()}
                </p>
                <p className="text-xs text-muted-foreground">
                  {walkInStats?.todayCount ?? 0} passes today (₱{Number(walkInStats?.todayRevenue ?? 0).toFixed(0)})
                </p>
                <p className="font-mono text-xs text-muted-foreground pt-1">
                  Reg {walkInRates.regular} · Stu {walkInRates.student} · Sen {walkInRates.senior} · PWD {walkInRates.pwd}
                </p>
              </div>
            </div>

            <div className="space-y-2">
              <div className="flex items-center justify-between text-xs font-semibold">
                <span className="inline-flex items-center gap-2 text-[#22C55E]">
                  <span className="h-3 w-3 rounded-sm bg-[#22C55E]" />
                  Monthly ({memberRevPct}%)
                </span>
                <span className="inline-flex items-center gap-2 text-[#38BDF8]">
                  <span className="h-3 w-3 rounded-sm bg-[#38BDF8]" />
                  Walk-In ({walkInRevPct}%)
                </span>
              </div>
              <div className="flex h-3 w-full overflow-hidden rounded-full bg-surface-3 gap-1">
                <div className="rounded-full bg-[#22C55E] transition-all duration-500" style={{ width: `${memberRevPct}%` }} />
                <div className="rounded-full bg-[#38BDF8] transition-all duration-500" style={{ width: `${walkInRevPct}%` }} />
              </div>
            </div>
          </Card>

          {/* Right 6 cols: Dashboard Workout Exercises & Reserved Floor Stations */}
          <Card className="xl:col-span-6 py-5 px-5 gap-4 border-border bg-card shadow-none flex flex-col justify-between">
            <div className="flex items-start justify-between gap-3">
              <div>
                <CardTitle className="text-lg">Today&apos;s Floor Workouts &amp; Stations</CardTitle>
                <CardDescription className="text-xs mt-1">
                  Active reserved stations on the gym floor &amp; top programmed exercises
                </CardDescription>
              </div>
              <div className="flex gap-1.5 shrink-0">
                <Button variant="ghost" size="sm" onClick={() => onNavigate('checkin')} className="text-volt cursor-pointer text-xs">
                  Check-In
                </Button>
                <Button variant="ghost" size="sm" onClick={() => onNavigate('workouts')} className="text-muted-foreground hover:text-foreground cursor-pointer text-xs">
                  Programs
                </Button>
              </div>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-3.5 flex-1">
              {/* Live reserved stations */}
              <div className="rounded-xl border border-border bg-surface-2 p-3.5 space-y-2.5">
                <div className="flex items-center justify-between text-xs font-semibold">
                  <span className="inline-flex items-center gap-1.5 text-[#38BDF8]">
                    <Cpu className="h-3.5 w-3.5" />
                    Reserved Stations Now
                  </span>
                  <span className="font-mono text-muted-foreground">{floorReservations.length} slots</span>
                </div>
                <div className="space-y-2">
                  {floorReservations.slice(0, 4).map((sr) => (
                    <div key={sr.reservationId} className="rounded-lg border border-border bg-card px-3 py-2 text-xs space-y-0.5">
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-semibold text-foreground truncate">{sr.exerciseName}</span>
                        <span className="font-mono text-[#38BDF8] shrink-0">{sr.startTime}</span>
                      </div>
                      <p className="text-muted-foreground truncate">
                        {sr.memberName} · {sr.stationName}
                      </p>
                    </div>
                  ))}
                  {floorReservations.length === 0 && (
                    <p className="text-xs text-muted-foreground py-4 text-center">No active floor reservations right now.</p>
                  )}
                </div>
              </div>

              {/* Popular programmed workout exercises */}
              <div className="rounded-xl border border-border bg-surface-2 p-3.5 space-y-2.5">
                <div className="flex items-center justify-between text-xs font-semibold">
                  <span className="inline-flex items-center gap-1.5 text-volt">
                    <Dumbbell className="h-3.5 w-3.5" />
                    Programmed Exercises
                  </span>
                  <span className="font-mono text-muted-foreground">Top 4</span>
                </div>
                <div className="space-y-2">
                  {topExercises.slice(0, 4).map((ex) => (
                    <div key={ex.exerciseId} className="rounded-lg border border-border bg-card px-3 py-2 text-xs space-y-0.5">
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-semibold text-foreground truncate">{ex.name}</span>
                        <span className="font-mono text-[#22C55E] shrink-0">{ex.planCount}×</span>
                      </div>
                      <p className="text-muted-foreground truncate">{ex.primaryMuscles || ex.muscleGroup}</p>
                    </div>
                  ))}
                  {topExercises.length === 0 && (
                    <p className="text-xs text-muted-foreground py-4 text-center">No saved workout plans yet.</p>
                  )}
                </div>
              </div>
            </div>
          </Card>
        </div>
      </BlurFade>

      {/* Main grid */}
      <BlurFade delay={0.1}>
        <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-stretch">
          {/* Monthly renewals chart and clear pass breakdown */}
          <Card className="xl:col-span-7 py-5 gap-4 border-border bg-card shadow-none flex flex-col justify-between">
            <div className="px-5 flex items-start justify-between gap-3">
              <div>
                <CardTitle className="text-lg">Monthly Pass Volume &amp; Renewals</CardTitle>
                <CardDescription className="text-xs mt-1">
                  New activations &amp; 1-month renewals across cycles
                </CardDescription>
              </div>
              <Button
                variant="ghost"
                size="sm"
                onClick={() => onNavigate('directory')}
                className="shrink-0 text-muted-foreground hover:text-foreground cursor-pointer text-xs"
              >
                View Roster
                <ArrowUpRight className="h-3.5 w-3.5" />
              </Button>
            </div>

            <CardContent className="px-5 space-y-5 flex-1 flex flex-col justify-between">
              <div className="h-56 w-full">
                {chartData.length > 0 ? (
                  <ResponsiveContainer width="100%" height="100%">
                    <AreaChart data={chartData} margin={{ top: 10, right: 26, left: -20, bottom: 0 }}>
                      <defs>
                        <linearGradient id="voltAreaFill" x1="0" y1="0" x2="0" y2="1">
                          <stop offset="0%" stopColor="#D4FF3F" stopOpacity={0.34} />
                          <stop offset="68%" stopColor="#22C55E" stopOpacity={0.08} />
                          <stop offset="100%" stopColor="#22C55E" stopOpacity={0} />
                        </linearGradient>
                      </defs>
                      <CartesianGrid strokeDasharray="4 4" vertical={false} stroke="rgba(160,162,170,0.16)" />
                      <XAxis
                        dataKey="month"
                        padding={{ left: 10, right: 10 }}
                        tickLine={false}
                        axisLine={false}
                        tick={{ fontSize: 12, fill: '#8B909A', fontFamily: 'Geist Mono, monospace' }}
                      />
                      <YAxis
                        allowDecimals={false}
                        tickLine={false}
                        axisLine={false}
                        tick={{ fontSize: 12, fill: '#8B909A', fontFamily: 'Geist Mono, monospace' }}
                      />
                      <Tooltip
                        contentStyle={{
                          backgroundColor: '#181A1F',
                          borderColor: 'rgba(212,255,63,0.45)',
                          borderRadius: '10px',
                          fontSize: '13px',
                          fontFamily: 'Geist Mono, monospace',
                          color: '#F4F4F1',
                        }}
                        itemStyle={{ color: '#D4FF3F' }}
                      />
                      <Area
                        type="monotone"
                        dataKey="renewals"
                        stroke="#D4FF3F"
                        strokeWidth={2.5}
                        fill="url(#voltAreaFill)"
                        activeDot={{ r: 5, fill: '#D4FF3F', stroke: '#09090B', strokeWidth: 2 }}
                      />
                    </AreaChart>
                  </ResponsiveContainer>
                ) : (
                  <div className="h-full flex items-center justify-center text-sm text-muted-foreground">
                    No monthly renewal history recorded yet.
                  </div>
                )}
              </div>

              {/* Enlarged & Distinct Color Legend Breakdown */}
              <div className="rounded-xl border border-border bg-surface-2 p-4 space-y-3">
                <div className="flex items-center justify-between text-sm">
                  <span className="font-semibold text-foreground">Membership Health Breakdown</span>
                  <span className="font-mono font-bold text-[#22C55E] tabular-nums">
                    {activePct}% ACTIVE
                  </span>
                </div>
                <div className="flex h-3 w-full overflow-hidden rounded-full bg-surface-3 gap-1">
                  {members.length > 0 && (
                    <>
                      <div
                        className="rounded-full bg-[#22C55E] transition-all duration-500"
                        style={{ width: `${(healthyCount / members.length) * 100}%` }}
                      />
                      <div
                        className="rounded-full bg-[#F59E0B] transition-all duration-500"
                        style={{ width: `${(expiringList.length / members.length) * 100}%` }}
                      />
                      <div
                        className="rounded-full bg-[#F43F5E] transition-all duration-500"
                        style={{ width: `${(expiredCount / members.length) * 100}%` }}
                      />
                    </>
                  )}
                </div>
                <div className="flex flex-wrap items-center gap-5 font-mono text-xs text-foreground">
                  <span className="flex items-center gap-2">
                    <span className="h-3 w-3 rounded-sm bg-[#22C55E]" />
                    Healthy ({healthyCount})
                  </span>
                  <span className="flex items-center gap-2">
                    <span className="h-3 w-3 rounded-sm bg-[#F59E0B]" />
                    Expiring ≤7d ({expiringList.length})
                  </span>
                  <span className="flex items-center gap-2">
                    <span className="h-3 w-3 rounded-sm bg-[#F43F5E]" />
                    Expired ({expiredCount})
                  </span>
                </div>
              </div>
            </CardContent>
          </Card>

          {/* Expiring and expired queue */}
          <Card className="xl:col-span-5 py-5 gap-4 border-border bg-card shadow-none flex flex-col">
            <div className="px-5 flex items-start justify-between gap-3">
              <div>
                <CardTitle className="text-lg">Renewal Queue</CardTitle>
                <CardDescription className="text-xs mt-1">
                  Urgent renewals &amp; instant member lookup
                </CardDescription>
              </div>
              <button type="button"
                onClick={() => onNavigate('radar')}
                className={cn(
                  'shrink-0 inline-flex items-center gap-2 rounded-full px-3 py-1 font-mono text-xs font-semibold cursor-pointer transition-opacity hover:opacity-85',
                  totalUrgent > 0 ? 'bg-[#F43F5E]/15 text-[#F43F5E]' : 'bg-[#22C55E]/15 text-[#22C55E]'
                )}
              >
                <span className={cn('h-2 w-2 rounded-full', totalUrgent > 0 ? 'bg-[#F43F5E]' : 'bg-[#22C55E]')} />
                {totalUrgent} Urgent
              </button>
            </div>

            <CardContent className="px-5 space-y-3 flex-1 flex flex-col">
              {/* Quick search */}
              <form
                onSubmit={(e) => {
                  e.preventDefault()
                  if (urgentQueue[0]) {
                    onSelectMember(urgentQueue[0])
                  }
                }}
                className="flex items-center gap-2.5 rounded-lg border border-input bg-surface-2 px-3.5 h-11 focus-within:border-volt transition-colors"
              >
                <ScanLine className="h-4 w-4 text-volt shrink-0" />
                <input
                  value={scanQuery}
                  onChange={(e) => setScanQuery(e.target.value)}
                  placeholder="Search Pass #ID or member name..."
                  className="flex-1 bg-transparent text-sm text-foreground placeholder:text-muted-foreground focus:outline-none"
                />
                <span className="font-mono text-xs text-muted-foreground">ENTER</span>
              </form>

              {/* Member rows */}
              <div className="space-y-2.5 flex-1">
                {urgentQueue.map((m) => {
                  const isExpired = m.status !== 'Active'
                  const isExpiring = !isExpired && m.daysRemaining >= 0 && m.daysRemaining <= 7
                  return (
                    <div
                      key={m.userId}
                      onClick={() => onSelectMember(m)}
                      className={cn(
                        'flex items-center justify-between gap-3 rounded-xl border px-3.5 py-3 bg-surface-2 hover:bg-surface-3/80 transition-colors cursor-pointer',
                        isExpired ? 'border-[#F43F5E]/40' : isExpiring ? 'border-[#F59E0B]/40' : 'border-border'
                      )}
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <Avatar className="h-9 w-9 border border-input shrink-0">
                          <AvatarFallback className="bg-surface-3 font-mono text-xs font-semibold">
                            {m.initials}
                          </AvatarFallback>
                        </Avatar>
                        <div className="min-w-0">
                          <div className="flex items-center gap-2">
                            <span
                              className={cn(
                                'h-2.5 w-2.5 rounded-full shrink-0',
                                isExpired ? 'bg-[#F43F5E]' : isExpiring ? 'bg-[#F59E0B]' : 'bg-[#22C55E]'
                              )}
                            />
                            <p className="truncate text-sm font-semibold text-foreground">{m.fullName}</p>
                          </div>
                          <p className="mt-0.5 font-mono text-xs text-muted-foreground tabular-nums truncate">
                            {m.balanceLabel} · {isExpired ? 'Expired' : `Ends ${m.endDate}`}
                          </p>
                        </div>
                      </div>
                      <Button
                        size="sm"
                        variant="outline"
                        className="shrink-0 border-input bg-surface-3/60 hover:bg-surface-3 cursor-pointer active:scale-[0.97] text-xs"
                        onClick={(e) => {
                          e.stopPropagation()
                          onRenewMember(m)
                        }}
                      >
                        <RefreshCw className="h-3.5 w-3.5" />
                        +1 Mo
                      </Button>
                    </div>
                  )
                })}

                {urgentQueue.length === 0 && (
                  <div className="py-12 text-center text-sm text-muted-foreground space-y-2.5">
                    <Progress value={100} className="w-28 mx-auto h-2 [&>div]:bg-[#22C55E]" />
                    <p>{scanQuery ? 'No members match that search.' : 'All member passes are active.'}</p>
                  </div>
                )}
              </div>
            </CardContent>
          </Card>
        </div>
      </BlurFade>
    </div>
  )
}

function MetricTile({ label, value, delta, footnote, dotColor, deltaColor }) {
  return (
    <Card className="py-5 px-5 gap-2.5 border-border bg-card shadow-none">
      <div className="flex items-center justify-between">
        <span className="text-xs font-semibold uppercase tracking-[0.08em] text-muted-foreground">
          {label}
        </span>
        <span className={cn('h-3 w-3 rounded-full', dotColor)} />
      </div>
      <div className="flex items-baseline gap-2.5">
        <span className="font-display text-4xl font-bold tracking-tight tabular-nums leading-none">
          <NumberFlow value={value} />
        </span>
        {delta && <span className={cn('font-mono text-xs font-semibold', deltaColor)}>{delta}</span>}
      </div>
      <p className="text-xs text-muted-foreground">{footnote}</p>
    </Card>
  )
}
