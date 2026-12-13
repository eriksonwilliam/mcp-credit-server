package dev.eriksonwilliam.mcpcredit.infrastructure.http;

import dev.eriksonwilliam.mcpcredit.infrastructure.mcp.Chamador;
import dev.eriksonwilliam.mcpcredit.infrastructure.mcp.PropriedadesDasFerramentas;
import dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade.Instrumentacao;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.transport.DefaultServerTransportSecurityValidator;
import java.time.Clock;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Segurança do transporte Streamable HTTP. O filtro valida Origin/Host, token,
 * limite e tamanho antes de qualquer coisa chegar ao MCP; o validador do SDK
 * continua ligado dentro do transporte como segunda camada. O stdio não carrega
 * esta configuração: é um processo local, sem rede e sem token.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
@EnableConfigurationProperties({PropriedadesDeSegurancaHttp.class, PropriedadesDosLimites.class})
public class SegurancaHttpConfiguration {

    @Bean
    Ambiente ambiente() {
        return nome -> Optional.ofNullable(System.getenv(nome));
    }

    /** Sem token configurado, o servidor HTTP não sobe. */
    @Bean
    TokensDeAcesso tokensDeAcesso(Ambiente ambiente) {
        return TokensDeAcesso.de(ambiente.variavel(TokensDeAcesso.VARIAVEL).orElse(null));
    }

    @Bean
    LimitadorDeRequisicoes limitadorDeRequisicoes(Clock relogio, PropriedadesDosLimites limites) {
        return new LimitadorDeRequisicoes(relogio, limites);
    }

    @Bean
    DefaultServerTransportSecurityValidator validadorDeOrigemEHost(PropriedadesDeSegurancaHttp propriedades) {
        return DefaultServerTransportSecurityValidator.builder()
                .allowedHosts(propriedades.hostsPermitidos())
                .allowedOrigins(propriedades.origensPermitidas())
                .build();
    }

    /**
     * Validador do SDK no transporte e o cliente autenticado no contexto MCP.
     * Sem o atributo do filtro a chamada falha: nada passa sem autenticação.
     */
    @Bean
    McpServerCustomizer<WebMvcStreamableServerTransportProvider.Builder> transporteSeguro(
            DefaultServerTransportSecurityValidator validador, PropriedadesDeSegurancaHttp propriedades) {
        return builder -> builder
                .securityValidator(validador)
                .sessionIdleTimeout(propriedades.sessaoOciosa())
                .contextExtractor(requisicao -> McpTransportContext.create(Collections.singletonMap(
                        Chamador.CHAVE_DO_CLIENTE, Objects.requireNonNull(
                                requisicao.servletRequest().getAttribute(Chamador.CHAVE_DO_CLIENTE),
                                "requisição MCP sem cliente autenticado"))));
    }

    @Bean
    FilterRegistrationBean<FiltroDeSegurancaMcp> filtroDeSegurancaMcp(
            DefaultServerTransportSecurityValidator validador, TokensDeAcesso tokens,
            LimitadorDeRequisicoes limitador, Instrumentacao instrumentacao, PropriedadesDeSegurancaHttp propriedades,
            PropriedadesDasFerramentas ferramentas) {
        FilterRegistrationBean<FiltroDeSegurancaMcp> registro = new FilterRegistrationBean<>(new FiltroDeSegurancaMcp(
                validador, tokens, limitador, instrumentacao, McpJsonDefaults.getMapper(),
                propriedades.tamanhoMaximoDaRequisicaoBytes(), new HashSet<>(ferramentas.permitidas())));
        registro.addUrlPatterns(FiltroDeSegurancaMcp.ALVO, FiltroDeSegurancaMcp.ALVO + "/*");
        return registro;
    }
}
