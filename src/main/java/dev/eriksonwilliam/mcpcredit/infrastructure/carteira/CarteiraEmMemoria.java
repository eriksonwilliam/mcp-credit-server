package dev.eriksonwilliam.mcpcredit.infrastructure.carteira;

import dev.eriksonwilliam.mcpcredit.application.CarteiraConsulta;
import dev.eriksonwilliam.mcpcredit.domain.Carteira;
import dev.eriksonwilliam.mcpcredit.domain.Cliente;
import dev.eriksonwilliam.mcpcredit.domain.ClienteId;
import dev.eriksonwilliam.mcpcredit.domain.Fatura;
import dev.eriksonwilliam.mcpcredit.domain.Transacao;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Carteira fictícia gerada uma vez e mantida em memória, sem escrita. */
public final class CarteiraEmMemoria implements CarteiraConsulta {

    private final Carteira carteira;

    public CarteiraEmMemoria(Carteira carteira) {
        this.carteira = carteira;
    }

    @Override
    public LocalDate dataReferencia() {
        return carteira.dataReferencia();
    }

    @Override
    public List<Cliente> clientes() {
        return carteira.clientes();
    }

    @Override
    public Optional<Cliente> cliente(ClienteId id) {
        return carteira.cliente(id);
    }

    @Override
    public List<Fatura> faturas(ClienteId id) {
        return carteira.faturasDe(id);
    }

    @Override
    public List<Transacao> transacoes(ClienteId id) {
        return carteira.transacoesDe(id);
    }
}
