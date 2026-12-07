import { Link, useLocation } from 'react-router-dom'
import { Trash2 } from 'lucide-react'
import { Badge, Banner, Button, Card, Empty, Field, Input, Kpi, Kv, Modal, PageHeader, Select, Table, Td, Toast } from '@/views/ui'
import { dateTime, money, monthLong } from '@/lib/format'
import { interpolate, useI18n } from '@/lib/i18n'
import { isTransferencia, origemProtegida } from '@/models/domain/dashboardBanking'
import { useAppViewModel } from '@/viewmodels/AppViewModel'
import { useExtratoDetalheViewModel, useExtratosViewModel } from '@/viewmodels/extratos/useExtratosViewModel'

function valorAssinado(row) {
  if (row.saida) return -row.amount
  return row.amount
}

function origemBadge(origem, p) {
  if (origem === 'IMPORTACAO') return { label: p.origImport, tone: 'info' }
  if (origem === 'ITAU') return { label: p.origItau, tone: 'success' }
  if (origem === 'PLUGGY') return { label: p.origPluggy, tone: 'success' }
  if (origem === 'XP') return { label: p.origXp, tone: 'warning' }
  return { label: p.origManual, tone: 'neutral' }
}

function TableSkeleton() {
  return (
    <div className="overflow-hidden rounded-[16px] border border-borda bg-superficie">
      <div className="space-y-3 p-4">
        {Array.from({ length: 6 }, (_, i) => (
          <div key={i} className="h-10 animate-pulse rounded-[8px] bg-superficie-2" />
        ))}
      </div>
    </div>
  )
}

export function ExtratosPage() {
  const { t } = useI18n()
  const p = t.pages
  const { period } = useAppViewModel()
  const flash = useLocation().state?.toast
  const {
    q,
    setQ,
    tipo,
    setTipo,
    bank,
    setBank,
    accountId,
    setAccountId,
    banks,
    contasFiltro,
    rows,
    allRows,
    page,
    pageCount,
    pageSize,
    setPage,
    totais,
    hasFilters,
    suggestedPeriod,
    filialNome,
    setPeriod,
    clearFilters,
    carregando,
    erro,
    toast,
    pendingDelete,
    setPendingDelete,
    saving,
    remove,
    empty,
    emptyRecorte,
  } = useExtratosViewModel()

  const periodoLabel = monthLong(period)
  const kicker = filialNome ? `${filialNome} · ${periodoLabel}` : `${t.shell.allCompanies} · ${periodoLabel}`
  const from = allRows.length ? page * pageSize + 1 : 0
  const to = Math.min(allRows.length, page * pageSize + rows.length)

  return (
    <div>
      <PageHeader
        kicker={kicker}
        title={p.stmtTitle}
        subtitle={p.stmtSub}
        actions={
          <Link to="/extratos/importar">
            <Button>{p.stmtImport}</Button>
          </Link>
        }
      >
        <Card className="p-0">
          <div className="grid gap-3 p-4 sm:grid-cols-2 xl:grid-cols-4">
            <Field label={p.stmtSearch}>
              <Input value={q} onChange={(e) => setQ(e.target.value)} placeholder={p.stmtSearch} />
            </Field>
            <Field label={p.stmtType}>
              <Select value={tipo} onChange={(e) => setTipo(e.target.value)}>
                <option value="">{p.stmtType}</option>
                <option value="RECEBIMENTO">{p.stmtIn}</option>
                <option value="PAGAMENTO">{p.stmtOut}</option>
              </Select>
            </Field>
            <Field label={p.stmtBank}>
              <Select
                value={bank}
                onChange={(e) => {
                  setBank(e.target.value)
                  setAccountId('')
                }}
              >
                <option value="">{p.stmtBank}</option>
                {banks.map((b) => (
                  <option key={b} value={b}>
                    {b}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label={p.stmtAccount}>
              <Select value={accountId} onChange={(e) => setAccountId(e.target.value)}>
                <option value="">{p.stmtAccount}</option>
                {contasFiltro.map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.bank} {a.number}
                  </option>
                ))}
              </Select>
            </Field>
          </div>
          {hasFilters ? (
            <div className="border-t border-borda px-4 py-3">
              <Button variant="secondary" onClick={clearFilters}>
                {p.stmtClearFilters}
              </Button>
            </div>
          ) : null}
        </Card>
      </PageHeader>

      {erro ? (
        <Banner tone="error" className="mb-4">
          {erro}
        </Banner>
      ) : null}

      {!carregando && !erro ? (
        <div className="mb-5 grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          <Kpi label={p.stmtKpiIn} value={money(totais.entradas)} />
          <Kpi label={p.stmtKpiOut} value={money(totais.saidas)} />
          <Kpi label={p.stmtKpiNet} value={money(totais.liquido)} hint={p.stmtKpiNetHint} />
          <Kpi
            label={p.stmtKpiCount}
            value={String(totais.qtd)}
            hint={totais.transfers ? interpolate(p.stmtTransfersHint, { n: totais.transfers }) : undefined}
          />
        </div>
      ) : null}

      {carregando ? (
        <div>
          <p className="t-apoio mb-3 text-texto-secundario">{p.stmtLoading}</p>
          <TableSkeleton />
        </div>
      ) : (
        <Table
          columns={[p.stmtColDate, p.stmtColDesc, p.stmtColAccount, p.stmtColValue, p.stmtColType, p.stmtColOrigin, p.stmtColActions]}
          empty={
            empty ? (
              <Empty
                action={
                  <div className="flex flex-wrap justify-center gap-2">
                    {emptyRecorte && suggestedPeriod ? (
                      <Button variant="secondary" onClick={() => setPeriod(suggestedPeriod)}>
                        {monthLong(suggestedPeriod)}
                      </Button>
                    ) : null}
                    <Link to="/extratos/importar">
                      <Button>{p.stmtImport}</Button>
                    </Link>
                  </div>
                }
              >
                {emptyRecorte
                  ? interpolate(p.stmtEmptyPeriod, { period: periodoLabel, hint: p.stmtEmptyHintMonth })
                  : p.stmtEmptyFilter}
              </Empty>
            ) : null
          }
          footer={
            <span className="flex flex-wrap items-center gap-3">
              {interpolate(p.stmtShowing, { from, to, n: allRows.length })}
              {pageCount > 1 ? (
                <span className="flex gap-2">
                  <Button variant="secondary" disabled={page <= 0} onClick={() => setPage(page - 1)}>
                    {p.stmtPagePrev}
                  </Button>
                  <Button variant="secondary" disabled={page >= pageCount - 1} onClick={() => setPage(page + 1)}>
                    {p.stmtPageNext}
                  </Button>
                </span>
              ) : null}
            </span>
          }
        >
          {rows.map((row) => {
            const origem = origemBadge(row.origem, p)
            const transfer = isTransferencia(row)
            return (
              <tr key={row.id}>
                <Td nowrap>{row.dtHora ? dateTime(row.dtHora) : row.date}</Td>
                <Td>
                  <Link to={`/extratos/${row.id}`}>{row.razaoSocial || '—'}</Link>
                  {transfer ? (
                    <span className="mt-1 block">
                      <Badge tone="warning">{p.stmtTransfer}</Badge>
                    </span>
                  ) : null}
                </Td>
                <Td>
                  {row.instituicao} {row.numeroConta}
                </Td>
                <Td className="num">{money(valorAssinado(row))}</Td>
                <Td>{row.entrada ? p.stmtIn : p.stmtOut}</Td>
                <Td>
                  <Badge tone={origem.tone}>{origem.label}</Badge>
                </Td>
                <Td>
                  {origemProtegida(row.origem) ? (
                    <span className="t-apoio text-faint" title={p.stmtDeleteManualOnly}>
                      —
                    </span>
                  ) : (
                    <Button
                      variant="ghost"
                      className="h-8 px-2"
                      title={p.stmtDelete}
                      aria-label={p.stmtDelete}
                      onClick={() => setPendingDelete(row)}
                    >
                      <Trash2 size={14} />
                    </Button>
                  )}
                </Td>
              </tr>
            )
          })}
        </Table>
      )}

      <Modal
        title={p.stmtDeleteTitle}
        open={!!pendingDelete}
        onClose={() => setPendingDelete(null)}
        footer={
          <>
            <Button variant="secondary" onClick={() => setPendingDelete(null)}>
              {t.shell.cancel}
            </Button>
            <Button onClick={remove} disabled={saving}>
              {p.stmtDelete}
            </Button>
          </>
        }
      >
        <p className="t-body text-texto-secundario">
          {interpolate(p.stmtDeleteBody, { name: pendingDelete?.razaoSocial || p.stmtLaunch })}
        </p>
      </Modal>
      <Toast message={toast || flash} />
    </div>
  )
}

export function ExtratoDetalhePage() {
  const { t } = useI18n()
  const p = t.pages
  const {
    operacao,
    carregando,
    erro,
    toast,
    confirmDelete,
    setConfirmDelete,
    saving,
    remove,
    missing,
    foraRecorte,
  } = useExtratoDetalheViewModel()

  if (carregando) {
    return (
      <div>
        <PageHeader kicker={p.stmtTitle} title={p.stmtLaunch} />
        <p className="t-apoio mb-3 text-texto-secundario">{p.stmtLoading}</p>
        <TableSkeleton />
      </div>
    )
  }

  if (missing) {
    return (
      <div>
        <PageHeader kicker={p.stmtTitle} title={p.stmtLaunch} />
        {erro ? (
          <Banner tone="error" className="mb-4">
            {erro}
          </Banner>
        ) : null}
        <Empty
          action={
            <Link to="/extratos">
              <Button variant="secondary">{p.stmtBackList}</Button>
            </Link>
          }
        >
          {erro || p.stmtNotFound}
        </Empty>
      </div>
    )
  }

  const origem = origemBadge(operacao.origem, p)
  const transfer = isTransferencia(operacao)

  return (
    <div>
      <PageHeader
        kicker={p.stmtTitle}
        title={operacao.razaoSocial || p.stmtLaunch}
        actions={
          <div className="flex flex-wrap gap-2">
            {!operacao.category ? (
              <Link to={`/conciliacao/${operacao.id}`}>
                <Button variant="secondary">{p.stmtClassify}</Button>
              </Link>
            ) : null}
            {origemProtegida(operacao.origem) ? null : (
              <Button variant="secondary" onClick={() => setConfirmDelete(true)}>
                {p.stmtDelete}
              </Button>
            )}
          </div>
        }
      />
      {erro ? (
        <Banner tone="error" className="mb-4">
          {erro}
        </Banner>
      ) : null}
      {foraRecorte ? (
        <Banner tone="info" className="mb-4">
          {p.stmtOutOfScope}
        </Banner>
      ) : null}
      <Card>
        <Kv
          items={[
            { label: p.stmtInstitution, value: operacao.instituicao || '—' },
            { label: p.stmtAccount, value: operacao.numeroConta || '—' },
            { label: p.stmtColDate, value: operacao.dtHora ? dateTime(operacao.dtHora) : operacao.date },
            { label: p.stmtColValue, value: money(valorAssinado(operacao)) },
            { label: p.stmtColType, value: operacao.entrada ? p.stmtIn : p.stmtOut },
            { label: p.stmtCategory, value: operacao.category || p.stmtNoCategory },
            { label: p.stmtColOrigin, value: origem.label },
            ...(transfer ? [{ label: p.stmtTransfer, value: p.stmtKpiNetHint }] : []),
          ]}
        />
      </Card>
      <Modal
        title={p.stmtDeleteTitle}
        open={confirmDelete}
        onClose={() => setConfirmDelete(false)}
        footer={
          <>
            <Button variant="secondary" onClick={() => setConfirmDelete(false)}>
              {t.shell.cancel}
            </Button>
            <Button onClick={remove} disabled={saving}>
              {p.stmtDelete}
            </Button>
          </>
        }
      >
        <p className="t-body text-texto-secundario">
          {interpolate(p.stmtDeleteBody, { name: operacao.razaoSocial || p.stmtLaunch })}
        </p>
      </Modal>
      <Toast message={toast} />
    </div>
  )
}
