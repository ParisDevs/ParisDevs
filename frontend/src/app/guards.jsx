import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { AppShell } from '@/views/layouts/AppShell'
import { canAccess } from '@/models/domain/configuracao'
import { useI18n } from '@/lib/i18n'
import { useAppViewModel } from '@/viewmodels/AppViewModel'
import { Empty } from '@/views/ui'
import { RouteErrorBoundary } from './RouteErrorBoundary'

export function ProtectedRoute() {
  const { usuario, token } = useAppViewModel()
  if (!usuario || !token) return <Navigate to="/login" replace />
  return <AppShell />
}

export function AuthedOutlet() {
  const location = useLocation()
  return (
    <RouteErrorBoundary resetKey={location.pathname}>
      <Outlet />
    </RouteErrorBoundary>
  )
}

export function RequireAccess({ accessKey, min = 'view', children }) {
  const { usuario } = useAppViewModel()
  const { t } = useI18n()
  if (!canAccess(usuario?.cargo, accessKey, min)) {
    return <Empty>{t.pages.noPermission}</Empty>
  }
  return children
}
