package com.mindspace.common.crypto;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Encrypts individual sensitive fields before they are stored.
 *
 * <p>Used for clinical notes, chat messages, direct messages, and practitioner
 * licence numbers. Everything else in the database is stored as plain columns.
 *
 * <p><b>What this protects against:</b> someone obtaining a database dump, a
 * stolen backup file, or read access to a replica. In those cases the sensitive
 * columns are unreadable without the key, which lives in the environment and
 * not in the database.
 *
 * <p><b>What it does NOT protect against:</b> an attacker who has compromised
 * the running application, because the application must be able to decrypt in
 * order to work. Column encryption is one layer, not the whole answer.
 *
 * <p>We use AES-GCM rather than AES-CBC because GCM also detects tampering: if
 * a stored value is modified, decryption fails loudly instead of returning
 * quietly corrupted text.
 */
@Service
public class FieldEncryptionService {

    /** AES-GCM standard nonce length. 12 bytes is the recommended size. */
    private static final int NONCE_LENGTH_BYTES = 12;

    /** GCM authentication tag length in bits. */
    private static final int TAG_LENGTH_BITS = 128;

    private final SecretKey secretKey;
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * @param base64Key a 32-byte (256-bit) key, base64 encoded, supplied via the
     *                  MINDSPACE_FIELD_ENCRYPTION_KEY environment variable.
     */
    public FieldEncryptionService(@Value("${mindspace.security.field-encryption-key}") String base64Key) {
        byte[] keyBytes = Base64.getDecoder().decode(base64Key);
        if (keyBytes.length != 32) {
            // Fail at startup rather than at the first attempt to save a note.
            throw new IllegalStateException(
                    "Field encryption key must be 32 bytes (256 bits) base64 encoded, but was "
                            + keyBytes.length + " bytes.");
        }
        this.secretKey = new SecretKeySpec(keyBytes, "AES");
    }

    /**
     * Encrypts plain text and returns a base64 string safe to store in a text
     * column.
     *
     * <p>A fresh random nonce is generated for every call and prepended to the
     * ciphertext. Reusing a nonce with the same key would break GCM's security
     * entirely, so it must never be a fixed value.
     */
    public String encrypt(String plainText) {
        if (plainText == null) {
            return null;
        }
        try {
            byte[] nonce = new byte[NONCE_LENGTH_BYTES];
            secureRandom.nextBytes(nonce);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, nonce));
            byte[] cipherText = cipher.doFinal(plainText.getBytes(java.nio.charset.StandardCharsets.UTF_8));

            // Layout: [12-byte nonce][ciphertext + 16-byte tag]
            byte[] combined = new byte[nonce.length + cipherText.length];
            System.arraycopy(nonce, 0, combined, 0, nonce.length);
            System.arraycopy(cipherText, 0, combined, nonce.length, cipherText.length);

            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not encrypt field", ex);
        }
    }

    /** Reverses {@link #encrypt(String)}. */
    public String decrypt(String storedValue) {
        if (storedValue == null) {
            return null;
        }
        try {
            byte[] combined = Base64.getDecoder().decode(storedValue);

            byte[] nonce = new byte[NONCE_LENGTH_BYTES];
            System.arraycopy(combined, 0, nonce, 0, NONCE_LENGTH_BYTES);

            byte[] cipherText = new byte[combined.length - NONCE_LENGTH_BYTES];
            System.arraycopy(combined, NONCE_LENGTH_BYTES, cipherText, 0, cipherText.length);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, nonce));

            return new String(cipher.doFinal(cipherText), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not decrypt field", ex);
        }
    }
}
