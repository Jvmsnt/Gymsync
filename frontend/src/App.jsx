import { useClock } from '@/lib/useClock'
import { useEffect, useRef, useState } from 'react'
import { toast } from 'sonner'
import {
  Bell,
  ChevronsUpDown,
  Download,
  Dumbbell,
  LayoutDashboard,
  LogOut,
  Menu,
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
import { TooltipProvider } from '@/components/ui/tooltip'
import { Button } from '@/components/ui/button'
import { Avatar, AvatarFallback } from '@/components/ui/avatar'
import { BaseActionMenu, StudioSwitch } from '@/components/BaseControls'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { MemberDrawer } from '@/features/members/MemberDrawer'
import { CommandMenu } from '@/components/CommandMenu'
import { needsRenewal } from '@/features/members/renewals'
import { OverviewBento } from '@/components/OverviewBento'
import { WalkInsView } from '@/features/visits/WalkInsView'
import { MemberCheckInView } from '@/features/visits/MemberCheckInView'
import { cn } from '@/lib/utils'
import { api, postJson } from '@/lib/api'
import { createWorkspace } from '@/lib/workspace'
import { BrandMark } from '@/components/BrandMark'
import { LoginView } from '@/components/LoginView'
import { DirectoryView } from '@/features/members/DirectoryView'
import { MemberFormModal } from '@/features/members/MemberFormModal'
import { WorkoutsHubView } from '@/features/workouts/WorkoutsHubView'
import { ExpiryAlertsView } from '@/features/members/ExpiryAlertsView'
import { StaffAccountsView } from '@/components/StaffAccountsView'

export default function App() {
  const [dark, setDark] = useState(true)
  const [user, setUser] = useState(null)
  const [authChecked, setAuthChecked] = useState(false)
  const [health, setHealth] = useState({ jdbcConnected: false, isMySql: false, dbLabel: 'Memory DB' })
  useEffect(() => {
    document.documentElement.classList.toggle('dark', dark)
  }, [dark])

  useEffect(() => {
    void Promise.allSettled([
      api('/api/health').then(setHealth),
      api('/api/me').then(({ user }) => setUser(user)),
    ]).then(() => setAuthChecked(true))
  }, [])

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
            setHealth(current => ({ ...current, setupRequired: false }))
            setUser(authUser)
            toast.success(`Signed in as ${authUser.fullName}`)
          }}
        />
      </TooltipProvider>
    )
  }

  return <Workspace key={user.userId} user={user} setUser={setUser} health={health} dark={dark} setDark={setDark} />
}

function Workspace({ user, setUser, health, dark, setDark }) {
  const now = useClock()
  const [activeTab, setActiveTab] = useState('overview')

  const [menuOpen, setMenuOpen] = useState(false)
  const [loadState, setLoadState] = useState('loading')
  const main = useRef(null)
  const menuButton = useRef(null)

  useEffect(() => {
    document.title = `${main.current.getAttribute('aria-label')} · GymSync`
    main.current.scrollTop = 0
    main.current.focus()
    return () => { document.title = 'GymSync' }
  }, [activeTab])

  const [selectedCheckInId, setSelectedCheckInId] = useState(null)
  const [drawerId, setDrawerId] = useState(null)
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [cmdOpen, setCmdOpen] = useState(false)
  const [memberModalOpen, setMemberModalOpen] = useState(false)
  const [editingMember, setEditingMember] = useState(null)
  const [prefillMember, setPrefillMember] = useState(null)
  const [memberToDelete, setMemberToDelete] = useState(null)

  const [data, setData] = useState({})
  const members = data.members ?? []
  const walkInStats = data.walkins ?? { todayCount: 0, insideCount: 0, todayRevenue: 0, totalRevenue: 0 }
  const walkIns = walkInStats.walkIns ?? []
  const checkInStats = data.checkins ?? {}
  const { checkIns = [], activeReservations = [], stationOccupancy = [] } = checkInStats
  const report = data.reports
  const rates = data.rates ?? []
  const drawerMember = members.find((member) => member.userId === drawerId) ?? null
  const [workspace] = useState(() => createWorkspace(api, setData, toast.error, setLoadState))
  const loadWorkspaceData = workspace.refresh

  useEffect(() => {
    void workspace.refresh()
    return workspace.cancel
  }, [workspace])

  const renewMember = async (m) => {
    try {
      const { member, endDate } = await postJson(`/api/members/${m.userId}/renew`, { revision: m.renewalRevision })
      void workspace.saved(member)
      toast.success(`Renewed ${member.fullName}`, {
        description: `1-month pass active through ${endDate}`,
        action: {
          label: 'Inspect Pass',
          onClick: () => {
            setDrawerId(member.userId)
            setDrawerOpen(true)
          },
        },
      })
    } catch (error) {
      toast.error(error.message)
      void loadWorkspaceData()
    }
  }

  const deleteMember = async (m) => {
    try {
      await api(`/api/members/${m.userId}`, { method: 'DELETE' })
      toast.success(`Removed ${m.fullName} from roster`)
      setDrawerOpen(false)
      setDrawerId(null)
      await workspace.removed(m.userId)
    } catch (error) {
      toast.error(error.message)
    }
  }

  const isAdmin = (user.role || '').toLowerCase() === 'admin'
  const due = members.filter(needsRenewal)

  const navGroups = [
    {
      label: 'Operations',
      items: [
        { id: 'overview', label: 'Dashboard', icon: LayoutDashboard },
        { id: 'checkin', label: 'Check-in', icon: ScanLine, badge: checkInStats.activeFloorCount || null },
        { id: 'directory', label: 'Members', icon: Users, badge: members.length },
        { id: 'walkins', label: 'Walk-ins', icon: UserCheck, badge: walkInStats.insideCount || null },
        { id: 'radar', label: 'Renewals', icon: Bell, badge: due.length || null, alert: due.length > 0 },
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

  const date = now.toLocaleDateString('en-PH', { weekday: 'long', month: 'long', day: 'numeric', year: 'numeric' })

  return (
    <TooltipProvider>
      <div className="workspace flex h-dvh flex-col bg-sidebar text-foreground md:flex-row"
        onKeyDown={event => {
          if (event.key === 'Escape' && menuOpen && !event.defaultPrevented) {
            setMenuOpen(false)
            menuButton.current.focus()
          }
        }}>
        <a href="#workspace" className="sr-only focus:not-sr-only focus:absolute focus:z-20 focus:bg-card focus:p-3">Skip to content</a>
        <button type="button" ref={menuButton} className="flex items-center gap-2 border-b p-3 font-semibold md:hidden"
          aria-expanded={menuOpen} aria-controls="navigation" onClick={() => setMenuOpen(!menuOpen)}>
          <Menu className="size-5" /> GymSync <span className="ms-auto text-sm">{menuOpen ? 'Close menu' : 'Menu'}</span>
        </button>
        <Toaster position="bottom-right" theme={dark ? 'dark' : 'light'} />

        {/* Sidebar */}
        <aside id="navigation" className={cn('no-print w-full shrink-0 flex-col justify-between gap-6 overflow-y-auto border-e p-4 md:flex md:w-60', menuOpen ? 'flex max-md:max-h-[70dvh]' : 'hidden')}>
          <div className="space-y-6">
            <div className="hidden items-center gap-2.5 px-2 pt-1 md:flex">
              <BrandMark />
              <p className="font-display text-xl font-bold">GymSync</p>
            </div>

            {/* Quick search */}
            <button type="button"
              onClick={() => setCmdOpen(true)}
              className="w-full flex items-center justify-between gap-2 rounded-lg border border-border bg-card px-3 h-10 text-xs text-muted-foreground hover:border-input hover:text-foreground transition-colors cursor-pointer"
            >
              <span className="flex items-center gap-2">
                <Search className="h-4 w-4" />
                <span>Quick lookup…</span>
              </span>
              <kbd className="rounded border border-input bg-surface-3 px-1.5 py-0.5 font-mono text-xs text-foreground">
                {navigator.platform.includes('Mac') ? '⌘K' : 'Ctrl K'}
              </kbd>
            </button>

            {/* Navigation */}
            <nav aria-label="Workspace" className="space-y-5">
              {navGroups.map((group) => (
                <div key={group.label} className="space-y-1">
                  <p className="px-2.5 text-xs font-semibold uppercase tracking-[0.08em] text-muted-foreground">
                    {group.label}
                  </p>
                  <div className="space-y-1">
                    {group.items.map((item) => {
                      const Icon = item.icon
                      const active = activeTab === item.id
                      return (
                        <button type="button"
                          key={item.id}
                          aria-current={active ? 'page' : undefined}
                          onClick={() => {
                            setMenuOpen(false)
                            setActiveTab(item.id)
                            main.current.focus()
                          }}
                          className={cn(
                            'relative w-full flex items-center justify-between rounded-lg px-3 py-2.5 text-sm font-medium transition-colors cursor-pointer',
                            active
                              ? 'bg-volt/10 text-foreground dark:text-volt'
                              : 'text-muted-foreground hover:text-foreground hover:bg-surface-2/60'
                          )}
                        >
                          <span className="relative z-10 flex items-center gap-2.5">
                            <Icon className={cn('h-4 w-4 shrink-0', active && 'text-volt')} />
                            <span>{item.label}</span>
                          </span>
                          {item.badge !== null && item.badge !== undefined && (
                            <span
                              className={cn(
                                'relative z-10 rounded-md px-2 py-0.5 font-mono text-xs tabular-nums',
                                item.alert
                                  ? 'bg-surface-3 text-foreground font-semibold'
                                  : 'bg-surface-3 text-muted-foreground'
                              )}
                            >
                              {item.badge.toLocaleString('en-PH')}
                            </span>
                          )}
                        </button>
                      )
                    })}
                  </div>
                </div>
              ))}
            </nav>
          </div>

          {/* Footer */}
          <div className="space-y-2.5 pt-3 border-t border-border">
            <div className="px-2 pt-2">
              <StudioSwitch id="sidebar-theme-switch" checked={dark} onCheckedChange={setDark} label="Dark mode" />
              <p className="mt-3 text-xs text-muted-foreground">{health.demo ? 'Demo data · resets on exit' : health.dbLabel}</p>
            </div>

            <BaseActionMenu
              trigger={
                <div className="flex items-center justify-between gap-2 rounded-xl border border-input bg-surface-2 p-2.5 hover:bg-surface-3 cursor-pointer">
                  <div className="flex items-center gap-2.5 min-w-0">
                    <Avatar className="h-8 w-8 border border-input">
                      <AvatarFallback className="bg-surface-3 font-mono text-[11px] font-semibold">
                        {operatorInitials}
                      </AvatarFallback>
                    </Avatar>
                    <div className="min-w-0">
                      <p className="wrap-anywhere text-sm font-semibold text-foreground">{user.fullName}</p>
                      <p className="text-xs text-muted-foreground">{isAdmin ? 'Administrator' : 'Staff'}</p>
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
        <main id="workspace" ref={main} tabIndex={-1} aria-label={currentNav.label}
          className="min-w-0 flex-1 overflow-y-auto bg-background px-4 py-5 outline-none lg:px-7 lg:py-7">
          <div className="mx-auto max-w-7xl">
            <header className="no-print mb-5 flex flex-wrap items-center justify-between gap-4">
              <div>
                {activeTab === 'overview' && <h1 className="text-2xl font-bold">{currentNav.label}</h1>}
                <p className="mt-1 text-sm text-muted-foreground">{date}</p>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <Button variant="ghost" size="icon" aria-label="Refresh dashboard" title="Refresh dashboard"
                  disabled={loadState === 'loading'} onClick={async () => {
                    if (await loadWorkspaceData()) { toast.success('Dashboard updated') }
                  }}>
                  <RefreshCw />
                </Button>
                <Button variant="outline" onClick={() => {
                  setEditingMember(null)
                  setPrefillMember(null)
                  setMemberModalOpen(true)
                }}>
                  <Plus /> Add member
                </Button>
                <Button variant="outline" onClick={() => setActiveTab('walkins')}><UserCheck /> Walk-in</Button>
                <Button onClick={() => setActiveTab('checkin')}><ScanLine /> Check in</Button>
              </div>
            </header>
            <div role="status">
              {loadState === 'loading' && <p className="mb-3 text-sm">Updating records…</p>}
              {loadState === 'error' && <p className="mb-3">Couldn’t update records. <button type="button" className="underline" onClick={loadWorkspaceData}>Try again</button></p>}
            </div>
            {activeTab === 'overview' && data.members && data.walkins && data.checkins && report && (
              <OverviewBento
                due={due}
                now={now}
                members={members}
                report={report}
                walkInStats={walkInStats}
                checkInStats={checkInStats}
                activeReservations={activeReservations}
                onSelectMember={(m) => {
                  setDrawerId(m.userId)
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
                  setDrawerId(m.userId)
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
                rates={rates}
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
            {activeTab === 'radar' && <ExpiryAlertsView onRenewMember={renewMember} alerts={due} />}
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
          </div>
        </main>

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
            setDrawerId(m.userId)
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
          rates={rates}
          key={memberModalOpen}
          open={memberModalOpen}
          member={editingMember}
          prefillMember={prefillMember}
          onClose={() => {
            setMemberModalOpen(false)
            setEditingMember(null)
            setPrefillMember(null)
          }}
          onSaved={(member) => {
            setMemberModalOpen(false)
            setEditingMember(null)
            setPrefillMember(null)
            void workspace.saved(member)
          }}
        />
      </div>
    </TooltipProvider>
  )
}
