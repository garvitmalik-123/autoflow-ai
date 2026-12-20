import { useCallback, useEffect, useMemo, useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'
import {
  ReactFlow, ReactFlowProvider, Background, Controls, MiniMap, Handle, Position,
  addEdge, useEdgesState, useNodesState, useReactFlow
} from '@xyflow/react'
import '@xyflow/react/dist/style.css'
import { Play, Save, CheckCircle2, Trash2, Copy } from 'lucide-react'
import api, { API_URL, errorMessage } from '../api/client'
import { NODE_TYPES } from '../lib/nodeTypes'

function FlowNode({ data, selected }) {
  const meta = NODE_TYPES[data.type]
  return (
    <div className={`min-w-[170px] rounded-xl border bg-navy-800 px-3 py-2 shadow-lg ${selected ? 'border-brand-400' : 'border-white/10'}`}>
      {data.type.endsWith('TRIGGER') ? null : <Handle type="target" position={Position.Left} />}
      <div className="flex items-center gap-2">
        <span className="h-2.5 w-2.5 rounded-full" style={{ background: meta.color }} />
        <div>
          <div className="text-sm font-medium text-white">{data.label}</div>
          <div className="text-[10px] uppercase tracking-wide text-slate-400">{meta.label}</div>
        </div>
      </div>
      {data.type === 'CONDITION' ? (
        <>
          <Handle type="source" id="true" position={Position.Right} style={{ top: '30%', background: '#22c55e' }} />
          <Handle type="source" id="false" position={Position.Right} style={{ top: '70%', background: '#ef4444' }} />
        </>
      ) : <Handle type="source" position={Position.Right} />}
    </div>
  )
}

const nodeTypes = { flowNode: FlowNode }

const toFlowNode = (n) => ({
  id: n.id, type: 'flowNode', position: n.position || { x: 0, y: 0 },
  data: { type: n.type, label: n.label, config: n.config || {} }
})
const toFlowEdge = (e) => ({
  id: e.id, source: e.source, target: e.target, sourceHandle: e.sourceHandle || undefined,
  label: e.sourceHandle || undefined, animated: true
})

function EditorInner() {
  const { id } = useParams()
  const isNew = id === 'new'
  const navigate = useNavigate()
  const location = useLocation()
  const { screenToFlowPosition } = useReactFlow()

  const [nodes, setNodes, onNodesChange] = useNodesState([])
  const [edges, setEdges, onEdgesChange] = useEdgesState([])
  const [meta, setMeta] = useState({ name: 'Untitled workflow', description: '', active: false })
  const [webhookToken, setWebhookToken] = useState(null)
  const [selectedId, setSelectedId] = useState(null)
  const [configText, setConfigText] = useState('')
  const [configError, setConfigError] = useState('')
  const [message, setMessage] = useState(null)

  useEffect(() => {
    const draft = location.state?.draft
    if (isNew) {
      if (draft) {
        setMeta({ name: draft.name, description: draft.description || '', active: false })
        setNodes(draft.nodes.map(toFlowNode))
        setEdges(draft.edges.map(toFlowEdge))
        setMessage({ ok: true, text: 'AI draft loaded. Review it, then save.' })
      }
      return
    }
    api.get(`/workflows/${id}`).then(({ data }) => {
      setMeta({ name: data.name, description: data.description || '', active: data.active })
      setWebhookToken(data.webhookToken)
      setNodes(data.nodes.map(toFlowNode))
      setEdges(data.edges.map(toFlowEdge))
    }).catch((e) => setMessage({ ok: false, text: errorMessage(e) }))
  }, [id]) // eslint-disable-line

  const selected = useMemo(() => nodes.find((n) => n.id === selectedId), [nodes, selectedId])
  useEffect(() => {
    if (selected) { setConfigText(JSON.stringify(selected.data.config, null, 2)); setConfigError('') }
  }, [selectedId]) // eslint-disable-line

  const onConnect = useCallback((c) => {
    const src = nodes.find((n) => n.id === c.source)
    const handle = src?.data.type === 'CONDITION' ? c.sourceHandle : undefined
    setEdges((eds) => addEdge({ ...c, id: `e-${c.source}-${c.target}-${handle || 'x'}`, sourceHandle: handle, label: handle, animated: true }, eds))
  }, [nodes, setEdges])

  const onDrop = (event) => {
    event.preventDefault()
    const type = event.dataTransfer.getData('application/autoflow')
    if (!type) return
    const position = screenToFlowPosition({ x: event.clientX, y: event.clientY })
    const nid = `n${Date.now().toString(36)}`
    setNodes((ns) => ns.concat({
      id: nid, type: 'flowNode', position,
      data: { type, label: NODE_TYPES[type].label, config: structuredClone(NODE_TYPES[type].config) }
    }))
  }

  const updateSelected = (patch) =>
    setNodes((ns) => ns.map((n) => (n.id === selectedId ? { ...n, data: { ...n.data, ...patch } } : n)))

  const onConfigChange = (text) => {
    setConfigText(text)
    try { updateSelected({ config: JSON.parse(text) }); setConfigError('') } catch { setConfigError('Invalid JSON') }
  }

  const deleteSelected = () => {
    setNodes((ns) => ns.filter((n) => n.id !== selectedId))
    setEdges((es) => es.filter((e) => e.source !== selectedId && e.target !== selectedId))
    setSelectedId(null)
  }

  const payload = () => ({
    name: meta.name, description: meta.description, active: meta.active,
    nodes: nodes.map((n) => ({ id: n.id, type: n.data.type, label: n.data.label, config: n.data.config, position: n.position })),
    edges: edges.map((e) => ({ id: e.id, source: e.source, target: e.target, sourceHandle: e.sourceHandle || null }))
  })

  const validate = async () => {
    try {
      const { data } = await api.post('/workflows/validate', payload())
      setMessage(data.valid ? { ok: true, text: 'Workflow is valid' } : { ok: false, text: data.errors.join(' | ') })
    } catch (e) { setMessage({ ok: false, text: errorMessage(e) }) }
  }

  const save = async () => {
    if (configError) return setMessage({ ok: false, text: 'Fix the JSON config first' })
    try {
      if (isNew) {
        const { data } = await api.post('/workflows', payload())
        navigate(`/workflows/${data.id}`, { replace: true })
      } else {
        const { data } = await api.put(`/workflows/${id}`, payload())
        setWebhookToken(data.webhookToken)
      }
      setMessage({ ok: true, text: 'Saved' })
    } catch (e) { setMessage({ ok: false, text: errorMessage(e) }) }
  }

  const run = async () => {
    try {
      const { data } = await api.post(`/workflows/${id}/execute`, { payload: {} })
      navigate(`/executions/${data.id}`)
    } catch (e) { setMessage({ ok: false, text: errorMessage(e) }) }
  }

  const grouped = Object.entries(NODE_TYPES).reduce((acc, [k, v]) => ((acc[v.group] ||= []).push([k, v]), acc), {})
  const webhookUrl = webhookToken ? `${API_URL}/api/webhooks/${webhookToken}` : null

  return (
    <div className="flex h-[calc(100vh-4rem)] flex-col gap-3">
      <div className="flex flex-wrap items-center gap-2">
        <input className="input max-w-xs" value={meta.name} onChange={(e) => setMeta({ ...meta, name: e.target.value })} />
        <input className="input max-w-sm" placeholder="Description" value={meta.description} onChange={(e) => setMeta({ ...meta, description: e.target.value })} />
        <label className="flex items-center gap-2 text-sm text-slate-300">
          <input type="checkbox" checked={meta.active} onChange={(e) => setMeta({ ...meta, active: e.target.checked })} /> Active
        </label>
        <div className="ml-auto flex gap-2">
          <button className="btn-ghost" onClick={validate}><CheckCircle2 size={16} /> Validate</button>
          <button className="btn-primary" onClick={save}><Save size={16} /> Save</button>
          <button className="btn-primary bg-emerald-600 hover:bg-emerald-500" onClick={run} disabled={isNew}><Play size={16} /> Run</button>
        </div>
      </div>
      {message && <div className={`rounded-lg p-2 text-sm ${message.ok ? 'bg-emerald-500/10 text-emerald-300' : 'bg-red-500/10 text-red-300'}`}>{message.text}</div>}
      {webhookUrl && (
        <div className="flex items-center gap-2 rounded-lg bg-white/5 p-2 text-xs text-slate-300">
          Webhook (POST, workflow must be active): <code className="truncate">{webhookUrl}</code>
          <button onClick={() => navigator.clipboard.writeText(webhookUrl)}><Copy size={14} /></button>
        </div>
      )}

      <div className="flex min-h-0 flex-1 gap-3">
        <aside className="hidden w-48 shrink-0 space-y-4 overflow-y-auto rounded-xl border border-white/10 bg-navy-900 p-3 md:block">
          {Object.entries(grouped).map(([group, items]) => (
            <div key={group}>
              <div className="mb-1 text-xs font-semibold uppercase text-slate-500">{group}</div>
              {items.map(([type, m]) => (
                <div key={type} draggable onDragStart={(e) => e.dataTransfer.setData('application/autoflow', type)}
                  className="mb-1 flex cursor-grab items-center gap-2 rounded-lg border border-white/10 bg-navy-800 px-2 py-1.5 text-sm hover:border-brand-500">
                  <span className="h-2 w-2 rounded-full" style={{ background: m.color }} /> {m.label}
                </div>
              ))}
            </div>
          ))}
        </aside>

        <div className="min-w-0 flex-1 overflow-hidden rounded-xl border border-white/10" onDrop={onDrop} onDragOver={(e) => e.preventDefault()}>
          <ReactFlow nodes={nodes} edges={edges} nodeTypes={nodeTypes} onNodesChange={onNodesChange} onEdgesChange={onEdgesChange}
            onConnect={onConnect} onNodeClick={(_, n) => setSelectedId(n.id)} onPaneClick={() => setSelectedId(null)}
            colorMode="dark" fitView deleteKeyCode={null}>
            <Background gap={20} color="#26306b" />
            <Controls />
            <MiniMap pannable zoomable />
          </ReactFlow>
        </div>

        {selected && (
          <aside className="hidden w-80 shrink-0 space-y-3 overflow-y-auto rounded-xl border border-white/10 bg-navy-900 p-3 lg:block">
            <div className="flex items-center justify-between">
              <div className="text-sm font-semibold text-white">{NODE_TYPES[selected.data.type].label}</div>
              <button className="text-slate-400 hover:text-red-400" onClick={deleteSelected}><Trash2 size={16} /></button>
            </div>
            <div className="text-xs text-slate-500">ID: {selected.id}</div>
            <input className="input" value={selected.data.label} onChange={(e) => updateSelected({ label: e.target.value })} />
            <div className="text-xs text-slate-400">Config (JSON). Use {'{{trigger.x}}'} or {'{{nodes.<id>.field}}'}.</div>
            <textarea className="input h-72 font-mono text-xs" value={configText} onChange={(e) => onConfigChange(e.target.value)} spellCheck={false} />
            {configError && <div className="text-xs text-red-400">{configError}</div>}
          </aside>
        )}
      </div>
    </div>
  )
}

export default function Editor() {
  return <ReactFlowProvider><EditorInner /></ReactFlowProvider>
}
