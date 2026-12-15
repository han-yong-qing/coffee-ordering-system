function groupSpecs(specs) {
  const groups = []
  specs.filter(s => s.status === 1).forEach(spec => {
    let group = groups.find(g => g.code === spec.groupCode)
    if (!group) { group = { code: spec.groupCode, name: spec.groupName, required: spec.required, options: [] }; groups.push(group) }
    group.options.push(spec)
  })
  return groups
}
function priceCents(text) {
  const parts = String(text).split('.')
  return Number(parts[0]) * 100 + Number((parts[1] || '').padEnd(2, '0').slice(0, 2))
}
function selectionView(product, selections) {
  const groups = groupSpecs(product.specs || []).map(group => ({ ...group,
    options: group.options.map(option => ({ ...option, selected: selections[group.code] === option.id })) }))
  const total = groups.reduce((sum, group) => {
    const option = group.options.find(s => s.selected)
    return sum + (option ? priceCents(option.priceDelta) : 0)
  }, priceCents(product.price))
  return { groups, totalPrice: (total / 100).toFixed(2), missingRequired: groups.some(g => g.required && !g.options.some(s => s.selected)) }
}
module.exports = { groupSpecs, priceCents, selectionView }
