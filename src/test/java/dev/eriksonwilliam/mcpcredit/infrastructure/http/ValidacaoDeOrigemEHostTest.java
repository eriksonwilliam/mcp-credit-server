package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Requisições HTTP cruas por socket: o cliente HTTP do JDK não deixa forjar o
 * cabeçalho Host, que é justamente o que um ataque de DNS rebinding faz.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ValidacaoDeOrigemEHostTest {

    private static final String INITIALIZE = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-11-25",\
            "capabilities":{},"clientInfo":{"name":"teste","version":"0"}}}""";

    @LocalServerPort
    private int porta;

    @Test
    void hostLocalSemOrigemEhAceito() throws IOException {
        assertThat(status("127.0.0.1:" + porta, null)).isEqualTo(200);
        assertThat(status("localhost:" + porta, null)).isEqualTo(200);
    }

    @Test
    void hostDesconhecidoEhRecusadoContraDnsRebinding() throws IOException {
        assertThat(status("evil.example:" + porta, null)).isEqualTo(421);
        assertThat(status("evil.example", null)).isEqualTo(421);
    }

    @Test
    void origemLocalEhAceita() throws IOException {
        assertThat(status("127.0.0.1:" + porta, "http://localhost:3000")).isEqualTo(200);
        assertThat(status("127.0.0.1:" + porta, "http://127.0.0.1:" + porta)).isEqualTo(200);
    }

    @Test
    void origemDeTerceiroEhRecusada() throws IOException {
        assertThat(status("127.0.0.1:" + porta, "http://evil.example")).isEqualTo(403);
        assertThat(status("127.0.0.1:" + porta, "https://localhost:3000")).isEqualTo(403);
        assertThat(status("evil.example", "http://evil.example")).isEqualTo(403);
    }

    private int status(String host, String origem) throws IOException {
        byte[] corpo = INITIALIZE.getBytes(StandardCharsets.UTF_8);
        StringBuilder requisicao = new StringBuilder()
                .append("POST /mcp HTTP/1.1\r\n")
                .append("Host: ").append(host).append("\r\n")
                .append("Content-Type: application/json\r\n")
                .append("Accept: application/json, text/event-stream\r\n")
                .append("Content-Length: ").append(corpo.length).append("\r\n")
                .append("Connection: close\r\n");
        if (origem != null) {
            requisicao.append("Origin: ").append(origem).append("\r\n");
        }
        requisicao.append("\r\n");
        try (Socket socket = new Socket("127.0.0.1", porta)) {
            OutputStream saida = socket.getOutputStream();
            saida.write(requisicao.toString().getBytes(StandardCharsets.US_ASCII));
            saida.write(corpo);
            saida.flush();
            String linhaDeStatus = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII)).readLine();
            return Integer.parseInt(linhaDeStatus.split(" ")[1]);
        }
    }
}
