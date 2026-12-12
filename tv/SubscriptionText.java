package com.fa1l0r.youtube;

import java.io.*;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public final class SubscriptionText {
    public static final class Invalid extends IOException {
        Invalid(String msg) { super(msg); }
    }

    public static String read(InputStream input) throws IOException {
        byte[] bytes = new byte[16385];
        int n = 0;
        while (n < bytes.length) {
            int read = input.read(bytes,n,bytes.length-n);
            if (read < 0) break;
            if (read == 0) throw new Invalid("Не удалось прочитать файл");
            n += read;
        }
        if (n == bytes.length) throw new Invalid("Файл больше 16 КБ. Выберите TXT с одной ссылкой.");
        String text;
        try {
            boolean wide = n >= 2 && ((bytes[0]==-1 && bytes[1]==-2) || (bytes[0]==-2 && bytes[1]==-1));
            text=(wide ? StandardCharsets.UTF_16 : StandardCharsets.UTF_8)
                .newDecoder().decode(ByteBuffer.wrap(bytes,0,n)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            throw new Invalid("Нужен текстовый файл в UTF-8 или UTF-16 с BOM.");
        }
        return validate(text);
    }

    public static String validate(String raw) throws Invalid {
        String s=raw.replaceFirst("^\\uFEFF","").replaceAll("^\\s+|\\s+$","");
        if(s.isEmpty()) throw new Invalid("Файл или поле ввода пусты.");
        if(s.contains("\n") || s.contains("\r"))
            throw new Invalid("Оставьте в TXT только одну ссылку.");
        try {
            URI u = new URI(s);
            if ("https".equalsIgnoreCase(u.getScheme()) && u.getHost()!=null &&
                    u.getUserInfo()==null && u.getPort()<=65535 && u.getPort()!=0) return s;
        } catch (java.net.URISyntaxException ignored) {}
        throw new Invalid("Нужна одна ссылка вида https://… без пояснений.");
    }
}
