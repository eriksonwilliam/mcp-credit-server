package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.application.ConsultasDeCredito;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class FerramentasMcpConfiguration {

    @Bean
    List<SyncToolSpecification> ferramentasDeConsulta(ConsultasDeCredito consultas) {
        TradutorDeFerramentas tradutor = new TradutorDeFerramentas(McpJsonDefaults.getMapper());
        return FerramentasDeConsulta.todas(consultas).stream().map(tradutor::especificacao).toList();
    }
}
