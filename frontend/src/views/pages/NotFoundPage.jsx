import { Link } from 'react-router-dom'
import { Button, Empty, PageHeader } from '@/views/ui'
import { useI18n } from '@/lib/i18n'

export function NotFoundPage() {
  const { t } = useI18n()
  return (
    <div>
      <PageHeader kicker="Paris Devs" title={t.pages.pageNotFound} subtitle={t.pages.pageNotFoundBody} />
      <Empty>
        <Link to="/dashboard">
          <Button>{t.pages.backDashboard}</Button>
        </Link>
      </Empty>
    </div>
  )
}
