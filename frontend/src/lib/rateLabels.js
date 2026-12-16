export function rateName(tier) {
  return tier.id === 'Senior' ? 'Senior Citizen' : tier.id
}

export function discountLabel(tier) {
  return tier.discount ? ` (${tier.discount}% Off)` : ''
}
