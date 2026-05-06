package com.example;
// ChatProtocol.java
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

public class ChatProtocol {

    public static final String APP_NAME = "Secure Chat";
    public static final String PROJECT_TITLE =
            "\u049a\u0430\u0443\u0456\u043f\u0441\u0456\u0437 \u0445\u0430\u0431\u0430\u0440 \u0430\u043b\u043c\u0430\u0441\u0443 \u04af\u0448\u0456\u043d "
                    + "\u0430\u0440\u043d\u0430\u0439\u044b \u0430\u049b\u0430\u0443\u043b\u0430\u0440\u0493\u0430 \u0442\u04e9\u0437\u0456\u043c\u0434\u0456 "
                    + "\u043f\u0440\u043e\u0433\u0440\u0430\u043c\u043c\u0430\u043b\u044b\u049b-\u0430\u043f\u043f\u0430\u0440\u0430\u0442\u0442\u044b\u049b "
                    + "\u0436\u04af\u0439\u0435\u043d\u0456 \u049b\u04b1\u0440\u0443";

    public static final String HELLO = "HELLO";
    public static final String WELCOME = "WELCOME";
    public static final String TEXT = "TEXT";
    public static final String CHAT = "CHAT";
    public static final String PRIVATE = "PRIVATE";
    public static final String SYSTEM = "SYS";
    public static final String USERS = "USERS";
    public static final String CLEAR = "CLEAR";
    public static final String DELETE = "DELETE";
    public static final String NAME = "NAME";
    public static final String FILE_BEGIN = "FILE_BEGIN";
    public static final String FILE_CHUNK = "FILE_CHUNK";
    public static final String FILE_END = "FILE_END";
    public static final String FILE_ERROR = "FILE_ERROR";
    public static final long MAX_FILE_SIZE = 10L * 1024 * 1024;

    private ChatProtocol() {
    }

    public static String encode(String value) {
        if (value == null) {
            value = "";
        }

        return Base64.getEncoder()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    public static String decode(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }

        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }

    public static String encodeBytes(byte[] buffer, int length) {
        byte[] part = new byte[length];
        System.arraycopy(buffer, 0, part, 0, length);
        return Base64.getEncoder().encodeToString(part);
    }

    public static byte[] decodeBytes(String value) {
        return Base64.getDecoder().decode(value);
    }

    public static String usersPacket(Iterable<String> names) {
        List<String> encoded = new ArrayList<>();

        for (String name : names) {
            encoded.add(encode(name));
        }

        return USERS + "|" + String.join(",", encoded);
    }

    public static String usersPacketWithIps(Iterable<UserInfo> users) {
        List<String> encoded = new ArrayList<>();

        for (UserInfo user : users) {
            encoded.add(encode(user.name) + ":" + encode(user.ip));
        }

        return USERS + "|" + String.join(",", encoded);
    }

    public static class UserInfo {
        public final String name;
        public final String ip;

        public UserInfo(String name, String ip) {
            this.name = name;
            this.ip = ip == null ? "" : ip;
        }
    }
}
