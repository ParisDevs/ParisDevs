import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Pencil, Trash2 } from 'lucide-react'
import { BankLogo } from '@/views/components/BankLogo'
import { Badge, Banner, Button, Card, Empty, Field, Input, Kpi, Modal, PageHeader, Select, Table, Td, Toast } from '@/views/ui'
import { configStatusMeta } from '@/models/domain/configuracao'
import { TIPOS_CONTA } from '@/models/domain/contaBancaria'
import { money } from '@/lib/format'
import { interpolate, useI18n } from '@/lib/i18n'
import { useAccess } from '@/viewmodels/useAccess'
import { useAppViewModel } from '@/viewmodels/AppViewModel'
import { useConfiguracaoViewModel } from '@/viewmodels/configuracao/useConfiguracaoViewModel'
import { useContasBancariasViewModel } from '@/viewmodels/configuracao/useContasBancariasViewModel'
import { CardAlso, ConfigCrumbs } from '@/views/features/configuracao/shell'

export function CnpjsPage() {
  const { filiais } = useConfiguracaoViewModel()
  return (
    <div>
      <PageHeader
        kicker="Configuração"
        title="CNPJs"
        subtitle="Consulta das empresas cadastradas. O cadastro fica em Organização."
        actions={
          <Link to="/configuracoes/organizacao">
            <Button>Cadastro em Organização</Button>
          </Link>
        }
      />
      <ConfigCrumbs current="CNPJs" />
      <Table
        columns={['Filial', 'CNPJ', 'Endereço']}
        empty={!filiais.length ? <Empty>Nenhuma filial.</Empty> : null}
        footer={filiais.length ? <span>Exibindo {filiais.length} filiais</span> : null}
      >
        {filiais.map((f) => (
          <tr key={f.idFilial}>
            <Td>{f.razaoSocial || '—'}</Td>
            <Td nowrap>{f.cnpj || '—'}</Td>
            <Td>{f.endereco || '—'}</Td>
          </tr>
        ))}
      </Table>
    </div>
  )
}

export function CnpjFormPage() {
  return (
    <div>
      <PageHeader kicker="Configuração" title="CNPJ" subtitle="Cadastro de CNPJ não está operacional neste slice." />
      <ConfigCrumbs current="CNPJ" />
      <Card className="max-w-xl space-y-4">
        <Banner tone="info">O cadastro de empresas é feito em Organização.</Banner>
        <CardAlso>
          <Link to="/configuracoes/cnpjs">
            <Button variant="secondary">Ver filiais</Button>
          </Link>
          <Link to="/configuracoes/organizacao">
            <Button variant="secondary">Organização</Button>
          </Link>
        </CardAlso>
      </Card>
    </div>
  )
}

export function BancosPage() {
  const { bancos, carregando, erro } = useContasBancariasViewModel()
  return (
    <div>
      <PageHeader
        kicker="Configuração"
        title="Bancos"
        subtitle="Instituições das contas cadastradas. O cadastro da conta fica em Contas bancárias."
      />
      <ConfigCrumbs current="Bancos" />
      {erro ? <p className="t-body mb-4 text-erro">{erro}</p> : null}
      {carregando ? <p className="t-body text-texto-secundario">Carregando...</p> : null}
      {!carregando ? (
        <Table
          columns={['Banco', 'Contas']}
          empty={!bancos.length ? <Empty>Nenhuma instituição neste recorte.</Empty> : null}
          footer={bancos.length ? <span>Exibindo {bancos.length} instituições</span> : null}
        >
          {bancos.map((b) => (
            <tr key={b.bank}>
              <Td>
                <span className="flex items-center gap-3">
                  <BankLogo bank={b.bank} size={28} />
                  {b.bank}
                </span>
              </Td>
              <Td>{b.count}</Td>
            </tr>
          ))}
        </Table>
      ) : null}
      <Card className="mt-4 max-w-xl">
        <CardAlso flush>
          <Link to="/conexoes">
            <Button variant="secondary">Conexões bancárias</Button>
          </Link>
          <Link to="/configuracoes/contas">
            <Button variant="secondary">Contas bancárias</Button>
          </Link>
          <Link to="/configuracoes/open-finance">
            <Button variant="secondary">Open Finance</Button>
          </Link>
        </CardAlso>
      </Card>
    </div>
  )
}

export function ContasBancariasPage() {
  const { t } = useI18n()
  const { can } = useAccess()
  const podeEditar = can('contas', 'edit')
  const p = t.pages
  const {
    q,
    setQ,
    filiais,
    rows,
    kpis,
    carregando,
    erro,
    toast,
    formMode,
    form,
    formErro,
    patchForm,
    openCreate,
    openEdit,
    closeForm,
    saveForm,
    pendingDelete,
    setPendingDelete,
    saving,
    remove,
    empty,
    emptyFiltro,
  } = useContasBancariasViewModel()

  const tipos = form.tipoConta && !TIPOS_CONTA.includes(form.tipoConta)
    ? [form.tipoConta, ...TIPOS_CONTA]
    : TIPOS_CONTA

  return (
    <div>
      <PageHeader
        kicker={p.prefKicker}
        title={p.contasTitle}
        subtitle={p.contasSub}
        actions={podeEditar ? <Button onClick={openCreate}>{p.newAccount}</Button> : null}
      />
      <ConfigCrumbs current={p.contasTitle} />
      <div className="mb-4 grid gap-3 sm:grid-cols-3">
        <Kpi label={p.total} value={String(kpis.total)} />
        <Kpi label={p.active} value={String(kpis.ativas)} />
        <Kpi label={p.inactive} value={String(kpis.inativas)} />
      </div>
      {erro ? <p className="t-body mb-4 text-erro">{erro}</p> : null}
      {carregando ? <p className="t-body text-texto-secundario">{t.shell.loading}</p> : null}
      {!carregando ? (
        <Table
          columns={[p.bank, p.agency, p.account, p.type, p.holder, t.shell.branch, p.colBalance, p.colStatus, ...(podeEditar ? [p.actions] : [])]}
          empty={
            empty || emptyFiltro ? (
              <Empty action={empty && podeEditar ? <Button onClick={openCreate}>{p.newAccount}</Button> : undefined}>
                {empty ? p.noAccountsHere : p.noAccountsFilter}
              </Empty>
            ) : null
          }
          footer={<span>{interpolate(p.showingAccounts, { n: rows.length })}</span>}
          toolbar={
            <Input
              className="max-w-md"
              placeholder={p.searchAccounts}
              value={q}
              onChange={(e) => setQ(e.target.value)}
              aria-label={p.searchAccounts}
            />
          }
        >
          {rows.map((a) => (
            <tr key={a.id}>
              <Td>
                <span className="flex items-center gap-3">
                  <BankLogo bank={a.bank} size={28} />
                  {a.bank}
                </span>
              </Td>
              <Td nowrap>
                {a.agencia}
                {a.agenciaDigito ? `-${a.agenciaDigito}` : ''}
              </Td>
              <Td>{a.number || '—'}</Td>
              <Td>{a.tipoConta || '—'}</Td>
              <Td>{a.nomeTitular || '—'}</Td>
              <Td>{a.filialNome || '—'}</Td>
              <Td className="num">{a.balanceUnavailable ? t.shell.unavailable : money(a.balance)}</Td>
              <Td>
                <Badge tone={a.ativo ? 'success' : 'neutral'}>{a.ativo ? p.accountActive : p.accountInactive}</Badge>
              </Td>
              {podeEditar ? (
              <Td>
                <div className="flex flex-wrap gap-1">
                  <Button variant="ghost" className="h-8 px-2" title={t.shell.edit} aria-label={t.shell.edit} onClick={() => openEdit(a)}>
                    <Pencil size={14} />
                  </Button>
                  <Button
                    variant="ghost"
                    className="h-8 px-2"
                    title={t.shell.delete}
                    aria-label={t.shell.delete}
                    onClick={() => setPendingDelete(a)}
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
      <Modal
        title={formMode === 'criar' ? p.newBankAccount : p.editBankAccount}
        subtitle={
          formMode === 'criar' ? p.formCreateSub : p.formEditSub
        }
        open={!!formMode}
        onClose={closeForm}
        footer={
          <>
            <Button type="button" variant="secondary" onClick={closeForm}>
              {t.shell.cancel}
            </Button>
            <Button type="submit" form="conta-form-dialog" disabled={saving}>
              {t.shell.save}
            </Button>
          </>
        }
      >
        <form id="conta-form-dialog" onSubmit={saveForm} className="space-y-4" noValidate>
          <Field label={t.shell.branch}>
            <Select value={form.fkFilial} onChange={(e) => patchForm('fkFilial', e.target.value)}>
              <option value="">{p.selectBranch}</option>
              {filiais.map((f) => (
                <option key={f.id} value={f.id}>
                  {f.nome}
                </option>
              ))}
            </Select>
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label={p.bankCode}>
              <Input value={form.codigoBanco} onChange={(e) => patchForm('codigoBanco', e.target.value)} />
            </Field>
            <Field label={p.institution}>
              <Input value={form.nomeInstituicao} onChange={(e) => patchForm('nomeInstituicao', e.target.value)} />
            </Field>
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label={p.agency}>
              <Input value={form.agencia} onChange={(e) => patchForm('agencia', e.target.value)} />
            </Field>
            <Field label={p.digit}>
              <Input value={form.agenciaDigito} onChange={(e) => patchForm('agenciaDigito', e.target.value)} />
            </Field>
          </div>
          <Field label={p.accountNumber}>
            <Input value={form.numeroConta} onChange={(e) => patchForm('numeroConta', e.target.value)} />
          </Field>
          <Field label={p.type}>
            <Select value={form.tipoConta} onChange={(e) => patchForm('tipoConta', e.target.value)}>
              {tipos.map((tipo) => (
                <option key={tipo} value={tipo}>
                  {tipo}
                </option>
              ))}
            </Select>
          </Field>
          <Field label={p.holderDoc}>
            <Input value={form.cpfCnpjTitular} onChange={(e) => patchForm('cpfCnpjTitular', e.target.value)} />
          </Field>
          <Field label={p.holder}>
            <Input value={form.nomeTitular} onChange={(e) => patchForm('nomeTitular', e.target.value)} />
          </Field>
          <Field label={p.colStatus}>
            <Select value={form.ativo ? 'true' : 'false'} onChange={(e) => patchForm('ativo', e.target.value === 'true')}>
              <option value="true">{p.accountActive}</option>
              <option value="false">{p.accountInactive}</option>
            </Select>
          </Field>
          {formErro ? <p className="t-body text-erro">{formErro}</p> : null}
        </form>
      </Modal>
      <Modal
        title={p.deleteAccount}
        open={!!pendingDelete}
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
        <p className="t-body">
          {interpolate(p.deleteAccountBody, { bank: pendingDelete?.bank, number: pendingDelete?.number })}
        </p>
      </Modal>
      <Toast message={toast} />
    </div>
  )
}

export function OpenFinancePage() {
  const { config, saveConfig, recordAudit } = useAppViewModel()
  const [toast, setToast] = useState(null)
  const [provider, setProvider] = useState(config.openFinance.provider)
  const status = configStatusMeta(config.openFinance.status)
  return (
    <div>
      <PageHeader kicker="Configuração" title="Open Finance" subtitle="Parâmetros locais do provedor. A autorização das contas é feita em Conexões bancárias." />
      <ConfigCrumbs current="Open Finance" />
      <Banner tone="info" className="mb-4">
        O sandbox da Pluggy e o extrato do Itaú são ligados em Conexões. A XP permanece aguardando autorização. Estes campos locais não chamam o banco.
      </Banner>
      <Card className="max-w-xl space-y-4">
        <div className="flex flex-wrap items-center gap-2">
          <h2 className="t-h3">Provedor</h2>
          <Badge tone={status.tone}>{status.label}</Badge>
        </div>
        <Field label="Provedor">
          <Select value={provider} onChange={(e) => setProvider(e.target.value)}>
            <option value="">Selecionar depois</option>
            <option value="pluggy">Provedor compatível (a definir)</option>
            <option value="proprio">Implementação autorizada própria</option>
          </Select>
        </Field>
        <p className="t-apoio">
          {config.openFinance.clientIdMasked
            ? `Client ID mascarado: ${config.openFinance.clientIdMasked}`
            : 'Nenhuma credencial técnica.'}
        </p>
        {config.openFinance.lastError ? <Banner tone="error">{config.openFinance.lastError}</Banner> : null}
        <div className="flex flex-wrap gap-2">
          <Button
            onClick={() => {
              saveConfig({
                openFinance: {
                  ...config.openFinance,
                  provider,
                  status: provider ? 'configurado' : 'nao_configurado',
                },
              })
              recordAudit({
                action: 'Parâmetros Open Finance',
                entity: 'Integração',
                before: config.openFinance.provider || 'vazio',
                after: provider || 'vazio',
                reason: 'Somente configuração local.',
              })
              setToast('Parâmetros salvos neste dispositivo.')
            }}
          >
            Salvar
          </Button>
        </div>
        <CardAlso>
          <Link to="/configuracoes/credenciais">
            <Button variant="secondary">Credenciais</Button>
          </Link>
          <Link to="/conexoes">
            <Button variant="secondary">Contas conectadas</Button>
          </Link>
        </CardAlso>
      </Card>
      <Toast message={toast} />
    </div>
  )
} 