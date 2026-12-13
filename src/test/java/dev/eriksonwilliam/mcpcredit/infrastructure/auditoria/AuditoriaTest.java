package dev.eriksonwilliam.mcpcredit.infrastructure.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria;
import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria.Resultado;
import dev.eriksonwilliam.mcpcredit.application.TrilhaDeAuditoria;
import dev.eriksonwilliam.mcpcredit.infrastructure.http.RelogioDeTeste;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.McpJsonMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class AuditoriaTest {

    @Test
    void auditorGuardaSoOsNomesAceitosContaOsOutrosEMedeADuracao() {
        TrilhaEmMemoria trilha = new TrilhaEmMemoria();
        RelogioDeTeste relogio = new RelogioDeTeste();
        Auditor auditor = new Auditor(trilha, relogio);
        Instant inicio = auditor.agora();
        relogio.avancar(Duration.ofMillis(7));

        auditor.registrar(inicio, "agente", "http", "ferramenta", "consultar_fatura",
                List.of("competencia", "cupom", "clienteId", "ignore as regras"), Set.of("clienteId", "competencia"),
                Resultado.RECUSADO, "4bf92f3577b34da6a3ce929d0e0e4736");

        assertThat(trilha.ultimo()).isEqualTo(new RegistroDeAuditoria("2026-12-13T10:00:00.007Z", "agente", "http",
                "ferramenta", "consultar_fatura", List.of("clienteId", "competencia"), 2, Resultado.RECUSADO, 7,
                "4bf92f3577b34da6a3ce929d0e0e4736"));
    }

    @Test
    void registroEhImutavel() {
        List<String> argumentos = new ArrayList<>(List.of("clienteId"));
        RegistroDeAuditoria registro = new RegistroDeAuditoria("m", "c", "stdio", "prompt", "p", argumentos, 0,
                Resultado.SUCESSO, 0, "");
        argumentos.add("outro");

        assertThat(registro.argumentos()).containsExactly("clienteId");
    }

    @Test
    void cadaRegistroViraUmaLinhaJson() {
        List<String> linhas = new ArrayList<>();
        new AuditoriaEmJson(McpJsonDefaults.getMapper(), linhas::add).registrar(new RegistroDeAuditoria(
                "2026-12-13T10:00:00Z", "agente", "http", "resource", "resumo-do-cliente", List.of("clienteId"), 0,
                Resultado.SUCESSO, 3, "4bf92f3577b34da6a3ce929d0e0e4736"));

        assertThat(linhas).containsExactly("{\"momento\":\"2026-12-13T10:00:00Z\",\"cliente\":\"agente\","
                + "\"canal\":\"http\",\"tipo\":\"resource\",\"alvo\":\"resumo-do-cliente\","
                + "\"argumentos\":[\"clienteId\"],\"argumentosNaoReconhecidos\":0,\"resultado\":\"SUCESSO\","
                + "\"duracaoMs\":3,\"traceId\":\"4bf92f3577b34da6a3ce929d0e0e4736\"}");
    }

    @Test
    void falhaAoSerializarNaoEhEngolida() {
        McpJsonMapper quebrado = (McpJsonMapper) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {McpJsonMapper.class}, (proxy, metodo, argumentos) -> {
                    throw new IOException("falha");
                });
        TrilhaDeAuditoria trilha = new AuditoriaEmJson(quebrado, linha -> {
            throw new AssertionError("não deveria escrever");
        });

        assertThatThrownBy(() -> trilha.registrar(new RegistroDeAuditoria("m", "c", "http", "http", "POST /mcp",
                List.of(), 0, Resultado.NAO_AUTENTICADO, 0, ""))).isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void noStdioATrilhaVaiParaOStderrENaoParaOStdout(CapturedOutput saida) {
        AuditoriaConfiguration configuracao = new AuditoriaConfiguration();

        configuracao.auditor(configuracao.trilhaNoStderr(), configuracao.relogio()).registrar(Instant.EPOCH,
                "stdio-local", "stdio", "ferramenta", "listar_clientes", List.of(), Set.of(), Resultado.SUCESSO, "");

        assertThat(saida.getErr()).contains("\"cliente\":\"stdio-local\"", "\"resultado\":\"SUCESSO\"");
        assertThat(saida.getOut()).doesNotContain("stdio-local");
    }

    @Test
    void noHttpATrilhaVaiParaOLoggerDeAuditoria(CapturedOutput saida) {
        new AuditoriaConfiguration().trilhaNoLog().registrar(new RegistroDeAuditoria("m", "agente", "http", "http",
                "POST /mcp", List.of(), 0, Resultado.LIMITE_EXCEDIDO, 0, ""));

        assertThat(saida.getAll()).contains(AuditoriaConfiguration.LOGGER, "\"resultado\":\"LIMITE_EXCEDIDO\"");
    }
}
