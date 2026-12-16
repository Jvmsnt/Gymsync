import { useState } from 'react'
import { toast } from 'sonner'
import { motion } from 'motion/react'
import { ArrowUpRight, Eye, EyeOff, QrCode, Shield, ShieldCheck, Users } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { DotPattern } from '@/components/ui/dot-pattern'
import { Spotlight } from '@/components/ui/spotlight'
import { BorderBeam } from '@/components/ui/border-beam'
import { StudioSwitch } from '@/components/BaseControls'
import { cn } from '@/lib/utils'
import { api } from '@/lib/api'
import { AdminSetup } from '@/components/AdminSetup'
import { BrandMark } from '@/components/BrandMark'

export function LoginView({ dark, health, onToggleDark, onSuccess }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [showPass, setShowPass] = useState(false)
  const [loading, setLoading] = useState(false)

  const submitLogin = async (u, p) => {
    setLoading(true)
    try {
      const data = await api('/api/login', {
        method: 'POST',
        body: JSON.stringify({ username: u, password: p }),
      })
      onSuccess(data.user)
    } catch (error) {
      toast.error(error.message)
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="min-h-screen grid lg:grid-cols-12 bg-background text-foreground">
      {/* Left panel */}
      <div className="hidden lg:flex lg:col-span-7 relative overflow-hidden flex-col justify-between bg-[#09090B] px-14 py-12 text-[#F4F4F1] border-r border-[#1F2228]">
        <Spotlight className="-top-40 left-0 md:left-32 md:-top-24" fill="#D4FF3F" />
        <DotPattern
          width={24}
          height={24}
          cr={1}
          className="text-[#2E323A]/85 [mask-image:radial-gradient(640px_circle_at_center,white,transparent)]"
        />

        {/* Brand Header */}
        <div className="relative z-10 flex items-center gap-3">
          <BrandMark className="h-9 w-9" />
          <div>
            <p className="font-display text-sm font-bold tracking-tight text-[#F4F4F1]">GYMSYNC</p>
            <p className="font-mono text-[10px] text-[#666973]">FRONT DESK · V2.0</p>
          </div>
        </div>

        {/* Hero and sample pass */}
        <motion.div
          initial={{ opacity: 0, y: 12 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.4, ease: 'easeOut' }}
          className="relative z-10 max-w-2xl space-y-8"
        >
          <div className="space-y-3">
            <span className="inline-flex items-center gap-2 rounded-full border border-[#D4FF3F]/35 bg-[#D4FF3F]/10 px-3 py-1 font-mono text-[11px] font-medium text-[#D4FF3F]">
              <span className="h-1.5 w-1.5 rounded-full bg-[#D4FF3F]" />
              FRONT DESK &amp; WORKOUT OPERATIONS
            </span>
            <h1 className="font-display text-5xl font-extrabold tracking-tight leading-[1.04] text-[#F4F4F1]">
              Fast desk check-ins.
            </h1>
            <p className="font-serif-accent text-4xl text-[#D4FF3F] leading-none">
              Zero spreadsheet guesswork.
            </p>
            <p className="pt-1 text-sm text-[#A0A2AA] leading-relaxed max-w-[48ch]">
              Check member passes, handle 1-month renewals, track expiring accounts, and manage workout plans from one place.
            </p>
          </div>

          {/* Sample pass card */}
          <div className="grid grid-cols-1 xl:grid-cols-12 gap-4 items-center">
            <div className="xl:col-span-8 relative rounded-2xl border border-[#2E323A] obsidian-pass-surface p-5 overflow-hidden shadow-2xl">
              <div className="space-y-1">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-mono text-[10px] uppercase tracking-[0.14em] text-[#D4FF3F]">
                    GymSync Member Pass · 1-Mo
                  </span>
                  <span className="inline-flex items-center gap-1 rounded-full bg-[#3DDC97]/15 px-2.5 py-0.5 font-mono text-[11px] font-medium text-[#3DDC97]">
                    <ShieldCheck className="h-3 w-3" />
                    Entry Cleared
                  </span>
                </div>
                <p className="font-display text-xl font-bold text-[#F4F4F1]">Carlos Mendoza</p>
                <p className="font-mono text-[11px] text-[#A0A2AA]">PASS #0003 · @carlos_m · BEGINNER</p>
              </div>

              <div className="my-3.5 h-px bg-[#2E323A]/70" />

              <div className="flex items-end justify-between">
                <div>
                  <p className="text-[10px] uppercase tracking-[0.1em] text-[#666973]">Cycle Balance</p>
                  <div className="flex items-baseline gap-1.5 mt-0.5">
                    <span className="font-display text-3xl font-bold text-[#D4FF3F] tabular-nums">18</span>
                    <span className="text-xs text-[#A0A2AA]">days left</span>
                  </div>
                </div>
                <div className="flex items-center gap-2.5">
                  <div className="text-right">
                    <p className="text-[10px] uppercase tracking-[0.1em] text-[#666973]">Valid Thru</p>
                    <p className="font-mono text-xs text-[#F4F4F1]">2026-12-09</p>
                  </div>
                  <div className="flex h-10 w-10 items-center justify-center rounded-lg border border-[#2E323A] bg-[#202329]">
                    <QrCode className="h-5 w-5 text-[#D4FF3F]" />
                  </div>
                </div>
              </div>

              <div className="mt-3.5 space-y-1.5">
                <div className="h-1.5 w-full rounded-full bg-[#202329] overflow-hidden">
                  <div
                    className="h-full w-3/5 rounded-full"
                    style={{ background: 'linear-gradient(90deg, #3DDC97 0%, #D4FF3F 100%)' }}
                  />
                </div>
                <div className="flex justify-between font-mono text-[10px] text-[#666973]">
                  <span>START 2026-11-09</span>
                  <span className="text-[#A0A2AA]">60% REMAINING</span>
                </div>
              </div>
              <BorderBeam size={110} duration={7} colorFrom="#D4FF3F" colorTo="#3DDC97" />
            </div>

            <div className="xl:col-span-4 space-y-2.5">
              {[
                ['SCAN LATENCY', '11 ms', 'text-[#D4FF3F]'],
                ['PASS CYCLE', '30 Days', 'text-[#F4F4F1]'],
                ['ACCESS SCOPE', 'Desk Only', 'text-[#3DDC97]'],
              ].map(([k, v, cls]) => (
                <div key={k} className="rounded-xl border border-[#1F2228] bg-[#121317] px-4 py-3">
                  <p className="text-[10px] font-medium uppercase tracking-[0.08em] text-[#666973]">{k}</p>
                  <p className={cn('mt-0.5 text-sm font-semibold', cls)}>{v}</p>
                </div>
              ))}
            </div>
          </div>
        </motion.div>

        <div className="relative z-10 flex items-center justify-between font-mono text-[11px] text-[#666973]">
          <span>DIT 2-3 GROUP 3 · JAVA + MYSQL + REACT</span>
          <span>ADMIN &amp; STAFF OPERATORS ONLY</span>
        </div>
      </div>

      {/* Sign-in form */}
      <div className="lg:col-span-5 flex flex-col justify-between p-8 sm:p-12 bg-card">
        <div className="flex items-center justify-between gap-3">
          <div className="flex items-center gap-2 lg:hidden">
            <BrandMark className="h-7 w-7" />
            <span className="font-display font-bold">GYMSYNC</span>
          </div>
          <div className="ml-auto flex items-center gap-3">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-[#3DDC97]/15 px-2.5 py-1 font-mono text-[11px] font-medium text-[#3DDC97]">
              <span className="h-1.5 w-1.5 rounded-full bg-[#3DDC97]" />
              {health.dbLabel}
            </span>
            <StudioSwitch id="login-theme" checked={dark} onCheckedChange={onToggleDark} />
          </div>
        </div>

        <motion.div
          initial={{ opacity: 0, y: 8 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.25 }}
          className="mx-auto w-full max-w-sm space-y-6"
        >
          {health.setupRequired ? (
            <AdminSetup onSuccess={onSuccess} />
          ) : (
            <>
              <div>
                <h2 className="font-display text-2xl font-bold tracking-tight">Operator Sign In</h2>
                <p className="mt-1.5 text-sm text-muted-foreground">
                  Authenticate with your Admin or Front Desk Staff credentials to open the operations console.
                </p>
              </div>

              <form
                className="space-y-4"
                autoComplete="off"
                onSubmit={(e) => {
                  e.preventDefault()
                  void submitLogin(username.trim(), password)
                }}
              >
                <div className="space-y-1.5">
                  <Label htmlFor="login-user" className="text-xs text-muted-foreground">
                    Username
                  </Label>
                  <Input
                    id="login-user"
                    value={username}
                    onChange={(e) => setUsername(e.target.value)}
                    placeholder="admin or staff"
                    autoComplete="off"
                    spellCheck={false}
                    className="h-11 bg-surface-2 border-input"
                    autoFocus
                  />
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="login-pass" className="text-xs text-muted-foreground">
                    Password
                  </Label>
                  <div className="relative">
                    <Input
                      id="login-pass"
                      type="text"
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder="Enter password"
                      autoComplete="off"
                      spellCheck={false}
                      style={!showPass ? { WebkitTextSecurity: 'disc' } : undefined}
                      className="h-11 pr-10 bg-surface-2 border-input"
                    />
                    <button
                      type="button"
                      onClick={() => setShowPass(!showPass)}
                      className="absolute right-3 top-3 text-muted-foreground hover:text-foreground cursor-pointer"
                    >
                      {showPass ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                    </button>
                  </div>
                </div>

                <Button type="submit" size="lg" className="w-full h-11 font-semibold cursor-pointer active:scale-[0.98]" disabled={loading}>
                  <ArrowUpRight className="h-4 w-4" />
                  {loading ? 'Authenticating...' : 'Open Desk Console'}
                </Button>
              </form>
            </>
          )}

          {health.demo && (
            <>
              <div className="flex items-center gap-3">
                <div className="h-px flex-1 bg-border" />
                <span className="text-[10px] font-semibold uppercase tracking-[0.08em] text-muted-foreground">
                  1-Click Demo Access
                </span>
                <div className="h-px flex-1 bg-border" />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <button
                  type="button"
                  onClick={() => submitLogin('admin', 'admin123')}
                  className="rounded-xl border border-input bg-surface-2 p-3.5 text-left hover:bg-surface-3 hover:border-volt/50 transition-colors cursor-pointer"
                >
                  <div className="flex items-center gap-2 text-xs font-semibold text-foreground">
                    <Shield className="h-4 w-4 text-volt" />
                    Admin Desk
                  </div>
                  <p className="mt-1 text-[11px] text-muted-foreground">Full roster &amp; staff</p>
                </button>

                <button
                  type="button"
                  onClick={() => submitLogin('staff', 'staff123')}
                  className="rounded-xl border border-input bg-surface-2 p-3.5 text-left hover:bg-surface-3 hover:border-[#3DDC97]/50 transition-colors cursor-pointer"
                >
                  <div className="flex items-center gap-2 text-xs font-semibold text-foreground">
                    <Users className="h-4 w-4 text-[#3DDC97]" />
                    Staff Desk
                  </div>
                  <p className="mt-1 text-[11px] text-muted-foreground">Check-in &amp; renewals</p>
                </button>
              </div>
            </>
          )}
        </motion.div>

        <div className="flex items-center justify-center gap-2 text-xs text-muted-foreground">
          <Shield className="h-3.5 w-3.5" />
          <span>{health.setupRequired ? 'Only administrators should know this password.' : 'Member accounts are roster-only and blocked from operator sign-in.'}</span>
        </div>
      </div>
    </div>
  )
}

/* Member directory */
