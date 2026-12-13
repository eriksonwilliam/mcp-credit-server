package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import java.util.Optional;

/**
 * Leitura de variáveis de ambiente. É porta para que o teste forneça os tokens
 * sem tocar o ambiente do processo, e para que o segredo nunca venha de arquivo
 * de configuração: só daqui.
 */
@FunctionalInterface
public interface Ambiente {

    Optional<String> variavel(String nome);
}
