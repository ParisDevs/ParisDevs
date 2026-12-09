# AGENTS.md

Aplicação interna de gestão financeira do Grupo Paris 6: SPA React + API Spring Boot + PostgreSQL. Prefira código/configuração em vez de documentação em prosa quando houver divergência.

## Estado do repositório (leia primeiro)

- Back-end atual: `backend-atualizado-grupo/backend/` (Spring Boot 4.1.1, Java 21, pacote `com.parisdevs.api`).
- No Git, `backend/` está excluído e `backend-atualizado-grupo/` está sem rastreamento. O `README.md` raiz, `wiki/` e `docs/` ainda apontam para `backend/`. Trate o novo caminho como atual; não restaure `backend/` sem confirmar com o usuário.
- A movimentação do back-end não foi commitada: rode `git status` antes de adicionar ao índice do Git ou renomear, para que uma exclusão/adição em massa não seja confundida com perda de trabalho.
- Sem integração contínua (CI), sem configuração de workspace ou manifesto na raiz e sem `AGENTS.md` ou `opencode.json` existentes.
- Documentação desatualizada: `wiki/Como-usar.md` afirma H2 e "qualquer senha"; `frontend/docs/estrutura-checklist.md` fala em `.tsx`, mas os fontes são `.jsx`. O README raiz é a melhor visão geral do produto, mas o caminho do back-end e a afirmação de "ordinal 0/1" estão desatualizados.

## Executar e verificar

Pré-requisitos: PostgreSQL, Java 21, Node 20+.

Back-end (a partir de `backend-atualizado-grupo/backend/`):

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run; ./run-api.ps1 também funciona
./mvnw test                   # Windows: mvnw.cmd test
./mvnw -Dtest=SaldoMovimentoTest test
```

- API: `http://localhost:8080`; Swagger: `/swagger-ui.html` (use Authorize com Bearer).
- `ApiApplicationTests` é um `@SpringBootTest` completo e precisa de PostgreSQL. Os testes em `src/test/.../domain/` são JUnit puro e não precisam de banco.

Front-end (a partir de `frontend/`):

```bash
npm install
npm run dev      # Vite em 5173, ou 5174 se estiver ocupada
npm run lint     # Oxlint; hoje finaliza com código 0, mas imprime avisos preexistentes do React
npm run build    # apenas vite build; sem verificação de tipos
```

- Sem executor de testes no front-end e sem TypeScript (`jsconfig.json` tem `checkJs: false`).
- O alias `@` resolve para `frontend/src` tanto no Vite quanto no jsconfig.

## Banco e dados iniciais (seed)

- Padrões do banco: `PARIS_DEVS`, usuário `springuser`, senha `spring` (`src/main/resources/application.properties`).
- `spring.jpa.hibernate.ddl-auto=update` cria/atualiza tabelas a partir das entidades; nunca executa `schema.sql` ou `data.sql`.
- Banco novo: rode `schema.sql` e depois `data.sql` manualmente. **Inconsistência nos dados iniciais:** `data.sql` insere `tipo_operacao` como `0/1`, enquanto `schema.sql` declara `VARCHAR(30)` com CHECK para `RECEBIMENTO`/`PAGAMENTO`; converta os valores antes de rodar os dados iniciais ou os inserts falharão.
- O H2 está no POM, mas não está configurado; a fonte de dados é explicitamente PostgreSQL.
- Usuários de exemplo (comparação de senha em texto puro em `UsuarioService.login`): `carlos@techsolutions.com`/`senha123` (ADMINISTRADOR), `ana@techsolutions.com`/`senha456` (FINANCEIRO), `pedro@inovacaodigital.com`/`senha789` (GERENTE).
- As operações de exemplo vão de nov/2025 a out/2026; os registros históricos de DRE em `data.sql` cobrem out/2026. Exemplo de OFX: `backend-atualizado-grupo/backend/extrato-teste.ofx`.

## Autenticação, API e sessão

- A autenticação usa um `JwtAuthFilter` personalizado, não o Spring Security; as senhas ficam em texto puro. Não presuma comportamento de BCrypt.
- Apenas `POST /usuarios/login`, Swagger e OPTIONS são públicos. Todo o resto exige `Authorization: Bearer <jwt>`; tokens ausentes/inválidos/expirados retornam 401 com `{"message": ...}`.
- O segredo e a expiração de 8h do JWT ficam em `application.properties`. As chaves de sessão são `pd.token`, `pd.usuario`, `pd.session`; um 401 as limpa e redireciona para `/login?motivo=expirada`.
- O front-end usa `VITE_API_URL || ''`; vazio significa proxy do Vite. Caminhos com proxy: `/usuarios`, `/filiais`, `/contasBancarias`, `/operacoes`, `/extratos`, `/dashboard/kpis`, `/dre`, `/assistente`, `/conexoes`, `/equipe`.
- O CORS permite apenas `http://localhost:5173` e `http://localhost:5174` por padrão (`app.cors.allowed-origins`).

## Arquitetura

- O front-end segue MVVM: `src/app/` rotas/guards/providers, `src/views/` páginas/layout/UI, `src/viewmodels/` estado/orquestração, `src/models/` (`api/`, `domain/`, dados simulados, sessão), `src/lib/` formatação pt-BR/i18n.
- Camadas do back-end: `controller -> service -> repository`, além de `dto`, `mapper`, `entity`, `enums`, `domain`, `integration`, `parser`, `config` e exceções personalizadas.
- Os módulos ligados à API incluem login, dashboard, operações, conciliação, extratos, conexões, chat/calendário/checklist da equipe, usuários/perfil/organização/contas/bancos e DRE. Ainda usam dados simulados (`fixture`) ou `localStorage`: documentos (rotas comentadas), DRE comparativa, fluxo de caixa, análises, alertas, telas de revisão da IA, plano de contas e contas a pagar/receber (rotas comentadas). Verifique o viewmodel da tela antes de presumir persistência.
- Os tokens de tema ficam em `src/styles/tokens.css`; o modo escuro é `html[data-theme='dark']`, persistido em `pd.config`.

## Regras de domínio (preservar)

- `valorOperacao` é sempre positivo; a direção é `TipoOperacao.RECEBIMENTO` ou `PAGAMENTO` (enum como texto no banco; a documentação antiga sobre ordinal 0/1 está errada).
- Transferências internas (qualquer texto contendo "transfer" em `categoria` ou `razaoSocial`) nunca entram como receita ou despesa.
- A DRE usa D-1 no fuso `America/Sao_Paulo` por padrão e agrega o mês civil do dia 1 até a data de referência. `receitaLiquida = receitaTotal * 0.87`; `mercadorias` = pagamentos que casam com `DreRegras.isMercadoria`; `resultado = receitaLiquida - todos os pagamentos`.
- `GET /dre` retorna o registro histórico (`snapshot`) gravado em `dre_diario` se existir; caso contrário, calcula ao vivo sem gravar. `POST /dre/gerar` insere ou atualiza por (`data_referencia`, `filial_id`).
- O saldo consolidado soma apenas contas ativas (`ativo = true`) com saldo não nulo.

## Integrações e segredos

- As conexões Itaú, XP e Pluggy usam o ambiente de testes (SANDBOX) por padrão (`app.*.producao-habilitada=false`). As credenciais vêm de variáveis de ambiente ou do endpoint em memória `PUT /conexoes/credencial`; elas não são persistidas pela aplicação.
- O assistente de IA suporta OpenAI/Claude/Gemini; as chaves vêm de `OPENAI_API_KEY`/`ANTHROPIC_API_KEY`/`GEMINI_API_KEY` ou de `PUT /assistente/credencial`, mantidas apenas na memória do processo.
- Importação de OFX: `POST /extratos/previa` valida e pré-visualiza sem gravar; `POST /extratos/importar` grava. Somente `.ofx`, máximo de 5 MB, precisa casar com uma conta ativa pelo número da conta na filial do usuário atual (ou com `idContaBancaria` informado) e deduplica por FITID com origem `IMPORTACAO`.
- Na importação OFX, transações com valor zero são ignoradas (contagem `ignoradas` na resposta); descrição e FITID são truncados em 255 caracteres para caber no schema; quando duas contas da filial têm o mesmo número, o `BANKID` do OFX desempata.
- Nunca envie ao Git arquivos `.env` ou chaves de provedores.

## Convenções

- Textos visíveis ao usuário, mensagens de erro e mensagens de commit existentes estão em pt-BR; mantenha novos textos de interface em português.
- O `README.md` é a melhor visão geral do produto; `docs/especificacao-plataforma-conciliacao-financeira.md` tem detalhes de domínio/especificação.
