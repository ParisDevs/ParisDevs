import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Banner, Button, Card, Empty, Field, Input, Kpi, PageHeader, Select, Table, Td } from '@/views/ui'
import { Dropzone } from '@/views/features/documentos/components/Dropzone'
import { formatFromName, parseByFormat, validateImportFile } from '@/models/domain/statementImport'
import { linhaJaExistente, operacaoDaLinha } from '@/models/domain/extratoLancamento'
import { inScope, mapConta, mapOperacao } from '@/models/domain/dashboardBanking'
import { listarContasBancarias } from '@/models/api/contaBancariaService'
import { cadastrarOperacao, listarOperacoes } from '@/models/api/operacaoService'
import { importarExtratoOfx, previsualizarExtratoOfx } from '@/models/api/extratoService'
import { money, monthLong } from '@/lib/format'
import { interpolate, useI18n } from '@/lib/i18n'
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

function mesPredominante(linhas) {
  const counts = {}
  for (const r of linhas) {
    const m = String(r.date || '').slice(0, 7)
    if (/^\d{4}-\d{2}$/.test(m)) counts[m] = (counts[m] || 0) + 1
  }
  return Object.entries(counts).sort((a, b) => b[1] - a[1])[0]?.[0] || ''
}

export function ImportarExtratoPage() {
  const { t } = useI18n()
  const p = t.pages
  const { scope, setPeriod } = useAppViewModel()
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
  const [reading, setReading] = useState(false)
  const [previaStats, setPreviaStats] = useState({ novas: 0, duplicadas: 0, ignoradas: 0 })
  const [manual, setManual] = useState({ date: '', description: '', amount: '', counterparty: '', document: '' })
  const matchedAccountIdRef = useRef('')
  const previaSeqRef = useRef(0)

  const scopedAccounts = useMemo(
    () => contas.filter((a) => inScope(a.companyId, scope)),
    [contas, scope],
  )
  const account = scopedAccounts.find((a) => a.id === accountId)
  const invalid = !backendOfx && rows.some((r) => r.missing.length > 0)
  const importaveis = rows.filter((r) => !r.possibleDuplicate && r.amount !== 0 && !(r.missing || []).length)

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
    setReading(false)
    setPreviaStats({ novas: 0, duplicadas: 0, ignoradas: 0 })
  }

  function aplicarPreviaOfx(previa, contaId) {
    const linhas = (previa?.transacoes || []).map(linhaDoBackend)
    const comDup = comDuplicidade(linhas, contaId)
    setRows(comDup)
    setPreviaStats({
      novas: comDup.filter((r) => !r.possibleDuplicate && r.amount !== 0).length,
      duplicadas: Number(previa?.duplicadas ?? comDup.filter((r) => r.possibleDuplicate).length),
      ignoradas: Number(previa?.ignoradas ?? 0),
    })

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
    setReading(true)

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
        setError(err.message || p.stmtNeedRows)
        setRows([])
        setWarning('')
      } finally {
        if (seq === previaSeqRef.current) setReading(false)
      }
      return
    }

    try {
      const text = await readFile(file)
      const parsed = parseByFormat(fmt, text)
      const comDup = comDuplicidade(parsed.rows)
      setRows(comDup)
      setWarning(parsed.warning ?? '')
      setPreviaStats({
        novas: comDup.filter((r) => !r.possibleDuplicate).length,
        duplicadas: comDup.filter((r) => r.possibleDuplicate).length,
        ignoradas: 0,
      })
    } catch {
      setError(p.stmtNeedRows)
      setRows([])
    } finally {
      setReading(false)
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
        setError(p.stmtAllDup)
        return
      }
      if (!importadas) {
        setError(p.stmtNeedRows)
        return
      }

      const partes = [interpolate(p.stmtImported, { n: importadas })]
      if (duplicadas) partes.push(interpolate(p.stmtImportedDups, { n: duplicadas }))
      if (ignoradas) partes.push(interpolate(p.stmtImportedZero, { n: ignoradas }))
      irParaLista(rows, partes.join(' '))
    } catch (err) {
      setError(err.message || 'Não foi possível importar o arquivo OFX.')
    } finally {
      setSaving(false)
    }
  }

  function irParaLista(linhas, extraToast) {
    const mes = mesPredominante(linhas)
    if (mes) setPeriod(mes)
    const avisoMes = mes ? ` ${interpolate(p.stmtImportedMonth, { period: monthLong(mes) })}` : ''
    navigate('/extratos', { state: { toast: `${extraToast}${avisoMes}` } })
  }

  async function confirm() {
    if (!account) {
      setError(p.stmtNeedAccount)
      return
    }
    if (!rows.length) {
      setError(p.stmtNeedRows)
      return
    }
    if (invalid) {
      setError(p.stmtFixFields)
      return
    }

    if (backendOfx) {
      await confirmarOfxBackend()
      return
    }

    const novas = rows.filter((row) => !linhaJaExistente(row, operacoes, account.id))
    if (!novas.length) {
      setError(p.stmtAllDup)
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
        setError(p.stmtAllDup)
        return
      }
      setOperacoes((prev) => [...gravadas, ...prev])
      const puladas = rows.length - gravadas.length
      const extra = puladas
        ? `${interpolate(p.stmtImported, { n: gravadas.length })} ${interpolate(p.stmtImportedDups, { n: puladas })}`
        : interpolate(p.stmtImported, { n: gravadas.length })
      irParaLista(novas, extra)
    } catch (err) {
      setError(err.message || 'Não foi possível gravar o extrato.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <div>
      <PageHeader
        kicker={p.stmtTitle}
        title={p.stmtImportTitle}
        subtitle={p.stmtImportSub}
        actions={
          <Link to="/extratos">
            <Button variant="secondary">{p.stmtBackList}</Button>
          </Link>
        }
      />

      {error ? (
        <Banner tone="error" className="mb-4">
          {error}
        </Banner>
      ) : null}

      {!scopedAccounts.length ? (
        <Empty
          action={
            <Link to="/configuracoes/contas">
              <Button>{p.stmtGoAccounts}</Button>
            </Link>
          }
        >
          {p.stmtNoAccountScope}
        </Empty>
      ) : (
        <div className="grid gap-4 lg:grid-cols-2">
          <Card className="space-y-4">
            <Field label={p.stmtRefAccount}>
              <Select value={accountId} onChange={(e) => setAccountId(e.target.value)}>
                {scopedAccounts.map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.bank} {a.number}
                    {a.filialNome ? ` · ${a.filialNome}` : ''}
                  </option>
                ))}
              </Select>
            </Field>
            <Dropzone
              accept={ACCEPT}
              title={reading ? p.stmtReading : p.stmtDropTitle}
              hint={
                <>
                  <span className="block font-medium text-texto">{p.stmtDropHintOfx}</span>
                  <span className="mt-1 block">{p.stmtDropHintOther}</span>
                </>
              }
              fileName={reading ? '' : fileName}
              hover={hover}
              reading={reading}
              onFile={onFile}
              onHover={setHover}
            />
            {warning ? <Banner tone="alert">{warning}</Banner> : null}
            {format ? <p className="t-apoio">{interpolate(p.stmtFormat, { format: format.toUpperCase() })}</p> : null}
            {format === 'ofx' && !backendOfx ? <Banner tone="info">{p.stmtQfxNote}</Banner> : null}
            {backendOfx && matchedAccount ? (
              <p className="t-apoio">{interpolate(p.stmtOfxAccount, { account: matchedAccount })}</p>
            ) : null}
            {backendOfx && accountNotice ? <Banner tone="info">{p.stmtOfxAdjusted}</Banner> : null}
          </Card>
          {backendOfx ? (
            <Card className="space-y-4">
              <h2 className="t-h3">{p.stmtOfxCardTitle}</h2>
              <p className="t-apoio">{p.stmtOfxCardBody}</p>
              <div className="grid gap-3 sm:grid-cols-2">
                <Kpi label={p.stmtKpiNew} value={String(previaStats.novas)} />
                <Kpi label={p.stmtKpiDup} value={String(previaStats.duplicadas)} />
                <Kpi label={p.stmtKpiZero} value={String(previaStats.ignoradas)} />
                <Kpi label={p.stmtKpiMatched} value={matchedAccount || '—'} />
              </div>
            </Card>
          ) : (
            <Card className="space-y-4">
              <h2 className="t-h3">{p.stmtManualCardTitle}</h2>
              <p className="t-apoio">{p.stmtManualCardBody}</p>
              <Field label={p.stmtManualDate}>
                <Input type="date" value={manual.date} onChange={(e) => setManual({ ...manual, date: e.target.value })} />
              </Field>
              <Field label={p.stmtManualDesc}>
                <Input value={manual.description} onChange={(e) => setManual({ ...manual, description: e.target.value })} />
              </Field>
              <Field label={p.stmtManualAmount}>
                <Input value={manual.amount} onChange={(e) => setManual({ ...manual, amount: e.target.value })} />
              </Field>
              <Field label={p.stmtManualParty}>
                <Input value={manual.counterparty} onChange={(e) => setManual({ ...manual, counterparty: e.target.value })} />
              </Field>
              <Field label={p.stmtManualDoc}>
                <Input value={manual.document} onChange={(e) => setManual({ ...manual, document: e.target.value })} />
              </Field>
              <Button variant="secondary" onClick={addManualRow} disabled={!scopedAccounts.length}>
                {p.stmtAddPreview}
              </Button>
            </Card>
          )}
        </div>
      )}

      <div className="mt-6">
        <h2 className="t-h2 mb-3">{interpolate(p.stmtPreview, { n: summary.count })}</h2>
        {summary.count ? (
          <p className="t-apoio mb-3">
            {p.stmtKpiIn} {money(summary.entradas)} · {p.stmtKpiOut} {money(summary.saidas)}
            {summary.dups ? ` · ${summary.dups} ${p.stmtKpiDup.toLowerCase()}` : ''}
          </p>
        ) : null}
        <Table
          columns={[p.stmtColDate, p.stmtColDesc, p.stmtManualParty, p.stmtManualDoc, p.stmtColValue, p.stmtConfidence, p.stmtColActions]}
          empty={!rows.length ? <Empty>{p.stmtPreviewEmpty}</Empty> : null}
        >
          {rows.map((r) => (
            <tr key={r.id} className={r.possibleDuplicate ? 'bg-alerta/40' : undefined}>
              <Td>
                {backendOfx ? (
                  <span>{r.date}</span>
                ) : (
                  <Input type="date" value={r.date} onChange={(e) => updateRow(r.id, { date: e.target.value })} />
                )}
              </Td>
              <Td>
                {backendOfx ? (
                  <span>{r.description}</span>
                ) : (
                  <Input value={r.description} onChange={(e) => updateRow(r.id, { description: e.target.value })} />
                )}
              </Td>
              <Td>
                {backendOfx ? (
                  <span>{r.counterparty}</span>
                ) : (
                  <Input value={r.counterparty} onChange={(e) => updateRow(r.id, { counterparty: e.target.value })} />
                )}
              </Td>
              <Td>
                {backendOfx ? (
                  <span>{r.document}</span>
                ) : (
                  <Input value={r.document} onChange={(e) => updateRow(r.id, { document: e.target.value })} />
                )}
              </Td>
              <Td>
                {backendOfx ? (
                  <span>{money(r.amount)}</span>
                ) : (
                  <Input value={String(r.amount)} onChange={(e) => updateRow(r.id, { amount: Number(e.target.value) })} />
                )}
              </Td>
              <Td>
                {r.confidence}%
                {r.missing.length ? (
                  <span className="t-apoio mt-1 block text-erro">{interpolate(p.stmtMissing, { fields: r.missing.join(', ') })}</span>
                ) : null}
                {r.possibleDuplicate ? <span className="t-apoio mt-1 block text-alerta-texto">{p.stmtDupRow}</span> : null}
              </Td>
              <Td>
                {backendOfx ? (
                  <span className="t-apoio text-faint">—</span>
                ) : (
                  <Button variant="ghost" onClick={() => setRows((prev) => prev.filter((x) => x.id !== r.id))}>
                    {p.stmtRemoveRow}
                  </Button>
                )}
              </Td>
            </tr>
          ))}
        </Table>
        <div className="mt-4 flex flex-wrap gap-2">
          <Button
            onClick={confirm}
            disabled={
              saving ||
              invalid ||
              !scopedAccounts.length ||
              (backendOfx ? previaStats.novas === 0 : !importaveis.length)
            }
          >
            {saving ? p.stmtSaving : p.stmtConfirm}
          </Button>
          <Button
            variant="secondary"
            onClick={() => {
              setError('')
              limparPrevia()
            }}
          >
            {p.stmtClearPreview}
          </Button>
        </div>
      </div>
    </div>
  )
}
