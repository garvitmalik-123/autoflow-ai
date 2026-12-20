import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../api/client'
import StatusBadge from '../components/StatusBadge'

export default function Dashboard() {
  const [stats, setStats] = useState(null)
  const [recent, setRecent] = useState([])

  useEffect(() => {
    api.get('/executions/stats').then((r) => setStats(r.data)).catch(() => {})
    api.get('/executions?size=5').then((r) => setRecent(r.data.items)).catch(() => {})
  }, [])

  const tiles = stats && [
    ['Workflows', stats.workflows], ['Executions', stats.executions], ['Succeeded', stats.success],
    ['Failed', stats.failed], ['Running', stats.running], ['Awaiting approval', stats.waitingApproval]
  ]

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold text-white">Dashboard</h1>
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-3 xl:grid-cols-6">
        {(tiles || []).map(([label, value]) => (
          <div key={label} className="card">
            <div className="text-3xl font-bold text-white">{value}</div>
            <div className="text-sm text-slate-400">{label}</div>
          </div>
        ))}
      </div>
      <div className="card">
        <div className="mb-3 flex items-center justify-between">
          <h2 className="font-semibold text-white">Recent executions</h2>
          <Link to="/executions" className="text-sm text-brand-400">View all</Link>
        </div>
        {recent.length === 0 && <p className="text-sm text-slate-400">No executions yet. Create a workflow and run it.</p>}
        <div className="divide-y divide-white/5">
          {recent.map((e) => (
            <Link key={e.id} to={`/executions/${e.id}`} className="flex items-center justify-between py-2 hover:text-white">
              <span>{e.workflowName}</span><StatusBadge status={e.status} />
            </Link>
          ))}
        </div>
      </div>
    </div>
  )
}
