package dev.eriksonwilliam.mcpcredit.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CarteiraTest {

    private final ClienteId id = ClienteId.numero(1);
    private final Cliente cliente = new Cliente(id, "Cliente Sintético 001", Centavos.de(1_000), 10);

    @Test
    void buscaClienteEDevolveListasVaziasParaQuemNaoExiste() {
        Carteira carteira = new Carteira(LocalDate.of(2026, 11, 30), List.of(cliente), Map.of(), Map.of());

        assertThat(carteira.cliente(id)).contains(cliente);
        assertThat(carteira.cliente(ClienteId.numero(2))).isEmpty();
        assertThat(carteira.faturasDe(ClienteId.numero(2))).isEmpty();
        assertThat(carteira.transacoesDe(ClienteId.numero(2))).isEmpty();
    }

    @Test
    void copiaTudoNaConstrucaoENaoAceitaAlteracao() {
        List<Cliente> clientes = new ArrayList<>(List.of(cliente));
        List<Transacao> transacoes = new ArrayList<>(List.of(ValoresTest.compra(10)));
        Map<ClienteId, List<Transacao>> porCliente = new HashMap<>(Map.of(id, transacoes));
        Carteira carteira = new Carteira(LocalDate.of(2026, 11, 30), clientes, Map.of(), porCliente);

        clientes.clear();
        transacoes.clear();
        porCliente.clear();

        assertThat(carteira.clientes()).containsExactly(cliente);
        assertThat(carteira.transacoesDe(id)).hasSize(1);
        assertThatThrownBy(() -> carteira.clientes().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> carteira.transacoesDe(id).clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> carteira.transacoes().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
}
