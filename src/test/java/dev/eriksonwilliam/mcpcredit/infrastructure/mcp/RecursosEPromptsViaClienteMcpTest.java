package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

import dev.eriksonwilliam.mcpcredit.ClienteMcpDeTeste;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema.EmbeddedResource;
import io.modelcontextprotocol.spec.McpSchema.ErrorCodes;
import io.modelcontextprotocol.spec.McpSchema.GetPromptRequest;
import io.modelcontextprotocol.spec.McpSchema.GetPromptResult;
import io.modelcontextprotocol.spec.McpSchema.Prompt;
import io.modelcontextprotocol.spec.McpSchema.PromptArgument;
import io.modelcontextprotocol.spec.McpSchema.ReadResourceRequest;
import io.modelcontextprotocol.spec.McpSchema.Resource;
import io.modelcontextprotocol.spec.McpSchema.ResourceTemplate;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.TextResourceContents;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Resources e prompts exercitados como um agente faria: pelo cliente MCP
 * oficial, contra o servidor real em porta aleatória.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RecursosEPromptsViaClienteMcpTest {

    @LocalServerPort
    private int porta;

    private McpSyncClient cliente;

    @BeforeEach
    void conectar() {
        cliente = ClienteMcpDeTeste.conectar(ClienteMcpDeTeste.transporte(porta));
        cliente.initialize();
    }

    @AfterEach
    void desconectar() {
        cliente.closeGracefully();
    }

    @Test
    void listaOsResourcesComMimeTypeEDescricao() {
        List<Resource> recursos = cliente.listResources().resources();
        List<ResourceTemplate> modelos = cliente.listResourceTemplates().resourceTemplates();

        assertThat(recursos).extracting(Resource::uri, Resource::mimeType).containsExactlyInAnyOrder(
                tuple("credit://clientes", "application/json"),
                tuple("credit://politicas/limites", "text/markdown"));
        assertThat(recursos).allSatisfy(recurso -> assertThat(recurso.description()).contains("Somente leitura"));
        assertThat(modelos).singleElement().satisfies(modelo -> {
            assertThat(modelo.uriTemplate()).isEqualTo("credit://clientes/{clienteId}/resumo");
            assertThat(modelo.mimeType()).isEqualTo("application/json");
            assertThat(modelo.description()).contains("Somente leitura");
        });
    }

    @Test
    void servidorNaoAnunciaAssinaturaDeResources() {
        assertThat(cliente.getServerCapabilities().resources().subscribe()).isFalse();
    }

    @Test
    void leOsResourcesPelaUri() {
        assertThat(ler("credit://clientes").text()).contains("\"quantidade\":20", "\"clienteId\":\"CLI-001\"");
        assertThat(ler("credit://politicas/limites").text()).startsWith("# Políticas fictícias de limite e simulação");
        TextResourceContents resumo = ler("credit://clientes/CLI-002/resumo");
        assertThat(resumo.uri()).isEqualTo("credit://clientes/CLI-002/resumo");
        assertThat(resumo.mimeType()).isEqualTo("application/json");
        assertThat(resumo.text()).contains("\"clienteId\":\"CLI-002\"", "\"ficticio\":true", "\"faturas\":[");
    }

    @Test
    void resourceInexistenteRespondeErroClaroSemDetalheInterno() {
        McpError clienteInexistente = erroAoLer("credit://clientes/CLI-999/resumo");
        McpError idMalFormado = erroAoLer("credit://clientes/segredo/resumo");
        McpError foraDosModelos = erroAoLer("credit://inexistente");

        assertThat(clienteInexistente.getJsonRpcError().code()).isEqualTo(ErrorCodes.RESOURCE_NOT_FOUND);
        assertThat(clienteInexistente.getJsonRpcError().message())
                .isEqualTo("Cliente CLI-999 não encontrado. Use listar_clientes para ver os clientes disponíveis.");
        assertThat(idMalFormado.getJsonRpcError().code()).isEqualTo(ErrorCodes.INVALID_PARAMS);
        assertThat(idMalFormado.getJsonRpcError().message()).doesNotContain("segredo");
        // URI fora de todo recurso: resposta padrão do SDK, que só devolve a URI enviada.
        assertThat(foraDosModelos.getJsonRpcError().code()).isEqualTo(ErrorCodes.RESOURCE_NOT_FOUND);
        assertThat(foraDosModelos.getJsonRpcError().data()).isEqualTo(Map.of("uri", "credit://inexistente"));
        for (McpError erro : List.of(clienteInexistente, idMalFormado, foraDosModelos)) {
            assertThat(erro.getJsonRpcError().message())
                    .doesNotContain("Exception", "\tat ", "java.", "dev.eriksonwilliam", "Cliente Sintético");
        }
    }

    @Test
    void listaOsPromptsComArgumentosDeclarados() {
        List<Prompt> prompts = cliente.listPrompts().prompts();

        assertThat(prompts).extracting(Prompt::name).containsExactlyInAnyOrder("analisar-fatura", "explicar-simulacao");
        assertThat(porNome(prompts, "analisar-fatura").arguments())
                .extracting(PromptArgument::name, PromptArgument::required)
                .containsExactly(tuple("clienteId", true),
                        tuple("competencia", false));
        assertThat(porNome(prompts, "explicar-simulacao").arguments())
                .extracting(PromptArgument::name, PromptArgument::required)
                .containsExactly(tuple("clienteId", true),
                        tuple("tipo", true));
    }

    @Test
    void renderizaOsPromptsComAsRegrasDeContencaoEOAnexo() {
        GetPromptResult fatura = obter("analisar-fatura", Map.of("clienteId", "CLI-002"));
        GetPromptResult simulacao = obter("explicar-simulacao", Map.of("clienteId", "CLI-002", "tipo", "compra-parcelada"));

        for (GetPromptResult resultado : List.of(fatura, simulacao)) {
            assertThat(((TextContent) resultado.messages().getFirst().content()).text())
                    .contains(PromptsDeCredito.REGRAS_DE_CONTENCAO);
        }
        assertThat(anexo(fatura).uri()).isEqualTo("credit://clientes/CLI-002/resumo");
        assertThat(anexo(simulacao).uri()).isEqualTo("credit://politicas/limites");
    }

    @Test
    void promptComArgumentoInvalidoOuDesconhecidoEhRecusado() {
        assertThat(erroAoObter("analisar-fatura", Map.of())).isEqualTo("clienteId é obrigatório.");
        assertThat(erroAoObter("analisar-fatura", Map.of("clienteId", "CLI-002", "cupom", "segredo")))
                .isEqualTo("Há argumentos não reconhecidos. Aceitos: clienteId, competencia.");
        assertThat(erroAoObter("explicar-simulacao", Map.of("clienteId", "CLI-002", "tipo", "saque")))
                .isEqualTo("tipo deve ser compra-parcelada ou pagamento-fatura.");
        McpError inexistente = catchThrowableOfType(McpError.class,
                () -> cliente.getPrompt(GetPromptRequest.builder("pagar-fatura").arguments(Map.of()).build()));
        assertThat(inexistente.getJsonRpcError().code()).isEqualTo(ErrorCodes.INVALID_PARAMS);
    }

    private TextResourceContents ler(String uri) {
        var resultado = cliente.readResource(ReadResourceRequest.builder(uri).build());
        assertThat(resultado.contents()).hasSize(1);
        return (TextResourceContents) resultado.contents().getFirst();
    }

    private McpError erroAoLer(String uri) {
        return catchThrowableOfType(McpError.class,
                () -> cliente.readResource(ReadResourceRequest.builder(uri).build()));
    }

    private GetPromptResult obter(String nome, Map<String, Object> argumentos) {
        return cliente.getPrompt(GetPromptRequest.builder(nome).arguments(argumentos).build());
    }

    private String erroAoObter(String nome, Map<String, Object> argumentos) {
        McpError erro = catchThrowableOfType(McpError.class, () -> obter(nome, argumentos));
        assertThat(erro.getJsonRpcError().code()).isEqualTo(ErrorCodes.INVALID_PARAMS);
        return erro.getJsonRpcError().message();
    }

    private static TextResourceContents anexo(GetPromptResult resultado) {
        return (TextResourceContents) ((EmbeddedResource) resultado.messages().get(1).content()).resource();
    }

    private static Prompt porNome(List<Prompt> prompts, String nome) {
        return prompts.stream().filter(prompt -> prompt.name().equals(nome)).findFirst().orElseThrow();
    }
}
