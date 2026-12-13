package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.application.ConsultasDeCredito;
import dev.eriksonwilliam.mcpcredit.application.SimulacoesDeCredito;
import dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade.Instrumentacao;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropriedadesDasFerramentas.class)
public class FerramentasMcpConfiguration {

    @Bean
    List<SyncToolSpecification> ferramentas(ConsultasDeCredito consultas, SimulacoesDeCredito simulacoes,
            Instrumentacao instrumentacao, PropriedadesDasFerramentas propriedades) {
        TradutorDeFerramentas tradutor = new TradutorDeFerramentas(McpJsonDefaults.getMapper(), instrumentacao,
                propriedades.tamanhoMaximoDaRespostaBytes());
        return permitidas(Stream.concat(
                        FerramentasDeConsulta.todas(consultas).stream(),
                        FerramentasDeSimulacao.todas(simulacoes).stream())
                .toList(), propriedades.permitidas())
                .stream()
                .map(tradutor::especificacao)
                .toList();
    }

    /**
     * Só o que está na allowlist é registrado. Um nome na lista que não é
     * ferramenta deste servidor impede a subida: erro de digitação na allowlist
     * não pode passar despercebido.
     */
    static List<FerramentaDeConsulta> permitidas(List<FerramentaDeConsulta> todas, List<String> allowlist) {
        Set<String> existentes = todas.stream().map(FerramentaDeConsulta::nome).collect(Collectors.toSet());
        Set<String> desconhecidas = new TreeSet<>(allowlist);
        desconhecidas.removeAll(existentes);
        if (!desconhecidas.isEmpty()) {
            throw new IllegalStateException("mcp-credit.ferramentas.permitidas cita ferramentas que não existem: "
                    + String.join(", ", desconhecidas));
        }
        return todas.stream().filter(ferramenta -> allowlist.contains(ferramenta.nome())).toList();
    }
}
