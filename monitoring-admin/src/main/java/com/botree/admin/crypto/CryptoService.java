package com.botree.admin.crypto;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;

/**
 * Field-level encryption for secrets stored at rest (e.g. target DB passwords
 * in bt_app_module.db_password). Master key + salt from env — rotate by
 * re-encrypting everything with a new key.
 */
@Service
public class CryptoService {

    private final TextEncryptor enc;

    public CryptoService(@Value("${crypto.master-key:}") String masterKey,
                          @Value("${crypto.salt:}") String salt) {
        if (masterKey.isBlank() || salt.isBlank())
            throw new IllegalStateException("crypto.master-key and crypto.salt are required");
        this.enc = Encryptors.delux(masterKey, salt);
    }

    public String encrypt(String plain) { return plain == null ? null : "enc:" + enc.encrypt(plain); }

    public String decrypt(String cipher) {
        if (cipher == null) return null;
        return cipher.startsWith("enc:") ? enc.decrypt(cipher.substring(4)) : cipher;
    }
}
