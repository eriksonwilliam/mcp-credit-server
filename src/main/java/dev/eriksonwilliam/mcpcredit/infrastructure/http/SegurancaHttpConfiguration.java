package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import io.modelcontextprotocol.server.transport.DefaultServerTransportSecurityValidator;
import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Liga o validador oficial do SDK MCP ao transporte Streamable HTTP. Host fora
 * da lista recebe 421; Origin presente e fora da lista recebe 403. Requisição
 * sem Origin (cliente que não é navegador) segue para o Host.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropriedadesDeSegurancaHttp.class)
public class SegurancaHttpConfiguration {

    @Bean
    McpServerCustomizer<WebMvcStreamableServerTransportProvider.Builder> validacaoDeOrigemEHost(
            PropriedadesDeSegurancaHttp propriedades) {
        DefaultServerTransportSecurityValidator validador = DefaultServerTransportSecurityValidator.builder()
                .allowedHosts(propriedades.hostsPermitidos())
                .allowedOrigins(propriedades.origensPermitidas())
                .build();
        return builder -> builder.securityValidator(validador);
    }
}
