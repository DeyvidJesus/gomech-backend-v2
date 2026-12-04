package com.gomech.api.modules.iam.application;

import com.gomech.api.core.tenancy.TenantContextHolder;
import com.gomech.api.modules.iam.domain.RefreshTokens;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Descobre a oficina de uma requisição de autenticação antes da transação que a processa (ADR-021).
 *
 * <p>Precisa rodar <b>antes</b> de entrar no método transacional, porque o Hibernate fixa o tenant
 * da sessão quando a transação começa. A oficina é colocada no contexto como
 * {@code TenantSource.REQUESTED}: escopa a busca do usuário ou da sessão, mas nunca vira identidade.
 * A identidade só existe depois que a senha ou o token forem verificados.
 *
 * <p>Se nada for encontrado, o contexto não é alterado e a autenticação falha com o erro genérico de
 * sempre.
 */
@Component
@RequiredArgsConstructor
public class PreAuthenticationTenantResolver {

    private final LoginDirectory loginDirectory;

    public void scopeByEmail(String email) {
        loginDirectory.findTenantIdByEmail(email).ifPresent(TenantContextHolder::setRequestedTenant);
    }

    public void scopeByRefreshToken(String refreshToken) {
        RefreshTokens.tenantOf(refreshToken).ifPresent(TenantContextHolder::setRequestedTenant);
    }
}
