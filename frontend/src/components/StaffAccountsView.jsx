import { useEffect, useState } from 'react'
import { toast } from 'sonner'
import { Pencil, Plus, Trash2 } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { cn } from '@/lib/utils'
import { api } from '@/lib/api'

export function StaffAccountsView({ currentUser, onCurrentUserUpdated }) {
  const EMPTY_FORM = { username: '', password: '', role: 'Staff', firstName: '', lastName: '', contactNo: '09' }
  const [users, setUsers] = useState([])
  const [open, setOpen] = useState(false)
  const [editingUser, setEditingUser] = useState(null)
  const [userToDelete, setUserToDelete] = useState(null)
  const [form, setForm] = useState(EMPTY_FORM)

  const load = async () => {
    try {
      const res = await api('/api/staff')
      setUsers(res.users || [])
    } catch (error) {
      toast.error(error.message)
    }
  }

  useEffect(() => {
    // oxlint-disable-next-line react/set-state-in-effect -- Fetch operator accounts on mount.
    void load()
  }, [])

  const openCreate = () => {
    setEditingUser(null)
    setForm(EMPTY_FORM)
    setOpen(true)
  }

  const openEdit = (u) => {
    setEditingUser(u)
    setForm({
      username: u.username || '',
      password: '',
      role: u.role || 'Staff',
      firstName: u.firstName || '',
      lastName: u.lastName || '',
      contactNo: u.contactNo || '09',
    })
    setOpen(true)
  }

  const submitOperator = async (e) => {
    e.preventDefault()
    try {
      if (editingUser) {
        const res = await api(`/api/staff/${editingUser.userId}`, { method: 'PUT', body: JSON.stringify(form) })
        toast.success(`Updated operator @${form.username}`)
        if (editingUser.userId === currentUser.userId && res?.user) {
          onCurrentUserUpdated?.(res.user)
        }
      } else {
        await api('/api/staff', { method: 'POST', body: JSON.stringify(form) })
        toast.success(`Created operator account @${form.username}`)
      }
      setOpen(false)
      setEditingUser(null)
      setForm(EMPTY_FORM)
      void load()
    } catch (error) {
      toast.error(error.message)
    }
  }

  const remove = async (u) => {
    if (u.userId === currentUser.userId) {
      return toast.error('Cannot delete your own active Admin session.')
    }
    try {
      await api(`/api/staff/${u.userId}`, { method: 'DELETE' })
      toast.success(`Deleted @${u.username}`)
      void load()
    } catch (error) {
      toast.error(error.message)
    }
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-[11px] font-mono font-semibold uppercase tracking-[0.12em] text-volt">
            Access &amp; Permissions
          </p>
          <h1 className="font-display mt-1 text-2xl font-bold tracking-tight">Staff &amp; Operator Accounts</h1>
          <p className="text-xs text-muted-foreground mt-0.5">
            Provision and manage Admin and Front Desk Staff console credentials
          </p>
        </div>
        <Button size="sm" onClick={openCreate} className="cursor-pointer active:scale-[0.97]">
          <Plus className="h-3.5 w-3.5" />
          Add Operator
        </Button>
      </div>

      <Card className="p-0 overflow-hidden border-border bg-card shadow-none">
        <Table>
          <TableHeader>
            <TableRow className="bg-surface-2 hover:bg-surface-2">
              <TableHead className="w-16 font-mono text-[10px] uppercase tracking-wider">ID</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Name</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Username</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Role</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Contact</TableHead>
              <TableHead className="text-right font-mono text-[10px] uppercase tracking-wider">Actions</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {users.map((u) => {
              const isSelf = u.userId === currentUser.userId
              return (
                <TableRow key={u.userId} className="hover:bg-surface-2/60">
                  <TableCell className="font-mono text-xs text-muted-foreground">#{u.userId}</TableCell>
                  <TableCell className="font-medium">
                    <span>{u.fullName}</span>
                    {isSelf && (
                      <span className="ml-2 rounded bg-surface-3 px-1.5 py-0.5 font-mono text-[10px] text-muted-foreground">
                        You
                      </span>
                    )}
                  </TableCell>
                  <TableCell className="font-mono text-xs text-muted-foreground">@{u.username}</TableCell>
                  <TableCell>
                    <span
                      className={cn(
                        'inline-flex items-center rounded-full px-2.5 py-0.5 font-mono text-[11px] font-medium',
                        u.role === 'Admin' && 'bg-[#D4FF3F]/15 text-volt',
                        u.role === 'Staff' && 'bg-[#6CC6FF]/15 text-[#6CC6FF]',
                        u.role !== 'Admin' && u.role !== 'Staff' && 'bg-surface-3 text-muted-foreground'
                      )}
                    >
                      {u.role}
                    </span>
                  </TableCell>
                  <TableCell className="font-mono text-xs tabular-nums text-muted-foreground">{u.contactNo}</TableCell>
                  <TableCell className="text-right">
                    <div className="inline-flex items-center justify-end gap-1">
                      <Button
                        variant="ghost"
                        size="icon-sm"
                        onClick={() => openEdit(u)}
                        title={`Edit @${u.username}`}
                        className="text-muted-foreground hover:text-foreground cursor-pointer"
                      >
                        <Pencil className="h-3.5 w-3.5" />
                      </Button>
                      <Button
                        variant="ghost"
                        size="icon-sm"
                        disabled={isSelf}
                        onClick={() => setUserToDelete(u)}
                        title={isSelf ? 'Cannot delete active session' : `Delete @${u.username}`}
                        className="text-[#FF5C7A] hover:bg-[#FF5C7A]/12 cursor-pointer"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </Button>
                    </div>
                  </TableCell>
                </TableRow>
              )
            })}
            {users.length === 0 && (
              <TableRow>
                <TableCell colSpan={6} className="py-10 text-center text-sm text-muted-foreground">
                  No operator accounts found.
                </TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </Card>

      <Dialog
        open={open}
        onOpenChange={(next) => {
          setOpen(next)
          if (!next) {
            setEditingUser(null)
          }
        }}
      >
        <DialogContent className="bg-card border-input">
          <DialogHeader>
            <DialogTitle>{editingUser ? `Edit Operator - @${editingUser.username}` : 'Create Operator Account'}</DialogTitle>
            <DialogDescription>
              {editingUser
                ? 'Update operator profile, role permissions, or set a new password.'
                : 'Grant Admin or Front Desk Staff console access.'}
            </DialogDescription>
          </DialogHeader>
          <form onSubmit={submitOperator} className="space-y-3.5">
            <div className="grid grid-cols-2 gap-3">
              <div className="space-y-1">
                <Label>Username *</Label>
                <Input value={form.username} onChange={(e) => setForm({ ...form, username: e.target.value })} />
              </div>
              <div className="space-y-1">
                <Label>{editingUser ? 'New Password (optional)' : 'Password *'}</Label>
                <Input
                  type="password"
                  placeholder={editingUser ? 'Leave blank to keep current' : 'At least 12 characters'}
                  minLength={12}
                  value={form.password}
                  onChange={(e) => setForm({ ...form, password: e.target.value })}
                />
              </div>
              <div className="space-y-1">
                <Label>First Name *</Label>
                <Input value={form.firstName} onChange={(e) => setForm({ ...form, firstName: e.target.value })} />
              </div>
              <div className="space-y-1">
                <Label>Last Name *</Label>
                <Input value={form.lastName} onChange={(e) => setForm({ ...form, lastName: e.target.value })} />
              </div>
              <div className="space-y-1">
                <Label>Role</Label>
                <Select value={form.role} onValueChange={(v) => setForm({ ...form, role: v })}>
                  <SelectTrigger className="w-full"><SelectValue /></SelectTrigger>
                  <SelectContent>
                    <SelectItem value="Staff">Staff</SelectItem>
                    <SelectItem value="Admin">Admin</SelectItem>
                  </SelectContent>
                </Select>
              </div>
              <div className="space-y-1">
                <Label>Contact No. *</Label>
                <Input value={form.contactNo} onChange={(e) => setForm({ ...form, contactNo: e.target.value })} />
              </div>
            </div>
            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => setOpen(false)}>Cancel</Button>
              <Button type="submit">{editingUser ? 'Save Operator' : 'Create Account'}</Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      <ConfirmDialog
        open={!!userToDelete}
        onOpenChange={(next) => !next && setUserToDelete(null)}
        title="Delete Operator Account"
        description={
          userToDelete
            ? `Revoke console access and permanently delete @${userToDelete.username} (${userToDelete.role})?`
            : ''
        }
        confirmLabel="Delete Operator"
        onConfirm={() => userToDelete && remove(userToDelete)}
      />
    </div>
  )
}
