package com.parisdevs.api.util;

import java.util.regex.Pattern;

public final class SegredoDetector {

    private static final Pattern[] PADROES = {
            Pattern.compile("(?i)\\b(sk|pk|rk)-[A-Za-z0-9_-]{16,}\\b"),
            Pattern.compile("(?i)\\b(api[_-]?key|client[_-]?secret|access[_-]?token|bearer)\\b\\s*[:=]\\s*\\S{8,}"),
            Pattern.compile("(?i)\\bAIza[0-9A-Za-z_-]{20,}\\b"),
            Pattern.compile("(?i)\\bxox[baprs]-[A-Za-z0-9-]{10,}\\b"),
            Pattern.compile("(?i)\\bghp_[A-Za-z0-9]{20,}\\b"),
            Pattern.compile("(?i)\\beyJ[A-Za-z0-9_-]{20,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\b")
    };

    private SegredoDetector() {
    }

    public static boolean pareceSegredo(String texto) {
        if (texto == null || texto.isBlank()) {
            return false;
        }
        for (Pattern padrao : PADROES) {
            if (padrao.matcher(texto).find()) {
                return true;
            }
        }
        return false;
    }
}
