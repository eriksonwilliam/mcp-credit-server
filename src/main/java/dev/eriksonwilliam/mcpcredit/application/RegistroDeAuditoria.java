package dev.eriksonwilliam.mcpcredit.application;

import java.util.List;

/**
 * Uma linha da trilha de auditoria.
 *
 * @param momento     instante UTC em ISO-8601
 * @param cliente     nome do cliente autenticado, {@code stdio-local} ou {@code anonimo}
 * @param canal       {@code http} ou {@code stdio}
 * @param tipo        {@code ferramenta}, {@code resource}, {@code prompt} ou {@code http}
 * @param alvo        nome da ferramenta, do resource ou do prompt; nunca a URI crua
 * @param argumentos  nomes dos argumentos reconhecidos, nunca os valores
 * @param argumentosNaoReconhecidos quantos argumentos fora do contrato vieram, sem os nomes
 * @param resultado   desfecho da chamada
 * @param duracaoMs   duração em milissegundos
 * @param traceId     trace da chamada, para ligar a linha ao span; vazio sem tracing
 */
public record RegistroDeAuditoria(
        String momento,
        String cliente,
        String canal,
        String tipo,
        String alvo,
        List<String> argumentos,
        int argumentosNaoReconhecidos,
        Resultado resultado,
        long duracaoMs,
        String traceId) {

    public RegistroDeAuditoria {
        argumentos = List.copyOf(argumentos);
    }

    public enum Resultado {
        SUCESSO,
        RECUSADO,
        ERRO_INTERNO,
        NAO_AUTENTICADO,
        ORIGEM_RECUSADA,
        LIMITE_EXCEDIDO,
        REQUISICAO_INVALIDA,
        FERRAMENTA_INEXISTENTE
    }
}
