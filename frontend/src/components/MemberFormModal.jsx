import { useState } from 'react'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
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
import { api } from '@/lib/api'

export function MemberFormModal({ open, member, prefillMember, onClose, onSaved }) {
  const isNew = !member
  const isUpgrade = isNew && !!prefillMember?.fromWalkInId
  const [form, setForm] = useState(() =>
    member
      ? {
          ...member,
          discountType: member.discountType || 'Regular',
          discountIdNo: member.discountIdNo || '',
          fitnessGoal: member.fitnessGoal || 'Bulk',
          password: '',
        }
      : {
          username: prefillMember?.username || '',
          password: '',
          firstName: prefillMember?.firstName || '',
          lastName: prefillMember?.lastName || '',
          contactNo: prefillMember?.contactNo || '09',
          emergencyContactName: '',
          emergencyContactNo: '09',
          fitnessLevel: 'Beginner',
          fitnessGoal: 'Bulk',
          discountType: prefillMember?.discountType || 'Regular',
          discountIdNo: prefillMember?.discountIdNo || '',
          gender: 'Male',
          birthdate: '',
          address: '',
        }
  )

  const rateFeeMap = { Regular: 1000, Student: 850, Senior: 800, PWD: 800 }
  const currentRate = form.discountType || 'Regular'
  const needsRateId = currentRate !== 'Regular'

  const submit = async (e) => {
    e.preventDefault()
    try {
      if (isNew) {
        const payload = prefillMember?.fromWalkInId
          ? { ...form, fromWalkInId: String(prefillMember.fromWalkInId) }
          : form
        await api('/api/members', { method: 'POST', body: JSON.stringify(payload) })
        toast.success(
          isUpgrade
            ? `Upgraded ${form.firstName} ${form.lastName} to Monthly Member`
            : `Registered ${form.firstName} ${form.lastName} with 1-month pass`
        )
      } else {
        await api(`/api/members/${member.userId}`, { method: 'PUT', body: JSON.stringify(form) })
        toast.success(`Updated profile for ${form.firstName} ${form.lastName}`)
      }
      onSaved()
    } catch (error) {
      toast.error(error.message)
    }
  }

  return (
    <Dialog open={open} onOpenChange={(v) => !v && onClose()}>
      <DialogContent className="sm:max-w-xl bg-card border-input">
        <DialogHeader>
          <DialogTitle>
            {isUpgrade
              ? 'Upgrade Walk-In to Monthly Member'
              : isNew
                ? 'Register New Member'
                : `Edit Profile - ${member?.fullName}`}
          </DialogTitle>
          <DialogDescription>
            {isNew ? 'Issues an active 1-month membership starting today.' : 'Update member profile details.'}
          </DialogDescription>
        </DialogHeader>

        <form onSubmit={submit} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div className="space-y-1">
              <Label>Username *</Label>
              <Input value={form.username || ''} onChange={(e) => setForm({ ...form, username: e.target.value })} />
            </div>
            <div className="space-y-1">
              <Label>{isNew ? 'Password *' : 'New Password (optional)'}</Label>
              <Input type="password" value={form.password || ''} onChange={(e) => setForm({ ...form, password: e.target.value })} />
            </div>
            <div className="space-y-1">
              <Label>First Name *</Label>
              <Input value={form.firstName || ''} onChange={(e) => setForm({ ...form, firstName: e.target.value })} />
            </div>
            <div className="space-y-1">
              <Label>Last Name *</Label>
              <Input value={form.lastName || ''} onChange={(e) => setForm({ ...form, lastName: e.target.value })} />
            </div>
            <div className="space-y-1">
              <Label>Contact No. *</Label>
              <Input value={form.contactNo || ''} onChange={(e) => setForm({ ...form, contactNo: e.target.value })} />
            </div>
            <div className="space-y-1">
              <Label>Fitness Level *</Label>
              <Select value={form.fitnessLevel || 'Beginner'} onValueChange={(v) => setForm({ ...form, fitnessLevel: v })}>
                <SelectTrigger className="w-full"><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value="Beginner">Beginner</SelectItem>
                  <SelectItem value="Intermediate">Intermediate</SelectItem>
                  <SelectItem value="Advanced">Advanced</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1">
              <Label>Workout Goal (3d/wk Split) *</Label>
              <Select value={form.fitnessGoal || 'Bulk'} onValueChange={(v) => setForm({ ...form, fitnessGoal: v })}>
                <SelectTrigger className="w-full"><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value="Bulk">Bulk (4 sets × 6-10)</SelectItem>
                  <SelectItem value="Cutting">Cutting (3 sets × 12-15 + Cardio)</SelectItem>
                  <SelectItem value="General Fitness">General Fitness (3 sets × 10-12)</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1">
              <Label>Membership Rate Tier *</Label>
              <Select
                value={currentRate}
                onValueChange={(v) => setForm({ ...form, discountType: v, discountIdNo: v === 'Regular' ? '' : form.discountIdNo })}
              >
                <SelectTrigger className="w-full"><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value="Regular">Regular · ₱1,000 / mo</SelectItem>
                  <SelectItem value="Student">Student · ₱850 / mo (15% Off)</SelectItem>
                  <SelectItem value="Senior">Senior Citizen · ₱800 / mo (20% Off)</SelectItem>
                  <SelectItem value="PWD">PWD · ₱800 / mo (20% Off)</SelectItem>
                </SelectContent>
              </Select>
            </div>
            {needsRateId && (
              <div className="space-y-1">
                <Label className="text-[#F59E0B]">{currentRate} ID Number *</Label>
                <Input
                  placeholder={currentRate === 'Student' ? 'e.g., 2024-00418-IC-0' : currentRate === 'Senior' ? 'e.g., OSCA-11809' : 'e.g., PWD-0421-311'}
                  value={form.discountIdNo || ''}
                  onChange={(e) => setForm({ ...form, discountIdNo: e.target.value })}
                />
              </div>
            )}
            <div className="space-y-1">
              <Label>Emergency Contact Name *</Label>
              <Input value={form.emergencyContactName || ''} onChange={(e) => setForm({ ...form, emergencyContactName: e.target.value })} />
            </div>
            <div className="space-y-1">
              <Label>Emergency Contact No. *</Label>
              <Input value={form.emergencyContactNo || ''} onChange={(e) => setForm({ ...form, emergencyContactNo: e.target.value })} />
            </div>
            <div className="space-y-1">
              <Label>Gender</Label>
              <Select value={form.gender || 'Male'} onValueChange={(v) => setForm({ ...form, gender: v })}>
                <SelectTrigger className="w-full"><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value="Male">Male</SelectItem>
                  <SelectItem value="Female">Female</SelectItem>
                  <SelectItem value="Other">Other</SelectItem>
                  <SelectItem value="Prefer not to say">Prefer not to say</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-1">
              <Label>Birthdate (YYYY-MM-DD)</Label>
              <Input placeholder="2002-05-15" value={form.birthdate || ''} onChange={(e) => setForm({ ...form, birthdate: e.target.value })} />
            </div>
          </div>

          <div className="space-y-1">
            <Label>Address (optional)</Label>
            <Input value={form.address || ''} onChange={(e) => setForm({ ...form, address: e.target.value })} />
          </div>

          <DialogFooter>
            <Button type="button" variant="outline" onClick={onClose}>Cancel</Button>
            <Button type="submit">
              {isNew ? `Activate Pass · ₱${rateFeeMap[currentRate] || 1000}` : 'Save Changes'}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}

/* Workouts and exercise library */
