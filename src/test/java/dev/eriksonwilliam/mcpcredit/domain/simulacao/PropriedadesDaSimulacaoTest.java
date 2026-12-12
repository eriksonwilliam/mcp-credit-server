package dev.eriksonwilliam.mcpcredit.domain.simulacao;

import static org.assertj.core.api.Assertions.assertThat;

import dev.eriksonwilliam.mcpcredit.domain.Carteira;
import dev.eriksonwilliam.mcpcredit.domain.Centavos;
import dev.eriksonwilliam.mcpcredit.domain.Cliente;
import dev.eriksonwilliam.mcpcredit.domain.Fatura;
import dev.eriksonwilliam.mcpcredit.domain.GeradorDeCarteira;
import dev.eriksonwilliam.mcpcredit.domain.StatusFatura;
import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Propriedades dos cálculos em carteiras e entradas sorteadas. */
class PropriedadesDaSimulacaoTest {

    static Stream<Long> seeds() {
        return LongStream.range(0, 200).boxed();
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void compraParceladaFechaAsContas(long seed) {
        Random sorteio = new Random(seed);
        Carteira carteira = new GeradorDeCarteira().gerar(seed, 5, LocalDate.of(2026, 11, 30));
        for (Cliente cliente : carteira.clientes()) {
            List<Fatura> faturas = carteira.faturasDe(cliente.id());
            int parcelas = 1 + sorteio.nextInt(24);
            // Sem juros, o valor precisa de ao menos 1 centavo por parcela.
            Centavos valor = Centavos.de(parcelas + sorteio.nextInt(10_000_000 - parcelas + 1));
            int pontosBase = sorteio.nextInt(1_501);

            SimulacaoDeCompra comJuros = Simulador.compraParcelada(cliente, faturas, valor, parcelas,
                    new TaxaMensal(pontosBase));
            SimulacaoDeCompra semJuros = Simulador.compraParcelada(cliente, faturas, valor, parcelas,
                    new TaxaMensal(0));
            SimulacaoDeCompra maisCara = Simulador.compraParcelada(cliente, faturas, valor, parcelas,
                    new TaxaMensal(pontosBase + 1));

            assertThat(comJuros.cronograma()).hasSize(parcelas);
            assertThat(comJuros.total()).isEqualTo(comJuros.valor().mais(comJuros.juros()));
            assertThat(semJuros.total()).isEqualTo(valor);
            assertThat(comJuros.total()).isGreaterThanOrEqualTo(semJuros.total());
            assertThat(maisCara.total()).as("juros não diminuem com a taxa").isGreaterThanOrEqualTo(comJuros.total());
            assertThat(comJuros.cabeNoLimite()).isEqualTo(valor.compareTo(comJuros.disponivelAntes()) <= 0);
            if (comJuros.cabeNoLimite()) {
                assertThat(comJuros.disponivelDepois().mais(valor)).isEqualTo(comJuros.disponivelAntes());
            } else {
                assertThat(comJuros.disponivelDepois().mais(comJuros.excedente())).isEqualTo(valor);
            }
            assertThat(Simulador.compraParcelada(cliente, faturas, valor, parcelas, new TaxaMensal(pontosBase)))
                    .as("mesma entrada, mesmo resultado").isEqualTo(comJuros);
        }
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void pagamentoFechaAsContas(long seed) {
        Random sorteio = new Random(seed);
        Carteira carteira = new GeradorDeCarteira().gerar(seed, 20, LocalDate.of(2026, 11, 30));
        for (Cliente cliente : carteira.clientes()) {
            List<Fatura> faturas = carteira.faturasDe(cliente.id());
            Fatura fechada = faturas.stream().filter(f -> f.status() == StatusFatura.FECHADA).findFirst().orElse(null);
            if (fechada == null || fechada.total().valor() == 0) {
                continue;
            }
            Centavos pagamento = Centavos.de(1 + sorteio.nextLong(fechada.total().valor()));
            TaxaMensal taxa = new TaxaMensal(sorteio.nextInt(1_501));

            SimulacaoDePagamento simulacao = Simulador.pagamento(cliente, faturas, pagamento, taxa);

            assertThat(simulacao.saldoRotativo().mais(pagamento)).isEqualTo(fechada.total());
            assertThat(simulacao.saldoProximaFatura()).isGreaterThanOrEqualTo(simulacao.saldoRotativo());
            assertThat(simulacao.disponivelDepois()).isEqualTo(simulacao.disponivelAntes().mais(pagamento));
            assertThat(simulacao.disponivelDepois()).isLessThanOrEqualTo(cliente.limiteTotal());
            assertThat(simulacao.quitada()).isEqualTo(pagamento.equals(fechada.total()));
        }
    }
}
