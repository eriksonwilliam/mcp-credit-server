package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import dev.eriksonwilliam.mcpcredit.ClienteMcpDeTeste;
import dev.eriksonwilliam.mcpcredit.ServidorDeTeste;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.Prompt;
import io.modelcontextprotocol.spec.McpSchema.Resource;
import io.modelcontextprotocol.spec.McpSchema.ResourceTemplate;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Contrato público do servidor: o que o cliente MCP recebe nas listagens,
 * comparado com os arquivos de {@code src/test/resources/contrato}. Uma mudança
 * de nome, schema, descrição ou anotação quebra o teste e aparece no diff do PR.
 * Para atualizar de propósito: {@code ./mvnw test -Dtest=ContratoMcpTest -Dcontrato.atualizar=true}.
 */
class ContratoMcpTest extends ServidorDeTeste {

    private static final Path PASTA = Path.of("src/test/resources/contrato");
    private static final JsonMapper JSON = JsonMapper.builder().build();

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
    void ferramentas() throws IOException {
        conferir("ferramentas.json", cliente.listTools().tools(), Tool::name);
    }

    @Test
    void resources() throws IOException {
        conferir("resources.json", cliente.listResources().resources(), Resource::uri);
    }

    @Test
    void modelosDeResource() throws IOException {
        conferir("modelos-de-resource.json", cliente.listResourceTemplates().resourceTemplates(),
                ResourceTemplate::uriTemplate);
    }

    @Test
    void prompts() throws IOException {
        conferir("prompts.json", cliente.listPrompts().prompts(), Prompt::name);
    }

    private static <T> void conferir(String arquivo, List<T> itens, Function<T, String> chave) throws IOException {
        List<T> ordenados = itens.stream().sorted(Comparator.comparing(chave)).toList();
        JsonNode atual = JSON.readTree(McpJsonDefaults.getMapper().writeValueAsString(ordenados));
        Path referencia = PASTA.resolve(arquivo);
        if (Boolean.getBoolean("contrato.atualizar")) {
            Files.createDirectories(PASTA);
            Files.writeString(referencia, JSON.writerWithDefaultPrettyPrinter().writeValueAsString(atual) + "\n");
        }

        assertThat(atual).as("contrato " + arquivo).isEqualTo(JSON.readTree(Files.readString(referencia)));
    }
}
