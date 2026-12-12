package dev.eriksonwilliam.mcpcredit.application;

import dev.eriksonwilliam.mcpcredit.domain.Cliente;
import dev.eriksonwilliam.mcpcredit.domain.ClienteId;
import dev.eriksonwilliam.mcpcredit.domain.Fatura;
import dev.eriksonwilliam.mcpcredit.domain.Transacao;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Porta de leitura da carteira. Só tem consultas: não existe operação de
 * escrita para um adapter implementar, e as listas devolvidas são imutáveis.
 */
public interface CarteiraConsulta {

    LocalDate dataReferencia();

    List<Cliente> clientes();

    Optional<Cliente> cliente(ClienteId id);

    /** Faturas do cliente em ordem cronológica de competência. */
    List<Fatura> faturas(ClienteId id);

    /** Lançamentos do cliente em ordem cronológica. */
    List<Transacao> transacoes(ClienteId id);
}
