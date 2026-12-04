package com.gomech.api.modules.iam.infrastructure.persistence.repository;

import com.gomech.api.modules.iam.infrastructure.persistence.model.LoginDirectoryEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Diretório global de login (ADR-021). A chave é o e-mail normalizado.
 * Acesso só pelo {@code LoginDirectory} do módulo iam.
 */
@Repository
public interface LoginDirectoryRepository extends JpaRepository<LoginDirectoryEntry, String> {
}
