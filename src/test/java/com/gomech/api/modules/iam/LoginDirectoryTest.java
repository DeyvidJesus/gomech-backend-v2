package com.gomech.api.modules.iam;

import com.gomech.api.core.tenancy.TenantContextHolder;
import com.gomech.api.core.tenancy.TenantSource;
import com.gomech.api.modules.iam.application.LoginDirectory;
import com.gomech.api.modules.iam.application.PreAuthenticationTenantResolver;
import com.gomech.api.modules.iam.infrastructure.persistence.model.LoginDirectoryEntry;
import com.gomech.api.modules.iam.infrastructure.persistence.repository.LoginDirectoryRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginDirectoryTest {

    @Mock
    private LoginDirectoryRepository repository;

    private LoginDirectory loginDirectory;
    private PreAuthenticationTenantResolver resolver;

    @BeforeEach
    void setUp() {
        loginDirectory = new LoginDirectory(repository);
        resolver = new PreAuthenticationTenantResolver(loginDirectory);
        TenantContextHolder.clear();
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    @DisplayName("Normaliza e-mail para minúsculas e sem espaços")
    void normalizesEmail() {
        assertThat(LoginDirectory.normalize("  Joao@Oficina.COM.br ")).isEqualTo("joao@oficina.com.br");
        assertThat(LoginDirectory.normalize(null)).isNull();
    }

    @Test
    @DisplayName("Registra o e-mail normalizado com usuário e oficina")
    void registersNormalizedEmail() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        when(repository.existsById("joao@oficina.com.br")).thenReturn(false);

        loginDirectory.register(" Joao@Oficina.com.br", userId, tenantId);

        ArgumentCaptor<LoginDirectoryEntry> captor = ArgumentCaptor.forClass(LoginDirectoryEntry.class);
        verify(repository).save(captor.capture());
        LoginDirectoryEntry entry = captor.getValue();
        assertThat(entry.getEmailNormalized()).isEqualTo("joao@oficina.com.br");
        assertThat(entry.getUserId()).isEqualTo(userId);
        assertThat(entry.getTenantId()).isEqualTo(tenantId);
        assertThat(entry.isNew()).isTrue();
    }

    @Test
    @DisplayName("Recusa e-mail que já pertence a qualquer oficina")
    void rejectsEmailRegisteredInAnyTenant() {
        when(repository.existsById("joao@oficina.com.br")).thenReturn(true);

        assertThatThrownBy(() -> loginDirectory.register("JOAO@oficina.com.br", UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("já está cadastrado");
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("E-mail vazio não consulta o diretório")
    void blankEmailIsNeverLookedUp() {
        assertThat(loginDirectory.findTenantIdByEmail("   ")).isEmpty();
        assertThat(loginDirectory.isRegistered(null)).isFalse();
        verify(repository, never()).findById(any());
    }

    @Test
    @DisplayName("Login escopa a oficina do e-mail como tenant não confiável")
    void loginScopesTenantAsUntrusted() {
        UUID tenantId = UUID.randomUUID();
        when(repository.findById("joao@oficina.com.br"))
                .thenReturn(Optional.of(new LoginDirectoryEntry("joao@oficina.com.br", UUID.randomUUID(), tenantId)));

        resolver.scopeByEmail("Joao@Oficina.com.br");

        assertThat(TenantContextHolder.getTenantId()).isEqualTo(tenantId);
        assertThat(TenantContextHolder.getSource()).isEqualTo(TenantSource.REQUESTED);
        assertThat(TenantContextHolder.isTrusted()).isFalse();
    }

    @Test
    @DisplayName("E-mail desconhecido não altera o contexto")
    void unknownEmailLeavesContextUntouched() {
        when(repository.findById("ninguem@oficina.com.br")).thenReturn(Optional.empty());

        resolver.scopeByEmail("ninguem@oficina.com.br");

        assertThat(TenantContextHolder.getTenantId()).isNull();
    }

    @Test
    @DisplayName("Refresh token escopa a oficina do prefixo e nunca substitui um tenant autenticado")
    void refreshTokenScopesTenantButNeverOverridesAuthenticated() {
        UUID tokenTenant = UUID.randomUUID();
        String token = tokenTenant + "." + UUID.randomUUID();

        resolver.scopeByRefreshToken(token);
        assertThat(TenantContextHolder.getTenantId()).isEqualTo(tokenTenant);

        UUID authenticatedTenant = UUID.randomUUID();
        TenantContextHolder.setAuthenticatedTenant(authenticatedTenant);
        resolver.scopeByRefreshToken(token);
        assertThat(TenantContextHolder.getTenantId()).isEqualTo(authenticatedTenant);
        assertThat(TenantContextHolder.getSource()).isEqualTo(TenantSource.AUTHENTICATED);
    }
}
