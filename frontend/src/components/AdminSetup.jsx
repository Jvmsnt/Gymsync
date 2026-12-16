import { useState } from 'react'
import { ArrowUpRight, Eye, EyeOff } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { postJson } from '@/lib/api'

export function AdminSetup({ onSuccess }) {
  const [visible, setVisible] = useState(false)
  const [saving, setSaving] = useState(false)
  const [message, setError] = useState('')
  const token = new URLSearchParams(window.location.hash.slice(1)).get('setup')

  async function submit(event) {
    event.preventDefault()
    const values = new FormData(event.currentTarget)
    const password = values.get('password')
    if (password !== values.get('confirm')) {
      setError('Passwords do not match. Enter the same password in both fields.')
      return
    }
    setSaving(true)
    try {
      const { user } = await postJson('/api/setup', { token, password })
      window.history.replaceState(null, '', window.location.pathname)
      onSuccess(user)
    } catch (error) {
      setError(error.message)
      setSaving(false)
    }
  }

  return (
    <>
      <div>
        <h2 className="font-display text-2xl font-bold tracking-tight">Set your admin password</h2>
        <p className="mt-1.5 text-sm text-muted-foreground">
          {token ? <>Next time, sign in as <strong className="text-foreground">admin</strong> with this password.</>
            : 'Use the setup window that GymSync opened. If you closed it, restart GymSync.'}
        </p>
      </div>
      {token && (
        <form className="space-y-4" onSubmit={submit} onChange={() => setError('')}>
          <input type="hidden" name="username" autoComplete="username" value="admin" />
          <div className="space-y-1.5">
            <Label htmlFor="setup-password" className="text-xs text-muted-foreground">New password</Label>
            <div className="relative">
              <Input id="setup-password" name="password" type={visible ? 'text' : 'password'}
                required minLength={12} autoComplete="new-password" autoFocus
                aria-describedby="setup-hint" className="h-11 pr-10 bg-surface-2 border-input" />
              <button type="button" aria-label={visible ? 'Hide passwords' : 'Show passwords'}
                className="absolute right-3 top-3 text-muted-foreground hover:text-foreground"
                onClick={() => setVisible(!visible)}>
                {visible ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
              </button>
            </div>
            <p id="setup-hint" className="text-xs text-muted-foreground">Use at least 12 characters. Avoid spaces at either end.</p>
          </div>
          <div className="space-y-1.5">
            <Label htmlFor="setup-confirm" className="text-xs text-muted-foreground">Confirm password</Label>
            <Input id="setup-confirm" name="confirm" type={visible ? 'text' : 'password'}
              required autoComplete="new-password" className="h-11 bg-surface-2 border-input" />
          </div>
          {message && <p role="alert" className="text-sm text-destructive">{message}</p>}
          <Button type="submit" size="lg" className="w-full h-11 font-semibold" disabled={saving}>
            <ArrowUpRight className="h-4 w-4" />
            {saving ? 'Saving…' : 'Save & Open Desk Console'}
          </Button>
        </form>
      )}
    </>
  )
}
