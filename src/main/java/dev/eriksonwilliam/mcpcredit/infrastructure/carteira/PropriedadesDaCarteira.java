package dev.eriksonwilliam.mcpcredit.infrastructure.carteira;

import java.time.LocalDate;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Parâmetros da massa fictícia. A data de referência é fixa de propósito:
 * a carteira não depende do dia em que o servidor sobe.
 */
@ConfigurationProperties("mcp-credit.carteira")
public record PropriedadesDaCarteira(long seed, int quantidadeDeClientes, LocalDate dataReferencia) {
}
