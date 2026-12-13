package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Hosts e origens aceitos pelo endpoint MCP HTTP (aceita o curinga de porta do
 * SDK, {@code localhost:*}), o tamanho máximo do corpo de uma requisição e o
 * tempo até uma sessão ociosa ser encerrada. O token não fica aqui: só vem da
 * variável de ambiente {@value TokensDeAcesso#VARIAVEL}.
 */
@ConfigurationProperties("mcp-credit.http")
public record PropriedadesDeSegurancaHttp(
        List<String> hostsPermitidos,
        List<String> origensPermitidas,
        int tamanhoMaximoDaRequisicaoBytes,
        Duration sessaoOciosa) {

    public PropriedadesDeSegurancaHttp {
        // Lista de hosts vazia faz o validador do SDK pular a checagem de Host,
        // o que desligaria a proteção contra DNS rebinding sem ninguém perceber.
        if (hostsPermitidos == null || hostsPermitidos.isEmpty()) {
            throw new IllegalArgumentException("mcp-credit.http.hosts-permitidos não pode ser vazio");
        }
        if (tamanhoMaximoDaRequisicaoBytes < 1) {
            throw new IllegalArgumentException("mcp-credit.http.tamanho-maximo-da-requisicao-bytes deve ser positivo");
        }
        if (sessaoOciosa == null || sessaoOciosa.isNegative() || sessaoOciosa.isZero()) {
            throw new IllegalArgumentException("mcp-credit.http.sessao-ociosa deve ser uma duração positiva");
        }
        hostsPermitidos = List.copyOf(hostsPermitidos);
        origensPermitidas = origensPermitidas == null ? List.of() : List.copyOf(origensPermitidas);
    }
}
