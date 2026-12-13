package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.application.ConsultasDeCredito;
import dev.eriksonwilliam.mcpcredit.application.SimulacoesDeCredito;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class FerramentasMcpConfiguration {

    @Bean
    List<SyncToolSpecification> ferramentas(ConsultasDeCredito consultas, SimulacoesDeCredito simulacoes) {
        TradutorDeFerramentas tradutor = new TradutorDeFerramentas(McpJsonDefaults.getMapper());
        return Stream.concat(
                        FerramentasDeConsulta.todas(consultas).stream(),
                        FerramentasDeSimulacao.todas(simulacoes).stream())
                .map(tradutor::especificacao)
                .toList();
    }
}
