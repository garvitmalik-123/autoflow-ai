import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../api/client'
import StatusBadge from '../components/StatusBadge'

const STATUSES = ['', 'PENDING', 'RUNNING', 'WAITING_APPROVAL', 'SUCCESS', 'FAILED', 'REJECTED']

export default function Executions() {
  const [data, setData] = useState({ items: [], totalPages: 0 })
  const [status, setStatus] = useState('')
  const [page, setPage] = useState(0)

  useEffect(() => {
    const load = () => api.get('/executions', { params: { status: status || undefined, page, size: 15 } }).then((r) => setData(r.data)).catch(() => {})
    load()
    const t = setInterval(load, 5000)
    return () => clearInterval(t)
  }, [status, page])

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-bold text-white">Execution history</h1>
        <select className="input w-52" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0) }}>
          {STATUSES.map((s) => <option key={s} value={s}>{s || 'All statuses'}</option>)}
        </select>
      </div>
      <div className="card overflow-x-auto p-0">
        <table className="w-full text-left text-sm">
          <thead className="border-b border-white/10 text-slate-400">
            <tr><th className="p-3">Workflow</th><th>Trigger</th><th>Status</th><th>Started</th><th>Duration</th></tr>
          </thead>
          <tbody>
            {data.items.map((e) => (
              <tr key={e.id} className="border-b border-white/5 hover:bg-white/5">
                <td className="p-3"><Link to={`/executions/${e.id}`} className="text-brand-400">{e.workflowName}</Link></td>
                <td>{e.triggerType}</td>
                <td><StatusBadge status={e.status} /></td>
                <td>{new Date(e.createdAt).toLocaleString()}</td>
                <td>{e.startedAt && e.finishedAt ? `${((new Date(e.finishedAt) - new Date(e.startedAt)) / 1000).toFixed(1)}s` : '-'}</td>
              </tr>
            ))}
            {data.items.length === 0 && <tr><td className="p-4 text-slate-400" colSpan={5}>No executions found.</td></tr>}
          </tbody>
        </table>
      </div>
      <div className="flex items-center gap-2">
        <button className="btn-ghost" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
        <span className="text-sm text-slate-400">Page {page + 1} of {Math.max(1, data.totalPages)}</span>
        <button className="btn-ghost" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
      </div>
    </div>
  )
}
