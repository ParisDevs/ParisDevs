
import { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { Building2 } from 'lucide-react'
import { Banner, Button, Card, Field, Input } from '@/views/ui'
import { useI18n } from '@/lib/i18n'
import { useAppViewModel } from '@/viewmodels/AppViewModel'
import { useLoginViewModel } from '@/viewmodels/auth/useLoginViewModel'
import { useRecoverViewModel } from '@/viewmodels/auth/useRecoverViewModel'

function AuthCard({
  kicker,
  title,
  subtitle,
  children,
}




) {
  return (
    <Card className="p-6 md:p-7">
      {kicker ? <p className="t-kicker mb-2">{kicker}</p> : null}
      <h1 className="t-h2">{title}</h1>
      {subtitle ? (
        <p className="t-body mt-2 mb-4 text-texto-secundario">
          {subtitle}
        </p>
      ) : (
        <div className="mb-4" />
      )}
      {children}
    </Card>
  )
}

export function LoginPage() {
  const {
    t,
    email,
    password,
    stay,
    error,
    loading,
    info,
    onEmailChange,
    onPasswordChange,
    setStay,
    submit,
    goSso,
  } = useLoginViewModel()

  return (
    <AuthCard
      kicker={t.loginKicker}
      title={t.loginTitle}
      subtitle={t.loginSubtitle}
    >
      {info ? (
        <Banner className="mb-4" tone="info">
          {info}
        </Banner>
      ) : null}

      <Button
        type="button"
        variant="secondary"
        className="w-full"
        onClick={goSso}
      >
        <Building2 size={16} />
        {t.sso}
      </Button>

      <p className="t-apoio mt-2 text-center text-faint">
        {t.ssoHint}
      </p>

      <div className="my-4 flex items-center gap-3">
        <span className="h-px flex-1 bg-borda" />
        <span className="t-apoio text-faint">{t.orLocal}</span>
        <span className="h-px flex-1 bg-borda" />
      </div>

      <form onSubmit={submit} className="space-y-3" noValidate>
        <Field
          label={t.user}
          error={error && !email.trim() ? error : undefined}
        >
          <Input
            type="text"
            value={email}
            onChange={(e) => onEmailChange(e.target.value)}
            autoComplete="username"
            autoCapitalize="none"
            spellCheck={false}
          />
        </Field>

        <Field
          label={t.password}
          error={error && email.trim() && !password ? error : undefined}
        >
          <Input
            type="password"
            value={password}
            onChange={(e) => onPasswordChange(e.target.value)}
            autoComplete="current-password"
          />
        </Field>

        {error ? (
          <p className="t-body text-erro">{error}</p>
        ) : null}

        <div className="flex flex-wrap items-center justify-between gap-3">
          <label className="t-body flex items-center gap-2">
            <input
              type="checkbox"
              checked={stay}
              onChange={(e) => setStay(e.target.checked)}
            />
            {t.stay}
          </label>

          <Button type="submit" disabled={loading}>
            {loading ? t.entering : t.enter}
          </Button>
        </div>

        <div className="flex flex-wrap gap-x-4 gap-y-1 pt-1">
          <Link className="t-label" to="/recuperar-senha">
            {t.forgot}
          </Link>

          <Link
            className="t-label"
            to="/recuperar-senha?acao=atualizar"
          >
            {t.update}
          </Link>

          <Link className="t-label" to="/">
            {t.presentation}
          </Link>
        </div>
      </form>
    </AuthCard>
  )
}

export function RecoverPage() {
  const { t, update, email, error, ok, loading, onEmailChange, submit } = useRecoverViewModel()

  return (
    <AuthCard
      kicker={t.loginKicker}
      title={update ? t.updateTitle : t.recoverTitle}
      subtitle={t.recoverHint}
    >
      <form onSubmit={submit} className="space-y-4">
        <Field label={t.user} error={error || undefined}>
          <Input
            type="text"
            value={email}
            onChange={(e) => onEmailChange(e.target.value)}
            autoComplete="username"
            autoCapitalize="none"
            spellCheck={false}
          />
        </Field>

        {ok ? <Banner tone="success">{ok}</Banner> : null}

        <Button
          type="submit"
          className="w-full"
          disabled={loading}
        >
          {loading ? t.sending : t.sendCode}
        </Button>

        <Link className="t-label block" to="/login">
          {t.backLogin}
        </Link>
      </form>
    </AuthCard>
  )
}

export function MfaPage() {
  const { t } = useI18n()
  const { session } = useAppViewModel()
  const navigate = useNavigate()
  const [params] = useSearchParams()

  const [code, setCode] = useState('')
  const [error, setError] = useState('')
  const [info, setInfo] = useState('')
  const [remember, setRemember] = useState(false)

  function submit(e) {
    e.preventDefault()

    if (code.replace(/\D/g, '').length !== 6) {
      setError(t.codeInvalid)
      return
    }

    if (params.get('origem') === 'senha') {
      navigate('/senha-alterada')
      return
    }

    navigate(session?.firstAccess ? '/authenticator' : '/contexto')
  }

  return (
    <AuthCard
      kicker={t.verification}
      title={t.mfaTitle}
      subtitle={t.mfaSubtitle}
    >
      <form onSubmit={submit} className="space-y-4">
        <Field label={t.code} error={error || undefined}>
          <Input
            inputMode="numeric"
            maxLength={6}
            value={code}
            onChange={(e) => {
              setCode(e.target.value)
              setError('')
            }}
          />
        </Field>

        <label className="t-body flex items-center gap-2">
          <input
            type="checkbox"
            checked={remember}
            onChange={(e) => setRemember(e.target.checked)}
          />
          {t.rememberDevice}
        </label>

        {info ? <Banner tone="info">{info}</Banner> : null}

        <Button type="submit" className="w-full">
          {t.confirm}
        </Button>

        <div className="flex justify-between">
          <button
            type="button"
            className="t-label"
            onClick={() => setInfo(t.codeSentInbox)}
          >
            {t.resendCode}
          </button>

          <button
            type="button"
            className="t-label"
            onClick={() => setInfo(t.useAuthenticator)}
          >
            {t.switchMethod}
          </button>
        </div>
      </form>
    </AuthCard>
  )
}

export function AuthenticatorPage() {
  const { t } = useI18n()
  const navigate = useNavigate()

  const [code, setCode] = useState('')
  const [error, setError] = useState('')

  return (
    <AuthCard
      kicker={t.verification}
      title={t.authenticatorTitle}
      subtitle={t.authenticatorSubtitle}
    >
      <div className="mb-4 flex h-40 items-center justify-center rounded-[8px] border border-borda bg-destaque t-apoio">
        {t.demoQr}
      </div>

      <p className="t-apoio mb-4">
        {t.manualKey}
      </p>

      <form
        className="space-y-4"
        onSubmit={(e) => {
          e.preventDefault()

          if (code.length !== 6) {
            setError(t.codeInvalid)
            return
          }

          navigate('/contexto')
        }}
      >
        <Field label={t.code} error={error || undefined}>
          <Input
            inputMode="numeric"
            maxLength={6}
            value={code}
            onChange={(e) => {
              setCode(e.target.value)
              setError('')
            }}
          />
        </Field>

        <Button type="submit" className="w-full">
          {t.confirmDevice}
        </Button>
      </form>
    </AuthCard>
  )
}

export function SsoPage() {
  const { t } = useI18n()

  return (
    <AuthCard
      kicker={t.loginKicker}
      title={t.ssoTitle}
      subtitle={t.ssoSubtitle}
    >
      <Banner tone="info" className="mb-4">
        {t.ssoBanner}
      </Banner>

      <Link to="/login">
        <Button type="button" className="w-full">
          {t.ssoContinueDemo}
        </Button>
      </Link>
    </AuthCard>
  )
}

export function PasswordChangedPage() {
  const { t } = useI18n()
  return (
    <AuthCard
      kicker={t.loginKicker}
      title={t.passwordChangedTitle}
      subtitle={t.passwordChangedSubtitle}
    >
      <Banner tone="info">
        {t.passwordChangedOk}
      </Banner>

      <Link to="/login" className="mt-6 block">
        <Button className="w-full">{t.enter}</Button>
      </Link>
    </AuthCard>
  )
}

export function SessionExpiredPage() {
  const { t } = useI18n()
  return (
    <AuthCard
      kicker={t.loginKicker}
      title={t.sessionExpiredTitle}
      subtitle={t.sessionExpiredSubtitle}
    >
      <Link to="/login?motivo=expirada">
        <Button className="w-full">{t.enter}</Button>
      </Link>
    </AuthCard>
  )
}
