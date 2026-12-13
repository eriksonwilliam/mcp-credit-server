package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.application.ConsultasDeCredito;
import dev.eriksonwilliam.mcpcredit.application.PoliticasDeCredito;
import dev.eriksonwilliam.mcpcredit.application.Respostas.ResumoDoCliente;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.server.McpServerFeatures.SyncResourceSpecification;
import io.modelcontextprotocol.server.McpServerFeatures.SyncResourceTemplateSpecification;
import io.modelcontextprotocol.spec.McpSchema.ReadResourceResult;
import io.modelcontextprotocol.spec.McpSchema.Resource;
import io.modelcontextprotocol.spec.McpSchema.ResourceTemplate;
import io.modelcontextprotocol.spec.McpSchema.TextResourceContents;
import io.modelcontextprotocol.util.DefaultMcpUriTemplateManager;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Os resources somente leitura: o mesmo contexto das ferramentas, endereçável
 * por URI estável. Nenhum é gravável nem aceita assinatura.
 */
public final class RecursosDeCredito {

    public static final String URI_CLIENTES = "credit://clientes";
    public static final String URI_RESUMO_DO_CLIENTE = "credit://clientes/{clienteId}/resumo";
    public static final String URI_POLITICAS_DE_LIMITES = "credit://politicas/limites";

    static final String JSON = "application/json";
    static final String MARKDOWN = "text/markdown";

    private final ConsultasDeCredito consultas;
    private final McpJsonMapper json;
    private final ErrosDoProtocolo erros;

    public RecursosDeCredito(ConsultasDeCredito consultas, McpJsonMapper json, ErrosDoProtocolo erros) {
        this.consultas = consultas;
        this.json = json;
        this.erros = erros;
    }

    public List<SyncResourceSpecification> estaticos() {
        return List.of(
                estatico(Resource.builder(URI_CLIENTES, "clientes")
                        .title("Clientes sintéticos")
                        .description("Lista dos clientes da carteira fictícia com ID, nome sintético, limite total "
                                + "em centavos e dia de vencimento. Somente leitura.")
                        .mimeType(JSON)
                        .build(), this::clientes),
                estatico(Resource.builder(URI_POLITICAS_DE_LIMITES, "politicas-de-limites")
                        .title("Políticas fictícias de limite e simulação")
                        .description("Regras fictícias do projeto: cálculo do limite, ciclo da fatura, faixas, "
                                + "taxas padrão e regras das simulações. Somente leitura.")
                        .mimeType(MARKDOWN)
                        .build(), this::politicas));
    }

    public List<SyncResourceTemplateSpecification> modelos() {
        ResourceTemplate resumo = ResourceTemplate.builder()
                .uriTemplate(URI_RESUMO_DO_CLIENTE)
                .name("resumo-do-cliente")
                .title("Resumo do cliente")
                .description("Limite total, utilizado e disponível em centavos e as faturas do cliente por "
                        + "competência e status. clienteId no formato CLI-NNN, por exemplo "
                        + "credit://clientes/CLI-001/resumo. Somente leitura.")
                .mimeType(JSON)
                .build();
        DefaultMcpUriTemplateManager modelo = new DefaultMcpUriTemplateManager(URI_RESUMO_DO_CLIENTE);
        return List.of(new SyncResourceTemplateSpecification(resumo, (exchange, requisicao) -> {
            Map<String, String> variaveis = modelo.extractVariableValues(requisicao.uri());
            return erros.lendoRecurso(exchange, resumo.name(), variaveis,
                    () -> new ReadResourceResult(List.of(resumo(variaveis.get("clienteId")))));
        }));
    }

    public TextResourceContents clientes() {
        return new TextResourceContents(URI_CLIENTES, JSON, escrever(consultas.listarClientes()));
    }

    public TextResourceContents resumo(String clienteId) {
        ResumoDoCliente resumo = consultas.resumoDoCliente(clienteId);
        // A URI devolvida usa o ID já validado pela consulta, nunca o texto cru da requisição.
        return new TextResourceContents(uriDoResumo(resumo.clienteId()), JSON, escrever(resumo));
    }

    public TextResourceContents politicas() {
        return new TextResourceContents(URI_POLITICAS_DE_LIMITES, MARKDOWN, PoliticasDeCredito.limites());
    }

    public static String uriDoResumo(String clienteId) {
        return URI_RESUMO_DO_CLIENTE.replace("{clienteId}", clienteId);
    }

    private SyncResourceSpecification estatico(Resource recurso, Supplier<TextResourceContents> leitura) {
        return new SyncResourceSpecification(recurso, (exchange, requisicao) -> erros.lendoRecurso(
                exchange, recurso.name(), Map.of(), () -> new ReadResourceResult(List.of(leitura.get()))));
    }

    private String escrever(Object resposta) {
        try {
            return json.writeValueAsString(resposta);
        } catch (IOException falha) {
            throw new UncheckedIOException(falha);
        }
    }
}
