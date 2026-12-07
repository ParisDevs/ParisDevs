/* Valor e data usam o locale atual (pt-BR ou en-US). Moeda permanece BRL. */

let locale = 'pt-BR'
let moneyFmt = makeMoney(locale)
let numberFmt = makeNumber(locale)

function makeMoney(loc) {
  return new Intl.NumberFormat(loc, {
    style: 'currency',
    currency: 'BRL',
    minimumFractionDigits: 2,
  })
}

function makeNumber(loc) {
  return new Intl.NumberFormat(loc, { maximumFractionDigits: 0 })
}

export function setFormatLocale(lang) {
  locale = lang === 'en' ? 'en-US' : 'pt-BR'
  moneyFmt = makeMoney(locale)
  numberFmt = makeNumber(locale)
}

try {
  if (typeof localStorage !== 'undefined' && localStorage.getItem('pd.lang') === 'en') {
    setFormatLocale('en')
  }
} catch {
  /* noop */
}

export function getFormatLocale() {
  return locale
}

export const money = (value) => moneyFmt.format(value)

export const moneyShort = (value) => {
  const abs = Math.abs(value)
  const en = locale.startsWith('en')
  if (abs >= 1_000_000) {
    const n = (value / 1_000_000).toFixed(1)
    return en ? `R$ ${n}m` : `R$ ${n.replace('.', ',')} mi`
  }
  if (abs >= 1_000) {
    const rounded = Math.round(value / 1000)
    return en ? `R$ ${numberFmt.format(rounded)}k` : `R$ ${numberFmt.format(rounded)} mil`
  }
  return money(value)
}

export const number = (value) => numberFmt.format(value)

export const percent = (value, digits = 1) => {
  const raw = value.toFixed(digits)
  return `${locale.startsWith('en') ? raw : raw.replace('.', ',')}%`
}

export const signedPercent = (value, digits = 1) =>
  `${value > 0 ? '+' : ''}${percent(value, digits)}`

export const date = (iso) => {
  const [y, m, d] = iso.slice(0, 10).split('-')
  return locale.startsWith('en') ? `${m}/${d}/${y}` : `${d}/${m}/${y}`
}

export const dateShort = (iso) => {
  const [, m, d] = iso.slice(0, 10).split('-')
  return locale.startsWith('en') ? `${m}/${d}` : `${d}/${m}`
}

export const dateTime = (iso) => {
  const time = iso.slice(11, 16)
  return time ? `${date(iso)} ${time}` : date(iso)
}

export const dateTimeMark = (iso) => {
  const time = iso.slice(11, 16)
  return time ? `${date(iso)} • ${time}` : date(iso)
}

export const weekdayLong = (iso) => {
  const [y, m, d] = String(iso ?? '').slice(0, 10).split('-').map(Number)
  if (!y || !m || !d) return ''
  const label = new Date(y, m - 1, d).toLocaleDateString(locale, { weekday: 'long' })
  return label ? `${label.charAt(0).toUpperCase()}${label.slice(1)}` : ''
}

const MONTHS_PT = [
  'janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho',
  'julho', 'agosto', 'setembro', 'outubro', 'novembro', 'dezembro',
]
const MONTHS_EN = [
  'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December',
]
const MONTHS_SHORT_PT = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez']
const MONTHS_SHORT_EN = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec']

/** '2026-09' -> 'setembro de 2026' / 'September 2026' */
export const monthLong = (ym) => {
  const [y, m] = ym.split('-')
  const idx = Number(m) - 1
  if (locale.startsWith('en')) return `${MONTHS_EN[idx]} ${y}`
  return `${MONTHS_PT[idx]} de ${y}`
}

/** '2026-09' -> 'set/26' / 'Sep/26' */
export const month = (ym) => {
  const [y, m] = ym.split('-')
  const names = locale.startsWith('en') ? MONTHS_SHORT_EN : MONTHS_SHORT_PT
  return `${names[Number(m) - 1]}/${y.slice(2)}`
}

export const cnpj = (digits) => digits

export const initials = (name) =>
  name
    .split(' ')
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() ?? '')
    .join('')
