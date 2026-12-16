import React, { useState } from 'react'
import { ArrowRight, Clock, ScanLine, Search, UserCheck, Users } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ConfirmDialog'

const count = (value) => value.toLocaleString('en-PH')
const pesos = (value) => '₱' + value.toLocaleString('en-PH', { maximumFractionDigits: 2 })
const panel = 'min-w-0 rounded-xl border bg-card p-4 lg:p-5'
const heading = 'text-lg font-semibold'
const muted = 'text-sm text-muted-foreground'

function Metric({ icon: Icon, label, value, detail, onClick }) {
  return (
    <button type="button" onClick={onClick} className={panel + ' flex flex-col text-start hover:border-muted-foreground active:bg-surface-3'}>
      <span className="flex w-full flex-1 items-start justify-between gap-1 font-medium">
        {label}<Icon className="mt-0.5 hidden size-[18px] shrink-0 text-muted-foreground @sm:block" />
      </span>
      <strong className="my-1.5 block text-3xl font-semibold tracking-tight">{count(value)}</strong>
      <span className={muted}>{detail}</span>
    </button>
  )
}

function Queue({ members, due, onNavigate, onSelectMember, onRenewMember }) {
  const trigger = React.useRef(null)
  const search = React.useRef(null)
  const [query, setQuery] = useState('')
  const [renewal, setRenewal] = useState(null)
  const term = query.trim().toLowerCase()
  const id = term.replace(/^#/, '')
  const results = term ? members.filter(m =>
    m.fullName.toLowerCase().includes(term) || m.username.toLowerCase().includes(term) ||
    (id && String(m.userId).padStart(4, '0').includes(id))
  ) : due

  return (
    <section className={panel + ' @container'}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className={heading}>{term ? 'Member search' : 'Renewal queue'}</h2>
        <Button variant="ghost" size="sm" onClick={() => onNavigate(term ? 'directory' : 'radar')}>
          {term ? 'All members' : 'All renewals'} <ArrowRight />
        </Button>
      </div>
      <label className="my-4 flex items-center gap-2 rounded-lg border border-muted-foreground bg-background px-3 focus-within:ring-2 focus-within:ring-ring">
        <Search className="size-4 shrink-0 text-muted-foreground" />
        <span className="sr-only">Search all members by name, username or ID</span>
        <input ref={search} type="search" value={query} onChange={e => setQuery(e.target.value)}
          onKeyDown={event => {
            if (event.key === 'Enter' && results.length) {
              onSelectMember(results[0])
            }
          }}
          placeholder="Search by name or ID" className="min-w-0 flex-1 py-2 text-base outline-none placeholder:text-muted-foreground md:text-sm" />
      </label>
      <p role="status" className={results.length ? 'sr-only' : muted}>
        {results.length ? `Showing ${Math.min(results.length, 6)} of ${count(results.length)}` :
          term ? 'No matches. Try another name or member ID.' : 'No expired passes or renewals due in the next 7 days.'}
      </p>
      <ul className="divide-y">
        {results.slice(0, 6).map(m => {
          const expired = m.status !== 'Active'
          const soon = m.daysRemaining <= 7
          const status = expired ? 'Expired' : !soon ? 'Active' : m.daysRemaining === 0 ? 'Due today' :
            m.daysRemaining === 1 ? 'Due tomorrow' : `Due in ${m.daysRemaining} days`
          return (
            <li key={m.userId} className="flex flex-wrap items-center gap-3 py-3 last:pb-0">
              <button type="button" onClick={() => onSelectMember(m)} className="group flex min-w-0 basis-full items-center gap-3 text-start @md:flex-1">
                <span aria-hidden="true" className="grid size-9 shrink-0 place-items-center rounded-full bg-surface-3 text-xs font-semibold">
                  {m.initials || <Users className="size-4" />}
                </span>
                <span className="min-w-0">
                  <bdi className="block font-semibold group-hover:underline">{m.fullName}</bdi>
                  <span className="text-[0.8125rem] text-muted-foreground">#{String(m.userId).padStart(4, '0')} · {m.endDate === 'N/A' ? 'No pass' :
                    <time dateTime={m.endDate}>{new Date(m.endDate + 'T00:00:00').toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' })}</time>}
                  </span>
                </span>
              </button>
              <span className={'me-auto rounded-md px-2 py-1 text-[0.8125rem] font-medium ' +
                (expired ? 'bg-destructive/10 text-destructive' : soon ? 'bg-amber-500/10 text-amber-800 dark:text-amber-300' : 'bg-volt/10 text-volt')}>
                {status}
              </span>
              <Button variant="outline" size="sm" aria-label={`Renew ${m.fullName}`} onClick={event => {
                trigger.current = event.currentTarget
                setRenewal(m)
              }}>Renew</Button>
            </li>
          )
        })}
      </ul>
      {results.length > 6 && <p className={muted + ' mt-4'}>Showing 6 of {count(results.length)}. {term ? 'Narrow your search.' : 'Open all renewals for the full list.'}</p>}
      <ConfirmDialog open={!!renewal} onOpenChange={open => { if (!open) { setRenewal(null) } }}
        title="Renew for one month?" destructive={false} confirmLabel="Renew pass"
        description={renewal && <span className="wrap-anywhere">{renewal.fullName} · {renewal.nextRenewalStart} – {renewal.nextRenewalEnd}</span>}
        onCloseAutoFocus={event => {
          event.preventDefault()
          const target = trigger.current?.isConnected ? trigger.current : search.current
          target?.focus()
        }}
        onConfirm={() => onRenewMember(renewal)} />
    </section>
  )
}

function PassChart({ months }) {
  const recent = months.slice(0, 6).reverse()
  const max = Math.max(1, ...recent.map(m => m.count))
  return (
    <section className={panel}>
      <h2 className={heading}>Pass starts</h2>
      <p className={muted}>New memberships and renewals by month</p>
      {!recent.length && <p className={muted + ' mt-4'}>No passes recorded yet.</p>}
      <ul className="mt-4 space-y-3">
        {recent.map(({ month, count: total }) => (
          <li key={month} className="flex flex-wrap items-center gap-3">
            <time dateTime={month} className="w-18 text-muted-foreground">
              {new Date(month + '-01T00:00:00').toLocaleDateString('en-US', { month: 'short', year: 'numeric' })}
            </time>
            <span className="h-2.5 flex-1 rounded-sm bg-surface-3">
              <span className="block h-full rounded-sm bg-volt" style={{ width: `${100 * total / max}%` }} />
            </span>
            <strong className="min-w-6 text-end font-semibold">{count(total)}</strong>
          </li>
        ))}
      </ul>
    </section>
  )
}

function RateSummary({ report }) {
  return (
    <section className={panel}>
      <h2 className={heading}>Members and walk-ins</h2>
      <table className="mt-3 w-full table-fixed text-end">
        <thead className="text-end text-muted-foreground">
          <tr><th className="text-start">Rate</th><th className="text-end">Members</th><th className="text-end">Walk-ins</th></tr>
        </thead>
        <tbody>
          {['Regular', 'Student', 'Senior', 'PWD'].map(rate => (
            <tr key={rate}>
              <th className="py-1 text-start font-normal">{rate}</th>
              <td>{count(report.memberRateCounts[rate.toLowerCase()])}</td>
              <td>{count(report.walkInRateCounts[rate.toLowerCase()])}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <h3 className="mt-3 border-t pt-3 font-semibold">All-time revenue</h3>
      <dl className="mt-2 space-y-1">
        <div className="flex flex-wrap justify-between gap-1"><dt>Memberships</dt><dd>{pesos(report.monthlyMemberRevenueTotal)}</dd></div>
        <div className="flex flex-wrap justify-between gap-1"><dt>Walk-ins</dt><dd>{pesos(report.walkInRevenueTotal)}</dd></div>
      </dl>
    </section>
  )
}

export function OverviewBento({ now, members, report, walkInStats, checkInStats, activeReservations, onNavigate, onSelectMember, onRenewMember }) {
  const active = members.filter(m => m.status === 'Active').length
  const expired = members.length - active
  const due = members.filter(m => m.status !== 'Active' || m.daysRemaining <= 7)
    .sort((a, b) => Math.abs(a.daysRemaining) - Math.abs(b.daysRemaining))
  const minutes = now.getHours() * 60 + now.getMinutes()
  const stations = activeReservations.filter(r => r.endMinute > minutes).sort((a, b) => a.startMinute - b.startMinute).slice(0, 5)

  return (
    <div className="@container grid gap-4 wrap-anywhere text-sm tabular-nums">
      <div className="grid grid-cols-2 gap-3 @3xl:grid-cols-4">
        <Metric icon={Users} label="Active members" value={active} detail={`Of ${count(members.length)} registered`} onClick={() => onNavigate('directory')} />
        <Metric icon={ScanLine} label="Member check-ins" value={checkInStats.todayMemberCheckIns} detail={`${count(checkInStats.activeFloorCount)} on the floor now`} onClick={() => onNavigate('checkin')} />
        <Metric icon={UserCheck} label="Walk-ins today" value={walkInStats.todayCount} detail={`${pesos(walkInStats.todayRevenue)} collected`} onClick={() => onNavigate('walkins')} />
        <Metric icon={Clock} label="Due within 7 days" value={due.length - expired} detail={`${count(expired)} already expired`} onClick={() => onNavigate('radar')} />
      </div>
      <div className="grid items-start gap-4 @4xl:grid-cols-[minmax(0,1.55fr)_minmax(0,1fr)]">
        <div className="grid min-w-0 gap-4">
          <Queue {...{ members, due, onNavigate, onSelectMember, onRenewMember }} />
          <section className={panel}>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className={heading}>Today’s stations</h2>
              <Button variant="ghost" size="sm" onClick={() => onNavigate('checkin')}>Check-ins <ArrowRight /></Button>
            </div>
            {stations.length === 0 && <p className={muted + ' mt-2'}>No current or upcoming reservations.</p>}
            {stations.map(r => (
              <div className="mt-3 flex justify-between gap-3" key={r.reservationId}>
                <div><bdi>{r.memberName}</bdi><p className={muted}>{r.exerciseName} · {r.stationName}</p></div>
                <span className="shrink-0">{r.startTime}</span>
              </div>
            ))}
            <details className="mt-4 border-t pt-3">
              <summary className="cursor-pointer font-medium">Most planned exercises</summary>
              {!report.topExercises.length && <p className={muted}>No exercises planned yet.</p>}
              {report.topExercises.slice(0, 5).map(ex => (
                <p key={ex.exerciseId} className="mt-2">{ex.name} · {ex.primaryMuscles || ex.muscleGroup} ({count(ex.planCount)})</p>
              ))}
            </details>
          </section>
        </div>
        <div className="grid min-w-0 gap-4">
          <PassChart months={report.monthlyRenewals} />
          <RateSummary report={report} />
        </div>
      </div>
    </div>
  )
}
