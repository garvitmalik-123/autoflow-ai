import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Plus, Trash2, Sparkles } from 'lucide-react'
import api, { errorMessage } from '../api/client'

export default function Workflows() {
  const [items, setItems] = useState([])
  const [prompt, setPrompt] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const navigate = useNavigate()

  const load = () => api.get('/workflows').then((r) => setItems(r.data)).catch((e) => setError(errorMessage(e)))
  useEffect(() => { load() }, [])

  const generate = async (e) => {
    e.preventDefault()
    setBusy(true); setError('')
    try {
      const { data } = await api.post('/ai/generate-workflow', { prompt })
      navigate('/workflows/new', { state: { draft: data.workflow } })
    } catch (err) { setError(errorMessage(err)) } finally { setBusy(false) }
  }

  const remove = async (id) => {
    if (!confirm('Delete this workflow?')) return
    await api.delete(`/workflows/${id}`)
    load()
  }

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-bold text-white">Workflows</h1>
        <Link to="/workflows/new" className="btn-primary"><Plus size={16} /> New workflow</Link>
      </div>

      <form onSubmit={generate} className="card flex flex-col gap-3 md:flex-row">
        <div className="flex flex-1 items-center gap-2">
          <Sparkles className="text-brand-400" size={18} />
          <input className="input" placeholder='Describe a workflow, e.g. "Summarize incoming customer feedback and generate a reply."'
            value={prompt} onChange={(e) => setPrompt(e.target.value)} minLength={5} maxLength={1000} required />
        </div>
        <button className="btn-primary justify-center" disabled={busy}>{busy ? 'Generating (can take a minute)...' : 'Generate with AI'}</button>
      </form>
      {error && <div className="rounded-lg bg-red-500/10 p-3 text-sm text-red-300">{error}</div>}

      <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
        {items.map((w) => (
          <div key={w.id} className="card">
            <div className="flex items-start justify-between">
              <Link to={`/workflows/${w.id}`} className="text-lg font-semibold text-white hover:text-brand-400">{w.name}</Link>
              <button onClick={() => remove(w.id)} className="text-slate-500 hover:text-red-400"><Trash2 size={16} /></button>
            </div>
            <p className="mt-1 line-clamp-2 text-sm text-slate-400">{w.description || 'No description'}</p>
            <div className="mt-3 flex gap-2 text-xs text-slate-400">
              <span>{w.nodes.length} nodes</span>
              <span className={w.active ? 'text-emerald-400' : ''}>{w.active ? 'Active' : 'Inactive'}</span>
            </div>
          </div>
        ))}
        {items.length === 0 && <p className="text-slate-400">No workflows yet.</p>}
      </div>
    </div>
  )
}
