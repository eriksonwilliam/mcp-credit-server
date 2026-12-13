package dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade;

import static org.assertj.core.api.Assertions.assertThat;

import dev.eriksonwilliam.mcpcredit.ServidorDeTeste;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;

/** Liveness e readiness respondem sem token e sem detalhe; o resto do actuator não existe. */
class SaudeViaHttpTest extends ServidorDeTeste {

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void livenessEReadinessRespondemUpSemToken() throws Exception {
        for (String sonda : new String[] {"liveness", "readiness"}) {
            HttpResponse<String> resposta = get("/actuator/health/" + sonda);

            assertThat(resposta.statusCode()).as(sonda).isEqualTo(200);
            assertThat(resposta.body()).isEqualTo("{\"status\":\"UP\"}");
        }
    }

    @Test
    void healthNaoMostraComponentesNemDetalhes() throws Exception {
        HttpResponse<String> resposta = get("/actuator/health");

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.body()).contains("\"status\":\"UP\"").doesNotContain("components", "details", "disk");
    }

    @Test
    void outrosEndpointsDoActuatorNaoEstaoExpostos() throws Exception {
        for (String caminho : new String[] {"/actuator/metrics", "/actuator/env", "/actuator/prometheus",
                "/actuator/beans", "/actuator/loggers", "/actuator/configprops"}) {
            assertThat(get(caminho).statusCode()).as(caminho).isEqualTo(404);
        }
    }

    private HttpResponse<String> get(String caminho) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
