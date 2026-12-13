package dev.eriksonwilliam.mcpcredit;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Domínio e aplicação não conhecem Micrometer nem OpenTelemetry: a
 * observabilidade fica toda em {@code infrastructure}. O teste lê o código-fonte,
 * sem dependência de análise de arquitetura.
 */
class CamadasSemObservabilidadeTest {

    private static final Path RAIZ = Path.of("src/main/java/dev/eriksonwilliam/mcpcredit");
    private static final Pattern IMPORT_DE_OBSERVABILIDADE =
            Pattern.compile("^import\\s+(static\\s+)?(io\\.micrometer|io\\.opentelemetry)\\..*", Pattern.MULTILINE);

    @Test
    void dominioEAplicacaoNaoImportamObservabilidade() {
        List<Path> fontes = fontes("domain", "application");

        assertThat(fontes).hasSizeGreaterThan(10);
        assertThat(fontes).allSatisfy(fonte -> assertThat(IMPORT_DE_OBSERVABILIDADE.matcher(ler(fonte)).find())
                .as(fonte.toString()).isFalse());
    }

    @Test
    void oPadraoPegaOImportQueDeveBarrar() {
        assertThat(IMPORT_DE_OBSERVABILIDADE.matcher("package x;\nimport io.micrometer.core.instrument.Timer;\n")
                .find()).isTrue();
        assertThat(IMPORT_DE_OBSERVABILIDADE.matcher("import static io.opentelemetry.api.GlobalOpenTelemetry.get;")
                .find()).isTrue();
        assertThat(IMPORT_DE_OBSERVABILIDADE.matcher("import java.time.Clock;").find()).isFalse();
    }

    private static List<Path> fontes(String... camadas) {
        return Stream.of(camadas).flatMap(camada -> {
            try (Stream<Path> arquivos = Files.walk(RAIZ.resolve(camada))) {
                return arquivos.filter(arquivo -> arquivo.toString().endsWith(".java")).toList().stream();
            } catch (IOException falha) {
                throw new UncheckedIOException(falha);
            }
        }).toList();
    }

    private static String ler(Path fonte) {
        try {
            return Files.readString(fonte);
        } catch (IOException falha) {
            throw new UncheckedIOException(falha);
        }
    }
}
