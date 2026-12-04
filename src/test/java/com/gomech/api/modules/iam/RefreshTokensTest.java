package com.gomech.api.modules.iam;

import com.gomech.api.modules.iam.domain.RefreshTokens;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RefreshTokensTest {

    @Test
    @DisplayName("O token gerado carrega a oficina no prefixo e é diferente a cada chamada")
    void generatedTokenCarriesTenantPrefix() {
        UUID tenantId = UUID.randomUUID();

        String first = RefreshTokens.generate(tenantId);
        String second = RefreshTokens.generate(tenantId);

        assertThat(first).startsWith(tenantId + ".");
        assertThat(first).hasSize(73);
        assertThat(first).isNotEqualTo(second);
        assertThat(RefreshTokens.tenantOf(first)).contains(tenantId);
    }

    @Test
    @DisplayName("Token no formato antigo, sem prefixo, não indica oficina")
    void legacyTokenHasNoTenant() {
        assertThat(RefreshTokens.tenantOf(UUID.randomUUID().toString())).isEmpty();
    }

    @Test
    @DisplayName("Prefixos inválidos ou abreviados são ignorados")
    void invalidPrefixesAreIgnored() {
        assertThat(RefreshTokens.tenantOf(null)).isEmpty();
        assertThat(RefreshTokens.tenantOf("")).isEmpty();
        assertThat(RefreshTokens.tenantOf(".abc")).isEmpty();
        // 36 caracteres antes do ponto, mas não é um UUID.
        assertThat(RefreshTokens.tenantOf("x".repeat(36) + ".abc")).isEmpty();
        assertThat(RefreshTokens.tenantOf("1-1-1-1-1.abc")).isEmpty();
    }

    @Test
    @DisplayName("Gerar token sem oficina é um erro de programação")
    void generateRequiresTenant() {
        assertThatThrownBy(() -> RefreshTokens.generate(null)).isInstanceOf(NullPointerException.class);
    }
}
