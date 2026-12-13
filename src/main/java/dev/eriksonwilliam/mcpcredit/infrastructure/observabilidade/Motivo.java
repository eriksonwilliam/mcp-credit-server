package dev.eriksonwilliam.mcpcredit.infrastructure.observabilidade;

import dev.eriksonwilliam.mcpcredit.application.RegistroDeAuditoria.Resultado;
import java.util.Locale;

/**
 * Por que uma chamada terminou como terminou. É o único vocabulário que entra
 * nas tags da métrica, junto com o desfecho que ele determina: um conjunto
 * fechado, sem nada que venha do cliente.
 */
public enum Motivo {
    NENHUM(Resultado.SUCESSO, Desfecho.SUCESSO),
    NAO_ENCONTRADO(Resultado.RECUSADO, Desfecho.RECUSADO),
    ENTRADA_INVALIDA(Resultado.RECUSADO, Desfecho.RECUSADO),
    RESPOSTA_GRANDE(Resultado.RECUSADO, Desfecho.RECUSADO),
    INTERNO(Resultado.ERRO_INTERNO, Desfecho.ERRO),
    NAO_AUTENTICADO(Resultado.NAO_AUTENTICADO, Desfecho.RECUSADO),
    ORIGEM_RECUSADA(Resultado.ORIGEM_RECUSADA, Desfecho.RECUSADO),
    LIMITE_EXCEDIDO(Resultado.LIMITE_EXCEDIDO, Desfecho.RECUSADO),
    REQUISICAO_INVALIDA(Resultado.REQUISICAO_INVALIDA, Desfecho.RECUSADO),
    FERRAMENTA_INEXISTENTE(Resultado.FERRAMENTA_INEXISTENTE, Desfecho.RECUSADO);

    /** Valor da tag {@code outcome}. */
    public enum Desfecho {
        SUCESSO,
        RECUSADO,
        ERRO;

        public String tag() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final Resultado resultado;
    private final Desfecho desfecho;

    Motivo(Resultado resultado, Desfecho desfecho) {
        this.resultado = resultado;
        this.desfecho = desfecho;
    }

    /** O resultado que a trilha de auditoria da fase 4 já registrava. */
    public Resultado resultado() {
        return resultado;
    }

    public Desfecho desfecho() {
        return desfecho;
    }

    /** Valor da tag {@code reason}. */
    public String tag() {
        return name().toLowerCase(Locale.ROOT);
    }
}
