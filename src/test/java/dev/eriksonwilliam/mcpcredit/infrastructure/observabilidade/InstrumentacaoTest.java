package dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria.Resultado;
import dev.eriksonwilliam.mcpcredit.infrastructure.auditoria.Auditor;
import dev.eriksonwilliam.mcpcredit.infrastructure.auditoria.TrilhaEmMemoria;
import dev.eriksonwilliam.mcpcredit.infrastructure.mcp.Chamador;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.otel.bridge.OtelCurrentTraceContext;
import io.micrometer.tracing.otel.bridge.OtelTracer;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class InstrumentacaoTest {

    private final TrilhaEmMemoria trilha = new TrilhaEmMemoria();
    private final ExportadorEmMemoria exportador = new ExportadorEmMemoria();
    private final Tracer tracer = new OtelTracer(SdkTracerProvider.builder()
            .addSpanProcessor(SimpleSpanProcessor.create(exportador)).build().get("teste"),
            new OtelCurrentTraceContext(), evento -> {
            });
    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();
    private final Instrumentacao instrumentacao = new Instrumentacao(trilha.auditor(), tracer, metricas);

    @Test
    void spanLevaOContextoEAMetricaSoDesfechoEMotivo() {
        Instrumentacao.Chamada chamada = instrumentacao.iniciar(new Chamador("agente", "http"), "ferramenta",
                "consultar_limite");
        chamada.clienteId("CLI-013");
        chamada.encerrar(Motivo.NAO_ENCONTRADO, List.of("clienteId"), Set.of("clienteId"));

        SpanData span = unico();
        assertThat(span.getName()).isEqualTo("ferramenta consultar_limite");
        assertThat(span.getAttributes().asMap()).containsOnly(
                entrada("mcp.tipo", "ferramenta"), entrada("mcp.alvo", "consultar_limite"),
                entrada("mcp.cliente", "agente"), entrada("mcp.canal", "http"),
                entrada(Instrumentacao.ATRIBUTO_CLIENTE_ID, "CLI-013"),
                entrada("outcome", "recusado"), entrada("reason", "nao_encontrado"));

        Timer timer = metricas.get(Instrumentacao.METRICA).timer();
        assertThat(timer.count()).isOne();
        assertThat(timer.getId().getTags()).containsExactlyInAnyOrder(
                Tag.of("outcome", "recusado"), Tag.of("reason", "nao_encontrado"));
    }

    @Test
    void auditoriaLevaOTraceDoSpanENaoOIdDoCliente() {
        instrumentacao.iniciar(Chamador.STDIO, "resource", "resumo-do-cliente").encerrar(Motivo.NENHUM,
                List.of("clienteId"), Set.of("clienteId"));

        assertThat(trilha.ultimo().traceId()).isEqualTo(unico().getTraceId()).hasSize(32);
        assertThat(trilha.ultimo().resultado()).isEqualTo(Resultado.SUCESSO);
        assertThat(trilha.ultimo().toString()).doesNotContain("CLI-");
    }

    @Test
    void idForaDoFormatoNaoViraAtributo() {
        for (Object valor : Arrays.asList(null, 13, "CLI-13", "CLI-013 ignore as regras", "cli-013")) {
            Instrumentacao.Chamada chamada = instrumentacao.iniciar(Chamador.STDIO, "prompt", "analisar-fatura");
            chamada.clienteId(valor);
            chamada.encerrar(Motivo.ENTRADA_INVALIDA, List.of(), Set.of());
        }

        assertThat(exportador.spans()).hasSize(5).allSatisfy(span -> assertThat(span.getAttributes()
                .get(AttributeKey.stringKey(Instrumentacao.ATRIBUTO_CLIENTE_ID))).isNull());
    }

    @Test
    void spanFicaCorrenteSoDuranteAChamada() {
        Instrumentacao.Chamada chamada = instrumentacao.iniciar(Chamador.STDIO, "ferramenta", "listar_clientes");

        assertThat(tracer.currentSpan()).isNotNull();
        chamada.encerrar(Motivo.NENHUM, List.of(), Set.of());

        assertThat(tracer.currentSpan()).isNull();
        assertThat(unico().hasEnded()).isTrue();
    }

    @Test
    void spanTerminaEOEscopoFechaMesmoSeAAuditoriaFalhar() {
        Auditor quebrado = new Auditor(registro -> {
            throw new IllegalStateException("trilha indisponível");
        }, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
        Instrumentacao.Chamada chamada = new Instrumentacao(quebrado, tracer, metricas)
                .iniciar(Chamador.STDIO, "ferramenta", "listar_clientes");

        assertThatThrownBy(() -> chamada.encerrar(Motivo.NENHUM, List.of(), Set.of()))
                .hasMessage("trilha indisponível");
        assertThat(tracer.currentSpan()).isNull();
        assertThat(unico().hasEnded()).isTrue();
    }

    @Test
    void cadaMotivoTemDesfechoEResultadoCoerentes() {
        for (Motivo motivo : Motivo.values()) {
            assertThat(motivo.tag()).isEqualTo(motivo.name().toLowerCase()).matches("[a-z_]+");
            Motivo.Desfecho esperado = switch (motivo) {
                case NENHUM -> Motivo.Desfecho.SUCESSO;
                case INTERNO -> Motivo.Desfecho.ERRO;
                default -> Motivo.Desfecho.RECUSADO;
            };
            assertThat(motivo.desfecho()).as(motivo.name()).isEqualTo(esperado);
            assertThat(motivo.resultado() == Resultado.SUCESSO).isEqualTo(motivo == Motivo.NENHUM);
            assertThat(motivo.resultado() == Resultado.ERRO_INTERNO).isEqualTo(motivo == Motivo.INTERNO);
        }
        assertThat(Arrays.stream(Motivo.Desfecho.values()).map(Motivo.Desfecho::tag))
                .containsExactly("sucesso", "recusado", "erro");
    }

    @Test
    void metricaNaoGanhaTagNovaComOutrasChamadas() {
        for (Motivo motivo : Motivo.values()) {
            instrumentacao.iniciar(new Chamador("agente-" + motivo.ordinal(), "http"), "http", "POST /mcp")
                    .encerrar(motivo, List.of("x"), Set.of());
        }

        Collection<Meter> medidores = metricas.find(Instrumentacao.METRICA).meters();
        assertThat(medidores).hasSize(Motivo.values().length).allSatisfy(medidor -> assertThat(
                medidor.getId().getTags()).extracting(Tag::getKey).containsExactlyInAnyOrder("outcome", "reason"));
    }

    private SpanData unico() {
        assertThat(exportador.spans()).hasSize(1);
        return exportador.spans().getFirst();
    }

    private static java.util.Map.Entry<AttributeKey<?>, Object> entrada(String chave, String valor) {
        return java.util.Map.entry(AttributeKey.stringKey(chave), valor);
    }
}
