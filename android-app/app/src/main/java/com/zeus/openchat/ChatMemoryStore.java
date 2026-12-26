package com.zeus.openchat;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Small encrypted on-device conversation archive; independent of whichever AI model is active. */
final class ChatMemoryStore {
    private static final String PREFS = "sailor_one_chat_memory";
    private static final String VALUE = "encrypted_transcript_v1";
    private static final String KEY_ALIAS = "sailor_one_chat_memory_key_v1";

    private ChatMemoryStore() {}

    static JSONArray load(Context context) throws Exception {
            String packedValue = prefs(context).getString(VALUE, null);
            if (packedValue == null) return new JSONArray();
            byte[] packed = Base64.decode(packedValue, Base64.NO_WRAP);
            if (packed.length <= 12) throw new IllegalStateException("Encrypted chat archive is truncated.");
            byte[] iv = new byte[12];
            byte[] ciphertext = new byte[packed.length - 12];
            System.arraycopy(packed, 0, iv, 0, 12);
            System.arraycopy(packed, 12, ciphertext, 0, ciphertext.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, existingKey(), new GCMParameterSpec(128, iv));
            String json = new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
            return new JSONArray(json);
    }

    static void save(Context context, JSONArray transcript) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = cipher.getIV();
        byte[] ciphertext = cipher.doFinal(transcript.toString().getBytes(StandardCharsets.UTF_8));
        byte[] packed = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, packed, 0, iv.length);
        System.arraycopy(ciphertext, 0, packed, iv.length, ciphertext.length);
        boolean committed = prefs(context).edit()
                .putString(VALUE, Base64.encodeToString(packed, Base64.NO_WRAP)).commit();
        if (!committed) throw new IllegalStateException("Encrypted chat archive could not be committed.");
    }

    static void clear(Context context) {
        prefs(context).edit().remove(VALUE).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static SecretKey existingKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (!store.containsAlias(KEY_ALIAS)) {
            throw new IllegalStateException("Encrypted chat archive exists but its Android Keystore key is missing.");
        }
        SecretKey existing = (SecretKey) store.getKey(KEY_ALIAS, null);
        if (existing == null) {
            throw new IllegalStateException("Android Keystore did not return the existing chat archive key.");
        }
        return existing;
    }

    private static SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(KEY_ALIAS)) {
            return (SecretKey) store.getKey(KEY_ALIAS, null);
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }
}
