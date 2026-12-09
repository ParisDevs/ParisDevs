import { ChevronDown } from 'lucide-react'
import { cn } from '@/lib/cn'
import { useI18n } from '@/lib/i18n'

export function LanguageSelect({ variant = 'app', className }) {
  const { lang, setLang, t } = useI18n()
  const auth = variant === 'auth'
  const field = variant === 'field'

  if (variant === 'icon') {
    const next = lang === 'en' ? 'pt' : 'en'
    return (
      <button
        type="button"
        className={cn(
          'inline-flex h-[34px] w-[34px] items-center justify-center rounded-[6px] text-[11px] font-semibold tracking-wide text-texto-secundario hover:bg-superficie-2',
          className,
        )}
        onClick={() => setLang(next)}
        title={t.language}
        aria-label={t.language}
      >
        {lang === 'en' ? 'EN' : 'PT'}
      </button>
    )
  }

  const select = (
    <span className={cn('relative', field ? 'block' : 'inline-flex', !field && className)}>
      <select
        value={lang}
        aria-label={t.language}
        className={cn(
          'appearance-none outline-none',
          auth &&
            'h-9 min-w-[11.5rem] rounded-[8px] border border-white/20 bg-menu-hover py-0 pr-8 pl-3 text-[13px] text-white',
          variant === 'app' &&
            'h-9 min-w-[9.5rem] max-w-[11.5rem] rounded-[8px] border border-borda-forte bg-superficie py-0 pr-8 pl-3 text-[13px] leading-9 text-texto',
          field &&
            'h-10 w-full rounded-[8px] border border-borda-forte bg-superficie px-3 pr-8 text-[14px] text-texto',
        )}
        style={auth ? { colorScheme: 'dark' } : undefined}
        onChange={(e) => setLang(e.target.value)}
      >
        <option value="pt">{t.languagePt}</option>
        <option value="en">{t.languageEn}</option>
      </select>
      <ChevronDown
        size={14}
        className={cn(
          'pointer-events-none absolute top-1/2 right-2.5 -translate-y-1/2',
          auth ? 'text-white/70' : 'text-faint',
        )}
      />
    </span>
  )

  if (variant === 'app') return select

  if (field) {
    return (
      <label className={cn('block', className)}>
        <span className="t-label mb-1.5 block">{t.language}</span>
        {select}
      </label>
    )
  }

  return (
    <label className={cn('flex items-center gap-2', className)}>
      <span className={auth ? 't-apoio text-white/60' : 't-apoio text-texto-secundario'}>{t.language}</span>
      {select}
    </label>
  )
}
