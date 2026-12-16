import { RefreshCw } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { cn } from '@/lib/utils'

export function ExpiryAlertsView({ members, onRenewMember }) {
  const alerts = members.filter((m) => m.status !== 'Active' || (m.daysRemaining >= 0 && m.daysRemaining <= 7))

  return (
    <div className="space-y-5">
      <div>
        <p className="text-[11px] font-mono font-semibold uppercase tracking-[0.12em] text-[#FFB547]">
          Renewal Queue
        </p>
        <h1 className="font-display mt-1 text-2xl font-bold tracking-tight">Expiring &amp; Expired Passes</h1>
        <p className="text-xs text-muted-foreground mt-0.5">
          Members whose 1-month pass is overdue or expiring within 7 days
        </p>
      </div>

      <Card className="p-0 overflow-hidden border-border bg-card shadow-none">
        <Table>
          <TableHeader>
            <TableRow className="bg-surface-2 hover:bg-surface-2">
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Member</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Contact</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Emergency Contact</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">End Date</TableHead>
              <TableHead className="font-mono text-[10px] uppercase tracking-wider">Status</TableHead>
              <TableHead className="text-right font-mono text-[10px] uppercase tracking-wider">Desk Action</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {alerts.map((a) => (
              <TableRow key={a.userId} className="hover:bg-surface-2/60">
                <TableCell className="font-medium">{a.fullName}</TableCell>
                <TableCell className="font-mono text-xs tabular-nums text-muted-foreground">{a.contactNo}</TableCell>
                <TableCell className="text-xs text-muted-foreground">
                  {a.emergencyContactName} ({a.emergencyContactNo})
                </TableCell>
                <TableCell className="font-mono text-xs tabular-nums">{a.endDate}</TableCell>
                <TableCell>
                  <span
                    className={cn(
                      'inline-flex items-center gap-2 rounded-full px-3 py-1 font-mono text-xs font-semibold tabular-nums',
                      a.status !== 'Active'
                        ? 'bg-[#F43F5E]/15 text-[#F43F5E]'
                        : 'bg-[#F59E0B]/15 text-[#F59E0B]'
                    )}
                  >
                    <span
                      className={cn(
                        'h-2 w-2 rounded-full',
                        a.status !== 'Active' ? 'bg-[#F43F5E]' : 'bg-[#F59E0B]'
                      )}
                    />
                    {a.balanceLabel}
                  </span>
                </TableCell>
                <TableCell className="text-right">
                  <Button
                    size="sm"
                    variant="outline"
                    onClick={() => onRenewMember(a)}
                    className="border-input bg-surface-2 hover:bg-surface-3 cursor-pointer"
                  >
                    <RefreshCw className="h-3.5 w-3.5" />
                    Renew +1 Mo
                  </Button>
                </TableCell>
              </TableRow>
            ))}
            {alerts.length === 0 && (
              <TableRow>
                <TableCell colSpan={6} className="py-12 text-center text-sm text-muted-foreground">
                  All member passes are currently active.
                </TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </Card>
    </div>
  )
}
