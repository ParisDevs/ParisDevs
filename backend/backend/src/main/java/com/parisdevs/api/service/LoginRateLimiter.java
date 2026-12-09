package com.parisdevs.api.service;

import com.parisdevs.api.exception.CredenciaisInvalidasException;
import org.springframework.stereotype.Service;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LoginRateLimiter {

    private static final int MAX_TENTATIVAS = 8;
    private static final long JANELA_MS = 15 * 60 * 1000L;

    private final ConcurrentHashMap<String, Tentativa> tentativas = new ConcurrentHashMap<>();

    public void verificar(String chave) {
        limparExpirados();
        String id = normalizar(chave);
        Tentativa atual = tentativas.get(id);
        if (atual != null && atual.bloqueado()) {
            throw new CredenciaisInvalidasException();
        }
    }

    public void registrarFalha(String chave) {
        String id = normalizar(chave);
        tentativas.compute(id, (ignored, atual) -> {
            long agora = System.currentTimeMillis();
            if (atual == null || atual.expirado(agora)) {
                return new Tentativa(1, agora);
            }
            return new Tentativa(atual.count + 1, atual.inicioMs);
        });
    }

    public void limpar(String chave) {
        tentativas.remove(normalizar(chave));
    }

    private void limparExpirados() {
        long agora = System.currentTimeMillis();
        Iterator<Map.Entry<String, Tentativa>> it = tentativas.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().expirado(agora)) {
                it.remove();
            }
        }
    }

    private static String normalizar(String chave) {
        return chave == null ? "" : chave.trim().toLowerCase();
    }

    private static final class Tentativa {
        private final int count;
        private final long inicioMs;

        private Tentativa(int count, long inicioMs) {
            this.count = count;
            this.inicioMs = inicioMs;
        }

        private boolean expirado(long agora) {
            return agora - inicioMs > JANELA_MS;
        }

        private boolean bloqueado() {
            return count >= MAX_TENTATIVAS && !expirado(System.currentTimeMillis());
        }
    }
}
