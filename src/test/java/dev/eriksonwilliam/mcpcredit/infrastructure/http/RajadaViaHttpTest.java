package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;

import dev.eriksonwilliam.mcpcredit.ServidorDeTeste;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.bean.override.convention.TestBean;

/** Rajada acima do limite, com limites baixos e o relógio do servidor nas mãos do teste. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "mcp-credit.limites.requisicoes-por-minuto=60",
        "mcp-credit.limites.rajada=3"})
@ExtendWith(OutputCaptureExtension.class)
class RajadaViaHttpTest extends ServidorDeTeste {

    private static final RelogioDeTeste RELOGIO = new RelogioDeTeste();
    private static final String INITIALIZE = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-11-25",\
            "capabilities":{},"clientInfo":{"name":"rajada","version":"0"}}}""";

    @TestBean(name = "relogio")
    Clock relogio;

    private final HttpClient http = HttpClient.newHttpClient();

    static Clock relogio() {
        return RELOGIO;
    }

    @Test
    void rajadaAcimaDoLimiteRecebe429PorClienteEVoltaComOTempo(CapturedOutput saida) throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(post(TOKEN).statusCode()).isEqualTo(200);
        }

        HttpResponse<String> excedida = post(TOKEN);

        assertThat(excedida.statusCode()).isEqualTo(429);
        assertThat(excedida.headers().firstValue("Retry-After")).contains("1");
        assertThat(excedida.body()).isEqualTo("Limite de requisições excedido para este cliente. Tente de novo em 1 s.");
        assertThat(post(OUTRO_TOKEN).statusCode()).as("o limite é de cada cliente").isEqualTo(200);

        RELOGIO.avancar(Duration.ofSeconds(1));
        assertThat(post(TOKEN).statusCode()).isEqualTo(200);
        assertThat(saida.getAll())
                .contains("\"cliente\":\"" + CLIENTE + "\"", "\"resultado\":\"LIMITE_EXCEDIDO\"")
                .doesNotContain(TOKEN);
    }

    private HttpResponse<String> post(String token) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/mcp"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(INITIALIZE))
                .build(), HttpResponse.BodyHandlers.ofString());
    }
}
