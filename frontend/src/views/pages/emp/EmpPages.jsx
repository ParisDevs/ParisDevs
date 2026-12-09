import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Banner, Button, Card, Empty, Kpi, PageHeader, Table, Td } from '@/views/ui'
import { GROUP_NAME } from '@/models/fixtures'
import { money } from '@/lib/format'
import { useAppViewModel, useDashboardNumbers } from '@/viewmodels/AppViewModel'
import { useI18n } from '@/lib/i18n'

export function EmpSelectPage() {
  const { setScope, filiais } = useAppViewModel()
  const navigate = useNavigate()
  const [choice, setChoice] = useState('grupo')

  return (
    <div>
      <PageHeader kicker="Acesso" title="Escolha o contexto" subtitle="O recorte vale para saldos, extrato, conciliação e DRE." />
      <Card className="space-y-4">
        <h2 className="t-h2">{GROUP_NAME}</h2>
        <label className="t-body flex items-center gap-2">
          <input type="radio" name="ctx" checked={choice === 'grupo'} onChange={() => setChoice('grupo')} />
          Todas as empresas
        </label>
        {filiais.map((f) => (
          <label key={f.idFilial} className="t-body flex items-center gap-2">
            <input type="radio" name="ctx" checked={String(choice) === String(f.idFilial)} onChange={() => setChoice(String(f.idFilial))} />
            {f.razaoSocial} · {f.cnpj}
            {f.endereco ? <span className="t-apoio text-texto-secundario">{f.endereco}</span> : null}
          </label>
        ))}
        {!filiais.length ? <Empty>Nenhuma empresa vinculada à sua conta.</Empty> : null}
        <Button
          onClick={() => {
            setScope(choice)
            navigate('/dashboard')
          }}
        >
          Continuar
        </Button>
      </Card>
    </div>
  )
}

export function EmpGroupPage() {
  const { filiais } = useAppViewModel()
  const { st, alerts } = useDashboardNumbers()
  const { t } = useI18n()
  return (
    <div>
      <PageHeader kicker="Contexto" title="Visão do grupo" subtitle="Empresas do grupo e saldos observados nas contas conectadas." />
      <div className="grid gap-4 md:grid-cols-4">
        <Kpi label="Receita" value={money(st.receitaBruta)} />
        <Kpi label="Despesas" value={money(st.despesasTotais)} />
        <Kpi label="Resultado" value={money(st.resultadoLiquido)} />
        <Kpi label="Caixa" value={money(st.receitaLiquida)} />
      </div>
      <h2 className="t-h2 mt-6 mb-4">CNPJs</h2>
      <div className="grid gap-4 md:grid-cols-3">
        {filiais.map((f) => (
          <Link key={f.idFilial} to="/empresas" className="block">
            <Card>
              <h3 className="t-h3">{f.razaoSocial}</h3>
              <p className="t-apoio text-texto-secundario">{f.cnpj}</p>
            </Card>
          </Link>
        ))}
      </div>
      <h2 className="t-h2 mt-6 mb-4">Alertas</h2>
      <Card>
        {alerts.slice(0, 4).map((a) => (
          <p key={a.id} className="t-body border-b border-borda py-3 last:border-0">
            {a.title}
          </p>
        ))}
        <Banner className="mt-4" tone="info">{t.pages.demoFixture}</Banner>
        <Link className="t-label mt-3 inline-block" to="/alertas">Alertas</Link>
        <Link className="t-label mt-3 ml-4 inline-block" to="/comparar-empresas">Comparar empresas</Link>
      </Card>
    </div>
  )
}

export function EmpCompaniesPage() {
  const { setScope, filiais } = useAppViewModel()
  const navigate = useNavigate()
  const [q, setQ] = useState('')
  const rows = filiais.filter((f) => `${f.razaoSocial} ${f.cnpj}`.toLowerCase().includes(q.toLowerCase()))

  return (
    <div>
      <PageHeader kicker="Contexto" title="Empresas" subtitle="CNPJs do grupo e recorte operacional." />
      <input className="mb-4 w-full max-w-sm rounded-[8px] border border-borda bg-superficie px-4 py-3" placeholder="Buscar empresa" value={q} onChange={(e) => setQ(e.target.value)} />
      <Table columns={['Empresa', 'CNPJ', '']} empty={!rows.length ? <Empty>Nenhuma empresa encontrada.</Empty> : null}>
        {rows.map((f) => (
          <tr key={f.idFilial}>
            <Td>{f.razaoSocial}</Td>
            <Td nowrap>{f.cnpj}</Td>
            <Td>
              <Button
                onClick={() => {
                  setScope(String(f.idFilial))
                  navigate('/dashboard')
                }}
              >
                Selecionar
              </Button>
              <Button variant="ghost" className="ml-2" onClick={() => navigate('/configuracoes/contas')}>
                Contas
              </Button>
            </Td>
          </tr>
        ))}
      </Table>
    </div>
  )
}

export function EmpComparePage() {
  const { filiais } = useAppViewModel()
  const { t } = useI18n()
  if (filiais.length < 2) return <Empty>Cadastre ao menos dois CNPJs para comparar.</Empty>
  return (
    <div>
      <PageHeader kicker="Contexto" title="Comparar empresas" subtitle="Empresas cadastradas. O comparativo gerencial fica no dashboard por recorte." />
      <Banner className="mb-4" tone="info">{t.pages.demoFixture}</Banner>
      <Table columns={['Empresa', 'CNPJ']}>
        {filiais.map((f) => (
          <tr key={f.idFilial}>
            <Td>{f.razaoSocial}</Td>
            <Td nowrap>{f.cnpj}</Td>
          </tr>
        ))}
      </Table>
      <Banner className="mt-4" tone="info">Transferência entre CNPJs do grupo fica fora da soma.</Banner>
    </div>
  )
}
