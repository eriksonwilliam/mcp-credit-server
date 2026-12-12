package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Hosts e origens aceitos pelo endpoint MCP HTTP. Aceita o curinga de porta
 * do SDK ({@code localhost:*}).
 */
@ConfigurationProperties("mcp-credit.http")
public record PropriedadesDeSegurancaHttp(List<String> hostsPermitidos, List<String> origensPermitidas) {

    public PropriedadesDeSegurancaHttp {
        // Lista de hosts vazia faz o validador do SDK pular a checagem de Host,
        // o que desligaria a proteção contra DNS rebinding sem ninguém perceber.
        if (hostsPermitidos == null || hostsPermitidos.isEmpty()) {
            throw new IllegalArgumentException("mcp-credit.http.hosts-permitidos não pode ser vazio");
        }
        hostsPermitidos = List.copyOf(hostsPermitidos);
        origensPermitidas = origensPermitidas == null ? List.of() : List.copyOf(origensPermitidas);
    }
}
