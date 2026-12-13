package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.application.ConsultasDeCredito;
import dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade.Instrumentacao;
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
    ErrosDoProtocolo errosDoProtocolo(Instrumentacao instrumentacao) {
        return new ErrosDoProtocolo(instrumentacao);
    }

    @Bean
    RecursosDeCredito recursosDeCredito(ConsultasDeCredito consultas, ErrosDoProtocolo erros) {
        return new RecursosDeCredito(consultas, McpJsonDefaults.getMapper(), erros);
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
    List<SyncPromptSpecification> prompts(ConsultasDeCredito consultas, RecursosDeCredito recursos,
            ErrosDoProtocolo erros) {
        return new PromptsDeCredito(consultas, recursos, erros).todos();
    }
}
