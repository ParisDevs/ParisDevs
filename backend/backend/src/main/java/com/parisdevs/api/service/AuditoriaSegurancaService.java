package com.parisdevs.api.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class AuditoriaSegurancaService {

    private static final Logger log = LoggerFactory.getLogger(AuditoriaSegurancaService.class);

    public void loginFalhou(String email) {
        log.warn("security.login_failed email={}", mascararEmail(email));
    }

    public void loginOk(Integer usuarioId, String cargo) {
        log.info("security.login_ok usuarioId={} cargo={}", usuarioId, cargo);
    }

    public void recuperacaoSolicitada(String email) {
        log.info("security.password_recovery_requested email={}", mascararEmail(email));
    }

    public void usuarioAlterado(String acao, Integer alvoId, Integer atorId) {
        log.info("security.usuario_{} alvoId={} atorId={}", acao, alvoId, atorId);
    }

    public void credencialProvedor(String provedor, Integer atorId) {
        log.info("security.credencial_provedor provedor={} atorId={}", provedor, atorId);
    }

    public void credencialAssistente(String provedor, Integer atorId) {
        log.info("security.credencial_assistente provedor={} atorId={}", provedor, atorId);
    }

    public void syncBancario(Long conexaoId, Integer atorId) {
        log.info("security.sync_bancario conexaoId={} atorId={}", conexaoId, atorId);
    }

    public void possivelSegredoEmTexto(String origem, Integer atorId) {
        log.warn("security.possible_secret_in_text origem={} atorId={}", origem, atorId);
    }

    private static String mascararEmail(String email) {
        if (email == null || email.isBlank()) {
            return "-";
        }
        String valor = email.trim();
        int at = valor.indexOf('@');
        if (at <= 1) {
            return "***";
        }
        return valor.charAt(0) + "***" + valor.substring(at);
    }
}
