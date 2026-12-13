package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Limites de uso por cliente autenticado no transporte HTTP. */
@ConfigurationProperties("mcp-credit.limites")
public record PropriedadesDosLimites(int requisicoesPorMinuto, int rajada) {

    public PropriedadesDosLimites {
        if (requisicoesPorMinuto < 1 || rajada < 1) {
            throw new IllegalArgumentException(
                    "mcp-credit.limites.requisicoes-por-minuto e mcp-credit.limites.rajada devem ser maiores que zero");
        }
    }
}
