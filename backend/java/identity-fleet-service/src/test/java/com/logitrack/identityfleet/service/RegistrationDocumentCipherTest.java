package com.logitrack.identityfleet.service;

import com.logitrack.identityfleet.exception.RegistrationUnavailableException;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import static org.assertj.core.api.Assertions.*;

class RegistrationDocumentCipherTest {
    private final String key = Base64.getEncoder().encodeToString(new byte[32]);
    private final RegistrationDocumentCipher cipher = new RegistrationDocumentCipher(key);
    private final byte[] pdf = new byte[]{37,80,68,70,45,49,46,55};
    @Test void encryptsWithFreshNonceAndAuthenticates() {
        var file = new MockMultipartFile("document", "test.pdf", "application/pdf", pdf);
        var a = cipher.encrypt(file);
        var b = cipher.encrypt(file);
        assertThat(a.nonce()).isNotEqualTo(b.nonce());
        assertThat(a.ciphertext()).isNotEqualTo(pdf);
        assertThat(cipher.decrypt(a.ciphertext(), a.nonce())).isEqualTo(pdf);
        a.ciphertext()[0] ^= 1;
        assertThatThrownBy(() -> cipher.decrypt(a.ciphertext(), a.nonce())).isInstanceOf(RegistrationUnavailableException.class);
    }
    @Test void rejectsSpoofedTypeOversizeAndMissingKey() {
        assertThatThrownBy(() -> cipher.encrypt(new MockMultipartFile("document", "x.png", "image/png", pdf)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cipher.encrypt(new MockMultipartFile("document", new byte[RegistrationDocumentCipher.MAX_BYTES + 1])))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RegistrationDocumentCipher("").encrypt(
            new MockMultipartFile("document", "test.pdf", "application/pdf", pdf)))
            .isInstanceOf(RegistrationUnavailableException.class);
    }
}
