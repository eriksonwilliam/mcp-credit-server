package dev.eriksonwilliam.mcpcredit.infrastructure.auditoria;

import dev.eriksonwilliam.mcpcredit.application.TrilhaDeAuditoria;
import io.modelcontextprotocol.json.McpJsonDefaults;
import java.time.Clock;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnNotWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * No HTTP, a trilha vai para o logger {@code mcp-credit.auditoria}. No stdio, o
 * stdout é só protocolo e o log do console fica desligado, então a trilha vai
 * para o stderr, que o protocolo reserva para diagnóstico.
 */
@Configuration(proxyBeanMethods = false)
public class AuditoriaConfiguration {

    public static final String LOGGER = "mcp-credit.auditoria";

    @Bean
    Clock relogio() {
        return Clock.systemUTC();
    }

    @Bean
    @ConditionalOnWebApplication
    TrilhaDeAuditoria trilhaNoLog() {
        return new AuditoriaEmJson(McpJsonDefaults.getMapper(), LoggerFactory.getLogger(LOGGER)::info);
    }

    @Bean
    @ConditionalOnNotWebApplication
    TrilhaDeAuditoria trilhaNoStderr() {
        return new AuditoriaEmJson(McpJsonDefaults.getMapper(), System.err::println);
    }

    @Bean
    Auditor auditor(TrilhaDeAuditoria trilha, Clock relogio) {
        return new Auditor(trilha, relogio);
    }
}
