import { auth } from '@/lib/i18n/auth'
import { landing } from '@/lib/i18n/landing'
import { pages } from '@/lib/i18n/pages'
import { shell } from '@/lib/i18n/shell'

const KEY = 'pd.lang'

export const dictionaries = {
  pt: { ...auth.pt, landing: landing.pt, shell: shell.pt, pages: pages.pt },
  en: { ...auth.en, landing: landing.en, shell: shell.en, pages: pages.en },
}

export function loadLang() {
  try {
    const stored = localStorage.getItem(KEY)
    if (stored === 'en' || stored === 'pt') return stored
  } catch {
    /* noop */
  }
  return 'pt'
}

export function saveLang(lang) {
  try {
    localStorage.setItem(KEY, lang)
  } catch {
    /* noop */
  }
}

export function htmlLang(lang) {
  return lang === 'en' ? 'en' : 'pt-BR'
}

export function interpolate(template, vars) {
  if (template == null) return ''
  if (!vars) return String(template)
  return String(template).replace(/\{(\w+)\}/g, (_, key) => (vars[key] == null ? '' : String(vars[key])))
}

export const copy = dictionaries

export function cargoI18n(t, cargo) {
  if (cargo === 'ADMINISTRADOR') return t.shell.cargoAdmin
  if (cargo === 'CONTADOR') return t.shell.cargoContador
  if (cargo === 'FINANCEIRO') return t.shell.cargoFinanceiro
  if (cargo === 'GERENTE') return t.shell.cargoGerente
  return cargo || '—'
}
