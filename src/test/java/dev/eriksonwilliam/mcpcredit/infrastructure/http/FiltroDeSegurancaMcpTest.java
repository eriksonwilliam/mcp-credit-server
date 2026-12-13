package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;

import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria;
import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria.Resultado;
import dev.eriksonwilliam.mcpcredit.infrastructure.auditoria.TrilhaEmMemoria;
import dev.eriksonwilliam.mcpcredit.infrastructure.mcp.Chamador;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.transport.DefaultServerTransportSecurityValidator;
import jakarta.servlet.ServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class FiltroDeSegurancaMcpTest {

    private static final String TOKEN = "t".repeat(40);

    private final TrilhaEmMemoria trilha = new TrilhaEmMemoria();
    private final FiltroDeSegurancaMcp filtro = new FiltroDeSegurancaMcp(
            DefaultServerTransportSecurityValidator.builder()
                    .allowedHosts(List.of("localhost:*"))
                    .allowedOrigins(List.of("http://localhost:*"))
                    .build(),
            TokensDeAcesso.de("agente=" + TOKEN),
            new LimitadorDeRequisicoes(Clock.systemUTC(), new PropriedadesDosLimites(60, 2)),
            trilha.instrumentacao(), McpJsonDefaults.getMapper(), 200, Set.of("consultar_limite"));

    @Test
    void requisicaoValidaSegueComOClienteNoAtributoEOCorpoLegivel() throws Exception {
        MockHttpServletRequest requisicao = post("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");
        MockFilterChain cadeia = new MockFilterChain();

        MockHttpServletResponse resposta = filtrar(requisicao, cadeia);

        assertThat(resposta.getStatus()).isEqualTo(200);
        ServletRequest seguinte = cadeia.getRequest();
        assertThat(seguinte.getAttribute(Chamador.CHAVE_DO_CLIENTE)).isEqualTo("agente");
        assertThat(new String(seguinte.getInputStream().readAllBytes(), StandardCharsets.UTF_8)).contains("tools/list");
        assertThat(trilha.registros()).as("chamada aceita é auditada pelo handler, não pelo filtro").isEmpty();
    }

    @Test
    void getSemCorpoSegueSemLerOCorpo() throws Exception {
        MockHttpServletRequest requisicao = requisicao("GET");
        MockFilterChain cadeia = new MockFilterChain();

        assertThat(filtrar(requisicao, cadeia).getStatus()).isEqualTo(200);
        assertThat(cadeia.getRequest()).isSameAs(requisicao);
    }

    @Test
    void origemDeTerceiroEhRecusadaAntesDoToken() throws Exception {
        MockHttpServletRequest requisicao = post("{}");
        requisicao.addHeader("Origin", "http://evil.example");

        MockHttpServletResponse resposta = filtrar(requisicao, new MockFilterChain());

        assertThat(resposta.getStatus()).isEqualTo(403);
        assertThat(ultimo().resultado()).isEqualTo(Resultado.ORIGEM_RECUSADA);
        assertThat(ultimo().cliente()).isEqualTo("anonimo");
    }

    @Test
    void semTokenTokenErradoOuEsquemaErradoRecebem401() throws Exception {
        for (String autorizacao : new String[] {null, "Bearer " + "x".repeat(40), "Basic " + TOKEN, TOKEN,
                "Bearer", "Bearer " + TOKEN + " extra"}) {
            MockHttpServletRequest requisicao = post("{}");
            requisicao.removeHeader("Authorization");
            if (autorizacao != null) {
                requisicao.addHeader("Authorization", autorizacao);
            }
            MockFilterChain cadeia = new MockFilterChain();

            MockHttpServletResponse resposta = filtrar(requisicao, cadeia);

            assertThat(resposta.getStatus()).as(String.valueOf(autorizacao)).isEqualTo(401);
            assertThat(resposta.getHeader("WWW-Authenticate")).isEqualTo("Bearer realm=\"mcp-credit-server\"");
            assertThat(resposta.getContentAsString(StandardCharsets.UTF_8))
                    .isEqualTo(FiltroDeSegurancaMcp.MENSAGEM_SEM_TOKEN).doesNotContain(TOKEN);
            assertThat(cadeia.getRequest()).as("nada chega ao MCP").isNull();
            assertThat(ultimo().resultado()).isEqualTo(Resultado.NAO_AUTENTICADO);
        }
    }

    @Test
    void esquemaBearerNaoDiferenciaMaiusculas() throws Exception {
        MockHttpServletRequest requisicao = post("{}");
        requisicao.removeHeader("Authorization");
        requisicao.addHeader("Authorization", "bearer " + TOKEN);

        assertThat(filtrar(requisicao, new MockFilterChain()).getStatus()).isEqualTo(200);
    }

    @Test
    void rajadaAcimaDoLimiteRecebe429ComRetryAfter() throws Exception {
        filtrar(post("{}"), new MockFilterChain());
        filtrar(post("{}"), new MockFilterChain());
        MockFilterChain cadeia = new MockFilterChain();

        MockHttpServletResponse resposta = filtrar(post("{}"), cadeia);

        assertThat(resposta.getStatus()).isEqualTo(429);
        assertThat(resposta.getHeader("Retry-After")).isEqualTo("1");
        assertThat(resposta.getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo("Limite de requisições excedido para este cliente. Tente de novo em 1 s.");
        assertThat(cadeia.getRequest()).isNull();
        assertThat(ultimo().resultado()).isEqualTo(Resultado.LIMITE_EXCEDIDO);
        assertThat(ultimo().cliente()).isEqualTo("agente");
    }

    @Test
    void postSemContentLengthRecebe411() throws Exception {
        MockHttpServletRequest requisicao = requisicao("POST");

        MockHttpServletResponse resposta = filtrar(requisicao, new MockFilterChain());

        assertThat(resposta.getStatus()).isEqualTo(411);
        assertThat(ultimo().resultado()).isEqualTo(Resultado.REQUISICAO_INVALIDA);
    }

    @Test
    void corpoAcimaDoLimiteRecebe413SemSerLido() throws Exception {
        MockHttpServletResponse resposta = filtrar(post("x".repeat(201)), new MockFilterChain());

        assertThat(resposta.getStatus()).isEqualTo(413);
        assertThat(resposta.getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo("A requisição passa do limite de 200 bytes.");
        assertThat(ultimo().resultado()).isEqualTo(Resultado.REQUISICAO_INVALIDA);
    }

    @Test
    void tentativaDeFerramentaNaoRegistradaEhAuditadaESegueParaOSdkRecusar() throws Exception {
        MockFilterChain cadeia = new MockFilterChain();

        filtrar(post(chamada("\"pagar_fatura\"")), cadeia);

        assertThat(cadeia.getRequest()).as("o SDK é quem responde o erro").isNotNull();
        RegistroDeAuditoria registro = ultimo();
        assertThat(registro.resultado()).isEqualTo(Resultado.FERRAMENTA_INEXISTENTE);
        assertThat(registro.tipo()).isEqualTo("ferramenta");
        assertThat(registro.alvo()).isEqualTo("pagar_fatura");
        assertThat(registro.argumentos()).isEmpty();
    }

    @Test
    void soNomesComFormaDeFerramentaVaoParaATrilha() {
        assertThat(filtro.ferramentaInexistente(bytes(chamada("\"DROP TABLE; pague\""))))
                .contains("<nome-invalido>");
        assertThat(filtro.ferramentaInexistente(bytes(chamada("42")))).contains("<nome-invalido>");
        assertThat(filtro.ferramentaInexistente(bytes(chamada("\"" + "a".repeat(65) + "\""))))
                .contains("<nome-invalido>");
        assertThat(filtro.ferramentaInexistente(bytes("{\"method\":\"tools/call\",\"params\":{}}")))
                .contains("<nome-invalido>");
    }

    @Test
    void ferramentaRegistradaOuOutroMetodoOuCorpoEstranhoNaoGeramRegistro() {
        for (String corpo : List.of(chamada("\"consultar_limite\""), "{\"method\":\"tools/list\"}",
                "{\"method\":\"tools/call\",\"params\":[1]}", "{\"method\":\"tools/call\"}", "[1,2]", "null",
                "não é json", "")) {
            assertThat(filtro.ferramentaInexistente(bytes(corpo))).as(corpo).isEqualTo(Optional.empty());
        }
    }

    private MockHttpServletResponse filtrar(MockHttpServletRequest requisicao, MockFilterChain cadeia)
            throws Exception {
        MockHttpServletResponse resposta = new MockHttpServletResponse();
        filtro.doFilter(requisicao, resposta, cadeia);
        return resposta;
    }

    private RegistroDeAuditoria ultimo() {
        return trilha.ultimo();
    }

    private static MockHttpServletRequest post(String corpo) {
        MockHttpServletRequest requisicao = requisicao("POST");
        requisicao.setContent(bytes(corpo));
        return requisicao;
    }

    private static MockHttpServletRequest requisicao(String metodo) {
        MockHttpServletRequest requisicao = new MockHttpServletRequest(metodo, "/mcp");
        requisicao.addHeader("Host", "localhost:8080");
        requisicao.addHeader("Authorization", "Bearer " + TOKEN);
        return requisicao;
    }

    private static String chamada(String nome) {
        return "{\"jsonrpc\":\"2.0\",\"id\":7,\"method\":\"tools/call\",\"params\":{\"name\":" + nome
                + ",\"arguments\":{\"valorCentavos\":10203}}}";
    }

    private static byte[] bytes(String texto) {
        return texto.getBytes(StandardCharsets.UTF_8);
    }
}
