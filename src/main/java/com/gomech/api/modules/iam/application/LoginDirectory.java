package com.gomech.api.modules.iam.application;

import com.gomech.api.modules.iam.infrastructure.persistence.model.LoginDirectoryEntry;
import com.gomech.api.modules.iam.infrastructure.persistence.repository.LoginDirectoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Diretório global de login (ADR-021).
 *
 * <p>Resolve a oficina dona de um e-mail antes da autenticação e garante que um e-mail pertença
 * a uma única oficina no sistema inteiro. Toda criação de usuário deve chamar {@link #register}
 * na mesma transação em que o usuário é salvo.
 */
@Service
@RequiredArgsConstructor
public class LoginDirectory {

    static final String EMAIL_ALREADY_REGISTERED =
            "Este e-mail já está cadastrado. Acesse a tela de Login com suas credenciais.";

    private final LoginDirectoryRepository repository;

    /** Forma canônica do e-mail usada no diretório e nas buscas de login. */
    public static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public Optional<UUID> findTenantIdByEmail(String email) {
        String normalized = normalize(email);
        if (normalized == null || normalized.isEmpty()) {
            return Optional.empty();
        }
        return repository.findById(normalized).map(LoginDirectoryEntry::getTenantId);
    }

    @Transactional(readOnly = true)
    public boolean isRegistered(String email) {
        String normalized = normalize(email);
        return normalized != null && !normalized.isEmpty() && repository.existsById(normalized);
    }

    /**
     * Registra o e-mail do usuário recém-criado. Falha se o e-mail já pertence a qualquer usuário,
     * de qualquer oficina.
     */
    @Transactional
    public void register(String email, UUID userId, UUID tenantId) {
        String normalized = normalize(email);
        if (normalized == null || normalized.isEmpty()) {
            throw new IllegalArgumentException("E-mail é obrigatório");
        }
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(tenantId, "tenantId");
        if (repository.existsById(normalized)) {
            throw new IllegalArgumentException(EMAIL_ALREADY_REGISTERED);
        }
        repository.save(new LoginDirectoryEntry(normalized, userId, tenantId));
    }
}
