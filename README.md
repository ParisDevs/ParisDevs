# Paris Devs

Sistema interno de gestão financeira do **Grupo Paris 6**.

Integra extrato bancário (Itaú, Pluggy/Open Finance ou lançamento manual), conciliação, classificação assistida, fluxo de caixa e **DRE gerencial** no mesmo recorte — uma empresa ou o grupo.

A meta é reduzir o fechamento de cerca de **45 dias em planilha** para uma **visão diária** de caixa e resultado, sem tratar transferência interna como receita ou despesa.

| | |
|---|---|
| Cliente | Grupo Paris 6 · Cultura & Gastronomia |
| Tipo | Website interno (sem cadastro público) |
| Turma | ADS A · 3º semestre · Grupo 9 |
| Frontend | React 19 (JSX, MVVM) + Vite 8 |
| API | Spring Boot 4.1.1 · Java 21 · PostgreSQL · JWT · BCrypt |

Documentação complementar: [wiki](wiki/Home.md) · [especificação](docs/especificacao-plataforma-conciliacao-financeira.md) · [design brief](docs/design-brief-paris-devs.md) · [integrações bancárias](docs/manual-integracoes-bancarias.md) · [checklist de segurança](docs/checklist-seguranca.md)

---

## Sumário

1. [O que o produto faz](#o-que-o-produto-faz)
2. [Estado do repositório](#estado-do-repositório)
3. [Como rodar](#como-rodar)
4. [Como entrar](#como-entrar)
5. [Recorte, período e atalhos](#recorte-período-e-atalhos)
6. [Módulos e rotas](#módulos-e-rotas)
7. [Regras de domínio](#regras-de-domínio)
8. [Arquitetura](#arquitetura)
9. [Frontend](#frontend)
10. [Backend](#backend)
11. [Identidade visual](#identidade-visual)
12. [Documentos](#documentos)
13. [Equipe](#equipe)

---

## O que o produto faz

Não é um leitor de extrato. É a operação financeira do grupo:

```
banco / extrato → normalização → conciliação → classificação (analista) →
plano de contas → consolidação por CNPJ ou grupo → caixa e DRE → alertas
```

1. O administrador liga uma conta ao Itaú ou à Pluggy **ou** o analista lança / importa o movimento.
2. A sincronização grava operações em `operacao` (origem `ITAU`, `PLUGGY`, `IMPORTACAO` ou `MANUAL`). A XP ainda não tem GET de extrato.
3. O analista concilia e classifica sobre essas operações.
4. Fluxo de caixa e DRE gerencial leem o que já está no PostgreSQL.

Sandbox é o padrão. Produção do Itaú e da Pluggy só liga com flag explícita no servidor. Campo a campo: [manual de integrações](docs/manual-integracoes-bancarias.md).

### Papéis

| Papel | Uso |
|---|---|
| Gestor / sócio | Saldo, caixa e DRE do dia, no CNPJ ou no grupo |
| Analista / contador | Concilia, classifica e revisa a fila |
| Administrador | Usuários, CNPJ, contas, credenciais de banco e de IA |
| Auditor | Lê a trilha e os recortes |

Cargos no banco: `ADMINISTRADOR`, `CONTADOR`, `FINANCEIRO`, `GERENTE`.

Credencial de provedor e chave de IA: só `ADMINISTRADOR`. Sincronizar extrato: administrador, financeiro, gerente ou contador.

### Limites deste slice

- A DRE é **gerencial**. Ela não substitui a DRE contábil/fiscal.
- Transferência interna (texto com `transfer`) fica fora de receita e despesa.
- SSO (`/sso`) e MFA (`/verificacao`) são telas de demonstração e **não** emitem JWT.
- A fila de classificação por IA, a DRE comparativa, o fluxo de caixa, analytics e alertas ainda usam fixture local.
- Documentos, contas a pagar, contas a receber e plano de contas estão **comentados** no menu e nas rotas.

### Empresas de demonstração (seed)

| Unidade | Endereço | CNPJ |
|---|---|---|
| Paris 6 Classique (Matriz 24h) | Rua Haddock Lobo, 1240 – Jardins, São Paulo – SP | `12345678000190` |
| Paris 6 Vaudeville | Rua Haddock Lobo, 1159 – Cerqueira César, São Paulo – SP | `98765432000110` |
| Paris 6 (Aeroporto de Guarulhos) | Terminal 3, Embarque Internacional – Guarulhos – SP | `11222333000181` |
| Paris 6 Petit (Shopping Anália Franco) | Av. Regente Feijó, 1739 – São Paulo – SP | `44555666000172` |
| Paris 6 Petit (Shopping Cidade São Paulo) | Av. Paulista, 1230 – Bela Vista, São Paulo – SP | `77888999000163` |
| Paris 6 Grande SP | Rua José Versolato, 111 – São Bernardo do Campo – SP | `15678912000104` |

Contas de seed: Itaú, XP, BTG Pactual, Bradesco e Santander (uma inativa). Operações de **nov/2025 a out/2026** e **dezembro/2026** (mês corrente do dashboard). Snapshots de DRE em `dre_diario`: outubro/2026 e D-1 **08/12/2026** (Classique e Vaudeville).

---

## Estado do repositório

| Pasta | Papel |
|---|---|
| [`frontend/`](frontend/) | Website React (JSX MVVM). Consome a API nas telas listadas abaixo. |
| [`backend/backend/`](backend/backend/) | API Spring Boot + PostgreSQL + JWT + BCrypt + Swagger. |
| [`wiki/`](wiki/) | Wiki: produto, uso, rotas, frontend, backend, domínio. |
| [`docs/`](docs/) | Especificação, design brief, integrações bancárias e checklist de segurança. |

### Ligado à API

Login, dashboard, operações, extratos (lista sobre `operacao`; OFX oficial em `POST /extratos/previa` e `POST /extratos/importar`), conciliação, usuários, perfil (foto), organização (filiais), contas bancárias, **DRE diária (D-1) + histórico**, conexões bancárias (Itaú, Pluggy, XP), assistente e equipe (colegas, conversas, eventos, checklist).

### Ainda local (fixtures / `localStorage`)

Classificação (`/ia`), DRE comparativa, fluxo de caixa, analytics, alertas e parâmetros locais de configuração (tema, notificações). A tela de auditoria do menu também é local; a API só registra eventos de segurança no log.

Onde a especificação fala de AWS ou mensageria, trate como **destino**, não como código já entregue.

---

## Como rodar

Os dois processos precisam estar no ar: PostgreSQL, API (`:8080`) e Vite (`:5173`).

### 1. PostgreSQL

Crie o banco **`PARIS_DEVS`** e o usuário **`springuser`** / senha **`spring`** (os mesmos defaults de `backend/backend/src/main/resources/application.properties`). Em outro ambiente, sobrescreva com `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD`.

O Hibernate usa `ddl-auto=update`. `spring.sql.init.mode=never`: a API **não executa** `schema.sql` nem `data.sql` na subida (um banco já populado quebraria no `INSERT` duplicado). Sem o seed, as tabelas sobem vazias e o login falha.

Na primeira vez (ou depois de dropar o banco), rode no Postgres, nesta ordem:

1. [`backend/backend/src/main/resources/schema.sql`](backend/backend/src/main/resources/schema.sql)
2. [`backend/backend/src/main/resources/data.sql`](backend/backend/src/main/resources/data.sql)

`tipo_operacao` no seed é texto (`RECEBIMENTO` / `PAGAMENTO`), alinhado ao `CHECK` do schema — não use ordinal 0/1.

### 2. Backend (API)

Requisito: **Java 21**. Maven Wrapper incluso. Código e POM em **`backend/backend/`**.

```bash
cd backend/backend
./mvnw spring-boot:run
```

Windows:

```bash
cd backend/backend
mvnw.cmd spring-boot:run
```

`.\run-api.ps1` no mesmo diretório também sobe a API.

API em `http://localhost:8080`. Swagger em `http://localhost:8080/swagger-ui.html` (Authorize com Bearer).

Produção:

```bash
java -jar api.jar --spring.profiles.active=prod
```

O profile `prod` exige `APP_JWT_SECRET` (pelo menos 32 caracteres, sem o default de desenvolvimento), URL e senha do banco e `APP_CORS_ALLOWED_ORIGINS`. Efeitos: `ddl-auto=validate`, SQL no log desligado, Swagger desligado e headers de segurança. Detalhe em [docs/checklist-seguranca.md](docs/checklist-seguranca.md).

Chaves opcionais (ambiente; o painel do administrador também pode enviá-las para a memória deste processo):

| Variável | Uso |
|---|---|
| `ITAU_CLIENT_ID` / `ITAU_CLIENT_SECRET` | Extrato Itaú (sandbox) |
| `PLUGGY_CLIENT_ID` / `PLUGGY_CLIENT_SECRET` | Open Finance via Pluggy |
| `XP_CLIENT_ID` / `XP_CLIENT_SECRET` / `XP_SUBSCRIPTION_KEY` | Credencial XP (sem GET de extrato) |
| `OPENAI_API_KEY` / `ANTHROPIC_API_KEY` / `GEMINI_API_KEY` | Assistente |

### 3. Frontend

Requisito: **Node.js 20+**.

```bash
cd frontend
npm install
npm run dev
```

Abre em `http://localhost:5173` (ou a próxima porta livre, por exemplo `5174`). Com `VITE_API_URL` vazio, o Vite faz proxy de `/usuarios`, `/filiais`, `/contasBancarias`, `/operacoes`, `/extratos`, `/dashboard/kpis`, `/dre`, `/assistente`, `/conexoes` e `/equipe` para `:8080`.

| Comando | Efeito |
|---|---|
| `npm run dev` | Servidor de desenvolvimento (Vite) |
| `npm run build` | Bundle de produção |
| `npm run preview` | Serve o `dist/` |
| `npm run lint` | Oxlint |

Landing: `/`. Sistema após o login: `/dashboard`.

---

## Como entrar

Não há cadastro público. O login devolve JWT; as demais rotas da API exigem `Authorization: Bearer`.

A senha no banco é **hash BCrypt** (`spring-security-crypto`). As contas de demonstração entram com o texto da tabela. Uma senha antiga ainda em texto puro é rehasheada no próximo login bem-sucedido. Oito falhas no mesmo e-mail, em 15 minutos, passam a responder como credencial inválida.

1. `/` → **Acessar sistema**, ou vá a `/login`.
2. E-mail e senha da tabela abaixo.
3. Abre `/dashboard`.

Idioma do login: Português (Brasil) ou English, no canto da barra.

| Pessoa | E-mail | Senha | Cargo |
|---|---|---|---|
| Carlos Silva | `carlos@techsolutions.com` | `senha123` | Administrador |
| Ana Souza | `ana@techsolutions.com` | `senha456` | Financeiro |
| Pedro Santos | `pedro@inovacaodigital.com` | `senha789` | Gerente |
| Erick | `erickvictorino@parisdevs.com` | `senha123` | Administrador |
| Felipe | `felipepatrocinio@parisdevs.com` | `senha123` | Financeiro |
| Giovanni | `giovannichambi@parisdevs.com` | `senha123` | Gerente |
| Josué | `josueavendano@parisdevs.com` | `senha123` | Contador |
| Kayke | `kaykesilva@parisdevs.com` | `senha123` | Financeiro |
| Nicolly | `nicollyolsak@parisdevs.com` | `senha123` | Gerente |
| Samara | `samarafarias@parisdevs.com` | `senha123` | Administrador |

Sandbox Itaú (seed): conta `1500 / 0099999-9` na Matriz → statementId `150000999999`. Cadastro em `/configuracoes/contas`; ligação em `/conexoes`.

Sessão: `pd.usuario` e `pd.token` no `localStorage`. Token vale 8 horas (`APP_JWT_EXPIRATION_MS`, default 28.800.000). 401 limpa a sessão e manda para `/login?motivo=expirada`.

---

## Recorte, período e atalhos

- **Topbar:** grupo ou filial e mês (`YYYY-MM`). O recorte vale para dashboard, operações, conciliação e contas. Dezembro/2026 no seed preenche o mês corrente do dashboard. A DRE diária **ignora o mês** da topbar (usa D-1 em `America/Sao_Paulo`) e só recorta as linhas pela empresa/filial. Se existir snapshot em `dre_diario` para essa data, o GET devolve o snapshot (não recalcula sozinho); `POST /dre/gerar` atualiza.
- **Tema:** ícone sol/lua na topbar (e em Preferências). Claro = sage/floresta; escuro = preto. A escolha fica em `pd.config` neste navegador.
- **Menu:** Operação (dashboard, operações, conexões, extratos, conciliação), Análise (Relatórios, Histórico DRE, fluxo, analytics, alertas), Configuração. A lista rola; **Sair** e o Grupo Paris 6 ficam no rodapé. Equipe abre pelo atalho do shell.
- **Sair:** confirma e encerra a sessão.
- **Assistente:** botão circular no canto inferior direito. Conversa com OpenAI, Claude ou Gemini quando há chave (variável de ambiente ou painel, só administrador). Sem chave, o chat informa que o assistente não está configurado. A chave enviada pelo painel fica só na memória do processo.

---

## Módulos e rotas

Rotas públicas não exigem sessão. As demais passam por `ProtectedRoute` (usuário **e** token) e o `AppShell`.

### Públicas

| Caminho | Tela |
|---|---|
| `/` | Landing |
| `/login` | Entrar (API + JWT) |
| `/recuperar-senha` | Recuperar ou atualizar senha |
| `/verificacao` | Duas etapas (demo) |
| `/authenticator` | Autenticador (demo) |
| `/sso` | SSO (provedor não configurado) |
| `/senha-alterada` | Senha atualizada |
| `/sessao-expirada` | Sessão encerrada |

### Contexto e operação

| Caminho | Tela | Dados |
|---|---|---|
| `/dashboard` | Visão financeira do dia | API |
| `/operacoes` | Lançamentos (CRUD) | API |
| `/conciliacao` | Conciliação sobre `operacao` | API |
| `/conexoes` | Itaú, Pluggy e XP | API |
| `/extratos` · `/extratos/importar` · `/extratos/:id` | Lista e detalhe sobre `operacao`; importar OFX no servidor (prévia + gravar) ou CSV/QFX/TXT no navegador | API |
| `/equipe` · `/equipe/:id` | Colegas, conversas, agenda e checklist | API |
| `/configuracoes/usuarios` | Cadastro de usuários | API |
| `/configuracoes/organizacao` | Empresas / filiais | API |
| `/configuracoes/contas` | Cadastro de contas bancárias | API |
| `/configuracoes/bancos` | Instituições | API |
| `/configuracoes/open-finance` · `/configuracoes/credenciais` | Credenciais de banco | API (memória do processo) |
| `/configuracoes/ia` | Chave do assistente | API (memória do processo) |
| `/ia` · `/ia/fila` · `/ia/revisao/:id` | Classificação e revisão humana | fixture |
| `/documentos` | Central de documentos | comentado |
| `/contas-a-pagar` · `/contas-a-receber` | Agenda | comentado |

### Análise e configuração

| Caminho | Tela | Dados |
|---|---|---|
| `/dre` | DRE diária até D-1 | API |
| `/dre/historico` · `/dre/historico/:data` | Snapshots gravados | API |
| `/dre/comparativa` | DRE comparativa | fixture |
| `/fluxo-de-caixa` | Caixa realizado | fixture |
| `/analytics` · `/alertas` | Indicadores e alertas | fixture |
| `/plano-de-contas` | Plano gerencial | comentado |
| `/configuracoes/preferencias` | Tema claro/escuro e alertas | local |
| `/configuracoes/*` | Demais parâmetros locais | misto |

Mapa completo: [wiki/Rotas.md](wiki/Rotas.md).

---

## Regras de domínio

Regras de produto em `frontend/src/models/domain/` e `backend/backend/src/main/java/com/parisdevs/api/domain/`. Persistência e contrato HTTP em `backend/backend/` e `frontend/src/models/api/`.

- **Caixa / extrato:** o que entrou ou saiu na conta, na data bancária. Dashboard, extrato e DRE leem o PostgreSQL; a tela não consulta o banco na hora.
- **Saldo:** lançamento manual e importação ajustam `conta.saldo`. Itaú e Pluggy gravam o snapshot do provedor na sincronização e o lançamento novo não mexe nesse saldo. XP não tem GET: saldo e movimento continuam os já cadastrados.
- **Uma origem ativa por conta.** A mesma conta não sincroniza Itaú e Pluggy ao mesmo tempo.
- **DRE gerencial diária:** acumulado do mês civil até D-1 (`America/Sao_Paulo`). `receita_total` = recebimentos; `receita_liquida` = × 0,87; mercadorias = pagamentos cuja categoria casa com `DreRegras`; resultado = líquida − todos os pagamentos. Snapshot em `dre_diario` (`UNIQUE` data + filial). GET usa snapshot se existir; senão calcula ao vivo e não grava. POST `/dre/gerar` faz UPSERT. Seed: outubro/2026 e **08/12/2026**.
- Transferência interna, aplicação e resgate **não** entram como receita ou despesa.
- Conta inativa **não** entra no saldo consolidado como zero.
- Operação: `valor` sempre positivo; `tipoOperacao` `RECEBIMENTO` ou `PAGAMENTO` **como texto** no banco (`VARCHAR`, não ordinal 0/1). Origem: `MANUAL`, `IMPORTACAO`, `ITAU`, `XP`, `PLUGGY`.
- Conciliação deste slice: categoria da operação; sem tabela extra e sem matching de documento.

Texto integral: especificação, seções 10–23 · [wiki/Dominio-e-regras.md](wiki/Dominio-e-regras.md) · [manual de integrações](docs/manual-integracoes-bancarias.md).

---

## Arquitetura

```
navegador  →  frontend (React JSX, MVVM)
                 ↳ models/api  →  Spring Boot :8080 (JWT Bearer)
                 ↳ models/fixtures + localStorage (telas ainda locais)

API         →  PostgreSQL PARIS_DEVS
                 ↳ filial → usuario
                 ↳ filial → conta_bancaria → operacao
                 ↳ filial → dre_diario (snapshot D-1)
                 ↳ conexao bancária → sincronização → operacao
                 ↳ equipe (conversa, mensagem, evento, checklist)

Provedores  →  Itaú (sandbox) · Pluggy (sandbox) · chaves de IA
               Segredo do painel fica na memória do processo.
```

Autenticação própria: filtro JWT (`JwtAuthFilter`), senha com BCrypt, limite de tentativas de login. Não usa `spring-boot-starter-security`.

---

## Frontend

Pasta [`frontend/`](frontend/). Stack: **React 19**, **JSX**, **Vite 8**, **Tailwind CSS v4**, **Recharts**, **React Router 7**, **axios**, **lucide-react**.

```
frontend/src/
  app/           rotas, guards, providers
  views/         telas, layout e primitivos de UI
  viewmodels/    estado e orquestração por módulo
  models/        api/, domain/, fixtures, sessão
  lib/           formatação pt-BR e i18n do login
  styles/        tokens.css
```

README técnico: [`frontend/README.md`](frontend/README.md).

---

## Backend

Pasta [`backend/backend/`](backend/backend/). **Spring Boot** 4.1.1, **Java 21**, JPA, Bean Validation, PostgreSQL, springdoc-openapi 3.1.0, jjwt 0.12.6, `spring-security-crypto` (BCrypt). Sem `spring-boot-starter-security`.

Pacote: `com.parisdevs.api`.

| Recurso | Caminho | Situação |
|---|---|---|
| Login | `POST /usuarios/login` | público; devolve `{ token, usuario }` |
| Usuários | `/usuarios` | CRUD; criar/excluir só administrador |
| Filiais | `/filiais` | CRUD |
| Contas bancárias | `/contasBancarias` | CRUD |
| Operações | `/operacoes` | CRUD |
| Dashboard | `GET /dashboard/kpis` | KPIs do recorte (`inicio`, `fim`) |
| DRE | `/dre` · `/dre/historico` · `POST /dre/gerar` | Diária D-1 e snapshots |
| Extratos OFX | `POST /extratos/previa` · `POST /extratos/importar` | Só `.ofx`, máx. 5 MB; prévia não grava |
| Conexões | `/conexoes` | Listar, criar, sincronizar, credencial, Pluggy |
| Assistente | `/assistente/status` · `/assistente/chat` · `PUT /assistente/credencial` | OpenAI, Claude ou Gemini |
| Equipe | `/equipe` | `GET /equipe/pessoas`, conversas, mensagens, eventos, checklist |
| Swagger | `/swagger-ui.html` | OpenAPI; desligado no profile `prod` |

Rotas públicas da API: `POST /usuarios/login`, `POST /usuarios/recuperar-senha` e, em desenvolvimento, Swagger. O restante exige JWT. CORS libera as origens de `APP_CORS_ALLOWED_ORIGINS` (default `http://localhost:5173` e `5174`).

Camadas: `controller` → `service` → `repository`, com `dto`, `mapper`, `entity`, `enums` e exceções de domínio. Filtros: `JwtAuthFilter`; em `prod`, `SecurityHeadersFilter` e `ProdSecurityGuard`.

---

## Identidade visual

- **Claro:** sidebar floresta `#062921`, canvas sage `#f3f7f5`, ouro `#c9b07a` na marca.
- **Escuro:** fundo e cards pretos/cinza (`#0a0a0a` / `#141414`); sidebar preta. Sem véu verde.
- Tema no ícone da topbar ou em Configurações → Preferências (`html[data-theme]`).
- Aplicação: **Inter**. Landing: **Manrope** + **Cormorant Garamond**.
- Landing em `/` com o texto **PARIS DEVS** (sem o selo do restaurante); a landing permanece clara.
- Selo do grupo no rodapé do menu interno (`public/brand/paris6-bistro.png`).
- Logotipos de banco em `frontend/public/banks/` (círculo). Avatar do perfil em `public/avatars/`.

---

## Documentos

| Arquivo | Uso |
|---|---|
| [wiki/Home.md](wiki/Home.md) | Índice da wiki |
| [docs/especificacao-plataforma-conciliacao-financeira.md](docs/especificacao-plataforma-conciliacao-financeira.md) | Produto, regras, arquitetura-alvo |
| [docs/design-brief-paris-devs.md](docs/design-brief-paris-devs.md) | Personas, tokens, telas (Figma/Stitch) |
| [docs/manual-integracoes-bancarias.md](docs/manual-integracoes-bancarias.md) | Itaú, Pluggy, XP e lançamento manual |
| [docs/checklist-seguranca.md](docs/checklist-seguranca.md) | Variáveis, profile `prod`, segredos |
| [docs/extratos/README.md](docs/extratos/README.md) | Arquivos de QA da importação OFX |
| [frontend/README.md](frontend/README.md) | Arquitetura do website |

---

## Equipe

**Grupo 9** · **ADS A** · 3º semestre

- Erick da Silva Victorino
- Felipe Barbosa do Patrocínio
- Giovanni Angel Alipaz Chambi
- Josué Alvarez Avendano
- Kayke Rodrigues da Silva
- Nicolly de Souza Olsak
- Samara da Silva Freitas Farias

Cliente de referência: **Grupo Paris 6**.
