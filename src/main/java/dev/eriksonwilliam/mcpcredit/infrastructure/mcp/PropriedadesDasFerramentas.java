package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Allowlist explícita das ferramentas expostas e o tamanho máximo de uma
 * resposta de ferramenta. Ferramenta fora da lista não é registrada.
 */
@ConfigurationProperties("mcp-credit.ferramentas")
public record PropriedadesDasFerramentas(List<String> permitidas, int tamanhoMaximoDaRespostaBytes) {

    public PropriedadesDasFerramentas {
        if (permitidas == null) {
            throw new IllegalArgumentException("mcp-credit.ferramentas.permitidas deve listar as ferramentas expostas");
        }
        if (tamanhoMaximoDaRespostaBytes < 1) {
            throw new IllegalArgumentException("mcp-credit.ferramentas.tamanho-maximo-da-resposta-bytes deve ser positivo");
        }
        permitidas = List.copyOf(permitidas);
    }
}
