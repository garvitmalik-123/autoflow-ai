import { STATUS_STYLE } from '../lib/nodeTypes'

export default function StatusBadge({ status }) {
  return (
    <span className={`rounded-full px-2.5 py-0.5 text-xs font-medium ${STATUS_STYLE[status] || ''}`}>
      {status?.replace('_', ' ')}
    </span>
  )
}
