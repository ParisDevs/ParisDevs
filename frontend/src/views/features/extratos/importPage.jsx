import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Banner, Button, Card, Empty, Field, Input, PageHeader, Select, Table, Td, Toast } from '@/views/ui'
import { Dropzone } from '@/views/features/documentos/components/Dropzone'
import { formatFromName, parseByFormat, validateImportFile } from '@/models/domain/statementImport'
import { linhaJaExistente, operacaoDaLinha } from '@/models/domain/extratoLancamento'
import { inScope, mapConta, mapOperacao } from '@/models/domain/dashboardBanking'
import { listarContasBancarias } from '@/models/api/contaBancariaService'
import { cadastrarOperacao, listarOperacoes } from '@/models/api/operacaoService'
import { importarExtratoOfx, previsualizarExtratoOfx } from '@/models/api/extratoService'
import { money } from '@/lib/format'
import { useAppViewModel } from '@/viewmodels/AppViewModel'


const ACCEPT = '.ofx,.qfx,.csv,.pdf,.txt,.xml,application/ofx,text/csv,application/pdf,text/plain,application/xml,text/xml'
const OFX_BACKEND_MAX_BYTES = 5 * 1024 * 1024

function readFile(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result ?? ''))
    reader.onerror = () => reject(new Error('Falha ao ler o arquivo.'))
    reader.readAsText(file)
  })
}

function linhaDoBackend(transacao, index) {
  const valor = Number(transacao?.valor)
  const row = {
    id: transacao?.identificador || `ofx-${index}`,
    date: String(transacao?.data ?? '').slice(0, 10),
    description: String(transacao?.descricao || transacao?.observacao || 'Movimentação OFX').trim(),
    counterparty: '',
    document: '',
    amount: Number.isFinite(valor) ? valor : 0,
    fitId: transacao?.identificador || '',
    confidence: 95,
  }
  const missing = []
  if (!row.date) missing.push('data')
  if (!row.description) missing.push('descrição')
  if (!Number.isFinite(row.amount) || row.amount === 0) missing.push('valor')
  return { ...row, missing }
}

export function ImportarExtratoPage() {
  const { scope } = useAppViewModel()
  const navigate = useNavigate()
  const [contas, setContas] = useState([])
  const [operacoes, setOperacoes] = useState([])
  const [accountId, setAccountId] = useState('')
  const [hover, setHover] = useState(false)
  const [saving, setSaving] = useState(false)
  const [fileName, setFileName] = useState('')
  const [format, setFormat] = useState(null)
  const [arquivo, setArquivo] = useState(null)
  const [backendOfx, setBackendOfx] = useState(false)
  const [matchedAccount, setMatchedAccount] = useState('')
  const [accountNotice, setAccountNotice] = useState('')
  const [error, setError] = useState('')
  const [warning, setWarning] = useState('')
  const [rows, setRows] = useState([])
  const [toast, setToast] = useState(null)
  const [manual, setManual] = useState({ date: '', description: '', amount: '', counterparty: '', document: '' })
  const matchedAccountIdRef = useRef('')
  const previaSeqRef = useRef(0)

  const scopedAccounts = useMemo(
    () => contas.filter((a) => inScope(a.companyId, scope)),
    [contas, scope],
  )
  const account = scopedAccounts.find((a) => a.id === accountId)
  const invalid = rows.some((r) => r.missing.length > 0)

  useEffect(() => {
    let ativo = true
    Promise.all([listarContasBancarias(), listarOperacoes()])
      .then(([contasDto, opsDto]) => {
        if (!ativo) return
        const mappedContas = (contasDto || []).map(mapConta).filter((a) => a.id)
        const byId = Object.fromEntries(mappedContas.map((a) => [a.id, a]))
        setContas(mappedContas)
        setOperacoes((opsDto || []).map((dto) => mapOperacao(dto, byId)).filter((t) => t.id))
      })
      .catch(() => {
        if (ativo) setError('Não foi possível consultar as contas para importar.')
      })
    return () => {
      ativo = false
    }
  }, [])

  useEffect(() => {
    setAccountId((current) => (scopedAccounts.some((a) => a.id === current) ? current : (scopedAccounts[0]?.id ?? '')))
  }, [scopedAccounts])

  useEffect(() => {
    setRows((prev) => {
      if (!prev.length) return prev
      return prev.map((row) => ({
        ...row,
        possibleDuplicate: linhaJaExistente(row, operacoes, accountId),
      }))
    })
  }, [accountId, operacoes])

  useEffect(() => {
    if (!backendOfx || !arquivo || !accountId) return
    if (String(matchedAccountIdRef.current) === String(accountId)) return

    let ativo = true
    const seq = ++previaSeqRef.current

    // A conta foi trocada manualmente: revalida o arquivo contra ela.
    previsualizarExtratoOfx(arquivo, accountId)
      .then((previa) => {
        if (!ativo || seq !== previaSeqRef.current) return
        matchedAccountIdRef.current = String(previa?.idContaBancaria ?? accountId)
        aplicarPreviaOfx(previa, accountId)
        setAccountNotice('')
        setError('')
      })
      .catch((err) => {
        if (!ativo || seq !== previaSeqRef.current) return
        matchedAccountIdRef.current = ''
        setRows([])
        setWarning('')
        setError(err.message || 'A conta selecionada não corresponde ao arquivo OFX.')
      })

    return () => {
      ativo = false
    }
  }, [accountId, backendOfx, arquivo])

  function comDuplicidade(lista, contaId = accountId, base = operacoes) {
    return lista.map((row) => ({
      ...row,
      possibleDuplicate: linhaJaExistente(row, base, contaId),
    }))
  }

  const summary = useMemo(() => ({
    count: rows.length,
    entradas: rows.filter((r) => r.amount > 0).reduce((s, r) => s + r.amount, 0),
    saidas: rows.filter((r) => r.amount < 0).reduce((s, r) => s + Math.abs(r.amount), 0),
    dups: rows.filter((r) => r.possibleDuplicate).length,
  }), [rows])

  function limparPrevia() {
    previaSeqRef.current += 1
    matchedAccountIdRef.current = ''
    setRows([])
    setFileName('')
    setWarning('')
    setFormat(null)
    setArquivo(null)
    setBackendOfx(false)
    setMatchedAccount('')
    setAccountNotice('')
  }

  function aplicarPreviaOfx(previa, contaId) {
    const linhas = (previa?.transacoes || []).map(linhaDoBackend)
    setRows(comDuplicidade(linhas, contaId))

    const numero = previa?.numeroContaVinculada || previa?.conta?.numeroConta || ''
    const instituicao = previa?.nomeInstituicao || ''
    setMatchedAccount([instituicao, numero].filter(Boolean).join(' · '))

    const duplicadas = Number(previa?.duplicadas ?? 0)
    const ignoradas = Number(previa?.ignoradas ?? 0)
    const avisos = []
    if (!linhas.length && !ignoradas) {
      avisos.push('Não encontramos transações OFX neste arquivo.')
    }
    if (duplicadas > 0) {
      avisos.push(`${duplicadas} transação(ões) já existem nesta conta e não serão importadas novamente.`)
    }
    if (ignoradas > 0) {
      avisos.push(`${ignoradas} transação(ões) com valor zero foram ignoradas.`)
    }
    setWarning(avisos.join(' '))

    return linhas
  }

  async function onFile(file) {
    const problem = validateImportFile(file)
    if (problem) {
      setError(problem)
      limparPrevia()
      return
    }
    const fmt = formatFromName(file.name)
    if (!fmt) return
    const usarBackend = fmt === 'ofx' && file.name.toLowerCase().endsWith('.ofx')

    if (usarBackend && file.size > OFX_BACKEND_MAX_BYTES) {
      setError('O arquivo OFX excede o limite de 5 MB do servidor.')
      limparPrevia()
      return
    }

    setError('')
    setWarning('')
    setAccountNotice('')
    setRows([])
    setMatchedAccount('')
    setFileName(file.name)
    setFormat(fmt)
    setArquivo(file)
    setBackendOfx(usarBackend)

    if (usarBackend) {
      const seq = ++previaSeqRef.current
      // Segura o efeito de troca de conta até esta prévia responder.
      matchedAccountIdRef.current = accountId
      try {
        // Prévia sem conta: o servidor identifica a conta pelo próprio OFX.
        const previa = await previsualizarExtratoOfx(file)
        if (seq !== previaSeqRef.current) return

        const contaId = previa?.idContaBancaria != null ? String(previa.idContaBancaria) : ''
        matchedAccountIdRef.current = contaId
        aplicarPreviaOfx(previa, contaId)

        if (contaId && contaId !== accountId) {
          setAccountNotice('A conta de referência foi ajustada para a conta informada no arquivo OFX.')
          setAccountId(contaId)
        } else {
          setAccountNotice('')
        }
      } catch (err) {
        if (seq !== previaSeqRef.current) return
        matchedAccountIdRef.current = ''
        setError(err.message || 'Não foi possível ler o arquivo OFX no servidor.')
        setRows([])
        setWarning('')
      }
      return
    }

    try {
      const text = await readFile(file)
      const parsed = parseByFormat(fmt, text)
      setRows(comDuplicidade(parsed.rows))
      setWarning(parsed.warning ?? '')
    } catch {
      setError('Não foi possível ler o conteúdo do arquivo.')
      setRows([])
    }
  }

  function updateRow(id, patch) {
    setRows((prev) => prev.map((r) => {
      if (r.id !== id) return r
      const next = { ...r, ...patch }
      const missing = []
      if (!next.date) missing.push('data')
      if (!next.description.trim()) missing.push('descrição')
      if (!Number.isFinite(next.amount) || next.amount === 0) missing.push('valor')
      return { ...next, missing, possibleDuplicate: linhaJaExistente(next, operacoes, accountId) }
    }))
  }

  function addManualRow() {
    const amount = Number(manual.amount.replace(',', '.'))
    if (!manual.date || !manual.description.trim() || !Number.isFinite(amount) || amount === 0) {
      setError('Preencha data, descrição e valor para a linha manual.')
      return
    }
    const row = {
      id: `m-${Date.now()}`,
      date: manual.date,
      description: manual.description.trim(),
      counterparty: manual.counterparty.trim(),
      document: manual.document.trim(),
      amount,
      fitId: '',
      confidence: 100,
      missing: [],
    }
    setRows((prev) => comDuplicidade([...prev, row]))
    setManual({ date: '', description: '', amount: '', counterparty: '', document: '' })
    setError('')
  }

  async function confirmarOfxBackend() {
    if (!arquivo) {
      setError('Selecione novamente o arquivo OFX para importar.')
      return
    }
    setSaving(true)
    setError('')
    try {
      const resultado = await importarExtratoOfx(arquivo, account.id)
      const importadas = Number(resultado?.importadas ?? 0)
      const duplicadas = Number(resultado?.duplicadas ?? 0)
      const ignoradas = Number(resultado?.ignoradas ?? 0)

      if (!importadas && duplicadas) {
        setError('Estas linhas já estão no extrato. Nenhum lançamento novo foi gravado.')
        return
      }
      if (!importadas) {
        setError(ignoradas
          ? `Não há movimentações para importar: ${ignoradas} transação(ões) têm valor zero.`
          : 'Não há movimentações novas para importar.')
        return
      }

      const partes = [`${importadas} lançamento(s) importados.`]
      if (duplicadas) partes.push(`${duplicadas} já existiam e não foram somados de novo.`)
      if (ignoradas) partes.push(`${ignoradas} com valor zero foram ignoradas.`)
      setToast(partes.join(' '))
      setTimeout(() => navigate('/extratos'), 600)
    } catch (err) {
      setError(err.message || 'Não foi possível importar o arquivo OFX.')
    } finally {
      setSaving(false)
    }
  }

  async function confirm() {
    if (!account) {
      setError('Selecione a conta de referência.')
      return
    }
    if (!rows.length) {
      setError('Não há movimentações para importar.')
      return
    }
    if (invalid) {
      setError('Corrija os campos obrigatórios antes de confirmar.')
      return
    }

    if (backendOfx) {
      await confirmarOfxBackend()
      return
    }

    const novas = rows.filter((row) => !linhaJaExistente(row, operacoes, account.id))
    if (!novas.length) {
      setError('Estas linhas já estão no extrato. O saldo não foi alterado.')
      return
    }
    setSaving(true)
    setError('')
    try {
      const gravadas = []
      for (const row of novas) {
        try {
          const dto = await cadastrarOperacao(operacaoDaLinha(row, account.id))
          gravadas.push(mapOperacao(dto, { [account.id]: account }))
        } catch (err) {
          if (!/já existe/i.test(err.message || '')) throw err
        }
      }
      if (!gravadas.length) {
        setError('Estas linhas já estão no extrato. O saldo não foi alterado.')
        return
      }
      setOperacoes((prev) => [...gravadas, ...prev])
      const puladas = rows.length - gravadas.length
      setToast(puladas
        ? `${gravadas.length} lançamento(s) gravados. ${puladas} já existiam e não foram somados de novo.`
        : 'Importação gravada. O saldo da conta e o dashboard incluem estes lançamentos.')
      setTimeout(() => navigate('/extratos'), 600)
    } catch (err) {
      setError(err.message || 'Não foi possível gravar o extrato.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <div>
      <PageHeader
        kicker="Extratos"
        title="Importar extrato"
        subtitle="OFX é validado e gravado no servidor. CSV, PDF, TXT, XML e QFX continuam sendo lidos no navegador. Extensão válida não garante extrato válido."
        actions={<Link to="/extratos"><Button variant="secondary">Voltar aos extratos</Button></Link>}
      />

      <div className="grid gap-4 lg:grid-cols-2">
        <Card className="space-y-4">
          <Field label="Conta de referência">
            <Select value={accountId} onChange={(e) => setAccountId(e.target.value)}>
              {scopedAccounts.map((a) => (
                <option key={a.id} value={a.id}>{a.bank} {a.number}{a.filialNome ? ` · ${a.filialNome}` : ''}</option>
              ))}
            </Select>
          </Field>
          <Dropzone
            accept={ACCEPT}
            hint="OFX até 5 MB · CSV, PDF, TXT, XML e QFX até 8 MB"
            fileName={fileName}
            hover={hover}
            error={error}
            onFile={onFile}
            onHover={setHover}
          />
          {warning ? <Banner tone="alert">{warning}</Banner> : null}
          {format ? <p className="t-apoio">Formato identificado: {format.toUpperCase()}</p> : null}
          {backendOfx && matchedAccount ? (
            <p className="t-apoio">Conta identificada no OFX: {matchedAccount}</p>
          ) : null}
          {backendOfx && accountNotice ? (
            <p className="t-apoio text-alerta-texto">{accountNotice}</p>
          ) : null}
        </Card>
        {backendOfx ? (
          <Card className="space-y-4">
            <h2 className="t-h3">Importação OFX no servidor</h2>
            <p className="t-apoio">
              O servidor valida a conta, evita duplicidades pelo FITID e grava o saldo informado no arquivo.
              A prévia abaixo é apenas para conferência.
            </p>
            <p className="t-apoio">
              Para incluir uma linha manual, use CSV/TXT/XML ou cadastre a operação diretamente em Operações.
            </p>
          </Card>
        ) : (
          <Card className="space-y-4">
            <h2 className="t-h3">Linha manual</h2>
            <p className="t-apoio">Disponível mesmo quando o arquivo não puder ser lido.</p>
            <Field label="Data"><Input type="date" value={manual.date} onChange={(e) => setManual({ ...manual, date: e.target.value })} /></Field>
            <Field label="Descrição"><Input value={manual.description} onChange={(e) => setManual({ ...manual, description: e.target.value })} /></Field>
            <Field label="Valor (negativo = saída)"><Input value={manual.amount} onChange={(e) => setManual({ ...manual, amount: e.target.value })} /></Field>
            <Field label="Contraparte"><Input value={manual.counterparty} onChange={(e) => setManual({ ...manual, counterparty: e.target.value })} /></Field>
            <Field label="Documento"><Input value={manual.document} onChange={(e) => setManual({ ...manual, document: e.target.value })} /></Field>
            <Button variant="secondary" onClick={addManualRow}>Adicionar à prévia</Button>
          </Card>
        )}
      </div>

      <div className="mt-6">
        <h2 className="t-h2 mb-3">Prévia ({summary.count})</h2>
        {summary.count ? (
          <p className="t-apoio mb-3">
            Entradas {money(summary.entradas)} · saídas {money(summary.saidas)}
            {summary.dups ? ` · ${summary.dups} possível(is) duplicidade(s)` : ''}
          </p>
        ) : null}
        <Table
          columns={['Data', 'Descrição', 'Contraparte', 'Documento', 'Valor', 'Confiança', '']}
          empty={!rows.length ? <Empty>Envie um arquivo ou inclua uma linha manual.</Empty> : null}
        >
          {rows.map((r) => (
            <tr key={r.id}>
              <Td>{backendOfx ? <span>{r.date}</span> : <Input type="date" value={r.date} onChange={(e) => updateRow(r.id, { date: e.target.value })} />}</Td>
              <Td>{backendOfx ? <span>{r.description}</span> : <Input value={r.description} onChange={(e) => updateRow(r.id, { description: e.target.value })} />}</Td>
              <Td>{backendOfx ? <span>{r.counterparty}</span> : <Input value={r.counterparty} onChange={(e) => updateRow(r.id, { counterparty: e.target.value })} />}</Td>
              <Td>{backendOfx ? <span>{r.document}</span> : <Input value={r.document} onChange={(e) => updateRow(r.id, { document: e.target.value })} />}</Td>
              <Td>{backendOfx ? <span>{String(r.amount)}</span> : <Input value={String(r.amount)} onChange={(e) => updateRow(r.id, { amount: Number(e.target.value) })} />}</Td>
              <Td>
                {r.confidence}%
                {r.missing.length ? <span className="block t-apoio text-erro">Falta: {r.missing.join(', ')}</span> : null}
                {r.possibleDuplicate ? <span className="block t-apoio text-alerta-texto">Possível duplicidade</span> : null}
              </Td>
              <Td>
                {backendOfx ? null : (
                  <Button variant="ghost" onClick={() => setRows((prev) => prev.filter((x) => x.id !== r.id))}>Remover</Button>
                )}
              </Td>
            </tr>
          ))}
        </Table>
        <div className="mt-4 flex gap-2">
          <Button onClick={confirm} disabled={!rows.length || saving}>{saving ? 'Gravando...' : 'Confirmar importação'}</Button>
          <Button variant="secondary" onClick={() => { setError(''); limparPrevia() }}>Limpar prévia</Button>
        </div>
        {error ? <p className="t-body mt-3 text-erro">{error}</p> : null}
      </div>
      <Toast message={toast} />
    </div>
  )
}
