package dev.eriksonwilliam.mcpcredit.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Fotografia imutável da carteira fictícia numa data de referência.
 * Faturas e transações de cada cliente vêm em ordem cronológica.
 */
public record Carteira(
        LocalDate dataReferencia,
        List<Cliente> clientes,
        Map<ClienteId, List<Fatura>> faturas,
        Map<ClienteId, List<Transacao>> transacoes) {

    public Carteira {
        clientes = List.copyOf(clientes);
        faturas = copiaProfunda(faturas);
        transacoes = copiaProfunda(transacoes);
    }

    public Optional<Cliente> cliente(ClienteId id) {
        return clientes.stream().filter(cliente -> cliente.id().equals(id)).findFirst();
    }

    public List<Fatura> faturasDe(ClienteId id) {
        return faturas.getOrDefault(id, List.of());
    }

    public List<Transacao> transacoesDe(ClienteId id) {
        return transacoes.getOrDefault(id, List.of());
    }

    private static <T> Map<ClienteId, List<T>> copiaProfunda(Map<ClienteId, List<T>> origem) {
        return Map.copyOf(origem.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entrada -> List.copyOf(entrada.getValue()))));
    }
}
