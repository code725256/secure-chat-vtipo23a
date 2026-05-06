package com.example;
// EncryptionUtil.java
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public class EncryptionUtil {

    private static final String KEY = "1234567890123456";
    private static final String AES_CBC = "AES/CBC/PKCS5Padding";
    private static final SecureRandom RANDOM = new SecureRandom();

    public static String encrypt(String text) throws Exception {
        byte[] iv = new byte[16];
        RANDOM.nextBytes(iv);

        Cipher cipher = Cipher.getInstance(AES_CBC);
        cipher.init(Cipher.ENCRYPT_MODE, key(), new IvParameterSpec(iv));

        byte[] encrypted = cipher.doFinal(text.getBytes(StandardCharsets.UTF_8));
        byte[] packet = new byte[iv.length + encrypted.length];

        System.arraycopy(iv, 0, packet, 0, iv.length);
        System.arraycopy(encrypted, 0, packet, iv.length, encrypted.length);

        return Base64.getEncoder().encodeToString(packet);
    }

    public static String decrypt(String text) throws Exception {
        byte[] packet = Base64.getDecoder().decode(text);

        if (packet.length < 17) {
            throw new IllegalArgumentException("Invalid encrypted packet");
        }

        byte[] iv = Arrays.copyOfRange(packet, 0, 16);
        byte[] encrypted = Arrays.copyOfRange(packet, 16, packet.length);

        Cipher cipher = Cipher.getInstance(AES_CBC);
        cipher.init(Cipher.DECRYPT_MODE, key(), new IvParameterSpec(iv));

        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }

    private static SecretKeySpec key() {
        return new SecretKeySpec(KEY.getBytes(StandardCharsets.UTF_8), "AES");
    }
}
