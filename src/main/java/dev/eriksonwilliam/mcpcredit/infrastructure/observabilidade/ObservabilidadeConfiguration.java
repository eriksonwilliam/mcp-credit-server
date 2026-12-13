package dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade;

import dev.eriksonwilliam.mcpcredit.infrastructure.auditoria.Auditor;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.tracing.Tracer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Sem tracing configurado, como nos testes de fatia ou com
 * {@code management.tracing.enabled=false}, o span vira no-op e a auditoria
 * registra o trace vazio; a métrica e a auditoria continuam.
 */
@Configuration(proxyBeanMethods = false)
public class ObservabilidadeConfiguration {

    @Bean
    Instrumentacao instrumentacao(Auditor auditor, ObjectProvider<Tracer> tracer, MeterRegistry metricas) {
        return new Instrumentacao(auditor, tracer.getIfAvailable(() -> Tracer.NOOP), metricas);
    }
}
