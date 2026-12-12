package dev.eriksonwilliam.mcpcredit.domain;

/** Valor monetário em centavos de real. Nunca negativo. */
public record Centavos(long valor) implements Comparable<Centavos> {

    public static final Centavos ZERO = new Centavos(0);

    public Centavos {
        if (valor < 0) {
            throw new IllegalArgumentException("valor em centavos não pode ser negativo");
        }
    }

    public static Centavos de(long valor) {
        return new Centavos(valor);
    }

    public Centavos mais(Centavos outro) {
        return new Centavos(Math.addExact(valor, outro.valor));
    }

    public Centavos menos(Centavos outro) {
        return new Centavos(valor - outro.valor);
    }

    @Override
    public int compareTo(Centavos outro) {
        return Long.compare(valor, outro.valor);
    }
}
