package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.application.ConsultasDeCredito;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServerFeatures.SyncPromptSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.SyncResourceSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.SyncResourceTemplateSpecification;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Resources e prompts como especificações explícitas, recolhidas pela autoconfiguração do Spring AI (ADR-002). */
@Configuration(proxyBeanMethods = false)
public class RecursosEPromptsMcpConfiguration {

    @Bean
    RecursosDeCredito recursosDeCredito(ConsultasDeCredito consultas) {
        return new RecursosDeCredito(consultas, McpJsonDefaults.getMapper());
    }

    @Bean
    List<SyncResourceSpecification> recursos(RecursosDeCredito recursos) {
        return recursos.estaticos();
    }

    @Bean
    List<SyncResourceTemplateSpecification> modelosDeRecurso(RecursosDeCredito recursos) {
        return recursos.modelos();
    }

    @Bean
    List<SyncPromptSpecification> prompts(ConsultasDeCredito consultas, RecursosDeCredito recursos) {
        return new PromptsDeCredito(consultas, recursos).todos();
    }
}
