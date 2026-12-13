package dev.eriksonwilliam.mcpcredit.infrastructure.mcp;

import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria.Resultado;
import dev.eriksonwilliam.mcpcredit.domain.ErroDeDominio;
import dev.eriksonwilliam.mcpcredit.domain.NaoEncontradoException;
import dev.eriksonwilliam.mcpcredit.infrastructure.auditoria.Auditor;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema.ErrorCodes;
import java.time.Instant;
import java.util.Collection;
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

    private final Auditor auditor;

    public ErrosDoProtocolo(Auditor auditor) {
        this.auditor = auditor;
    }

    /** Leitura de resource: o que não existe vira {@code -32002}; entrada inválida, {@code -32602}. */
    public <T> T lendoRecurso(McpSyncServerExchange exchange, String recurso, Set<String> variaveis,
            Supplier<T> leitura) {
        return executar(exchange, "resource", recurso, variaveis, variaveis, ErrorCodes.RESOURCE_NOT_FOUND, leitura);
    }

    /** Renderização de prompt: argumento inválido ou cliente inexistente viram {@code -32602}. */
    public <T> T renderizandoPrompt(McpSyncServerExchange exchange, String prompt, Collection<String> recebidos,
            Set<String> aceitos, Supplier<T> renderizacao) {
        return executar(exchange, "prompt", prompt, recebidos, aceitos, ErrorCodes.INVALID_PARAMS, renderizacao);
    }

    private <T> T executar(McpSyncServerExchange exchange, String tipo, String alvo, Collection<String> recebidos,
            Set<String> aceitos, int codigoDeNaoEncontrado, Supplier<T> acao) {
        Instant inicio = auditor.agora();
        Chamador chamador = Chamador.de(exchange);
        Resultado resultado = Resultado.ERRO_INTERNO;
        try {
            T resposta = acao.get();
            resultado = Resultado.SUCESSO;
            return resposta;
        } catch (NaoEncontradoException naoEncontrado) {
            resultado = Resultado.RECUSADO;
            throw erro(codigoDeNaoEncontrado, naoEncontrado.getMessage());
        } catch (ErroDeDominio invalido) {
            resultado = Resultado.RECUSADO;
            throw erro(ErrorCodes.INVALID_PARAMS, invalido.getMessage());
        } catch (RuntimeException inesperada) {
            LOG.error("Falha inesperada ao atender {} {}", tipo, alvo, inesperada);
            throw erro(ErrorCodes.INTERNAL_ERROR, MENSAGEM_DE_ERRO_INTERNO);
        } finally {
            auditor.registrar(inicio, chamador.cliente(), chamador.canal(), tipo, alvo, recebidos, aceitos, resultado);
        }
    }

    private static McpError erro(int codigo, String mensagem) {
        return McpError.builder(codigo).message(mensagem).build();
    }
}
