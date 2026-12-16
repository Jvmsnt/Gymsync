import React, { useState } from 'react'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'

export function ConfirmDialog({
  open,
  onOpenChange,
  title,
  description,
  confirmLabel = 'Confirm',
  cancelLabel = 'Cancel',
  destructive = true,
  onConfirm,
  onCloseAutoFocus,
}) {
  const [busy, setBusy] = useState(false)

  const handleConfirm = async () => {
    if (!onConfirm || busy) {
      return
    }
    setBusy(true)
    try {
      await onConfirm()
      onOpenChange(false)
    } finally {
      setBusy(false)
    }
  }

  return (
    <Dialog open={open} onOpenChange={(next) => !busy && onOpenChange(next)}>
      <DialogContent onCloseAutoFocus={onCloseAutoFocus} className="sm:max-w-md bg-card border-input">
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          {description && <DialogDescription>{description}</DialogDescription>}
        </DialogHeader>
        <DialogFooter>
          <Button type="button" variant="outline" disabled={busy} onClick={() => onOpenChange(false)}>
            {cancelLabel}
          </Button>
          <Button
            type="button"
            variant={destructive ? 'ghost' : 'default'}
            disabled={busy}
            onClick={handleConfirm}
            className={
              destructive
                ? 'bg-[#FF5C7A]/15 text-[#FF5C7A] hover:bg-[#FF5C7A]/25 hover:text-[#FF5C7A] border border-[#FF5C7A]/30 cursor-pointer active:scale-[0.97]'
                : 'cursor-pointer active:scale-[0.97]'
            }
          >
            {busy ? 'Processing...' : confirmLabel}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
