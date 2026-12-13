package dev.eriksonwilliam.mcpcredit.application;

import dev.eriksonwilliam.mcpcredit.domain.Cliente;
import dev.eriksonwilliam.mcpcredit.domain.ClienteId;
import dev.eriksonwilliam.mcpcredit.domain.NaoEncontradoException;

/** Busca comum a consultas e simulações; a mensagem ecoa só o ID já validado. */
final class BuscaDeCliente {

    private BuscaDeCliente() {
    }

    static Cliente buscar(CarteiraConsulta carteira, String clienteId) {
        ClienteId id = ClienteId.de(clienteId);
        return carteira.cliente(id).orElseThrow(() -> new NaoEncontradoException(
                "Cliente " + id + " não encontrado. Use listar_clientes para ver os clientes disponíveis."));
    }
}
