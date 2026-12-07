import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { RefreshCw, Unplug } from 'lucide-react'
import { BankLogo } from '@/views/components/BankLogo'
import { Badge, Banner, Button, Empty, Field, Input, Modal, PageHeader, Select, Table, Tabs, Td, Toast } from '@/views/ui'
import { listarContasBancarias } from '@/models/api/contaBancariaService'
import { conectarPluggy, criarConexao, listarConexoes, removerConexao, salvarCredencialProvedor, sincronizarConexao } from '@/models/api/conexaoService'
import { dateTime, money } from '@/lib/format'
import { interpolate, useI18n } from '@/lib/i18n'
import { useAccess } from '@/viewmodels/useAccess'

function mesAtual() {
  const agora = new Date()
  const ano = agora.getFullYear()
  const mes = String(agora.getMonth() + 1).padStart(2, '0')
  const ultimo = new Date(ano, agora.getMonth() + 1, 0).getDate()
  return { inicio: `${ano}-${mes}-01`, fim: `${ano}-${mes}-${String(ultimo).padStart(2, '0')}` }
}

function nomeBanco(conta) {
  return String(conta?.nomeInstituicao || '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
}

function rotuloOrigem(provedor, p) {
  if (provedor === 'ITAU') return p.itau
  if (provedor === 'XP') return p.xp
  if (provedor === 'PLUGGY') return p.originOf
  return p.originManual
}

function selo(status, temConexao, p) {
  if (!temConexao) return <Badge tone="neutral">{p.badgeManual}</Badge>
  if (status === 'CONECTADA') return <Badge tone="success">{p.badgeConnected}</Badge>
  if (status === 'ERRO') return <Badge tone="danger">{p.badgeError}</Badge>
  if (status === 'AGUARDANDO_AUTORIZACAO') return <Badge tone="warning">{p.badgeWaiting}</Badge>
  if (status === 'SINCRONIZANDO') return <Badge tone="warning">{p.badgeSyncing}</Badge>
  return <Badge tone="neutral">{p.badgeReady}</Badge>
}

function recorteErro(texto) {
  const valor = String(texto || '').trim()
  if (!valor) return ''
  const frase = valor.split(/(?<=[.!?])\s/)[0]
  return frase.length > 140 ? `${frase.slice(0, 137)}…` : frase
}

function totalPassos(provedor) {
  return provedor === 'PLUGGY' ? 3 : 2
}

export function ConexoesPage() {
  const { t } = useI18n()
  const { can } = useAccess()
  const p = t.pages
  const podeLigar = can('conexoes', 'edit')
  const podeConta = can('contas', 'edit')
  const periodo = useMemo(mesAtual, [])
  const [contas, setContas] = useState([])
  const [conexoes, setConexoes] = useState([])
  const [erroPagina, setErroPagina] = useState('')
  const [erroLinha, setErroLinha] = useState({})
  const [toast, setToast] = useState('')
  const [carregando, setCarregando] = useState(true)
  const [ocupado, setOcupado] = useState(false)

  const [fluxoAberto, setFluxoAberto] = useState(false)
  const [provedor, setProvedor] = useState('ITAU')
  const [passo, setPasso] = useState(1)
  const [contaId, setContaId] = useState('')
  const [digito, setDigito] = useState('')
  const [tipoConta, setTipoConta] = useState('current_account')
  const [cname, setCname] = useState('')
  const [ips, setIps] = useState('')
  const [avaliacao, setAvaliacao] = useState(false)
  const [clientId, setClientId] = useState('')
  const [clientSecret, setClientSecret] = useState('')
  const [extra, setExtra] = useState('')
  const [guardadas, setGuardadas] = useState({})
  const [comoObter, setComoObter] = useState(false)
  const [erroFluxo, setErroFluxo] = useState('')
  const [conexaoPluggy, setConexaoPluggy] = useState(null)
  const [usuario, setUsuario] = useState('user-ok')
  const [senha, setSenha] = useState('')
  const [mfa, setMfa] = useState('123456')
  const [cpf, setCpf] = useState('')

  const [sincronizarAlvo, setSincronizarAlvo] = useState(null)
  const [inicio, setInicio] = useState(periodo.inicio)
  const [fim, setFim] = useState(periodo.fim)
  const [desconectar, setDesconectar] = useState(null)

  async function carregar() {
    setCarregando(true)
    setErroPagina('')
    try {
      const [listaContas, listaConexoes] = await Promise.all([listarContasBancarias(), listarConexoes()])
      setContas(listaContas)
      setConexoes(listaConexoes)
    } catch (err) {
      setErroPagina(err.message || p.apiFail)
    } finally {
      setCarregando(false)
    }
  }

  useEffect(() => {
    carregar()
  }, [])

  const porConta = useMemo(() => {
    const mapa = new Map()
    for (const conexao of conexoes) mapa.set(String(conexao.idContaBancaria), conexao)
    return mapa
  }, [conexoes])

  const contasDoProvedor = useMemo(() => {
    return contas.filter((conta) => {
      const nome = nomeBanco(conta)
      if (provedor === 'ITAU') return nome.includes('itau')
      if (provedor === 'XP') return nome.includes('xp')
      return true
    })
  }, [contas, provedor])

  const ligadas = conexoes.length
  const credencialAtiva = Boolean(guardadas[provedor] || conexoes.some((c) => c.provedor === provedor && c.credencialConfigurada))

  function resetarFluxo(origem = 'ITAU') {
    setProvedor(origem)
    setPasso(1)
    setContaId('')
    setDigito('')
    setTipoConta('current_account')
    setCname('')
    setIps('')
    setAvaliacao(false)
    setClientId('')
    setClientSecret('')
    setExtra('')
    setComoObter(false)
    setErroFluxo('')
    setConexaoPluggy(null)
    setUsuario('user-ok')
    setSenha('')
    setMfa('123456')
    setCpf('')
  }

  function abrirFluxo() {
    resetarFluxo('ITAU')
    setFluxoAberto(true)
  }

  function fecharFluxo() {
    setFluxoAberto(false)
    setErroFluxo('')
  }

  function trocarProvedor(id) {
    resetarFluxo(id)
  }

  async function guardarCredencial() {
    if (credencialAtiva && !clientId && !clientSecret) return true
    if (provedor !== 'XP' && (!clientId.trim() || !clientSecret.trim())) {
      setErroFluxo(p.credRequired)
      return false
    }
    setOcupado(true)
    setErroFluxo('')
    try {
      await salvarCredencialProvedor({ provedor, clientId, clientSecret, extra })
      setGuardadas((atual) => ({ ...atual, [provedor]: true }))
      setClientId('')
      setClientSecret('')
      setExtra('')
      return true
    } catch (err) {
      setErroFluxo(err.message)
      return false
    } finally {
      setOcupado(false)
    }
  }

  async function ligarConta() {
    if (!contaId) {
      setErroFluxo(p.chooseAccount)
      return null
    }
    setOcupado(true)
    setErroFluxo('')
    try {
      const criada = await criarConexao({
        idContaBancaria: Number(contaId),
        provedor,
        ambiente: 'SANDBOX',
        digitoVerificador: digito,
        tipoContaItau: tipoConta,
        cname,
        ips,
        avaliacaoSolicitada: avaliacao,
      })
      await carregar()
      return criada
    } catch (err) {
      setErroFluxo(err.message)
      return null
    } finally {
      setOcupado(false)
    }
  }

  async function avancar() {
    if (passo === 1) {
      const ok = await guardarCredencial()
      if (ok) setPasso(2)
      return
    }
    if (passo === 2) {
      const criada = await ligarConta()
      if (!criada) return
      if (provedor === 'PLUGGY') {
        setConexaoPluggy(criada)
        setPasso(3)
        return
      }
      setFluxoAberto(false)
      setToast(provedor === 'XP' ? p.xpRegistered : p.accountLinked)
      return
    }
    if (passo === 3) {
      await entrarSandbox(conexaoPluggy?.idConexao)
    }
  }

  async function entrarSandbox(id) {
    if (!id) {
      setErroFluxo(p.linkPrev)
      return
    }
    setOcupado(true)
    setErroFluxo('')
    try {
      await conectarPluggy(id, { usuario, senha, mfa, cpf })
      setSenha('')
      setFluxoAberto(false)
      setToast(p.sandboxConnected)
      await carregar()
    } catch (err) {
      setErroFluxo(err.message)
    } finally {
      setOcupado(false)
    }
  }

  async function confirmarSincronizar() {
    if (!sincronizarAlvo) return
    const id = sincronizarAlvo.idConexao
    setOcupado(true)
    setErroLinha((atual) => ({ ...atual, [id]: '' }))
    try {
      const resposta = await sincronizarConexao(id, { inicio, fim })
      setSincronizarAlvo(null)
      if (resposta.status === 'AGUARDANDO_AUTORIZACAO') {
        setToast(p.xpWait)
      } else {
        setToast(interpolate(p.stmtUpdated, { n: resposta.novas, m: resposta.atualizadas }))
      }
      await carregar()
    } catch (err) {
      setErroLinha((atual) => ({ ...atual, [id]: recorteErro(err.message) }))
      setSincronizarAlvo(null)
    } finally {
      setOcupado(false)
    }
  }

  async function confirmarDesconectar() {
    if (!desconectar) return
    setOcupado(true)
    try {
      await removerConexao(desconectar.idConexao)
      setToast(p.connRemoved)
      setDesconectar(null)
      await carregar()
    } catch (err) {
      setErroPagina(err.message)
      setDesconectar(null)
    } finally {
      setOcupado(false)
    }
  }

  function abrirSandboxExistente(conexao) {
    resetarFluxo('PLUGGY')
    setConexaoPluggy(conexao)
    setPasso(3)
    setFluxoAberto(true)
  }

  const passos = totalPassos(provedor)
  const tituloPasso = passo === 1 ? p.stepCredential : passo === 2 ? p.stepAccount : p.stepSandbox

  return (
    <div>
      <PageHeader
        kicker={p.kickerOp}
        title={p.conexoesTitle}
        subtitle={p.conexoesSub}
        actions={podeLigar ? <Button onClick={abrirFluxo} disabled={!contas.length}>{p.linkBank}</Button> : null}
      />

      {erroPagina ? <Banner tone="error" className="mb-4">{erroPagina}</Banner> : null}

      {carregando ? <p className="t-body text-texto-secundario">{t.shell.loading}</p> : null}

      {!carregando && contas.length === 0 ? (
        <Empty action={podeConta ? <Link to="/configuracoes/contas"><Button>{p.registerAccount}</Button></Link> : undefined}>
          {p.noAccountsLink}
        </Empty>
      ) : null}

      {!carregando && contas.length > 0 ? (
        <>
          {ligadas === 0 ? (
            <Banner tone="info" className="mb-4">
              {p.noneLinked}
            </Banner>
          ) : null}
          <Table
            columns={[p.colAccount, p.colOrigin, p.colBalance, p.colStatus, '']}
            footer={<span>{interpolate(p.footerLinked, { n: ligadas, s: ligadas === 1 ? '' : 's', m: contas.length - ligadas, ms: contas.length - ligadas === 1 ? '' : 'is' })}</span>}
          >
            {contas.map((conta) => {
              const conexao = porConta.get(String(conta.idContaBancaria))
              const erro = conexao ? (erroLinha[conexao.idConexao] || recorteErro(conexao.ultimoErro)) : ''
              const xpPendente = conexao?.provedor === 'XP'
              return (
                <tr key={conta.idContaBancaria}>
                  <Td>
                    <div className="flex items-center gap-3">
                      <BankLogo bank={conta.nomeInstituicao} size={28} />
                      <span>
                        {conta.nomeInstituicao}
                        <span className="mt-0.5 block t-apoio text-faint">{conta.agencia} / {conta.numeroConta}</span>
                      </span>
                    </div>
                  </Td>
                  <Td>
                    {rotuloOrigem(conexao?.provedor, p)}
                    {xpPendente ? <span className="mt-0.5 block t-apoio text-faint">{p.xpPending}</span> : null}
                    {erro ? <span className="mt-1 block t-apoio text-erro">{erro}</span> : null}
                  </Td>
                  <Td className="num">{conta.saldo == null ? '—' : money(conta.saldo)}</Td>
                  <Td>
                    {selo(conexao?.status, Boolean(conexao), p)}
                    {conexao?.ultimaSincronizacao ? (
                      <span className="mt-1 block t-apoio text-faint">{dateTime(conexao.ultimaSincronizacao)}</span>
                    ) : (
                      <span className="mt-1 block t-apoio text-faint">{conexao ? p.stillNoSync : p.badgeManual}</span>
                    )}
                  </Td>
                  <Td>
                    {conexao ? (
                      <div className="flex flex-wrap justify-end gap-1">
                        {conexao.provedor !== 'XP' ? (
                          <Button
                            variant="ghost"
                            className="h-8 px-2"
                            title={p.sync}
                            aria-label={p.sync}
                            disabled={ocupado}
                            onClick={() => setSincronizarAlvo(conexao)}
                          >
                            <RefreshCw size={14} />
                          </Button>
                        ) : null}
                        {podeLigar && conexao.provedor === 'PLUGGY' && conexao.status !== 'CONECTADA' ? (
                          <Button variant="ghost" className="h-8 px-2" disabled={ocupado} onClick={() => abrirSandboxExistente(conexao)}>
                            {p.sandbox}
                          </Button>
                        ) : null}
                        {podeLigar ? (
                        <Button
                          variant="ghost"
                          className="h-8 px-2"
                          title={p.disconnect}
                          aria-label={p.disconnect}
                          onClick={() => setDesconectar(conexao)}
                        >
                          <Unplug size={14} />
                        </Button>
                        ) : null}
                      </div>
                    ) : null}
                  </Td>
                </tr>
              )
            })}
          </Table>
        </>
      ) : null}

      <Modal
        wide
        open={fluxoAberto}
        onClose={fecharFluxo}
        title={p.linkBankTitle}
        subtitle={interpolate(p.stepOf, { n: passo, total: passos, title: tituloPasso })}
        footer={
          <>
            {passo > 1 ? <Button variant="secondary" onClick={() => { setErroFluxo(''); setPasso(passo - 1) }} disabled={ocupado}>{p.back}</Button> : (
              <Button variant="secondary" onClick={fecharFluxo}>{t.shell.cancel}</Button>
            )}
            <Button onClick={avancar} disabled={ocupado}>
              {passo === passos ? (provedor === 'PLUGGY' ? p.connectSandbox : p.linkAccount) : p.continue}
            </Button>
          </>
        }
      >
        <Tabs
          value={provedor}
          onChange={trocarProvedor}
          items={[
            { id: 'ITAU', label: p.itau },
            { id: 'XP', label: p.xp },
            { id: 'PLUGGY', label: p.openFinance },
          ]}
        />

        {erroFluxo ? <Banner tone="error" className="mt-4">{erroFluxo}</Banner> : null}

        {passo === 1 ? (
          <div className="mt-5 space-y-3">
            <p className="t-body text-texto-secundario">
              {provedor === 'ITAU' && p.itauHint}
              {provedor === 'XP' && p.xpHint}
              {provedor === 'PLUGGY' && p.pluggyHint}
            </p>
            {credencialAtiva ? <Badge tone="success">{p.credSaved}</Badge> : null}
            <Field label={p.clientId}>
              <Input value={clientId} onChange={(e) => setClientId(e.target.value)} autoComplete="off" />
            </Field>
            <Field label={provedor === 'XP' ? p.certPath : p.clientSecret}>
              <Input value={clientSecret} onChange={(e) => setClientSecret(e.target.value)} type={provedor === 'XP' ? 'text' : 'password'} autoComplete="off" />
            </Field>
            {provedor === 'XP' ? (
              <Field label={p.signKey}>
                <Input value={extra} onChange={(e) => setExtra(e.target.value)} type="password" autoComplete="off" />
              </Field>
            ) : null}
            <button type="button" className="t-label" onClick={() => setComoObter((v) => !v)}>
              {comoObter ? p.hideHowTo : p.howTo}
            </button>
            {comoObter ? (
              <p className="t-apoio text-texto-secundario">
                {provedor === 'ITAU' && p.howItau}
                {provedor === 'XP' && p.howXp}
                {provedor === 'PLUGGY' && p.howPluggy}
              </p>
            ) : null}
          </div>
        ) : null}

        {passo === 2 ? (
          <div className="mt-5 space-y-3">
            <p className="t-body text-texto-secundario">
              {p.agencyFrom}{' '}
              <Link className="t-label" to="/configuracoes/contas">{p.configAccounts}</Link>.
            </p>
            <Field label={p.account}>
              <Select value={contaId} onChange={(e) => setContaId(e.target.value)}>
                <option value="">{p.select}</option>
                {contasDoProvedor.map((conta) => (
                  <option key={conta.idContaBancaria} value={conta.idContaBancaria}>
                    {conta.nomeInstituicao} · {conta.agencia} / {conta.numeroConta}
                  </option>
                ))}
              </Select>
            </Field>
            {provedor === 'ITAU' ? (
              <>
                <Field label={p.type}>
                  <Select value={tipoConta} onChange={(e) => setTipoConta(e.target.value)}>
                    <option value="current_account">{p.checking}</option>
                    <option value="savings_account">{p.savings}</option>
                  </Select>
                </Field>
                <Field label={p.digitHint}>
                  <Input value={digito} onChange={(e) => setDigito(e.target.value)} inputMode="numeric" />
                </Field>
              </>
            ) : null}
            {provedor === 'XP' ? (
              <>
                <Field label={p.certCname}>
                  <Input value={cname} onChange={(e) => setCname(e.target.value)} />
                </Field>
                <Field label={p.serverIps}>
                  <Input value={ips} onChange={(e) => setIps(e.target.value)} />
                </Field>
                <label className="t-body flex items-center gap-2">
                  <input type="checkbox" checked={avaliacao} onChange={(e) => setAvaliacao(e.target.checked)} />
                  {p.securityEval}
                </label>
              </>
            ) : null}
          </div>
        ) : null}

        {passo === 3 ? (
          <div className="mt-5 space-y-3">
            <p className="t-body text-texto-secundario">
              {p.sandboxLogin}
            </p>
            <Field label={t.user}>
              <Input value={usuario} onChange={(e) => setUsuario(e.target.value)} />
            </Field>
            <Field label={t.password}>
              <Input value={senha} onChange={(e) => setSenha(e.target.value)} type="password" placeholder="password-ok" />
            </Field>
            <Field label={p.confirmCode}>
              <Input value={mfa} onChange={(e) => setMfa(e.target.value)} />
            </Field>
            <Field label={p.cpfSandbox}>
              <Input value={cpf} onChange={(e) => setCpf(e.target.value)} placeholder="761.092.776-73" />
            </Field>
          </div>
        ) : null}
      </Modal>

      <Modal
        open={!!sincronizarAlvo}
        onClose={() => setSincronizarAlvo(null)}
        title={p.sync}
        subtitle={sincronizarAlvo ? `${rotuloOrigem(sincronizarAlvo.provedor, p)} · ${sincronizarAlvo.agencia} / ${sincronizarAlvo.numeroConta}` : ''}
        footer={
          <>
            <Button variant="secondary" onClick={() => setSincronizarAlvo(null)}>{t.shell.cancel}</Button>
            <Button onClick={confirmarSincronizar} disabled={ocupado}>{p.sync}</Button>
          </>
        }
      >
        <div className="grid gap-3 sm:grid-cols-2">
          <Field label={p.from}>
            <Input type="date" value={inicio} onChange={(e) => setInicio(e.target.value)} />
          </Field>
          <Field label={p.until}>
            <Input type="date" value={fim} onChange={(e) => setFim(e.target.value)} />
          </Field>
        </div>
      </Modal>

      <Modal
        title={p.disconnect}
        open={!!desconectar}
        onClose={() => setDesconectar(null)}
        footer={
          <>
            <Button variant="secondary" onClick={() => setDesconectar(null)}>{t.shell.cancel}</Button>
            <Button onClick={confirmarDesconectar} disabled={ocupado}>{p.disconnect}</Button>
          </>
        }
      >
        <p className="t-body text-texto-secundario">{p.disconnectBody}</p>
      </Modal>
      <Toast message={toast} />
    </div>
  )
}
