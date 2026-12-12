package dev.eriksonwilliam.mcpcredit.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ValoresTest {

    private static final LocalDate DIA = LocalDate.of(2026, 11, 10);

    @Test
    void centavosSomamESubtraem() {
        assertThat(Centavos.de(150).mais(Centavos.de(50))).isEqualTo(Centavos.de(200));
        assertThat(Centavos.de(150).menos(Centavos.de(50))).isEqualTo(Centavos.de(100));
        assertThat(Centavos.de(1).compareTo(Centavos.de(2))).isNegative();
    }

    @Test
    void centavosNuncaFicamNegativos() {
        assertThatThrownBy(() -> Centavos.de(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Centavos.de(1).menos(Centavos.de(2))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void clienteIdAceitaSoOFormatoSintetico() {
        assertThat(ClienteId.de("CLI-007").valor()).isEqualTo("CLI-007");
        assertThat(ClienteId.numero(7)).isEqualTo(ClienteId.de("CLI-007"));
        assertThat(ClienteId.numero(7)).hasToString("CLI-007");
    }

    @Test
    void clienteIdInvalidoNaoEcoaAEntrada() {
        assertThatThrownBy(() -> ClienteId.de("segredo-123"))
                .isInstanceOf(ValidacaoException.class)
                .hasMessage("clienteId deve seguir o formato CLI-NNN, por exemplo CLI-001.")
                .hasNoCause();
        assertThatThrownBy(() -> ClienteId.de(null)).isInstanceOf(ValidacaoException.class);
    }

    @Test
    void errosDeDominioNaoCarregamStackTrace() {
        assertThat(new NaoEncontradoException("x").getStackTrace()).isEmpty();
        assertThat(new ValidacaoException("x").getStackTrace()).isEmpty();
    }

    @Test
    void clienteExigeLimitePositivoEDiaDeVencimentoValido() {
        ClienteId id = ClienteId.numero(1);
        assertThatThrownBy(() -> new Cliente(id, "n", Centavos.ZERO, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Cliente(id, "n", Centavos.de(1), 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Cliente(id, "n", Centavos.de(1), 29)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Cliente(id, "n", Centavos.de(1), 28).diaVencimento()).isEqualTo(28);
    }

    @Test
    void clienteExigeIdNomeELimite() {
        ClienteId id = ClienteId.numero(1);
        Centavos limite = Centavos.de(1);
        assertThatThrownBy(() -> new Cliente(null, "n", limite, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Cliente(id, "n", null, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Cliente(id, null, limite, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Cliente(id, "  ", limite, 10)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void transacaoExigeTodosOsCamposEValorPositivo() {
        Centavos um = Centavos.de(1);
        TipoTransacao compra = TipoTransacao.COMPRA;
        assertThatThrownBy(() -> new Transacao(null, "d", um, compra)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Transacao(DIA, "d", um, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Transacao(DIA, "d", null, compra)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Transacao(DIA, null, um, compra)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Transacao(DIA, "", um, compra)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Transacao(DIA, "d", Centavos.ZERO, compra))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new Transacao(DIA, "d", um, compra).valor()).isEqualTo(um);
    }

    @Test
    void faturaTotalizaAsComprasEEImutavel() {
        List<Transacao> compras = new ArrayList<>(List.of(compra(1000), compra(250)));
        Fatura fatura = fatura(StatusFatura.FECHADA, compras);
        compras.clear();

        assertThat(fatura.total()).isEqualTo(Centavos.de(1250));
        assertThat(fatura.compras()).hasSize(2);
        assertThatThrownBy(() -> fatura.compras().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThat(fatura(StatusFatura.ABERTA, List.of()).total()).isEqualTo(Centavos.ZERO);
    }

    @Test
    void faturaRejeitaVencimentoAntesDoFechamentoEPagamentoNoCiclo() {
        assertThatThrownBy(() -> new Fatura(YearMonth.of(2026, 11), DIA, DIA, StatusFatura.ABERTA, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        Transacao pagamento = new Transacao(DIA, "p", Centavos.de(1), TipoTransacao.PAGAMENTO);
        assertThatThrownBy(() -> fatura(StatusFatura.ABERTA, List.of(pagamento)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void limiteUtilizadoSoContaFaturasNaoPagas() {
        Cliente cliente = new Cliente(ClienteId.numero(1), "n", Centavos.de(10_000), 10);
        Limite limite = Limite.de(cliente, List.of(
                fatura(StatusFatura.PAGA, List.of(compra(9_000))),
                fatura(StatusFatura.FECHADA, List.of(compra(2_000))),
                fatura(StatusFatura.ABERTA, List.of(compra(1_333)))));

        assertThat(limite.utilizado()).isEqualTo(Centavos.de(3_333));
        assertThat(limite.disponivel()).isEqualTo(Centavos.de(6_667));
        assertThat(limite.utilizacaoPercentual()).isEqualByComparingTo(new BigDecimal("33.33"));
    }

    @Test
    void percentualEhTruncadoEmDuasCasas() {
        Limite limite = new Limite(Centavos.de(3), Centavos.de(2));

        assertThat(limite.utilizacaoPercentual()).isEqualByComparingTo(new BigDecimal("66.66"));
    }

    @Test
    void limiteRejeitaTotalZeroEUtilizadoAcimaDoTotal() {
        assertThatThrownBy(() -> new Limite(Centavos.ZERO, Centavos.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Limite(Centavos.de(1), Centavos.de(2))).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Limite(Centavos.de(2), Centavos.de(2)).disponivel()).isEqualTo(Centavos.ZERO);
    }

    static Transacao compra(long valor) {
        return new Transacao(DIA, "Loja de Teste", Centavos.de(valor), TipoTransacao.COMPRA);
    }

    static Fatura fatura(StatusFatura status, List<Transacao> compras) {
        return new Fatura(YearMonth.of(2026, 11), DIA, DIA.plusDays(7), status, compras);
    }
}
