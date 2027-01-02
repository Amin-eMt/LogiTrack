package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.exception.RegistrationUnavailableException;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.Arrays;

@Service
public class RegistrationDocumentCipher {
    public static final int MAX_BYTES = 5 * 1024 * 1024;
    private final String encodedKey;
    private final SecureRandom random = new SecureRandom();

    public RegistrationDocumentCipher(@Value("${logitrack.registration.document-key:}") String encodedKey) {
        this.encodedKey = encodedKey;
    }
    public record Encrypted(String type, byte[] ciphertext, byte[] nonce) {
        @Override public String toString() { return "Encrypted[redacted]"; }
    }
    private SecretKeySpec key() {
        try {
            byte[] key = Base64.getDecoder().decode(encodedKey);
            if (key.length != 32) throw new IllegalArgumentException();
            return new SecretKeySpec(key, "AES");
        } catch (IllegalArgumentException ex) { throw new RegistrationUnavailableException(); }
    }
    public Encrypted encrypt(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES)
            throw new IllegalArgumentException("Justificatif requis, maximum 5 Mo");
        try {
            byte[] bytes = file.getBytes();
            String type = detect(bytes);
            if (type == null || !type.equals(file.getContentType()))
                throw new IllegalArgumentException("Format de justificatif invalide");
            byte[] nonce = new byte[12];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(128, nonce));
            return new Encrypted(type, cipher.doFinal(bytes), nonce);
        } catch (IOException | GeneralSecurityException ex) { throw new RegistrationUnavailableException(); }
    }
    public byte[] decrypt(byte[] ciphertext, byte[] nonce) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, nonce));
            return cipher.doFinal(ciphertext);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new RegistrationUnavailableException();
        }
    }
    private String detect(byte[] bytes) {
        if (bytes.length >= 5 && Arrays.equals(Arrays.copyOf(bytes, 5), new byte[]{37,80,68,70,45}))
            return "application/pdf";
        if (bytes.length >= 3 && (bytes[0] & 255) == 255 && (bytes[1] & 255) == 216 && (bytes[2] & 255) == 255)
            return "image/jpeg";
        if (bytes.length >= 8 && Arrays.equals(Arrays.copyOf(bytes, 8), new byte[]{(byte)137,80,78,71,13,10,26,10}))
            return "image/png";
        return null;
    }
}
