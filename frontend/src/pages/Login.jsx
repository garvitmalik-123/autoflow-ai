import { useState } from 'react'
import { Navigate, useNavigate } from 'react-router-dom'
import { Zap } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { errorMessage } from '../api/client'

export default function Login() {
  const { user, login, register } = useAuth()
  const navigate = useNavigate()
  const [mode, setMode] = useState('login')
  const [form, setForm] = useState({ name: '', email: '', password: '' })
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  if (user) return <Navigate to="/" replace />
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })

  const submit = async (e) => {
    e.preventDefault()
    setError(''); setBusy(true)
    try {
      if (mode === 'login') await login(form.email, form.password)
      else await register(form.name, form.email, form.password)
      navigate('/')
    } catch (err) { setError(errorMessage(err)) } finally { setBusy(false) }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-gradient-to-br from-navy-950 via-navy-900 to-brand-700/30 p-4">
      <form onSubmit={submit} className="card w-full max-w-sm space-y-4">
        <div className="flex items-center gap-2 text-xl font-bold text-white">
          <span className="rounded-lg bg-brand-600 p-1.5"><Zap size={20} /></span> AutoFlow AI
        </div>
        <p className="text-sm text-slate-400">{mode === 'login' ? 'Sign in to your workspace' : 'Create your account'}</p>
        {mode === 'register' && <input className="input" placeholder="Name" value={form.name} onChange={set('name')} required />}
        <input className="input" type="email" placeholder="Email" value={form.email} onChange={set('email')} required />
        <input className="input" type="password" placeholder="Password (min 8 chars)" minLength={8} value={form.password} onChange={set('password')} required />
        {error && <div className="rounded-lg bg-red-500/10 p-2 text-sm text-red-300">{error}</div>}
        <button className="btn-primary w-full justify-center" disabled={busy}>{busy ? 'Please wait...' : mode === 'login' ? 'Sign in' : 'Sign up'}</button>
        <button type="button" className="w-full text-center text-sm text-brand-400" onClick={() => setMode(mode === 'login' ? 'register' : 'login')}>
          {mode === 'login' ? "No account? Register" : 'Have an account? Sign in'}
        </button>
      </form>
    </div>
  )
}
