import { useCallback, useEffect, useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { Client } from '@stomp/stompjs'
import { Check, X } from 'lucide-react'
import api, { WS_URL, errorMessage } from '../api/client'
import StatusBadge from '../components/StatusBadge'

const LEVEL = { INFO: 'text-slate-300', WARN: 'text-amber-300', ERROR: 'text-red-400' }

export default function ExecutionDetail() {
  const { id } = useParams()
  const [exec, setExec] = useState(null)
  const [logs, setLogs] = useState([])
  const [comment, setComment] = useState('')
  const [error, setError] = useState('')
  const [live, setLive] = useState(false)
  const endRef = useRef(null)

  const refresh = useCallback(() => api.get(`/executions/${id}`).then((r) => setExec(r.data)).catch((e) => setError(errorMessage(e))), [id])

  useEffect(() => {
    refresh()
    api.get(`/executions/${id}/logs`).then((r) => setLogs(r.data)).catch(() => {})

    const client = new Client({
      brokerURL: WS_URL,
      connectHeaders: { Authorization: `Bearer ${localStorage.getItem('token')}` },
      reconnectDelay: 4000,
      onConnect: () => {
        setLive(true)
        client.subscribe(`/topic/executions/${id}`, (msg) => {
          const ev = JSON.parse(msg.body)
          if (ev.type === 'LOG') setLogs((prev) => (prev.some((l) => l.id === ev.logId) ? prev : [...prev, { id: ev.logId, nodeId: ev.nodeId, level: ev.level, message: ev.message, timestamp: ev.timestamp }]))
          else refresh()
        })
      },
      onWebSocketClose: () => setLive(false)
    })
    client.activate()
    return () => { client.deactivate() }
  }, [id, refresh])

  useEffect(() => { endRef.current?.scrollIntoView({ behavior: 'smooth' }) }, [logs])

  const decide = async (kind) => {
    try { await api.post(`/executions/${id}/${kind}`, { comment }); setComment(''); refresh() } catch (e) { setError(errorMessage(e)) }
  }

  if (!exec) return <p className="text-slate-400">{error || 'Loading...'}</p>
  const labels = Object.fromEntries(exec.nodes.map((n) => [n.id, n.label]))

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="text-2xl font-bold text-white">{exec.workflowName}</h1>
        <StatusBadge status={exec.status} />
        <span className={`text-xs ${live ? 'text-emerald-400' : 'text-slate-500'}`}>{live ? '● live' : '○ offline'}</span>
      </div>
      {error && <div className="rounded-lg bg-red-500/10 p-2 text-sm text-red-300">{error}</div>}
      {exec.error && <div className="rounded-lg bg-red-500/10 p-3 text-sm text-red-300">{exec.error}</div>}

      {exec.status === 'WAITING_APPROVAL' && (
        <div className="card border-amber-500/40">
          <div className="mb-2 font-semibold text-amber-300">Approval required</div>
          <p className="mb-3 whitespace-pre-wrap text-sm">{exec.approvalMessage}</p>
          <div className="flex flex-wrap gap-2">
            <input className="input max-w-sm" placeholder="Comment (optional)" value={comment} onChange={(e) => setComment(e.target.value)} />
            <button className="btn-primary bg-emerald-600 hover:bg-emerald-500" onClick={() => decide('approve')}><Check size={16} /> Approve</button>
            <button className="btn-danger" onClick={() => decide('reject')}><X size={16} /> Reject</button>
          </div>
        </div>
      )}

      <div className="grid gap-4 lg:grid-cols-2">
        <div className="card">
          <h2 className="mb-2 font-semibold text-white">Live logs</h2>
          <div className="h-96 overflow-y-auto rounded-lg bg-navy-950 p-3 font-mono text-xs">
            {logs.map((l) => (
              <div key={l.id} className={LEVEL[l.level]}>
                <span className="text-slate-500">{new Date(l.timestamp).toLocaleTimeString()} </span>
                {l.nodeId && <span className="text-brand-400">[{labels[l.nodeId] || l.nodeId}] </span>}
                {l.message}
              </div>
            ))}
            <div ref={endRef} />
          </div>
        </div>
        <div className="card">
          <h2 className="mb-2 font-semibold text-white">Node outputs</h2>
          <div className="h-96 space-y-3 overflow-y-auto text-xs">
            {Object.entries(exec.nodeOutputs).map(([nid, out]) => (
              <div key={nid}>
                <div className="mb-1 font-semibold text-brand-400">{labels[nid] || nid}</div>
                <pre className="overflow-x-auto whitespace-pre-wrap rounded-lg bg-navy-950 p-2">{JSON.stringify(out, null, 2)}</pre>
              </div>
            ))}
            {Object.keys(exec.nodeOutputs).length === 0 && <p className="text-slate-400">No output yet.</p>}
          </div>
        </div>
      </div>
    </div>
  )
}
