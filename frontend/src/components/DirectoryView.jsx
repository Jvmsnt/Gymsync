import { useMemo, useState } from 'react'
import { Search, UserPlus } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Avatar, AvatarFallback } from '@/components/ui/avatar'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { cn } from '@/lib/utils'

export function DirectoryView({ members, onSelectMember, onNewMember }) {
  const [search, setSearch] = useState('')
  const [filter, setFilter] = useState('all')

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase()
    return members.filter((m) => {
      if (filter === 'active' && m.status !== 'Active') {
        return false
      }
      if (filter === 'expired' && m.status === 'Active') {
        return false
      }
      if (filter === 'expiring' && !(m.status === 'Active' && m.daysRemaining >= 0 && m.daysRemaining <= 7)) {
        return false
      }
      if (!q) {
        return true
      }
      return (
        m.fullName.toLowerCase().includes(q) ||
        m.username.toLowerCase().includes(q) ||
        (m.contactNo || '').toLowerCase().includes(q) ||
        (m.fitnessLevel || '').toLowerCase().includes(q) ||
        String(m.userId) === q ||
        `#${m.userId}` === q ||
        `#${String(m.userId).padStart(3, '0')}`.includes(q) ||
        `#${String(m.userId).padStart(4, '0')}`.includes(q)
      )
    })
  }, [members, search, filter])

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-[11px] font-mono font-semibold uppercase tracking-[0.12em] text-volt">
            Member Roster · {members.length} Members
          </p>
          <h1 className="font-display mt-1 text-2xl font-bold tracking-tight">Member Directory</h1>
        </div>
        <Button size="sm" onClick={onNewMember} className="cursor-pointer active:scale-[0.97]">
          <UserPlus className="h-3.5 w-3.5" />
          Register Member
        </Button>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="relative w-80 max-w-full">
          <Search className="h-4 w-4 text-muted-foreground absolute left-3 top-2.5" />
          <Input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search by name, @username, phone..."
            className="pl-9 bg-card border-input"
          />
        </div>

        <Tabs value={filter} onValueChange={setFilter}>
          <TabsList className="bg-card border border-border">
            <TabsTrigger value="all">All ({members.length})</TabsTrigger>
            <TabsTrigger value="active">Active</TabsTrigger>
            <TabsTrigger value="expiring">Expiring ≤7d</TabsTrigger>
            <TabsTrigger value="expired">Expired</TabsTrigger>
          </TabsList>
        </Tabs>
      </div>

      <Card className="p-0 overflow-hidden border-border bg-card shadow-none">
        <Table>
          <TableHeader>
            <TableRow className="bg-surface-2 hover:bg-surface-2">
              <TableHead className="w-16 font-mono text-xs uppercase tracking-wider">ID</TableHead>
              <TableHead className="font-mono text-xs uppercase tracking-wider">Member</TableHead>
              <TableHead className="font-mono text-xs uppercase tracking-wider">Rate &amp; ID</TableHead>
              <TableHead className="font-mono text-xs uppercase tracking-wider">Goal &amp; Tier</TableHead>
              <TableHead className="font-mono text-xs uppercase tracking-wider">Cycle Period</TableHead>
              <TableHead className="font-mono text-xs uppercase tracking-wider">Balance</TableHead>
              <TableHead className="text-right font-mono text-xs uppercase tracking-wider">Status</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {filtered.map((m) => {
              const isAct = m.status === 'Active'
              const isExpSoon = isAct && m.daysRemaining >= 0 && m.daysRemaining <= 7
              const rateType = m.discountType || 'Regular'
              return (
                <TableRow
                  key={m.userId}
                  onClick={() => onSelectMember(m)}
                  className="cursor-pointer hover:bg-[#D4FF3F]/6 transition-colors"
                >
                  <TableCell className="font-mono text-xs text-muted-foreground tabular-nums">
                    #{String(m.userId).padStart(3, '0')}
                  </TableCell>
                  <TableCell>
                    <div className="flex items-center gap-2.5">
                      <Avatar className="h-8 w-8 border border-input">
                        <AvatarFallback className="bg-surface-3 font-mono text-xs font-semibold">
                          {m.initials}
                        </AvatarFallback>
                      </Avatar>
                      <div>
                        <p className="font-semibold text-sm leading-none">{m.fullName}</p>
                        <p className="font-mono text-xs text-muted-foreground mt-1">@{m.username}</p>
                      </div>
                    </div>
                  </TableCell>
                  <TableCell>
                    <div className="flex flex-col gap-0.5">
                      <span
                        className={cn(
                          'inline-flex w-fit rounded-md px-2 py-0.5 font-mono text-xs font-semibold',
                          rateType === 'Regular' && 'bg-surface-3 text-foreground',
                          rateType === 'Student' && 'bg-[#38BDF8]/15 text-[#38BDF8]',
                          rateType === 'Senior' && 'bg-[#F59E0B]/15 text-[#F59E0B]',
                          rateType === 'PWD' && 'bg-[#A78BFA]/15 text-[#A78BFA]'
                        )}
                      >
                        {rateType} · ₱{Number(m.monthlyFee || 1000).toFixed(0)}
                      </span>
                      {m.discountIdNo && (
                        <span className="font-mono text-[11px] text-muted-foreground">ID: {m.discountIdNo}</span>
                      )}
                    </div>
                  </TableCell>
                  <TableCell>
                    <span className="rounded-md bg-surface-3 px-2.5 py-0.5 font-mono text-xs text-foreground">
                      {m.fitnessGoal || 'Bulk'} · {m.fitnessLevel}
                    </span>
                  </TableCell>
                  <TableCell className="font-mono text-xs text-muted-foreground tabular-nums">
                    {m.startDate} → {m.endDate}
                  </TableCell>
                  <TableCell className="font-mono text-xs font-semibold tabular-nums">{m.balanceLabel}</TableCell>
                  <TableCell className="text-right">
                    <span
                      className={cn(
                        'inline-flex items-center gap-2 rounded-full px-3 py-1 font-mono text-xs font-semibold',
                        isAct && !isExpSoon && 'bg-[#22C55E]/15 text-[#22C55E]',
                        isExpSoon && 'bg-[#F59E0B]/15 text-[#F59E0B]',
                        !isAct && 'bg-[#F43F5E]/15 text-[#F43F5E]'
                      )}
                    >
                      <span
                        className={cn(
                          'h-2 w-2 rounded-full',
                          isAct && !isExpSoon ? 'bg-[#22C55E]' : isExpSoon ? 'bg-[#F59E0B]' : 'bg-[#F43F5E]'
                        )}
                      />
                      {isAct ? (isExpSoon ? 'Expiring' : 'Active') : 'Expired'}
                    </span>
                  </TableCell>
                </TableRow>
              )
            })}
            {filtered.length === 0 && (
              <TableRow>
                <TableCell colSpan={7} className="py-12 text-center text-sm text-muted-foreground">
                  No members match your search criteria.
                </TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </Card>
    </div>
  )
}
