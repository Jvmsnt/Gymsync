const datasets = ['members', 'walkins', 'checkins', 'reports', 'rates']

export function createWorkspace(read, publish, warn, onStatus) {
  let generation = 0
  let data = {}

  function cancel() {
    generation++
  }

  function update(name, value) {
    data = { ...data, [name]: value }
    publish(data)
  }

  async function refresh() {
    const current = ++generation
    let failed = false
    onStatus?.('loading')
    await Promise.all(datasets.map(async (name) => {
      let result
      try {
        result = await read(`/api/${name}`)
      } catch (error) {
        if (current === generation) {
          failed = true
          warn(`Could not refresh ${name}. Data may be outdated. ${error.message}`)
        }
        return
      }
      if (current === generation) {
        update(name, name === 'members' ? result.members : result)
      }
    }))
    if (current === generation) {
      onStatus?.(failed ? 'error' : 'ready')
      return !failed
    }
    return false
  }

  function saved(member) {
    const roster = data.members ?? []
    const index = roster.findIndex((row) => row.userId === member.userId)
    update('members', index < 0 ? [member, ...roster] : roster.map((row, i) => i === index ? member : row))
    return refresh()
  }

  function removed(userId) {
    update('members', data.members.filter((row) => row.userId !== userId))
    return refresh()
  }

  return { refresh, cancel, saved, removed }
}
