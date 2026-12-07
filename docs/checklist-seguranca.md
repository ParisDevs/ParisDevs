# Checklist de segurança (ParisDevs)

## Variáveis de ambiente

| Variável | Obrigatória em prod | Notas |
|---|---|---|
| `APP_JWT_SECRET` | sim | ≥ 32 caracteres; sem o default de desenvolvimento |
| `SPRING_DATASOURCE_URL` | sim | JDBC PostgreSQL |
| `SPRING_DATASOURCE_USERNAME` | sim | |
| `SPRING_DATASOURCE_PASSWORD` | sim | sem default fraco em prod |
| `APP_CORS_ALLOWED_ORIGINS` | sim | lista CSV de origens; sem `*` |
| `APP_SWAGGER_ENABLED` | recomendado `false` | profile `prod` já desliga |
| `ITAU_CLIENT_ID` / `ITAU_CLIENT_SECRET` | se usar Itaú | nunca no git |
| `PLUGGY_CLIENT_ID` / `PLUGGY_CLIENT_SECRET` | se usar Pluggy | |
| `XP_*` | se usar XP | |
| `OPENAI_API_KEY` / `ANTHROPIC_API_KEY` / `GEMINI_API_KEY` | se usar assistente | |

## Não commitar

- `.env`, dumps de banco, certificados `.p12`/`.pem`, client secrets, tokens JWT reais
- Qualquer valor de produção de `APP_JWT_SECRET` ou senha de DB

## Profile produção

```bash
java -jar api.jar --spring.profiles.active=prod
```

Efeitos: `ddl-auto=validate`, `show-sql=false`, Swagger/OpenAPI desligados, headers de segurança, falha no boot se JWT fraco.

## Credenciais de provedor / IA

- Preferir variáveis de ambiente
- `PUT /conexoes/credencial` e `PUT /assistente/credencial` só `ADMINISTRADOR`
- Segredo fica só na memória do processo (some no restart) — vault externo é follow-up
- Nunca retornam no JSON; nunca logar o valor

## Sessão no browser

- Hoje: JWT em `localStorage` / `sessionStorage`, enviado como `Authorization: Bearer`
- Logout limpa token/usuário/sessão
- Follow-up: cookie `HttpOnly` + `Secure` + `SameSite`

## Senhas de demonstração (seed)

Login de demo permanece o mesmo texto (`senha123`, etc.); no banco o valor é BCrypt. Contas já existentes em plaintext são rehasheadas no próximo login bem-sucedido.
