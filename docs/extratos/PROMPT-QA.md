```text
Você é QA sênior do Paris Devs (React JSX MVVM + API Spring Boot). Teste só as telas /extratos, /extratos/:id e /extratos/importar. Textos novos não. Não altere código nem o parser OFX do servidor neste ciclo. Sem commit. Use os arquivos em docs/extratos/. Verifique no navegador ponta a ponta. Relatório em pt-BR.

## Ambiente

API :8080, Vite :5173 ou :5174. Login: carlos@techsolutions.com / senha123 (ADMINISTRADOR, filial Classique). Seed: conta Itaú 341 número 12345-6 (ativa). Recorte da topbar: mês YYYY-MM. Operações de exemplo vão até ~nov/2026; dezembro vazio é recorte, não API caída.

OFX oficial = POST /extratos/previa e POST /extratos/importar, só .ofx, máx 5 MB. Prévia não grava. Valor zero = ignoradas. Dedup FITID origem IMPORTACAO. Conta casa pelo número (normalizado) na filial do usuário; BANKID desempata. Truncar descrição/FITID 255. QFX/CSV/PDF/TXT/XML = parse no browser e cadastrarOperacao um a um (origem MANUAL). valorOperacao sempre positivo; direção RECEBIMENTO/PAGAMENTO. Texto "transfer" em categoria/razaoSocial: na lista pode aparecer com badge Transferência; totais gerenciais não somam como receita/despesa.

## Arquivos (docs/extratos/)

01-itau-classique-nov2026.ofx — caminho feliz servidor (inclui TED transferencia + valor 0).
02-itau-classique-duplicata.ofx — mesmo FITID QA-ITAU-NOV-001 + linha nova.
03-conta-inexistente.ofx — ACCTID 00000-0.
04-sem-fitid.ofx — STMTTRN sem FITID.
05-ofx-quebrado.ofx — lixo.
06-qfx-navegador.qfx — não pode ir ao POST /extratos.
07-lancamentos.csv — browser.
08-csv-sem-colunas.csv — browser, aviso.
09-extrato.txt — browser.
10-lancamentos.xml — browser.
11-ofx-sem-transacoes.ofx — servidor, zero STMTTRN.
12-pdf-texto.pdf — browser, confiança baixa.
13-nao-aceito.exe — dropzone recusa.

## Casos (obrigatório)

Lista
QA-E01 Dezembro na topbar: empty cita o mês, atalho para mês com dado, CTA Importar; não parece erro de API.
QA-E02 Trocar para novembro/2026: linhas, KPIs (entradas, saídas, líquido sem transfer, quantidade), badges de origem, transferência marcada se houver.
QA-E03 >50 linhas (se houver): paginação; rodapé total vs exibido.
QA-E04 Origem IMPORTACAO: célula ações "—" e tooltip; MANUAL: excluir.
QA-E05 Deep link /extratos/:id de um id da lista; se mudar o mês/filial e o lançamento sair do recorte, banner "existe, mas em outra filial/mês".
QA-E06 Sem categoria: link para /conciliacao/:id (se a rota existir).
QA-E07 Filtros com label visível; limpar filtros; kicker filial · mês.

Importar
QA-I01 Copy: OFX = servidor 5 MB; demais = navegador. Dropzone não trata PDF/CSV como OFX.
QA-I02 01-*.ofx: prévia com KPIs (novas, duplicadas, valor zero, conta casada Itaú 12345-6). Transferência visível. Confirmar habilitado se houver novas. Banner, não overlay.
QA-I03 Confirmar 01: origem IMPORTACAO; lista em novembro (se topbar era dezembro, ajusta o mês ou avisa).
QA-I04 Reenviar 01 ou enviar 02: duplicata destacada; confirmar desabilitado se só duplicata/zero; 02 pode ter 1 nova.
QA-I05 03: Banner conta não encontrada.
QA-I06 04: Banner FITID ausente / inválido.
QA-I07 05: Banner OFX inválido.
QA-I08 11: prévia sem novas (ou aviso sem transações); confirmar desabilitado.
QA-I09 06 .qfx: parse local; banner QFX ≠ endpoint; Network sem POST /extratos/previa.
QA-I10 07 CSV: prévia local; TED transferência; confirmar vira MANUAL na conta escolhida.
QA-I11 08 CSV: aviso sem colunas; não grava.
QA-I12 09 TXT e 10 XML: pelo menos uma linha na prévia.
QA-I13 12 PDF: aviso de confiança limitada ou empty com CTA manual — não POST OFX.
QA-I14 13 .exe: formato não aceito, mensagem específica.
QA-I15 Linha avulsa no formulário manual: origem MANUAL, não OFX.
QA-I16 Sem conta no recorte (se conseguir filtrar filial sem conta): empty + CTA /configuracoes/contas.

Rede
No DevTools, CSV/QFX/PDF/TXT/XML nunca disparam POST /extratos/previa nem /importar.

## Entrega

1. Tabela ID · pass/fail/blocked · nota.
2. P0/P1 com reprodução e arquivo usado.
3. O que o 01.ofx gravou (qtd, transferência, zero ignorado).
4. O que você não testou.
Sem commit. Sem consertar código a menos que um blocker impeça o roteiro — aí registre e siga.
```
