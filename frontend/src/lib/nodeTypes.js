export const NODE_TYPES = {
  MANUAL_TRIGGER: { label: 'Manual Trigger', group: 'Triggers', color: '#22c55e', config: {} },
  WEBHOOK_TRIGGER: { label: 'Webhook Trigger', group: 'Triggers', color: '#22c55e', config: {} },
  SCHEDULE_TRIGGER: { label: 'Schedule Trigger', group: 'Triggers', color: '#22c55e', config: { cron: '0 0 9 * * *' } },
  HTTP_REQUEST: { label: 'HTTP Request', group: 'Actions', color: '#38bdf8', config: { url: 'https://api.example.com/data', method: 'GET' } },
  EMAIL_DRAFT: { label: 'Email Draft', group: 'Actions', color: '#f59e0b', config: { to: 'user@example.com', subject: 'Subject', body: 'Hello' } },
  AI_TEXT: { label: 'AI Text', group: 'Actions', color: '#a78bfa', config: { prompt: 'Write a short reply to: {{trigger.message}}' } },
  AI_SUMMARIZE: { label: 'AI Summarize', group: 'Actions', color: '#a78bfa', config: { input: '{{trigger.message}}', style: 'paragraph', maxSentences: 3 } },
  TRANSFORM: { label: 'Transform', group: 'Actions', color: '#14b8a6', config: { mappings: { key: '{{trigger.value}}' } } },
  CONDITION: { label: 'If / Else', group: 'Logic', color: '#f472b6', config: { left: '{{trigger.value}}', operator: 'EQUALS', right: 'yes' } },
  APPROVAL: { label: 'Approval', group: 'Logic', color: '#fb923c', config: { message: 'Please approve to continue' } }
}

export const STATUS_STYLE = {
  PENDING: 'bg-slate-500/20 text-slate-300',
  RUNNING: 'bg-sky-500/20 text-sky-300',
  WAITING_APPROVAL: 'bg-amber-500/20 text-amber-300',
  SUCCESS: 'bg-emerald-500/20 text-emerald-300',
  FAILED: 'bg-red-500/20 text-red-300',
  REJECTED: 'bg-rose-500/20 text-rose-300'
}
