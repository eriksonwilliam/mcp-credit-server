package dev.eriksonwilliam.mcpcredit;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import java.time.Duration;

/** Cliente MCP oficial do SDK, falando com o servidor real pelo Streamable HTTP. */
public final class ClienteMcpDeTeste {

    private ClienteMcpDeTeste() {
    }

    public static HttpClientStreamableHttpTransport transporte(int porta) {
        return HttpClientStreamableHttpTransport.builder("http://127.0.0.1:" + porta)
                .endpoint("/mcp")
                .build();
    }

    public static McpSyncClient conectar(HttpClientStreamableHttpTransport transporte) {
        return McpClient.sync(transporte)
                .clientInfo(new McpSchema.Implementation("teste", "0.0.0"))
                .requestTimeout(Duration.ofSeconds(10))
                .build();
    }
}
