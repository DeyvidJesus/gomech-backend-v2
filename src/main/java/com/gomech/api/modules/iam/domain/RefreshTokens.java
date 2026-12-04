package com.gomech.api.modules.iam.domain;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Formato do refresh token opaco (ADR-021): {@code <tenantId>.<aleatório>}.
 *
 * <p>O prefixo diz em qual oficina procurar a sessão, porque a renovação acontece antes de existir
 * um tenant confiável. Ele não concede acesso sozinho: o token inteiro ainda precisa coincidir com
 * uma sessão ativa gravada no banco. A parte aleatória tem a mesma entropia do formato anterior
 * ({@link UUID#randomUUID()}).
 */
public final class RefreshTokens {

    private static final char SEPARATOR = '.';
    private static final int UUID_LENGTH = 36;

    private RefreshTokens() {
    }

    public static String generate(UUID tenantId) {
        Objects.requireNonNull(tenantId, "tenantId");
        return tenantId.toString() + SEPARATOR + UUID.randomUUID();
    }

    /** Oficina indicada no prefixo do token, ou vazio se o token não tem prefixo válido. */
    public static Optional<UUID> tenantOf(String refreshToken) {
        if (refreshToken == null || refreshToken.indexOf(SEPARATOR) != UUID_LENGTH) {
            return Optional.empty();
        }
        try {
            UUID tenantId = UUID.fromString(refreshToken.substring(0, UUID_LENGTH));
            // UUID.fromString aceita formas abreviadas; só vale a forma canônica.
            return tenantId.toString().equalsIgnoreCase(refreshToken.substring(0, UUID_LENGTH))
                    ? Optional.of(tenantId)
                    : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
