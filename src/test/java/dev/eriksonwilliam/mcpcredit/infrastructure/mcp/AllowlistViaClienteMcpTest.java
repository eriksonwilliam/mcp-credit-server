package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import dev.eriksonwilliam.mcpcredit.ClienteMcpDeTeste;
import dev.eriksonwilliam.mcpcredit.ServidorDeTeste;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Com uma allowlist menor, a ferramenta fora da lista não existe para o agente. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "mcp-credit.limites.requisicoes-por-minuto=1000000",
        "mcp-credit.limites.rajada=1000000",
        "mcp-credit.ferramentas.permitidas=listar_clientes,consultar_limite"})
@ExtendWith(OutputCaptureExtension.class)
class AllowlistViaClienteMcpTest extends ServidorDeTeste {

    @Test
    void ferramentaForaDaAllowlistNaoEhListadaNemChamavel(CapturedOutput saida) {
        McpSyncClient cliente = ClienteMcpDeTeste.conectar(ClienteMcpDeTeste.transporte(porta));
        cliente.initialize();

        assertThat(cliente.listTools().tools()).extracting(Tool::name)
                .containsExactlyInAnyOrder("listar_clientes", "consultar_limite");
        McpError erro = catchThrowableOfType(McpError.class, () -> cliente.callTool(CallToolRequest.builder()
                .name("simular_compra_parcelada")
                .arguments(Map.of("clienteId", "CLI-002", "valorCentavos", 100, "parcelas", 3)).build()));
        cliente.closeGracefully();

        assertThat(erro).isNotNull();
        assertThat(saida.getAll()).contains("\"alvo\":\"simular_compra_parcelada\"",
                "\"resultado\":\"FERRAMENTA_INEXISTENTE\"");
    }
}
