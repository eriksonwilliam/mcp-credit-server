package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ChamadorTest {

    @Test
    void semContextoDeTransporteOChamadorEhOProcessoLocal() {
        assertThat(Chamador.de(null)).isEqualTo(Chamador.STDIO);
        assertThat(Chamador.de(exchange(McpTransportContext.EMPTY))).isEqualTo(Chamador.STDIO);
        assertThat(Chamador.de(exchange(McpTransportContext.create(Map.of(Chamador.CHAVE_DO_CLIENTE, 7)))))
                .isEqualTo(Chamador.STDIO);
    }

    @Test
    void comClienteNoContextoOChamadorEhOClienteHttp() {
        assertThat(Chamador.de(exchange(McpTransportContext.create(Map.of(Chamador.CHAVE_DO_CLIENTE, "agente")))))
                .isEqualTo(new Chamador("agente", "http"));
    }

    private static McpSyncServerExchange exchange(McpTransportContext contexto) {
        return new McpSyncServerExchange(null) {
            @Override
            public McpTransportContext transportContext() {
                return contexto;
            }
        };
    }
}
