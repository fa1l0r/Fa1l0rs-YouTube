package com.fa1l0r.youtube;

import java.util.Locale;

public final class TunnelHealth {
    public static String reason(Throwable failure) {
        String s = (failure.getClass().getName()+" "+failure.getMessage()).toLowerCase(Locale.ROOT);
        if (s.contains("unknownhost") || s.contains("no such host") || s.contains("lookup ") || s.contains("dns")) return "DNS";
        if (s.contains("certificate") || s.contains("ssl") || s.contains("tls") || s.contains("x509")) return "TLS";
        if (s.contains("timeout") || s.contains("timed out") || s.contains("deadline")) return "тайм-аут";
        if (s.contains("refused")) return "отказ сервера";
        if (s.contains("reset") || s.contains("eof")) return "разрыв соединения";
        if (s.contains("unreachable") || s.contains("no route")) return "нет маршрута";
        if (s.contains("protect")) return "защита сокета";
        if (s.contains("config")) return "конфигурация";
        return "ошибка сети";
    }

    public static String summary(String youtube, String fallback) {
        if ("OK".equals(youtube)) return "Подключён · YouTube доступен";
        if ("OK".equals(fallback)) return "Подключён · YouTube — "+youtube;
        return "Туннель активен · YouTube — "+youtube+" · резерв — "+fallback;
    }
}
