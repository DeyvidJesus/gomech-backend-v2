-- ==========================================
-- ADR-021: diretório global de login
-- ==========================================
-- Mapeia o e-mail normalizado (minúsculo, sem espaços) para o usuário e a oficina.
-- É consultado ANTES de existir um tenant confiável (login, refresh), por isso fica
-- deliberadamente fora do isolamento por tenant. Guarda só o e-mail normalizado e
-- identificadores; nunca credenciais.
--
-- A chave primária no e-mail torna o e-mail único no sistema inteiro: uma conta
-- pertence a uma oficina. As FKs são verificadas no commit (DEFERRABLE), porque a
-- entrada é gravada na mesma transação em que o usuário e a oficina são criados e a
-- ordem dos INSERTs no flush do Hibernate não é garantida.

CREATE TABLE login_directory (
    email_normalized VARCHAR(255) PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_login_directory_tenant_id ON login_directory(tenant_id);

-- Carga inicial a partir dos usuários ativos. Se o mesmo e-mail existir em mais de
-- uma oficina (permitido até esta migration), fica o cadastro mais antigo; os demais
-- precisam ser resolvidos manualmente antes de voltarem a entrar.
INSERT INTO login_directory (email_normalized, user_id, tenant_id, created_at)
SELECT DISTINCT ON (lower(trim(u.email)))
       lower(trim(u.email)),
       u.id,
       u.tenant_id,
       COALESCE(u.created_at, CURRENT_TIMESTAMP)
FROM users u
WHERE u.deleted_at IS NULL
ORDER BY lower(trim(u.email)), u.created_at NULLS LAST, u.id;
