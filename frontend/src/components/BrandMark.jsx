import { cn } from '@/lib/utils'

export function BrandMark({ className = 'h-8 w-8' }) {
  return (
    <svg viewBox="0 0 36 36" fill="none" className={cn('shrink-0', className)} aria-hidden="true">
      <rect width="36" height="36" rx="10" fill="#D4FF3F" />
      <path d="M10 22.5L15.5 11H21L17 18H26L14.5 27L17.5 20H10V22.5Z" fill="#0A0B0D" />
      <rect x="23" y="10" width="4" height="4" rx="1" fill="#0A0B0D" />
    </svg>
  )
}
