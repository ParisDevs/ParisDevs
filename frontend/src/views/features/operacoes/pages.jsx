import { useState } from 'react'
import { Pencil, Trash2 } from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import { Badge, Button, Card, Empty, Field, Input, Kv, Modal, PageHeader, Select, Table, Td, Toast } from '@/views/ui'
import { BankLogo } from '@/views/components/BankLogo'
import { dateTime, money } from '@/lib/format'
import { interpolate, useI18n } from '@/lib/i18n'
import { useAccess } from '@/viewmodels/useAccess'
import { useOperacoesViewModel } from '@/viewmodels/operacoes/useOperacoesViewModel'
import { useOperacaoFormViewModel } from '@/viewmodels/operacoes/useOperacaoFormViewModel'

function TipoBadge({ tipo }) {
  const { t } = useI18n()
  if (tipo === 'RECEBIMENTO') return <Badge tone="success">{t.pages.receipt}</Badge>
  if (tipo === 'PAGAMENTO') return <Badge tone="danger">{t.pages.payment}</Badge>
  return <Badge>{t.pages.undefinedType}</Badge>
}

function OperacaoFormFields({ form, patch, contasRecorte, scroll }) {
  const { t } = useI18n()
  const p = t.pages
  return (
    <div className={scroll ? 'max-h-[min(28rem,calc(100vh-16rem))] space-y-4 overflow-y-auto pr-1' : 'space-y-4'}>
      <Field label={p.account}>
        <Select value={form.idContaBancaria} onChange={(e) => patch('idContaBancaria', e.target.value)}>
          <option value="">{p.selectAccount}</option>
          {contasRecorte.map((a) => (
            <option key={a.id} value={a.id}>
              {a.bank} {a.number}
            </option>
          ))}
        </Select>
      </Field>
      <Field label={p.type}>
        <Select value={form.tipoOperacao} onChange={(e) => patch('tipoOperacao', e.target.value)}>
          <option value="RECEBIMENTO">{p.receipt}</option>
          <option value="PAGAMENTO">{p.payment}</option>
        </Select>
      </Field>
      <Field label={p.value}>
        <Input
          value={form.valorOperacao}
          onChange={(e) => patch('valorOperacao', e.target.value)}
          inputMode="decimal"
        />
      </Field>
      <Field label={p.legalName}>
        <Input value={form.razaoSocial} onChange={(e) => patch('razaoSocial', e.target.value)} />
      </Field>
      <Field label={p.category}>
        <Input value={form.categoria} onChange={(e) => patch('categoria', e.target.value)} />
      </Field>
      <Field label={p.datetime}>
        <Input type="datetime-local" value={form.dtHora} onChange={(e) => patch('dtHora', e.target.value)} />
      </Field>
    </div>
  )
}

function OperacaoFormDialog({
  open,
  title,
  subtitle,
  onClose,
  form,
  patch,
  contasRecorte,
  erro,
  saving,
  onSubmit,
  carregando,
}) {
  const { t } = useI18n()
  return (
    <Modal
      title={title}
      subtitle={subtitle}
      open={open}
      onClose={onClose}
      footer={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            {t.shell.cancel}
          </Button>
          <Button type="submit" form="operacao-form-dialog" disabled={saving || carregando}>
            {t.shell.save}
          </Button>
        </>
      }
    >
      {carregando ? <p className="t-body text-texto-secundario">{t.shell.loading}</p> : null}
      {!carregando ? (
        <form id="operacao-form-dialog" onSubmit={onSubmit} className="space-y-4" noValidate>
          <OperacaoFormFields form={form} patch={patch} contasRecorte={contasRecorte} scroll />
          {erro ? <p className="t-body text-erro">{erro}</p> : null}
        </form>
      ) : null}
    </Modal>
  )
}

export function OperacoesPage() {
  const { t } = useI18n()
  const { can } = useAccess()
  const podeEditar = can('operacoes', 'edit')
  const p = t.pages
  const {
    q,
    setQ,
    tipo,
    setTipo,
    bank,
    setBank,
    accountId,
    setAccountId,
    categoria,
    setCategoria,
    banks,
    contasFiltro,
    categorias,
    rows,
    carregando,
    erro,
    empty,
    emptyRecorte,
    toast,
    pendingDelete,
    setPendingDelete,
    formMode,
    openCreate,
    openEdit,
    closeForm,
    editForm,
    patchEdit,
    editErro,
    contasEdicao,
    saving,
    saveForm,
    remove,
  } = useOperacoesViewModel()
  const navigate = useNavigate()

  return (
    <div>
      <PageHeader
        kicker={p.kickerOp}
        title={p.opsTitle}
        subtitle={p.opsSub}
        actions={podeEditar ? <Button onClick={openCreate}>{p.newOp}</Button> : null}
      >
        <Card className="p-0">
          <div className="flex flex-wrap items-center justify-between gap-3 border-b border-borda px-4 py-3">
            <p className="t-label text-texto-secundario">{p.filters}</p>
          </div>
          <div className="grid gap-3 p-4 sm:grid-cols-2 lg:grid-cols-6">
            <Input
              className="sm:col-span-2"
              value={q}
              onChange={(e) => setQ(e.target.value)}
              placeholder={p.searchCounterparty}
              aria-label={p.searchCounterparty}
            />
            <Select value={tipo} onChange={(e) => setTipo(e.target.value)} aria-label={p.type}>
              <option value="">{p.type}</option>
              <option value="RECEBIMENTO">{p.receipt}</option>
              <option value="PAGAMENTO">{p.payment}</option>
            </Select>
            <Select
              value={bank}
              onChange={(e) => {
                setBank(e.target.value)
                setAccountId('')
              }}
              aria-label={p.institution}
            >
              <option value="">{p.institution}</option>
              {banks.map((b) => (
                <option key={b} value={b}>
                  {b}
                </option>
              ))}
            </Select>
            <Select value={accountId} onChange={(e) => setAccountId(e.target.value)} aria-label={p.account}>
              <option value="">{p.account}</option>
              {contasFiltro.map((a) => (
                <option key={a.id} value={a.id}>
                  {a.bank} {a.number}
                </option>
              ))}
            </Select>
            <Select value={categoria} onChange={(e) => setCategoria(e.target.value)} aria-label={p.category}>
              <option value="">{p.category}</option>
              {categorias.map((c) => (
                <option key={c} value={c}>
                  {c}
                </option>
              ))}
            </Select>
          </div>
        </Card>
      </PageHeader>

      {erro ? <p className="t-body mb-4 text-erro">{erro}</p> : null}
      {carregando ? <p className="t-body text-texto-secundario">{t.shell.loading}</p> : null}

      {!carregando ? (
        <Table
          columns={[p.colDate, p.colCounterparty, p.category, p.colInstAccount, p.type, p.value, ...(podeEditar ? [p.actions] : [])]}
          empty={
            empty ? (
              <Empty
                action={
                  emptyRecorte && podeEditar ? <Button onClick={openCreate}>{p.newOp}</Button> : undefined
                }
              >
                {emptyRecorte ? p.noOpsScope : p.noOpsFilter}
              </Empty>
            ) : null
          }
          footer={<span>{interpolate(p.showingEntries, { n: rows.length })}</span>}
        >
          {rows.map((row) => (
            <tr key={row.id} className="cursor-pointer" onClick={() => navigate(`/operacoes/${row.id}`)}>
              <Td nowrap>{row.dtHora ? dateTime(row.dtHora) : row.date}</Td>
              <Td>
                <Link to={`/operacoes/${row.id}`} onClick={(e) => e.stopPropagation()}>
                  {row.razaoSocial || '—'}
                </Link>
              </Td>
              <Td>{row.category || '—'}</Td>
              <Td>
                <span className="inline-flex items-center gap-2.5">
                  <BankLogo bank={row.instituicao} size={22} />
                  <span>
                    {row.instituicao} {row.numeroConta}
                  </span>
                </span>
              </Td>
              <Td>
                <TipoBadge tipo={row.tipo} />
              </Td>
              <Td className="num">{money(row.amount)}</Td>
              {podeEditar ? (
              <Td>
                <div className="flex flex-wrap gap-1" onClick={(e) => e.stopPropagation()}>
                  <Button
                    variant="ghost"
                    className="h-8 px-2"
                    title={t.shell.edit}
                    aria-label={t.shell.edit}
                    onClick={() => openEdit(row)}
                  >
                    <Pencil size={14} />
                  </Button>
                  <Button
                    variant="ghost"
                    className="h-8 px-2"
                    title={t.shell.delete}
                    aria-label={t.shell.delete}
                    onClick={() => setPendingDelete(row)}
                  >
                    <Trash2 size={14} />
                  </Button>
                </div>
              </Td>
              ) : null}
            </tr>
          ))}
        </Table>
      ) : null}

      <OperacaoFormDialog
        open={podeEditar && !!formMode}
        title={formMode === 'criar' ? p.newOp : p.editOp}
        subtitle={formMode === 'criar' ? p.newOpHint : p.editOpHint}
        onClose={closeForm}
        form={editForm}
        patch={patchEdit}
        contasRecorte={contasEdicao}
        erro={editErro}
        saving={saving}
        onSubmit={saveForm}
      />
      <Modal
        title={p.deleteOp}
        open={podeEditar && !!pendingDelete}
        onClose={() => setPendingDelete(null)}
        footer={
          <>
            <Button variant="secondary" onClick={() => setPendingDelete(null)}>
              {t.shell.cancel}
            </Button>
            <Button onClick={remove} disabled={saving}>
              {t.shell.delete}
            </Button>
          </>
        }
      >
        <p className="t-body text-texto-secundario">
          {interpolate(p.deleteOpBody, {
            who: pendingDelete?.razaoSocial
              ? interpolate(p.theEntryOf, { name: pendingDelete.razaoSocial })
              : p.thisEntry,
          })}
        </p>
      </Modal>
      <Toast message={toast} />
    </div>
  )
}

export function OperacaoDetalhePage() {
  const { t } = useI18n()
  const { can } = useAccess()
  const podeEditar = can('operacoes', 'edit')
  const p = t.pages
  const [editOpen, setEditOpen] = useState(false)
  const {
    operacao,
    form,
    patch,
    contasRecorte,
    carregando,
    erro,
    toast,
    confirmDelete,
    setConfirmDelete,
    remove,
    saving,
    missing,
    submit,
  } = useOperacaoFormViewModel('detalhe', { onSaved: () => setEditOpen(false) })

  if (carregando) {
    return (
      <div>
        <PageHeader kicker={p.kickerOp} title={p.opDetail} />
        <p className="t-body text-texto-secundario">{t.shell.loading}</p>
      </div>
    )
  }

  if (missing) {
    return (
      <div>
        <PageHeader kicker={p.kickerOp} title={p.opDetail} />
        {erro ? <p className="t-body mb-4 text-erro">{erro}</p> : null}
        <Empty>{p.noOpsScope}</Empty>
      </div>
    )
  }

  return (
    <div>
      <PageHeader
        kicker={p.kickerOp}
        title={p.opDetail}
        actions={
          podeEditar ? (
          <div className="flex gap-2">
            <Button onClick={() => setEditOpen(true)}>{t.shell.edit}</Button>
            <Button variant="secondary" onClick={() => setConfirmDelete(true)}>
              {t.shell.delete}
            </Button>
          </div>
          ) : null
        }
      />
      {erro && !editOpen ? <p className="t-body mb-4 text-erro">{erro}</p> : null}
      <Card>
        <Kv
          items={[
            { label: p.colCounterparty, value: operacao.razaoSocial || '—' },
            { label: p.category, value: operacao.category || '—' },
            { label: p.type, value: operacao.entrada ? p.receipt : p.payment },
            { label: p.value, value: money(operacao.amount) },
            { label: p.colDate, value: operacao.dtHora ? dateTime(operacao.dtHora) : operacao.date },
            { label: p.institution, value: operacao.instituicao || '—' },
            { label: p.account, value: operacao.numeroConta || '—' },
          ]}
        />
      </Card>
      <OperacaoFormDialog
        open={editOpen}
        title={p.editOp}
        subtitle={p.editOpHint}
        onClose={() => setEditOpen(false)}
        form={form}
        patch={patch}
        contasRecorte={contasRecorte}
        erro={erro}
        saving={saving}
        onSubmit={submit}
      />
      <Modal
        title={p.deleteOp}
        open={confirmDelete}
        onClose={() => setConfirmDelete(false)}
        footer={
          <>
            <Button variant="secondary" onClick={() => setConfirmDelete(false)}>
              {t.shell.cancel}
            </Button>
            <Button onClick={remove} disabled={saving}>
              {t.shell.delete}
            </Button>
          </>
        }
      >
        <p className="t-body text-texto-secundario">
          {interpolate(p.deleteOpBody, { who: p.thisEntry })}
        </p>
      </Modal>
      <Toast message={toast} />
    </div>
  )
}

export function OperacaoFormPage({ mode }) {
  const { t } = useI18n()
  const p = t.pages
  const navigate = useNavigate()
  const { form, patch, contasRecorte, carregando, saving, erro, toast, submit } = useOperacaoFormViewModel(mode)
  const criar = mode === 'criar'

  return (
    <div>
      <PageHeader kicker={p.kickerOp} title={criar ? p.newOp : p.editOp} />
      <OperacaoFormDialog
        open
        title={criar ? p.newOp : p.editOp}
        subtitle={criar ? p.newOpHint : p.editOpHint}
        onClose={() => navigate('/operacoes')}
        form={form}
        patch={patch}
        contasRecorte={contasRecorte}
        erro={erro}
        saving={saving}
        onSubmit={submit}
        carregando={carregando}
      />
      <Toast message={toast} />
    </div>
  )
}
