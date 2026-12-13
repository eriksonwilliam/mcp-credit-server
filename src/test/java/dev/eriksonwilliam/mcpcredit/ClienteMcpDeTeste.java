package dev.eriksonwilliam.mcpcredit;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import java.net.http.HttpRequest;
import java.time.Duration;

/** Cliente MCP oficial do SDK, falando com o servidor real pelo Streamable HTTP, com token bearer. */
public final class ClienteMcpDeTeste {

    private ClienteMcpDeTeste() {
    }

    public static HttpClientStreamableHttpTransport transporte(int porta) {
        return transporte(porta, ServidorDeTeste.TOKEN);
    }

    public static HttpClientStreamableHttpTransport transporte(int porta, String token) {
        return HttpClientStreamableHttpTransport.builder("http://127.0.0.1:" + porta)
                .endpoint("/mcp")
                .requestBuilder(HttpRequest.newBuilder().header("Authorization", "Bearer " + token))
                .build();
    }

    public static McpSyncClient conectar(HttpClientStreamableHttpTransport transporte) {
        return McpClient.sync(transporte)
                .clientInfo(new McpSchema.Implementation("teste", "0.0.0"))
                .requestTimeout(Duration.ofSeconds(10))
                .build();
    }
}
