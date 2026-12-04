package com.gomech.api.modules.iam.infrastructure.persistence.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Entrada do diretório global de login (ADR-021): e-mail normalizado → usuário e oficina.
 *
 * <p>Não tem {@code @TenantId} de propósito. O diretório é consultado antes de existir um tenant
 * confiável (login, refresh) e por isso fica fora do isolamento por tenant. Guarda só o e-mail
 * normalizado e identificadores, nunca credenciais.
 *
 * <p>Implementa {@link Persistable} para que {@code save} sempre faça INSERT numa entrada nova: um
 * e-mail repetido falha na chave primária em vez de sobrescrever o dono anterior com um MERGE.
 */
@Entity
@Table(name = "login_directory")
public class LoginDirectoryEntry implements Persistable<String> {

    @Id
    @Column(name = "email_normalized", nullable = false, length = 255)
    private String emailNormalized;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Transient
    private boolean newEntry = true;

    protected LoginDirectoryEntry() {
    }

    public LoginDirectoryEntry(String emailNormalized, UUID userId, UUID tenantId) {
        this.emailNormalized = emailNormalized;
        this.userId = userId;
        this.tenantId = tenantId;
        this.createdAt = OffsetDateTime.now();
    }

    @Override
    public String getId() {
        return emailNormalized;
    }

    @Override
    public boolean isNew() {
        return newEntry;
    }

    @PostLoad
    @PostPersist
    void markPersisted() {
        this.newEntry = false;
    }

    public String getEmailNormalized() {
        return emailNormalized;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
