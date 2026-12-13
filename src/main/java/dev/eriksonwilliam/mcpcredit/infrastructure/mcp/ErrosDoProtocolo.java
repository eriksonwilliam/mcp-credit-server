package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.domain.ErroDeDominio;
import dev.eriksonwilliam.mcpcredit.domain.NaoEncontradoException;
import dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade.Instrumentacao;
import dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade.Motivo;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema.ErrorCodes;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tradução de falhas para erro JSON-RPC na leitura de resources e na
 * renderização de prompts, com o registro de cada chamada na auditoria.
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

    private final Instrumentacao instrumentacao;

    public ErrosDoProtocolo(Instrumentacao instrumentacao) {
        this.instrumentacao = instrumentacao;
    }

    /** Leitura de resource: o que não existe vira {@code -32002}; entrada inválida, {@code -32602}. */
    public <T> T lendoRecurso(McpSyncServerExchange exchange, String recurso, Map<String, String> variaveis,
            Supplier<T> leitura) {
        return executar(exchange, "resource", recurso, variaveis, variaveis.keySet(), ErrorCodes.RESOURCE_NOT_FOUND,
                leitura);
    }

    /** Renderização de prompt: argumento inválido ou cliente inexistente viram {@code -32602}. */
    public <T> T renderizandoPrompt(McpSyncServerExchange exchange, String prompt, Map<String, ?> argumentos,
            Set<String> aceitos, Supplier<T> renderizacao) {
        return executar(exchange, "prompt", prompt, argumentos == null ? Map.of() : argumentos, aceitos,
                ErrorCodes.INVALID_PARAMS, renderizacao);
    }

    private <T> T executar(McpSyncServerExchange exchange, String tipo, String alvo, Map<String, ?> recebidos,
            Set<String> aceitos, int codigoDeNaoEncontrado, Supplier<T> acao) {
        Instrumentacao.Chamada chamada = instrumentacao.iniciar(Chamador.de(exchange), tipo, alvo);
        Motivo motivo = Motivo.INTERNO;
        try {
            chamada.clienteId(recebidos.get("clienteId"));
            T resposta = acao.get();
            motivo = Motivo.NENHUM;
            return resposta;
        } catch (NaoEncontradoException naoEncontrado) {
            motivo = Motivo.NAO_ENCONTRADO;
            throw erro(codigoDeNaoEncontrado, naoEncontrado.getMessage());
        } catch (ErroDeDominio invalido) {
            motivo = Motivo.ENTRADA_INVALIDA;
            throw erro(ErrorCodes.INVALID_PARAMS, invalido.getMessage());
        } catch (RuntimeException inesperada) {
            LOG.error("Falha inesperada ao atender {} {}", tipo, alvo, inesperada);
            throw erro(ErrorCodes.INTERNAL_ERROR, MENSAGEM_DE_ERRO_INTERNO);
        } finally {
            chamada.encerrar(motivo, recebidos.keySet(), aceitos);
        }
    }

    private static McpError erro(int codigo, String mensagem) {
        return McpError.builder(codigo).message(mensagem).build();
    }
}
