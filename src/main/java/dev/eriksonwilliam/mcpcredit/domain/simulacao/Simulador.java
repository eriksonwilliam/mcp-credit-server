package dev.eriksonwilliam.mcpcredit.domain.simulacao;

import dev.eriksonwilliam.mcpcredit.domain.Centavos;
import dev.eriksonwilliam.mcpcredit.domain.Cliente;
import dev.eriksonwilliam.mcpcredit.domain.Fatura;
import dev.eriksonwilliam.mcpcredit.domain.Limite;
import dev.eriksonwilliam.mcpcredit.domain.NaoEncontradoException;
import dev.eriksonwilliam.mcpcredit.domain.StatusFatura;
import dev.eriksonwilliam.mcpcredit.domain.ValidacaoException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Simulações puras sobre a carteira fictícia: recebem o estado, devolvem uma
 * projeção e não guardam nada. Regras fictícias, deste projeto:
 * <ul>
 *   <li>compra com taxa zero: valor dividido igualmente, o resto da divisão na última parcela,
 *       e o total igual ao valor; como cada parcela vale no mínimo 1 centavo, o valor precisa ser
 *       de ao menos 1 centavo por parcela;</li>
 *   <li>compra com taxa: tabela Price, parcelas iguais arredondadas ao centavo (HALF_UP), com piso
 *       de 1 centavo; se o arredondamento deixar o total abaixo do valor, a última parcela
 *       recebe a diferença, então o total nunca fica abaixo do valor;</li>
 *   <li>a 1ª parcela cai na fatura aberta e as demais nas competências seguintes;</li>
 *   <li>a compra consome do limite o valor total à vista;</li>
 *   <li>o pagamento libera limite no valor pago; o saldo não pago vai para o
 *       rotativo e paga juros de um ciclo pela taxa informada, sem outros encargos.</li>
 * </ul>
 */
public final class Simulador {

    private static final MathContext PRECISAO = MathContext.DECIMAL128;

    private Simulador() {
    }

    public static SimulacaoDeCompra compraParcelada(
            Cliente cliente, List<Fatura> faturas, Centavos valor, int parcelas, TaxaMensal taxa) {
        if (valor.valor() <= 0 || parcelas < 1) {
            throw new IllegalArgumentException("compra exige valor positivo e ao menos uma parcela");
        }
        if (taxa.ehZero() && valor.valor() < parcelas) {
            throw new ValidacaoException("Sem juros, cada parcela vale no mínimo 1 centavo: em " + parcelas
                    + " parcelas, o valor deve ser de pelo menos " + parcelas + " centavos.");
        }
        Fatura aberta = faturas.stream()
                .filter(fatura -> fatura.status() == StatusFatura.ABERTA)
                .findFirst()
                .orElseThrow(() -> new NaoEncontradoException(
                        "Não há fatura aberta para receber a compra no cliente " + cliente.id() + "."));
        List<Long> valores = taxa.ehZero() ? semJuros(valor.valor(), parcelas) : price(valor.valor(), parcelas, taxa);
        List<Parcela> cronograma = new ArrayList<>();
        for (int i = 0; i < parcelas; i++) {
            YearMonth competencia = aberta.competencia().plusMonths(i);
            cronograma.add(new Parcela(i + 1, competencia, competencia.atDay(cliente.diaVencimento()),
                    Centavos.de(valores.get(i))));
        }
        Centavos disponivel = Limite.de(cliente, faturas).disponivel();
        boolean cabe = valor.compareTo(disponivel) <= 0;
        return new SimulacaoDeCompra(valor, taxa, cronograma, disponivel, cabe,
                cabe ? disponivel.menos(valor) : disponivel,
                cabe ? Centavos.ZERO : valor.menos(disponivel));
    }

    public static SimulacaoDePagamento pagamento(
            Cliente cliente, List<Fatura> faturas, Centavos pagamento, TaxaMensal taxaRotativo) {
        if (pagamento.valor() <= 0) {
            throw new IllegalArgumentException("pagamento exige valor positivo");
        }
        Fatura fechada = faturas.stream()
                .filter(fatura -> fatura.status() == StatusFatura.FECHADA)
                .max(Comparator.comparing(Fatura::competencia))
                .orElseThrow(() -> new NaoEncontradoException(
                        "Não há fatura fechada a pagar para o cliente " + cliente.id() + "."));
        if (fechada.total().equals(Centavos.ZERO)) {
            throw new ValidacaoException("A fatura fechada do cliente " + cliente.id() + " não tem valor a pagar.");
        }
        if (pagamento.compareTo(fechada.total()) > 0) {
            throw new ValidacaoException("O valor do pagamento não pode ser maior que o total da fatura fechada.");
        }
        Centavos saldo = fechada.total().menos(pagamento);
        Centavos juros = Centavos.de(BigDecimal.valueOf(saldo.valor()).multiply(taxaRotativo.fracao())
                .setScale(0, RoundingMode.HALF_UP).longValueExact());
        Centavos disponivel = Limite.de(cliente, faturas).disponivel();
        return new SimulacaoDePagamento(fechada, pagamento, taxaRotativo, saldo, juros,
                disponivel, disponivel.mais(pagamento));
    }

    /** Exige valor de ao menos 1 centavo por parcela, garantido por quem chama. */
    private static List<Long> semJuros(long valor, int parcelas) {
        long parcela = valor / parcelas;
        List<Long> valores = new ArrayList<>(Collections.nCopies(parcelas - 1, parcela));
        valores.add(parcela + valor % parcelas);
        return valores;
    }

    /**
     * Parcela = PV · i · (1+i)^n / ((1+i)^n − 1), arredondada ao centavo.
     *
     * <p>Com valor pequeno ou taxa baixa, o arredondamento pode dar parcela zero
     * (1 centavo em 24×) ou total abaixo do valor (100 centavos em 3× a 1 ponto-base
     * dá 33 + 33 + 33). Daí o piso de 1 centavo e o ajuste na última parcela.
     */
    private static List<Long> price(long valor, int parcelas, TaxaMensal taxa) {
        BigDecimal i = taxa.fracao();
        BigDecimal fator = BigDecimal.ONE.add(i).pow(parcelas, PRECISAO);
        long parcela = Math.max(1, BigDecimal.valueOf(valor)
                .multiply(i).multiply(fator)
                .divide(fator.subtract(BigDecimal.ONE), PRECISAO)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact());
        long ultima = Math.max(parcela, valor - parcela * (parcelas - 1));
        List<Long> valores = new ArrayList<>(Collections.nCopies(parcelas - 1, parcela));
        valores.add(ultima);
        return valores;
    }
}
