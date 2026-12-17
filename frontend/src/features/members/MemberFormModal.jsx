import { rateName, discountLabel } from '@/lib/rateLabels'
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

export function MemberFormModal({ rates, member, prefillMember, onClose, onSaved }) {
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

  const currentRate = form.discountType || 'Regular'
  const tier = rates.find((rate) => rate.id === currentRate)
  const needsRateId = tier?.needsId

  const textField = (name, label, props = {}) => (
    <div className="space-y-1">
      <Label htmlFor={name}>{label}</Label>
      <Input id={name} {...props} value={form[name] || ''}
        onChange={(event) => setForm({ ...form, [name]: event.target.value })} />
    </div>
  )

  const submit = async (e) => {
    e.preventDefault()
    if (!tier) {
      return
    }
    try {
      const payload = isUpgrade ? { ...form, fromWalkInId: String(prefillMember.fromWalkInId) } : form
      const result = await api(isNew ? '/api/members' : `/api/members/${member.userId}`, {
        method: isNew ? 'POST' : 'PUT',
        body: JSON.stringify(payload),
      })
      const name = `${form.firstName} ${form.lastName}`
      if (isUpgrade) {
        toast.success(`Upgraded ${name} to Monthly Member`)
      } else {
        toast.success(isNew ? `Registered ${name} with 1-month pass` : `Updated profile for ${name}`)
      }
      onSaved(result.member)
    } catch (error) {
      toast.error(error.message)
    }
  }

  return (
    <Dialog open onOpenChange={(v) => !v && onClose()}>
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
            {textField('username', 'Username *')}
            {textField('password', isNew ? 'Password *' : 'New Password (optional)', { type: 'password' })}
            {textField('firstName', 'First Name *')}
            {textField('lastName', 'Last Name *')}
            {textField('contactNo', 'Contact No. *')}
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
                onValueChange={(v) => setForm({ ...form, discountType: v, discountIdNo: rates.find((rate) => rate.id === v)?.needsId ? form.discountIdNo : '' })}
              >
                <SelectTrigger className="w-full"><SelectValue /></SelectTrigger>
                <SelectContent>
                  {rates.map((rate) => (
                    <SelectItem key={rate.id} value={rate.id}>
                      {rateName(rate)} · ₱{rate.monthly.toLocaleString('en-US')} / mo{discountLabel(rate)}
                    </SelectItem>
                  ))}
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
            {textField('emergencyContactName', 'Emergency Contact Name *')}
            {textField('emergencyContactNo', 'Emergency Contact No. *')}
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
            {textField('birthdate', 'Birthdate (YYYY-MM-DD)', { placeholder: '2002-05-15' })}
          </div>

          {textField('address', 'Address (optional)')}

          <DialogFooter>
            <Button type="button" variant="outline" onClick={onClose}>Cancel</Button>
            <Button type="submit" disabled={!tier}>
              {!tier ? 'Waiting for rates' : isNew ? `Activate Pass · ₱${tier.monthly}` : 'Save Changes'}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}

/* Workouts and exercise library */
