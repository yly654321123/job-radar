export const STAGE_LABELS = {
  TO_APPLY: '待投递',
  APPLIED: '已投递',
  WRITTEN_TEST: '笔试',
  INTERVIEW: '面试',
  OFFER: 'Offer',
  REJECTED: '未通过',
  WITHDRAWN: '已放弃'
}

export const PIPELINE = ['TO_APPLY', 'APPLIED', 'WRITTEN_TEST', 'INTERVIEW', 'OFFER']
export const TERMINAL = ['REJECTED', 'WITHDRAWN']

export const CATEGORY_LABELS = {
  SKILL: '技能',
  EXPERIENCE: '经验',
  EDUCATION: '学历',
  CERTIFICATE: '证书',
  SOFT: '软素质',
  OTHER: '其他'
}

export const QUESTION_TYPE_LABELS = {
  GAP: '补短板',
  TECH: '专业技能',
  PROJECT: '项目深挖',
  BEHAVIOR: '行为面试'
}

export const MASTERY_LABELS = {
  NEW: '未准备',
  READY: '已掌握',
  WEAK: '需加强'
}

export function stageLabel(s) {
  return STAGE_LABELS[s] || s || '—'
}

export function stageTone(s) {
  return {
    TO_APPLY: 'tone-sand',
    APPLIED: 'tone-blue',
    WRITTEN_TEST: 'tone-violet',
    INTERVIEW: 'tone-amber',
    OFFER: 'tone-green',
    REJECTED: 'tone-red',
    WITHDRAWN: 'tone-gray'
  }[s] || 'tone-gray'
}

export function parseTime(s) {
  if (!s) return null
  if (s instanceof Date) return s
  const d = new Date(String(s).replace(' ', 'T'))
  return isNaN(d.getTime()) ? null : d
}

const pad = (n) => String(n).padStart(2, '0')

export function fmtDate(s) {
  const d = parseTime(s)
  if (!d) return '—'
  return `${d.getFullYear()}.${pad(d.getMonth() + 1)}.${pad(d.getDate())}`
}

export function fmtShortDate(s) {
  const d = parseTime(s)
  if (!d) return '—'
  return `${pad(d.getMonth() + 1)}月${pad(d.getDate())}日`
}

export function fmtDateTime(s) {
  const d = parseTime(s)
  if (!d) return '—'
  return `${pad(d.getMonth() + 1)}月${pad(d.getDate())}日 ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

export function fmtTime(s) {
  const d = parseTime(s)
  if (!d) return '—'
  return `${pad(d.getHours())}:${pad(d.getMinutes())}`
}

export function dayParts(s) {
  const d = parseTime(s)
  if (!d) return { day: '--', month: '--', weekday: '' }
  const wd = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()]
  return { day: pad(d.getDate()), month: `${d.getMonth() + 1}月`, weekday: wd }
}

export function relativeDay(s) {
  const d = parseTime(s)
  if (!d) return ''
  const today = new Date()
  const a = new Date(today.getFullYear(), today.getMonth(), today.getDate())
  const b = new Date(d.getFullYear(), d.getMonth(), d.getDate())
  const diff = Math.round((b - a) / 86400000)
  if (diff === 0) return '今天'
  if (diff === 1) return '明天'
  if (diff === 2) return '后天'
  if (diff === -1) return '昨天'
  if (diff < 0) return `已过 ${Math.abs(diff)} 天`
  return `${diff} 天后`
}

export function salaryText(min, max) {
  if (!min && !max) return '薪资面议'
  if (min && max) return `${min}-${max} 元/月`
  return `${min || max} 元/月起`
}

export function scoreTone(score) {
  if (score == null) return 'score-none'
  if (score >= 80) return 'score-high'
  if (score >= 65) return 'score-mid'
  if (score >= 45) return 'score-low'
  return 'score-bad'
}

export function scoreLabel(score) {
  if (score == null) return '未分析'
  if (score >= 80) return '匹配度很高'
  if (score >= 65) return '值得推进'
  if (score >= 45) return '存在差距'
  return '差距较大'
}

export function matchLabel(level) {
  return { MATCH: '匹配', PARTIAL: '部分匹配', GAP: '缺口' }[level] || level
}

export function matchTone(level) {
  return { MATCH: 'match', PARTIAL: 'partial', GAP: 'gap' }[level] || 'gap'
}

export function engineLabel(engine) {
  return engine === 'AI' ? 'AI 语义匹配' : '本地规则引擎'
}

export function toApiDateTime(date) {
  if (!date) return null
  const d = date instanceof Date ? date : parseTime(date)
  if (!d) return null
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}:00`
}

export function fileSizeText(bytes) {
  if (!bytes) return ''
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(0)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}
