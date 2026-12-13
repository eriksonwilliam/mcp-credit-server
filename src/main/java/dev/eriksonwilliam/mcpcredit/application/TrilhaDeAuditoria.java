package dev.eriksonwilliam.mcpcredit.application;

/**
 * Porta da trilha de auditoria: quem chamou, o quê, quando e com que
 * resultado. Nunca recebe valor de argumento, token ou conteúdo de resposta.
 */
@FunctionalInterface
public interface TrilhaDeAuditoria {

    void registrar(RegistroDeAuditoria registro);
}
