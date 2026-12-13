package dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade;

import dev.eriksonwilliam.mcpcredit.domain.ClienteId;
import dev.eriksonwilliam.mcpcredit.infrastructure.auditoria.Auditor;
import dev.eriksonwilliam.mcpcredit.infrastructure.mcp.Chamador;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.time.Instant;
import java.util.Collection;
import java.util.Set;

/**
 * Um ponto só para o que cada chamada deixa de rastro: a linha de auditoria, o
 * span e a métrica. Cada destino recebe uma parte diferente, de propósito:
 *
 * <ul>
 *   <li>a métrica {@value #METRICA} só tem as tags {@code outcome} e
 *       {@code reason}, ambas de {@link Motivo};</li>
 *   <li>o span leva tipo, alvo, cliente, canal e, quando válido, o ID do
 *       cliente sintético, que não aparece em nenhum outro lugar;</li>
 *   <li>a auditoria leva os nomes dos argumentos e o trace, nunca valores.</li>
 * </ul>
 */
public final class Instrumentacao {

    public static final String METRICA = "mcp.chamadas";
    public static final String ATRIBUTO_CLIENTE_ID = "credit.cliente_id";

    private final Auditor auditor;
    private final Tracer tracer;
    private final MeterRegistry metricas;

    public Instrumentacao(Auditor auditor, Tracer tracer, MeterRegistry metricas) {
        this.auditor = auditor;
        this.tracer = tracer;
        this.metricas = metricas;
    }

    /** Abre o span da chamada e o deixa como span corrente até {@link Chamada#encerrar}. */
    public Chamada iniciar(Chamador chamador, String tipo, String alvo) {
        Span span = tracer.nextSpan()
                .name(tipo + " " + alvo)
                .tag("mcp.tipo", tipo)
                .tag("mcp.alvo", alvo)
                .tag("mcp.cliente", chamador.cliente())
                .tag("mcp.canal", chamador.canal())
                .start();
        return new Chamada(chamador, tipo, alvo, span, tracer.withSpan(span));
    }

    public final class Chamada {

        private final Chamador chamador;
        private final String tipo;
        private final String alvo;
        private final Span span;
        private final Tracer.SpanInScope escopo;
        private final Instant inicio = auditor.agora();
        private final Timer.Sample amostra = Timer.start(metricas);

        private Chamada(Chamador chamador, String tipo, String alvo, Span span, Tracer.SpanInScope escopo) {
            this.chamador = chamador;
            this.tipo = tipo;
            this.alvo = alvo;
            this.span = span;
            this.escopo = escopo;
        }

        /**
         * O ID do cliente vira atributo do span só se tiver o formato de ID:
         * qualquer outro valor é entrada não confiável e não sai daqui.
         */
        public void clienteId(Object valor) {
            if (valor instanceof String texto && ClienteId.ehValido(texto)) {
                span.tag(ATRIBUTO_CLIENTE_ID, texto);
            }
        }

        public void encerrar(Motivo motivo, Collection<String> recebidos, Set<String> aceitos) {
            span.tag("outcome", motivo.desfecho().tag()).tag("reason", motivo.tag());
            try {
                auditor.registrar(inicio, chamador.cliente(), chamador.canal(), tipo, alvo, recebidos, aceitos,
                        motivo.resultado(), span.context().traceId());
                amostra.stop(Timer.builder(METRICA)
                        .description("Chamadas MCP e recusas na borda HTTP, por desfecho e motivo")
                        .tag("outcome", motivo.desfecho().tag())
                        .tag("reason", motivo.tag())
                        // Buckets para o p95 no painel; não acrescentam tag nenhuma.
                        .publishPercentileHistogram()
                        .register(metricas));
            } finally {
                escopo.close();
                span.end();
            }
        }
    }
}
