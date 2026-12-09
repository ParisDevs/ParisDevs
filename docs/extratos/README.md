# Fixtures de QA — extratos

Arquivos para testar `/extratos`, `/extratos/:id` e `/extratos/importar`. Prompt do agente: [PROMPT-QA.md](PROMPT-QA.md).

Conta-alvo do OFX oficial (seed, filial Classique / Carlos): Itaú **341**, número **12345-6**. Datas em **novembro 2026** — mude o mês na topbar; dezembro vazio é recorte, não falha.

| Arquivo | Canal | O que prova |
|---|---|---|
| `01-itau-classique-nov2026.ofx` | Servidor `POST /extratos` | Casa conta; crédito; débito; transferência (`transfer`); valor zero = ignoradas |
| `02-itau-classique-duplicata.ofx` | Servidor | Mesmo FITID `QA-ITAU-NOV-001` + uma linha nova |
| `03-conta-inexistente.ofx` | Servidor | Conta `00000-0` não cadastrada |
| `04-sem-fitid.ofx` | Servidor | Transação sem FITID |
| `05-ofx-quebrado.ofx` | Servidor | OFX inválido |
| `06-qfx-navegador.qfx` | Só browser | QFX ≠ `POST /extratos` |
| `07-lancamentos.csv` | Browser | CSV `;` com data/descrição/valor; uma TED transferência |
| `08-csv-sem-colunas.csv` | Browser | Sem colunas de data/valor |
| `09-extrato.txt` | Browser | Linhas com data e valor misturados |
| `10-lancamentos.xml` | Browser | Nós `<lancamento>` |
| `11-ofx-sem-transacoes.ofx` | Servidor | Extrato válido sem `STMTTRN` |
| `12-pdf-texto.pdf` | Browser | PDF mínimo; confiança baixa |
| `13-nao-aceito.exe` | Dropzone | Extensão recusada |

Não envie CSV/PDF/QFX ao endpoint OFX. Máximo OFX no servidor: 5 MB. Origem gravada: OFX = `IMPORTACAO` (não exclui na UI); CSV/manual = `MANUAL`.
