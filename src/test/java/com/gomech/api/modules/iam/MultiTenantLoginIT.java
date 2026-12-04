package com.gomech.api.modules.iam;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gomech.api.modules.iam.api.dto.AuthResponse;
import com.gomech.api.modules.iam.api.dto.LoginRequest;
import com.gomech.api.modules.iam.api.dto.RefreshTokenRequest;
import com.gomech.api.modules.iam.api.dto.RegisterWorkshopRequest;
import com.gomech.api.modules.iam.domain.RefreshTokens;
import com.gomech.api.modules.iam.infrastructure.persistence.repository.LoginDirectoryRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ADR-021, passo A: duas oficinas autenticando lado a lado, cada uma resolvida pelo diretório de
 * login e pelo prefixo do refresh token, com e-mail único no sistema inteiro.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MultiTenantLoginIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LoginDirectoryRepository loginDirectoryRepository;

    @Test
    @DisplayName("Duas oficinas fazem login e renovam o token, cada uma na sua oficina")
    void twoWorkshopsLoginAndRefreshInTheirOwnTenant() throws Exception {
        AuthResponse alpha = register("Oficina Alpha", "Ana Alpha", "ana@alpha-oficina.com.br");
        AuthResponse beta = register("Oficina Beta", "Bruno Beta", "bruno@beta-oficina.com.br");

        UUID alphaTenant = alpha.user().tenantId();
        UUID betaTenant = beta.user().tenantId();
        assertThat(alphaTenant).isNotEqualTo(betaTenant);

        assertThat(loginDirectoryRepository.findById("ana@alpha-oficina.com.br"))
                .hasValueSatisfying(entry -> assertThat(entry.getTenantId()).isEqualTo(alphaTenant));
        assertThat(loginDirectoryRepository.findById("bruno@beta-oficina.com.br"))
                .hasValueSatisfying(entry -> assertThat(entry.getTenantId()).isEqualTo(betaTenant));

        // E-mail digitado com caixa diferente ainda encontra a oficina certa.
        AuthResponse alphaLogin = login("ANA@Alpha-Oficina.com.br");
        AuthResponse betaLogin = login("bruno@beta-oficina.com.br");

        assertThat(alphaLogin.user().tenantId()).isEqualTo(alphaTenant);
        assertThat(betaLogin.user().tenantId()).isEqualTo(betaTenant);
        assertThat(RefreshTokens.tenantOf(alphaLogin.refreshToken())).contains(alphaTenant);
        assertThat(RefreshTokens.tenantOf(betaLogin.refreshToken())).contains(betaTenant);

        AuthResponse alphaRefreshed = refresh(alphaLogin.refreshToken());
        AuthResponse betaRefreshed = refresh(betaLogin.refreshToken());

        assertThat(alphaRefreshed.user().tenantId()).isEqualTo(alphaTenant);
        assertThat(betaRefreshed.user().tenantId()).isEqualTo(betaTenant);
        assertThat(RefreshTokens.tenantOf(alphaRefreshed.refreshToken())).contains(alphaTenant);
    }

    @Test
    @DisplayName("O mesmo e-mail não pode abrir uma segunda oficina, mesmo com caixa diferente")
    void emailIsUniqueAcrossWorkshops() throws Exception {
        register("Oficina Gama", "Gabriel Gama", "gabriel@gama-oficina.com.br");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(workshop(
                                "Oficina Gama Filial", "Gabriel Gama", "Gabriel@Gama-Oficina.com.br"))))
                .andExpect(status().isBadRequest());

        assertThat(loginDirectoryRepository.findById("gabriel@gama-oficina.com.br")).isPresent();
    }

    @Test
    @DisplayName("E-mail desconhecido e senha errada devolvem o mesmo erro genérico")
    void unknownEmailAndWrongPasswordLookTheSame() throws Exception {
        register("Oficina Delta", "Diana Delta", "diana@delta-oficina.com.br");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("ninguem@delta-oficina.com.br", "Password@123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Credenciais inválidas"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("diana@delta-oficina.com.br", "SenhaErrada@999"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Credenciais inválidas"));
    }

    private RegisterWorkshopRequest workshop(String name, String owner, String email) {
        return new RegisterWorkshopRequest(
                name,
                "Rua das Oficinas, 100 - São Bernardo do Campo",
                3,
                List.of("Mecânica Geral"),
                owner,
                email,
                "Password@123"
        );
    }

    private AuthResponse register(String name, String owner, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(workshop(name, owner, email))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class);
    }

    private AuthResponse login(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, "Password@123"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class);
    }

    private AuthResponse refresh(String refreshToken) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class);
    }
}
