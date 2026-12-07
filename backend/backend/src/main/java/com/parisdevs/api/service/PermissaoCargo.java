package com.parisdevs.api.service;

import com.parisdevs.api.enums.Cargo;

public final class PermissaoCargo {

    public enum Recurso {
        OPERACAO_WRITE,
        CONTA_WRITE,
        FILIAL_WRITE,
        CONEXAO_WRITE,
        USUARIO_WRITE,
        ASSISTENTE_CREDENCIAL,
        SYNC
    }

    private PermissaoCargo() {
    }

    public static boolean pode(Cargo cargo, Recurso recurso) {
        if (cargo == null || recurso == null) {
            return false;
        }
        return switch (recurso) {
            case OPERACAO_WRITE -> cargo == Cargo.ADMINISTRADOR || cargo == Cargo.FINANCEIRO;
            case CONTA_WRITE -> cargo == Cargo.ADMINISTRADOR || cargo == Cargo.FINANCEIRO || cargo == Cargo.GERENTE;
            case FILIAL_WRITE -> cargo == Cargo.ADMINISTRADOR || cargo == Cargo.GERENTE;
            case CONEXAO_WRITE, USUARIO_WRITE, ASSISTENTE_CREDENCIAL -> cargo == Cargo.ADMINISTRADOR;
            case SYNC -> true;
        };
    }
}
