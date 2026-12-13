package dev.eriksonwilliam.mcpcredit;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * O catálogo do README é o que o servidor publica: cada tabela do README é
 * comparada com os arquivos de contrato, que o {@code ContratoMcpTest} confere
 * contra as listagens do servidor real. Mudou uma ferramenta, um resource ou
 * um prompt sem atualizar o README, o teste cai.
 */
class CatalogoDoReadmeTest {

    private static final Path README = Path.of("README.md");
    private static final Path CONTRATO = Path.of("src/test/resources/contrato");
    private static final Pattern PRIMEIRA_COLUNA = Pattern.compile("^\\| `([^`]+)` \\|", Pattern.MULTILINE);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void ferramentasDoReadmeSaoAsDoServidor() throws IOException {
        assertThat(tabela("### Ferramentas")).containsExactlyInAnyOrderElementsOf(campo("ferramentas.json", "name"));
    }

    @Test
    void resourcesDoReadmeSaoOsDoServidor() throws IOException {
        List<String> publicados = new ArrayList<>(campo("resources.json", "uri"));
        publicados.addAll(campo("modelos-de-resource.json", "uriTemplate"));

        assertThat(tabela("### Resources")).containsExactlyInAnyOrderElementsOf(publicados);
    }

    @Test
    void promptsDoReadmeSaoOsDoServidor() throws IOException {
        assertThat(tabela("### Prompts")).containsExactlyInAnyOrderElementsOf(campo("prompts.json", "name"));
    }

    /** Primeira coluna da tabela logo abaixo do título, até o próximo título. */
    private static List<String> tabela(String titulo) throws IOException {
        String readme = Files.readString(README);
        int inicio = readme.indexOf(titulo);
        assertThat(inicio).as("README sem a seção " + titulo).isNotNegative();
        int fim = readme.indexOf("\n#", inicio + titulo.length());
        Matcher linhas = PRIMEIRA_COLUNA.matcher(readme.substring(inicio, fim < 0 ? readme.length() : fim));
        List<String> nomes = new ArrayList<>();
        while (linhas.find()) {
            nomes.add(linhas.group(1));
        }
        assertThat(nomes).as("tabela vazia em " + titulo).isNotEmpty();
        return nomes;
    }

    private static List<String> campo(String arquivo, String nome) throws IOException {
        List<String> valores = new ArrayList<>();
        for (JsonNode item : JSON.readTree(Files.readString(CONTRATO.resolve(arquivo)))) {
            valores.add(item.get(nome).asString());
        }
        return valores;
    }
}
