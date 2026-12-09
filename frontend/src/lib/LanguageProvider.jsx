import { createContext, useContext, useEffect, useMemo, useState } from 'react'
import { setFormatLocale } from '@/lib/format'
import { dictionaries, htmlLang, loadLang, saveLang } from '@/lib/i18n-core'

const I18nContext = createContext(null)

function applyDocumentLang(lang) {
  document.documentElement.lang = htmlLang(lang)
  setFormatLocale(lang)
}

export function LanguageProvider({ children }) {
  const [lang, setLangState] = useState(loadLang)

  useEffect(() => {
    applyDocumentLang(lang)
  }, [lang])

  function setLang(next) {
    const value = next === 'en' ? 'en' : 'pt'
    saveLang(value)
    setLangState(value)
    applyDocumentLang(value)
  }

  const t = useMemo(() => dictionaries[lang] || dictionaries.pt, [lang])
  const value = useMemo(() => ({ lang, setLang, t }), [lang, t])

  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>
}

export function useI18n() {
  const ctx = useContext(I18nContext)
  if (!ctx) throw new Error('useI18n precisa do LanguageProvider')
  return ctx
}

export function useAuthCopy() {
  return useI18n()
}
