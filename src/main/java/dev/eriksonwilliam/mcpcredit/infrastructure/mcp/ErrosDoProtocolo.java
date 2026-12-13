package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.domain.ErroDeDominio;
import dev.eriksonwilliam.mcpcredit.domain.NaoEncontradoException;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema.ErrorCodes;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tradução de falhas para erro JSON-RPC na leitura de resources e na
 * renderização de prompts.
 *
 * <p>Diferente das ferramentas, que devolvem {@code isError} no resultado,
 * resources e prompts falham com erro de protocolo. Se o handler lançar algo
 * que não seja {@link McpError}, o SDK manda a mensagem da exceção ao cliente;
 * por isso toda falha passa por aqui. Um {@link ErroDeDominio} sai com a
 * mensagem do domínio; qualquer outra falha sai genérica e o detalhe vai para o log.
 */
public final class ErrosDoProtocolo {

    public static final String MENSAGEM_DE_ERRO_INTERNO = TradutorDeFerramentas.MENSAGEM_DE_ERRO_INTERNO;

    private static final Logger LOG = LoggerFactory.getLogger(ErrosDoProtocolo.class);

    private ErrosDoProtocolo() {
    }

    /** Leitura de resource: o que não existe vira {@code -32002}; entrada inválida, {@code -32602}. */
    public static <T> T lendoRecurso(String uri, Supplier<T> leitura) {
        return executar("resource " + uri, ErrorCodes.RESOURCE_NOT_FOUND, leitura);
    }

    /** Renderização de prompt: argumento inválido ou cliente inexistente viram {@code -32602}. */
    public static <T> T renderizandoPrompt(String nome, Supplier<T> renderizacao) {
        return executar("prompt " + nome, ErrorCodes.INVALID_PARAMS, renderizacao);
    }

    private static <T> T executar(String alvo, int codigoDeNaoEncontrado, Supplier<T> acao) {
        try {
            return acao.get();
        } catch (NaoEncontradoException naoEncontrado) {
            throw erro(codigoDeNaoEncontrado, naoEncontrado.getMessage());
        } catch (ErroDeDominio invalido) {
            throw erro(ErrorCodes.INVALID_PARAMS, invalido.getMessage());
        } catch (RuntimeException inesperada) {
            LOG.error("Falha inesperada ao atender {}", alvo, inesperada);
            throw erro(ErrorCodes.INTERNAL_ERROR, MENSAGEM_DE_ERRO_INTERNO);
        }
    }

    private static McpError erro(int codigo, String mensagem) {
        return McpError.builder(codigo).message(mensagem).build();
    }
}
