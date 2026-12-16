export function isExpiring({ status, daysRemaining }) {
  return status === 'Active' && daysRemaining >= 0 && daysRemaining <= 7
}

export function needsRenewal(member) {
  return member.status !== 'Active' || isExpiring(member)
}
