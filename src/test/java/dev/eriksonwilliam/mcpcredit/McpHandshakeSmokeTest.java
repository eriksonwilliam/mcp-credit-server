package dev.eriksonwilliam.mcpcredit;

import static org.assertj.core.api.Assertions.assertThat;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Sobe o servidor de verdade (porta aleatória, transporte Streamable HTTP) e
 * conversa com ele usando o cliente oficial do SDK MCP, como um agente faria.
 */
class McpHandshakeSmokeTest extends ServidorDeTeste {

    private HttpClientStreamableHttpTransport transport;
    private McpSyncClient client;

    @BeforeEach
    void connect() {
        transport = ClienteMcpDeTeste.transporte(porta);
        client = ClienteMcpDeTeste.conectar(transport);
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
    void listasDeFerramentasRecursosEPromptsRespondem() {
        client.initialize();

        assertThat(client.listTools().tools()).isNotEmpty();
        assertThat(client.listResources().resources()).isNotEmpty();
        assertThat(client.listResourceTemplates().resourceTemplates()).isNotEmpty();
        assertThat(client.listPrompts().prompts()).isNotEmpty();
    }
}
