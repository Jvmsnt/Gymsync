import { useMinuteClock } from '@/lib/useMinuteClock'
import { useEffect, useState } from 'react'
import { toast } from 'sonner'
import { AnimatePresence, motion } from 'motion/react'
import {
  Activity,
  Bell,
  ChevronsUpDown,
  Download,
  Dumbbell,
  LayoutDashboard,
  LogOut,
  Plus,
  RefreshCw,
  ScanLine,
  Search,
  Shield,
  UserCheck,
  UserPlus,
  Users,
} from 'lucide-react'
import { Toaster } from '@/components/ui/sonner'
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from '@/components/ui/tooltip'
import { Button } from '@/components/ui/button'
import { Avatar, AvatarFallback } from '@/components/ui/avatar'
import { BaseActionMenu, StudioSwitch } from '@/components/BaseControls'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { MemberDrawer } from '@/components/MemberDrawer'
import { CommandMenu } from '@/components/CommandMenu'
import { OverviewBento } from '@/components/OverviewBento'
import { WalkInsView } from '@/components/WalkInsView'
import { MemberCheckInView } from '@/components/MemberCheckInView'
import { cn } from '@/lib/utils'
import { api } from '@/lib/api'
import { BrandMark } from '@/components/BrandMark'
import { LoginView } from '@/components/LoginView'
import { DirectoryView } from '@/components/DirectoryView'
import { MemberFormModal } from '@/components/MemberFormModal'
import { WorkoutsHubView } from '@/components/WorkoutsHubView'
import { ExpiryAlertsView } from '@/components/ExpiryAlertsView'
import { StaffAccountsView } from '@/components/StaffAccountsView'

export default function App() {
  const now = useMinuteClock()
  const [dark, setDark] = useState(true)
  const [user, setUser] = useState(null)
  const [authChecked, setAuthChecked] = useState(false)
  const [health, setHealth] = useState({ jdbcConnected: false, isMySql: false, dbLabel: 'Memory DB' })
  const [activeTab, setActiveTab] = useState('overview')

  const [members, setMembers] = useState([])
  const [walkIns, setWalkIns] = useState([])
  const [walkInStats, setWalkInStats] = useState({ todayCount: 0, insideCount: 0, todayRevenue: 0, totalRevenue: 0 })
  const [checkIns, setCheckIns] = useState([])
  const [checkInStats, setCheckInStats] = useState({ activeFloorCount: 0, todayMemberCheckIns: 0 })
  const [activeReservations, setActiveReservations] = useState([])
  const [stationOccupancy, setStationOccupancy] = useState([])
  const [selectedCheckInId, setSelectedCheckInId] = useState(null)
  const [report, setReport] = useState(null)
  const [drawerMember, setDrawerMember] = useState(null)
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [cmdOpen, setCmdOpen] = useState(false)
  const [memberModalOpen, setMemberModalOpen] = useState(false)
  const [editingMember, setEditingMember] = useState(null)
  const [prefillMember, setPrefillMember] = useState(null)
  const [memberToDelete, setMemberToDelete] = useState(null)

  useEffect(() => {
    document.documentElement.classList.toggle('dark', dark)
  }, [dark])

  useEffect(() => {
    api('/api/health').then(setHealth).catch(() => {})
    api('/api/me')
      .then((res) => {
        if (res?.user) {
          setUser(res.user)
        }
      })
      .catch(() => {})
      .finally(() => setAuthChecked(true))
  }, [])

  const loadWorkspaceData = async () => {
    try {
      const [mRes, wRes, cRes, rRes] = await Promise.all([
        api('/api/members'),
        api('/api/walkins'),
        api('/api/checkins'),
        api('/api/reports'),
      ])
      const list = mRes.members || []
      setMembers(list)
      setWalkIns(wRes.walkIns || [])
      setWalkInStats({
        todayCount: wRes.todayCount ?? 0,
        insideCount: wRes.insideCount ?? 0,
        todayRevenue: wRes.todayRevenue ?? 0,
        totalRevenue: wRes.totalRevenue ?? 0,
      })
      setCheckIns(cRes.checkIns || [])
      setCheckInStats({
        activeFloorCount: cRes.activeFloorCount ?? 0,
        todayMemberCheckIns: cRes.todayMemberCheckIns ?? 0,
      })
      setActiveReservations(cRes.activeReservations || [])
      setStationOccupancy(cRes.stationOccupancy || [])
      setReport(rRes)
      setDrawerMember((prev) => (prev ? list.find((m) => m.userId === prev.userId) || null : null))
      return list
    } catch (error) {
      toast.error(error.message)
      return null
    }
  }

  useEffect(() => {
    if (user) {
      // oxlint-disable-next-line react/set-state-in-effect -- Refresh the workspace after sign-in.
      void loadWorkspaceData()
    }
  }, [user])

  const renewMember = async (m) => {
    try {
      const res = await api(`/api/members/${m.userId}/renew`, { method: 'POST' })
      const freshMembers = await loadWorkspaceData()
      const fresh = freshMembers?.find((x) => x.userId === m.userId) || m
      toast.success(`Renewed ${fresh.fullName}`, {
        description: `1-month pass active through ${res.endDate}`,
        action: {
          label: 'Inspect Pass',
          onClick: () => {
            setDrawerMember(fresh)
            setDrawerOpen(true)
          },
        },
      })
    } catch (error) {
      toast.error(error.message)
    }
  }

  const deleteMember = async (m) => {
    try {
      await api(`/api/members/${m.userId}`, { method: 'DELETE' })
      toast.success(`Removed ${m.fullName} from roster`)
      setDrawerOpen(false)
      setDrawerMember(null)
      await loadWorkspaceData()
    } catch (error) {
      toast.error(error.message)
    }
  }

  if (!user) {
    if (!authChecked) {
      return <div className="min-h-screen bg-background" />
    }
    return (
      <TooltipProvider>
        <Toaster position="bottom-right" theme={dark ? 'dark' : 'light'} />
        <LoginView
          dark={dark}
          health={health}
          onToggleDark={() => setDark(!dark)}
          onSuccess={(authUser) => {
            setUser(authUser)
            setActiveTab('overview')
            toast.success(`Signed in as ${authUser.fullName}`)
          }}
        />
      </TooltipProvider>
    )
  }

  const isAdmin = (user.role || '').toLowerCase() === 'admin'
  const alertCount = members.filter((m) => m.status !== 'Active' || (m.daysRemaining >= 0 && m.daysRemaining <= 7)).length

  const navGroups = [
    {
      label: 'Operations',
      items: [
        { id: 'overview', label: 'Dashboard', icon: LayoutDashboard },
        { id: 'checkin', label: 'Member Check-In', icon: ScanLine, badge: checkInStats.activeFloorCount || null },
        { id: 'directory', label: 'Members', icon: Users, badge: members.length },
        { id: 'walkins', label: 'Walk-Ins', icon: UserCheck, badge: walkInStats.insideCount || null },
        { id: 'radar', label: 'Expiring Soon', icon: Bell, badge: alertCount || null, alert: alertCount > 0 },
      ],
    },
    {
      label: 'Training',
      items: [{ id: 'workouts', label: 'Workouts Hub', icon: Dumbbell }],
    },
    ...(isAdmin
      ? [
          {
            label: 'Administration',
            items: [{ id: 'team', label: 'Staff & Accounts', icon: Shield }],
          },
        ]
      : []),
  ]

  const flatNav = navGroups.flatMap((g) => g.items)
  const currentNav = flatNav.find((n) => n.id === activeTab) || flatNav[0]

  const operatorInitials = (user.fullName || user.username || 'OP')
    .split(' ')
    .map((s) => s[0])
    .join('')
    .slice(0, 2)
    .toUpperCase()

  const shiftLabel = now
    .toLocaleDateString('en-US', { month: 'short', day: 'numeric' })
    .toUpperCase()

  return (
    <TooltipProvider>
      <div className="h-screen w-screen overflow-hidden flex bg-sidebar text-foreground">
        <Toaster position="bottom-right" theme={dark ? 'dark' : 'light'} />

        {/* Sidebar */}
        <aside className="no-print w-64 shrink-0 flex flex-col justify-between p-4 select-none border-r border-border bg-sidebar">
          <div className="space-y-5">
            {/* Brand */}
            <div className="flex items-center justify-between px-1">
              <div className="flex items-center gap-3">
                <BrandMark className="h-9 w-9" />
                <div>
                  <p className="font-display text-base font-bold leading-none tracking-tight">GymSync</p>
                  <p className="mt-1 font-mono text-xs text-muted-foreground">FRONT DESK</p>
                </div>
              </div>
              <span className="rounded-md bg-[#D4FF3F]/15 px-2 py-0.5 font-mono text-xs font-semibold text-volt">
                {isAdmin ? 'ADMIN' : 'STAFF'}
              </span>
            </div>

            {/* Quick search */}
            <button type="button"
              onClick={() => setCmdOpen(true)}
              className="w-full flex items-center justify-between gap-2 rounded-lg border border-border bg-card px-3 h-10 text-xs text-muted-foreground hover:border-input hover:text-foreground transition-colors cursor-pointer"
            >
              <span className="flex items-center gap-2">
                <Search className="h-4 w-4" />
                <span>Quick lookup...</span>
              </span>
              <kbd className="rounded border border-input bg-surface-3 px-1.5 py-0.5 font-mono text-xs text-foreground">
                ⌘K
              </kbd>
            </button>

            {/* Navigation */}
            <div className="space-y-4">
              {navGroups.map((group) => (
                <div key={group.label} className="space-y-1">
                  <p className="px-2.5 text-xs font-semibold uppercase tracking-[0.08em] text-muted-foreground/80">
                    {group.label}
                  </p>
                  <div className="space-y-1">
                    {group.items.map((item) => {
                      const Icon = item.icon
                      const active = activeTab === item.id
                      return (
                        <button type="button"
                          key={item.id}
                          onClick={() => setActiveTab(item.id)}
                          className={cn(
                            'relative w-full flex items-center justify-between rounded-lg px-3 py-2.5 text-sm font-medium transition-colors cursor-pointer',
                            active
                              ? 'text-foreground'
                              : 'text-muted-foreground hover:text-foreground hover:bg-surface-2/60'
                          )}
                        >
                          {active && (
                            <motion.span
                              layoutId="sidebarActiveNav"
                              transition={{ type: 'spring', stiffness: 460, damping: 36 }}
                              className="absolute inset-0 rounded-lg bg-surface-2 border border-input"
                            >
                              <span className="absolute left-0 top-1/2 -translate-y-1/2 h-5 w-[3px] rounded-r bg-volt" />
                            </motion.span>
                          )}
                          <span className="relative z-10 flex items-center gap-2.5">
                            <Icon className={cn('h-4 w-4 shrink-0', active && 'text-volt')} />
                            <span>{item.label}</span>
                          </span>
                          {item.badge !== null && item.badge !== undefined && (
                            <span
                              className={cn(
                                'relative z-10 rounded-md px-2 py-0.5 font-mono text-xs tabular-nums',
                                item.alert
                                  ? 'bg-[#F43F5E]/15 text-[#F43F5E] font-semibold'
                                  : 'bg-surface-3 text-muted-foreground'
                              )}
                            >
                              {item.badge}
                            </span>
                          )}
                        </button>
                      )
                    })}
                  </div>
                </div>
              ))}
            </div>
          </div>

          {/* Footer */}
          <div className="space-y-2.5 pt-3 border-t border-border">
            <div className="px-3 py-2 rounded-lg bg-card border border-border">
              <StudioSwitch
                id="sidebar-theme-switch"
                checked={dark}
                onCheckedChange={setDark}
                label="Dark Mode"
                description={dark ? 'Dark theme' : 'Light theme'}
              />
            </div>

            <Tooltip>
              <TooltipTrigger asChild>
                <div className="flex items-center justify-between rounded-lg border border-border bg-card px-3 py-2 font-mono text-xs text-muted-foreground cursor-default">
                  <span className="flex items-center gap-2">
                    <Activity className="h-4 w-4 text-[#22C55E]" />
                    <span>{health.dbLabel}</span>
                  </span>
                  <span className="h-2 w-2 rounded-full bg-[#22C55E]" />
                </div>
              </TooltipTrigger>
              <TooltipContent side="right">
                {health.demo ? 'Demo data is discarded on exit' : health.dbLabel}
              </TooltipContent>
            </Tooltip>

            <BaseActionMenu
              trigger={
                <div className="flex items-center justify-between gap-2 rounded-xl border border-input bg-surface-2 p-2.5 hover:bg-surface-3 transition-colors cursor-pointer">
                  <div className="flex items-center gap-2.5 min-w-0">
                    <Avatar className="h-8 w-8 border border-input">
                      <AvatarFallback className="bg-surface-3 font-mono text-[11px] font-semibold">
                        {operatorInitials}
                      </AvatarFallback>
                    </Avatar>
                    <div className="min-w-0">
                      <p className="truncate text-xs font-semibold text-foreground">{user.fullName}</p>
                      <p className="truncate font-mono text-[10px] text-muted-foreground">@{user.username} · Desk</p>
                    </div>
                  </div>
                  <ChevronsUpDown className="h-3.5 w-3.5 text-muted-foreground shrink-0" />
                </div>
              }
              items={[
                {
                  label: 'Command Palette (Ctrl+K)',
                  icon: <Search className="h-3.5 w-3.5" />,
                  onClick: () => setCmdOpen(true),
                },
                {
                  label: 'Register New Member',
                  icon: <UserPlus className="h-3.5 w-3.5" />,
                  onClick: () => {
                    setEditingMember(null)
                    setPrefillMember(null)
                    setMemberModalOpen(true)
                  },
                },
                ...(isAdmin
                  ? [
                      {
                        label: 'Export CSV Report',
                        icon: <Download className="h-3.5 w-3.5" />,
                        onClick: () => (window.location.href = '/api/reports/csv'),
                      },
                    ]
                  : []),
                { separator: true },
                {
                  label: 'Sign Out',
                  icon: <LogOut className="h-3.5 w-3.5" />,
                  danger: true,
                  onClick: async () => {
                    try {
                      await api('/api/logout', { method: 'POST' })
                    } catch {
                      toast.error('Sign out failed. Retry before leaving the desk.')
                      return
                    }
                    setUser(null)
                  },
                },
              ]}
            />
          </div>
        </aside>

        {/* Main content */}
        <div className="flex-1 p-2.5 pl-2 flex flex-col overflow-hidden">
          <section className="flex-1 rounded-xl border border-border bg-background flex flex-col overflow-hidden">
            {/* Top bar */}
            <header className="no-print h-15 shrink-0 border-b border-border bg-card px-6 flex items-center justify-between gap-4">
              <div className="flex items-center gap-2 text-sm text-muted-foreground">
                <span>GymSync</span>
                <span className="font-mono">/</span>
                <span className="font-semibold text-foreground">{currentNav?.label}</span>
              </div>

              <div className="flex items-center gap-2.5">
                <span className="hidden lg:inline-flex items-center gap-2 rounded-full bg-[#D4FF3F]/15 px-3 py-1 font-mono text-xs font-semibold text-volt">
                  <span className="h-2 w-2 rounded-full bg-volt" />
                  SHIFT LIVE · {shiftLabel}
                </span>

                {isAdmin && (
                  <a href="/api/reports/csv" download>
                    <Button variant="outline" size="sm" className="border-input bg-surface-2 hover:bg-surface-3 cursor-pointer text-xs">
                      <Download className="h-3.5 w-3.5" />
                      Export CSV
                    </Button>
                  </a>
                )}

                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => setActiveTab('checkin')}
                  className="border-[#22C55E]/40 bg-[#22C55E]/12 text-[#22C55E] hover:bg-[#22C55E]/20 cursor-pointer text-xs"
                >
                  <ScanLine className="h-3.5 w-3.5" />
                  Member Check-In
                </Button>

                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => setActiveTab('walkins')}
                  className="border-[#38BDF8]/40 bg-[#38BDF8]/12 text-[#38BDF8] hover:bg-[#38BDF8]/20 cursor-pointer text-xs"
                >
                  <UserCheck className="h-3.5 w-3.5" />
                  Walk-In
                </Button>

                <Button
                  size="sm"
                  onClick={() => {
                    setEditingMember(null)
                    setPrefillMember(null)
                    setMemberModalOpen(true)
                  }}
                  className="cursor-pointer active:scale-[0.97] text-xs"
                >
                  <Plus className="h-3.5 w-3.5" />
                  Register member
                </Button>

                <Button variant="ghost" size="icon-sm" onClick={loadWorkspaceData} title="Sync roster" className="cursor-pointer">
                  <RefreshCw className="h-3.5 w-3.5" />
                </Button>
              </div>
            </header>

            {/* Page body */}
            <main className="flex-1 overflow-y-auto px-7 py-6">
              <div className="mx-auto max-w-6xl">
                <AnimatePresence mode="wait">
                  <motion.div
                    key={activeTab}
                    initial={{ opacity: 0, y: 6 }}
                    animate={{ opacity: 1, y: 0 }}
                    exit={{ opacity: 0, y: -4 }}
                    transition={{ duration: 0.16, ease: 'easeOut' }}
                  >
                    {activeTab === 'overview' && (
                      <OverviewBento
                        now={now}
                        members={members}
                        report={report}
                        walkInStats={walkInStats}
                        checkInStats={checkInStats}
                        activeReservations={activeReservations}
                        onSelectMember={(m) => {
                          setDrawerMember(m)
                          setDrawerOpen(true)
                        }}
                        onRenewMember={renewMember}
                        onNavigate={setActiveTab}
                      />
                    )}

                    {activeTab === 'checkin' && (
                      <MemberCheckInView
                        members={members}
                        checkIns={checkIns}
                        stationOccupancy={stationOccupancy}
                        selectedCheckInId={selectedCheckInId}
                        onSelectCheckInId={setSelectedCheckInId}
                        onRefresh={loadWorkspaceData}
                      />
                    )}

                    {activeTab === 'directory' && (
                      <DirectoryView
                        members={members}
                        onSelectMember={(m) => {
                          setDrawerMember(m)
                          setDrawerOpen(true)
                        }}
                        onNewMember={() => {
                          setEditingMember(null)
                          setPrefillMember(null)
                          setMemberModalOpen(true)
                        }}
                      />
                    )}

                    {activeTab === 'walkins' && (
                      <WalkInsView
                        now={now}
                        walkIns={walkIns}
                        stats={walkInStats}
                        isAdmin={isAdmin}
                        onRefresh={loadWorkspaceData}
                        onUpgradeToMonthly={(w) => {
                          const parts = (w.fullName || '').trim().split(/\s+/)
                          const firstName = parts[0] || ''
                          const lastName = parts.slice(1).join(' ')
                          const baseUser = (firstName + (lastName ? '_' + lastName[0] : ''))
                            .toLowerCase()
                            .replaceAll(/[^a-z0-9_]/g, '')
                          setEditingMember(null)
                          setPrefillMember({
                            username: baseUser,
                            firstName,
                            lastName,
                            contactNo: w.contactNo || '09',
                            discountType: w.discountType || 'Regular',
                            discountIdNo: w.discountIdNo || '',
                            fromWalkInId: w.walkinId,
                          })
                          setMemberModalOpen(true)
                        }}
                      />
                    )}

                    {activeTab === 'workouts' && <WorkoutsHubView isAdmin={isAdmin} members={members} />}
                    {activeTab === 'radar' && <ExpiryAlertsView onRenewMember={renewMember} members={members} />}
                    {activeTab === 'team' && isAdmin && (
                      <StaffAccountsView
                        currentUser={user}
                        onCurrentUserUpdated={(updated) => {
                          setUser(updated)
                          if ((updated.role || '').toLowerCase() !== 'admin') {
                            setActiveTab('overview')
                          }
                        }}
                      />
                    )}
                  </motion.div>
                </AnimatePresence>
              </div>
            </main>
          </section>
        </div>

        {/* Member pass drawer */}
        <MemberDrawer
          member={drawerMember}
          open={drawerOpen}
          onOpenChange={setDrawerOpen}
          isAdmin={isAdmin}
          onRenew={renewMember}
          onEdit={(m) => {
            setEditingMember(m)
            setMemberModalOpen(true)
          }}
          onDelete={(m) => setMemberToDelete(m)}
          onCheckInProgram={async (m) => {
            try {
              const res = await api('/api/checkins', {
                method: 'POST',
                body: JSON.stringify({ userId: String(m.userId) }),
              })
              setSelectedCheckInId(res.checkIn.checkinId)
              await loadWorkspaceData()
              setDrawerOpen(false)
              setActiveTab('checkin')
              toast.success(`Opened today's program for ${m.fullName}`)
            } catch (error) {
              toast.error(error.message)
            }
          }}
        />

        <ConfirmDialog
          open={!!memberToDelete}
          onOpenChange={(open) => !open && setMemberToDelete(null)}
          title="Remove Member Record"
          description={
            memberToDelete
              ? `Permanently delete ${memberToDelete.fullName} (#${String(memberToDelete.userId).padStart(4, '0')}) and all membership cycles and workout plans? This cannot be undone.`
              : ''
          }
          confirmLabel="Remove Member"
          onConfirm={() => memberToDelete && deleteMember(memberToDelete)}
        />

        {/* Quick search modal */}
        <CommandMenu
          open={cmdOpen}
          onOpenChange={setCmdOpen}
          members={members}
          isAdmin={isAdmin}
          dark={dark}
          onToggleDark={() => setDark(!dark)}
          onNavigate={setActiveTab}
          onSelectMember={(m) => {
            setDrawerMember(m)
            setDrawerOpen(true)
          }}
          onNewMember={() => {
            setEditingMember(null)
            setPrefillMember(null)
            setMemberModalOpen(true)
          }}
          onLogWalkIn={() => setActiveTab('walkins')}
        />

        <MemberFormModal
          key={memberModalOpen}
          open={memberModalOpen}
          member={editingMember}
          prefillMember={prefillMember}
          onClose={() => {
            setMemberModalOpen(false)
            setEditingMember(null)
            setPrefillMember(null)
          }}
          onSaved={() => {
            setMemberModalOpen(false)
            setEditingMember(null)
            setPrefillMember(null)
            void loadWorkspaceData()
          }}
        />
      </div>
    </TooltipProvider>
  )
}

/* Sign-in view */
