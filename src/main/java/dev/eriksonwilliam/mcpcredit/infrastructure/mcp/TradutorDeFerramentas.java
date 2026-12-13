package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria.Resultado;
import dev.eriksonwilliam.mcpcredit.domain.ErroDeDominio;
import dev.eriksonwilliam.mcpcredit.infrastructure.auditoria.Auditor;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.annotation.method.tool.utils.McpJsonSchemaGenerator;

/**
 * Traduz uma {@link FerramentaDeConsulta} para a especificação do SDK MCP.
 *
 * <p>O handler é próprio, e não o de {@code @McpTool}, porque o padrão do
 * Spring AI devolve ao agente a mensagem da exceção e da causa raiz. Aqui só
 * sai a mensagem de um {@link ErroDeDominio}, que é escrita para o chamador;
 * qualquer outra falha vira uma mensagem genérica e o detalhe fica no log.
 */
public final class TradutorDeFerramentas {

    public static final String MENSAGEM_DE_ERRO_INTERNO =
            "Não foi possível concluir a consulta por um erro interno. Tente novamente mais tarde.";
    public static final String MENSAGEM_DE_RESPOSTA_GRANDE =
            "A resposta passou do tamanho máximo configurado e não foi enviada. Peça menos itens.";

    private static final Logger LOG = LoggerFactory.getLogger(TradutorDeFerramentas.class);
    private static final TypeRef<Map<String, Object>> MAPA = new TypeRef<>() {
    };

    private final McpJsonMapper json;
    private final Auditor auditor;
    private final int tamanhoMaximoDaRespostaBytes;

    public TradutorDeFerramentas(McpJsonMapper json, Auditor auditor, int tamanhoMaximoDaRespostaBytes) {
        this.json = json;
        this.auditor = auditor;
        this.tamanhoMaximoDaRespostaBytes = tamanhoMaximoDaRespostaBytes;
    }

    public SyncToolSpecification especificacao(FerramentaDeConsulta ferramenta) {
        Tool tool = Tool.builder()
                .name(ferramenta.nome())
                .title(ferramenta.titulo())
                .description(ferramenta.descricao())
                .inputSchema(json, ferramenta.schemaDeEntrada())
                .outputSchema(json, McpJsonSchemaGenerator.generateFromType(ferramenta.tipoDeSaida()))
                .annotations(ToolAnnotations.builder()
                        .title(ferramenta.titulo())
                        .readOnlyHint(true)
                        .destructiveHint(false)
                        .idempotentHint(true)
                        .openWorldHint(false)
                        .build())
                .build();
        return SyncToolSpecification.builder()
                .tool(tool)
                .callHandler((exchange, requisicao) ->
                        executar(ferramenta, requisicao.arguments(), Chamador.de(exchange)))
                .build();
    }

    CallToolResult executar(FerramentaDeConsulta ferramenta, Map<String, Object> argumentos, Chamador chamador) {
        Instant inicio = auditor.agora();
        Set<String> aceitos = Set.of();
        Resultado resultado = Resultado.ERRO_INTERNO;
        try {
            aceitos = camposAceitos(ferramenta);
            Object resposta = ferramenta.consulta().apply(new Argumentos(argumentos, aceitos));
            String texto = json.writeValueAsString(resposta);
            if (texto.getBytes(StandardCharsets.UTF_8).length > tamanhoMaximoDaRespostaBytes) {
                resultado = Resultado.RECUSADO;
                return falha(MENSAGEM_DE_RESPOSTA_GRANDE);
            }
            resultado = Resultado.SUCESSO;
            return CallToolResult.builder()
                    .structuredContent(json.convertValue(resposta, MAPA))
                    // Texto com o mesmo JSON, para clientes que ainda não leem structuredContent.
                    .addTextContent(texto)
                    .build();
        } catch (ErroDeDominio erro) {
            resultado = Resultado.RECUSADO;
            return falha(erro.getMessage());
        } catch (RuntimeException | IOException inesperada) {
            LOG.error("Falha inesperada na ferramenta {}", ferramenta.nome(), inesperada);
            return falha(MENSAGEM_DE_ERRO_INTERNO);
        } finally {
            auditor.registrar(inicio, chamador.cliente(), chamador.canal(), "ferramenta", ferramenta.nome(),
                    argumentos == null ? Set.of() : argumentos.keySet(), aceitos, resultado);
        }
    }

    /** Os campos aceitos saem do próprio schema de entrada: uma fonte só. */
    private Set<String> camposAceitos(FerramentaDeConsulta ferramenta) throws IOException {
        Map<String, Object> schema = json.readValue(ferramenta.schemaDeEntrada(), MAPA);
        return ((Map<?, ?>) schema.get("properties")).keySet().stream()
                .map(String.class::cast)
                .collect(Collectors.toUnmodifiableSet());
    }

    private static CallToolResult falha(String mensagem) {
        return CallToolResult.builder().isError(true).addTextContent(mensagem).build();
    }
}
