package dev.eriksonwilliam.mcpcredit;

import static org.assertj.core.api.Assertions.assertThat;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Sobe o servidor de verdade (porta aleatória, transporte Streamable HTTP) e
 * conversa com ele usando o cliente oficial do SDK MCP, como um agente faria.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class McpHandshakeSmokeTest {

    @LocalServerPort
    private int port;

    private HttpClientStreamableHttpTransport transport;
    private McpSyncClient client;

    @BeforeEach
    void connect() {
        transport = HttpClientStreamableHttpTransport.builder("http://127.0.0.1:" + port)
                .endpoint("/mcp")
                .build();
        client = McpClient.sync(transport)
                .clientInfo(new McpSchema.Implementation("smoke-test", "0.0.0"))
                .requestTimeout(Duration.ofSeconds(10))
                .build();
    }

    @AfterEach
    void disconnect() {
        client.closeGracefully();
    }

    @Test
    void handshakeIdentificaOServidorENegociaUmaVersaoSuportadaDoProtocolo() {
        McpSchema.InitializeResult resultado = client.initialize();

        assertThat(resultado.serverInfo().name()).isEqualTo("mcp-credit-server");
        assertThat(resultado.serverInfo().version()).isEqualTo("0.1.0");
        assertThat(transport.protocolVersions()).contains(resultado.protocolVersion());
    }

    @Test
    void handshakeAnunciaAsTresCapacidadesDoProtocolo() {
        McpSchema.ServerCapabilities capacidades = client.initialize().capabilities();

        assertThat(capacidades.tools()).isNotNull();
        assertThat(capacidades.resources()).isNotNull();
        assertThat(capacidades.prompts()).isNotNull();
    }

    @Test
    void listasDeFerramentasRecursosEPromptsRespondemVaziasNaFaseZero() {
        client.initialize();

        assertThat(client.listTools().tools()).isEmpty();
        assertThat(client.listResources().resources()).isEmpty();
        assertThat(client.listPrompts().prompts()).isEmpty();
    }
}
