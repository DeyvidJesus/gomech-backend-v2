# GoMech Backend: contexto para o Claude Code

API do GoMech: Java 21, Spring Boot 3.3, monolito modular multi-tenant sobre PostgreSQL com Row Level Security e Flyway. Faz parte do workspace `gomech` (repositório raiz). Produto, roadmap e decisões ficam lá, em `docs/produto/`, e as ADRs em `docs/adr/`. Leia o `CLAUDE.md` da raiz antes de planejar uma funcionalidade.

## Comandos

```bash
./mvnw test                                           # unitários + regras de arquitetura (ArchUnit)
./mvnw -B -ntp verify                                 # tudo, incluindo *IT com Testcontainers (exige Docker); é o que a CI roda
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

- API em `http://localhost:8080`, health em `/actuator/health`, OpenAPI em `/swagger-ui.html`.
- O profile `local` usa `localhost:5432/gomech_db` com `postgres/postgres` por padrão (`application-local.yml`).
- Para falar com o serviço de IA rodando localmente: `GOMECH_AI_BASE_URL=http://localhost:8000` e `GOMECH_AI_SERVICE_SECRET=gm-ai-local-dev-secret`. Sem chave do Pagar.me, use `PAGARME_MOCK_ENABLED=true`.
- **Sessões do Claude na nuvem:** Maven Central é bloqueado pela rede, então o build não roda ali. Valide pela CI do PR.

## Estrutura

```text
src/main/java/com/gomech/api/
├── core/            # infraestrutura transversal: segurança, tenant, eventos, notificação
└── modules/
    ├── iam/  crm/  operations/  inventory/  tools/
    ├── finance/  billing/  analytics/  ai/
    └── <módulo>/
        ├── api/             # contratos públicos (controllers, DTOs, interfaces *Contract)
        ├── application/     # serviços de aplicação, orquestração
        ├── domain/          # regras de negócio puras
        ├── events/          # eventos de domínio publicados pelo módulo
        └── infrastructure/  # JPA, adaptadores externos
src/main/resources/db/migration/   # Flyway, V1 a V20
```

## Regras

- **Fronteira de módulo:** um módulo só usa outro pelo pacote `api/` dele ou por eventos de domínio no `EventBus`. Nunca importe `application`, `domain` ou `infrastructure` de outro módulo. O `ModuleArchitectureRulesTest` quebra o build (ADR-002, ADR-003, ADR-008).
- **Tenant:** toda entidade de negócio tem `tenant_id` com `@TenantId`, e as tabelas têm política de RLS. Ao criar tabela nova, inclua a política de RLS na mesma migration (ADR-014, ADR-017). Não use SQL nativo que contorne o contexto de tenant.
- **Migrations:** a próxima é `V21__...`. Nunca edite uma migration já aplicada (V1 a V20).
- **IA:** ações sugeridas pela IA viram `AiActionProposal` com TTL e só executam após confirmação humana (`POST /api/v1/ai/actions/proposals/{id}/confirm`). Nada de IA gravando direto no banco (ADR-018).
- **Idempotência:** consumidores de eventos, mutações financeiras e webhooks precisam ser idempotentes (ADR-003, ADR-010; exemplo de webhook na V15).
- **Testes:** pirâmide da ADR-015. Lógica de domínio tem teste unitário; mudança que toca tenant, RLS ou fluxo crítico tem teste de integração (`*IT`).
- **API REST:** siga a ADR-004 (versão `/api/v1`, erros padronizados por `*ExceptionHandler`).

## Lacunas conhecidas (dez/2026)

- **Isolamento fail-open:** sem tenant no contexto, `HibernateTenantIdentifierResolver` devolve o Tenant Zero e `isRoot` é verdadeiro para ele. No Hibernate 6.5, sessão root **não liga o filtro de tenant** e enxerga todas as oficinas. Login, refresh, Google, rotas `/api/v1/public/**`, webhooks e listeners rodam assim hoje. O RLS está nas migrations, mas a aplicação nunca define `app.current_tenant` (o `PostgresRlsSessionManager` não tem chamadores) e conecta como dona das tabelas, então ele não se aplica. O e-mail é único só por oficina (`idx_users_tenant_email`). Correção na ADR-021 da raiz.
- **Sem jobs agendados:** não existe nenhum `@Scheduled`, logo não há follow-up automático. O motor de automação está no roadmap (semana 2) e exige ADR, por causa das várias instâncias no Cloud Run.
- **`core/notification/WhatsAppService`** existe, mas nada o chama. Não ligar a API não oficial com cliente pagante (DP-004).
- **Portal de orçamento** (`PublicQuoteController`) aprova ou recusa o orçamento inteiro; não há aprovação por item.
- Sem emissão de nota fiscal. Ela será integrada por um provedor terceiro, sem emissão própria (DP-009 na raiz); a escolha do provedor sai em ADR própria.

## Git

Branch por tarefa (`feature/`, `fix/`, `chore/`, `docs/`), PR para `master`, Conventional Commits com escopo do módulo (`feat(operations): ...`). Depois do merge, atualize o ponteiro do submódulo na raiz.
