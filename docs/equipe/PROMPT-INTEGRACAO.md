```text
Você é engenheiro do Paris Devs (SPA React JSX MVVM + API Spring Boot 4 / Java 21 + PostgreSQL). Integre ponta a ponta a tela Equipe (/equipe e /equipe/:id) com o banco. Textos de UI em pt-BR. Sem commit a menos que o usuário peça. Não altere parser OFX, DRE, conciliação nem telas de demonstração (analytics, alertas, fluxo, IA).

## Problema (já reproduzido)

O front já chama a API. A tela quebra na carga inicial.

1. useEquipeViewModel faz Promise.all([listarConversasEquipe(), listarPessoasEquipe()]).
2. GET /equipe/pessoas na API em localhost:8080 responde 404 (processo Java antigo; o OpenAPI em /v3/api-docs não lista /equipe/pessoas).
3. O 404 rejeita o Promise.all: a tela mostra “Não foi possível carregar os colegas.” e não completa conversas, mesmo com GET /equipe/conversas, /nao-lidas, /eventos e /checklist em 200.
4. O código-fonte já tem EquipeController.listarPessoas + EquipeService.listarPessoas (ColegaDto: id, nome, cargo, foto). A lacuna é runtime + robustez do front.

Login: carlos@techsolutions.com / senha123. API :8080, Vite :5173 (ou :5174). Proxy Vite: /equipe → 8080. JWT Bearer em tudo, menos login.

Back-end atual no disco: backend/backend/ (pacote com.parisdevs.api). Confirme com git status antes de mexer em massa. Subir: mvnw.cmd spring-boot:run a partir de backend/backend/. Depois de reiniciar, GET /v3/api-docs deve listar /equipe/pessoas.

## Contrato (não inventar paths)

GET    /equipe/pessoas
GET    /equipe/conversas
GET    /equipe/nao-lidas                         → { total }
POST   /equipe/conversas/diretas                 body { usuarioId }
POST   /equipe/conversas/grupos                  body { titulo, usuarioIds } → 201
POST   /equipe/conversas/{id}/membros            body { usuarioId }
DELETE /equipe/conversas/{id}/membros/{usuarioId} → 204
GET    /equipe/conversas/{id}/mensagens
POST   /equipe/conversas/{id}/mensagens          body { texto } → 201
PATCH  /equipe/conversas/{id}/mensagens/{mensagemId} body { texto }
DELETE /equipe/conversas/{id}/mensagens/{mensagemId} → 204
POST   /equipe/conversas/{id}/leitura            → 204
GET    /equipe/eventos?ano&mes
POST   /equipe/eventos                           → 201
PATCH  /equipe/eventos/{id}
DELETE /equipe/eventos/{id}                      → 204
GET    /equipe/checklist
POST   /equipe/checklist                         body { texto } → 201
PATCH  /equipe/checklist/{id}                    body { feito? texto? }
DELETE /equipe/checklist/{id}                    → 204

ConversaResumoDto: id, tipo, tituloExibicao, ultimaMensagem, ultimaEm, naoLidas, membros, foto, cargo, filial, podeEscrever.
Tipos: RECADO, DIRETA, GRUPO (confira o enum no código).
Colegas: usuários do sistema; o front filtra o usuário logado. Sem colegas, modal “Nova conversa” mostra empty, mas o chat ainda deve abrir.

Auth: JwtAuthFilter. Toda rota /equipe exige Bearer. 401 com { message }. Mensagens de erro da API em { message } (pt-BR).

## O que fazer

A. Runtime
- Pare o Java antigo na 8080 e suba o backend/backend atual.
- Prove GET /equipe/pessoas 200 com JWT. Swagger deve listar a rota.
- Se a rota não aparecer, o processo ainda é build velha — não “implemente de novo” o controller; descubra o classpath.

B. Front (frontend/src/viewmodels/equipe/useEquipeViewModel.js e pages)
- Não deixe /equipe/pessoas derrubar conversas: pessoas e conversas independentes; erro de colegas não zera o chat.
- Badge de não lidas (useEquipeNaoLidas / GET /equipe/nao-lidas) já é best-effort; mantenha.
- Confira campos que a UI lê (id, nome, cargo, foto dos colegas; id/tipo/tituloExibicao/naoLidas/membros das conversas; id/texto/autor das mensagens). Ajuste mapper só se o JSON real divergir.
- GET /equipe/pessoas 404 nunca deve ser o estado final depois do restart.

C. CRUD na UI (navegador, ponta a ponta)
- Abrir /equipe: lista de conversas + thread + trilho (lembretes/checklist).
- Nova conversa direta com um colega (Ana/Pedro do seed).
- Novo grupo com título + 1+ colegas.
- Enviar, editar e apagar mensagem (persistir; F5 mantém).
- Marcar leitura: não lidas zeram ao abrir.
- Lembrete: criar/editar/toggle feito/excluir no mês visível.
- Checklist: criar/toggle/editar/excluir.
- Deep link /equipe/:id abre aquela conversa.
- Trocar de usuário (outro login) não vê mensagens privadas de outra conta além das regras atuais do EquipeService.

D. Não fazer
- Não mockar colegas em fixture.
- Não gravar chat em localStorage.
- Não criar tabela nova se as entidades Conversa/Mensagem/EventoPessoal/ItemChecklist já existem.
- Não integrar MFA/SSO nesta tarefa.

## Aceite

1. GET /v3/api-docs contém /equipe/pessoas.
2. Login Carlos → /equipe carrega sem banner de erro de colegas.
3. Modal nova conversa lista pelo menos Ana e Pedro (seed).
4. Mensagem, grupo, lembrete e item de checklist sobrevivem a reload.
5. Promise.all não é mais ponto único de falha da carga inicial.
6. Relatório curto em pt-BR: o que mudou, o que testou, o que ficou fora (membros de grupo via API se a UI não expõe).

Verifique no navegador. Sem commit.
```
