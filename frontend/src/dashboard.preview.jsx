import React, { useState } from 'react'
import { createRoot } from 'react-dom/client'
import { needsRenewal } from '@/features/members/renewals'
import { OverviewBento } from './components/OverviewBento'
import './index.css'

const cases = { demo: 'Demo data', worst: 'Worst case', empty: 'Empty', one: 'One', large: '1,000 rows' }
const names = ['Aleksandra Wiśniewska-Kowalczyk', 'J', 'Đặng Thị Ngọc Hân', '王秀英', 'نور الهدى عبد الرحمن', 'Christopher Alexander Montgomery III']

function fixture(mode) {
  const worst = mode === 'worst' || mode === 'large'
  const total = { demo: 4, worst: 6, empty: 0, one: 1, large: 1000 }[mode]
  const members = Array.from({ length: total }, (_, i) => {
    const fullName = worst ? names[i % names.length] : ['Hannah Garcia', 'Angela Reyes', 'Mark Dela Cruz', 'Kevin Torres'][i]
    return {
      fullName, userId: i + 1, username: 'member' + i,
      initials: i === 1 ? '' : fullName[0],
      status: i % 2 ? 'Expired' : 'Active', daysRemaining: i % 2 ? -1 : i % 7,
      endDate: i === 1 ? 'N/A' : '2026-12-16', nextRenewalStart: '2026-12-17', nextRenewalEnd: '2027-01-16',
    }
  })
  const visits = worst ? 1284 : total
  const revenue = worst ? 98_765_432.75 : total * 100
  const rates = { regular: total, student: 0, senior: 0, pwd: 0 }
  return {
    now: new Date(), members, due: members.filter(needsRenewal),
    checkInStats: { todayMemberCheckIns: visits, activeFloorCount: total },
    walkInStats: { todayCount: visits, todayRevenue: revenue },
    activeReservations: total ? [{ reservationId: 1, memberName: members[0].fullName, stationName: 'Adjustable incline bench', exerciseName: 'Alternating dumbbell chest press', startMinute: 1380, endMinute: 1440, startTime: '11:00 PM' }] : [],
    report: {
      monthlyRenewals: total ? [{ month: '2026-12', count: visits }] : [],
      memberRateCounts: rates, walkInRateCounts: rates, monthlyMemberRevenueTotal: revenue, walkInRevenueTotal: revenue,
      topExercises: total ? [{ exerciseId: 1, name: 'Romanian deadlift', muscleGroup: 'Hamstrings', planCount: visits }] : [],
    },
  }
}

function Preview() {
  const [mode, setMode] = useState(new URLSearchParams(location.search).get('data') || 'demo')
  const [action, setAction] = useState('')
  return (
    <main className="workspace mx-auto max-w-7xl bg-background p-4 pb-32 text-foreground">
      <h1 className="mb-3 text-xl font-semibold">Dashboard preview</h1>
      <p role="status">{action}</p>
      <OverviewBento key={mode} {...fixture(mode)} onNavigate={setAction}
        onSelectMember={m => setAction(m.fullName)} onRenewMember={m => setAction('Preview renewal · ' + m.fullName)} />
      <div className="fixed inset-x-2 bottom-2 mx-auto flex w-fit flex-wrap justify-center rounded-xl bg-gray-200 p-1 text-xs text-black">
        {Object.entries(cases).map(([key, label]) => (
          <button type="button" key={key} aria-pressed={mode === key} className="rounded-lg px-2 py-2 aria-pressed:bg-white" onClick={() => {
            history.replaceState(null, '', '?data=' + key)
            setMode(key)
            setAction('')
          }}>{label}</button>
        ))}
      </div>
    </main>
  )
}

createRoot(document.getElementById('root')).render(<Preview />)
