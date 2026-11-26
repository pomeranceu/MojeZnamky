package cz.bakaprumery.app;

import android.content.SharedPreferences;
import android.content.Context;
import android.util.Base64;
import android.util.Log;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Šifrované úložiště citlivých řetězců aplikace.
 * Klíč je uložen v Android Keystore a hodnoty jsou šifrovány AES-256-GCM.
 *
 * Každý soubor SharedPreferences (každý účet, demo režim, seznam účtů) má vlastní klíč
 * Android Keystore a vlastní AAD. Data jednoho účtu tak nejdou dešifrovat klíčem jiného
 * a odhlášení jednoho účtu (smazání jeho klíče) neovlivní ostatní.
 * Neregistrovaný soubor používá původní klíč a AAD souboru „baka_preferences“ (verze ≤ 1.0.1).
 */
final class SecurePreferences {
    private static final String TAG = "BakaSecurePrefs";
    private static final String PREFIX = "enc:v1:";
    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final Object KEY_LOCK = new Object();

    private static final class Spec {
        final String prefsName;
        final String keyAlias;
        Spec(String prefsName, String keyAlias) {
            this.prefsName = prefsName;
            this.keyAlias = keyAlias;
        }
    }

    private static final Spec LEGACY = new Spec(
            AccountRegistry.LEGACY_PREFS, AccountRegistry.LEGACY_DATA_ALIAS);
    // Android vrací pro daný soubor v rámci procesu vždy stejnou instanci SharedPreferences.
    private static final Map<SharedPreferences, Spec> SPECS = new IdentityHashMap<>();

    private SecurePreferences() { }

    /** Přiřadí souboru vlastní klíč Android Keystore (alias) a AAD podle názvu souboru. */
    static void register(SharedPreferences prefs, String prefsName, String keyAlias) {
        if (prefs == null || prefsName == null || keyAlias == null || keyAlias.isEmpty()) return;
        synchronized (SPECS) {
            SPECS.put(prefs, new Spec(prefsName, keyAlias));
        }
    }

    private static Spec spec(SharedPreferences prefs) {
        synchronized (SPECS) {
            Spec spec = SPECS.get(prefs);
            return spec == null ? LEGACY : spec;
        }
    }

    /** Načte hodnotu a při prvním čtení automaticky zašifruje starý prostý text. */
    static String getString(Context context, SharedPreferences prefs,
                            String key, String defaultValue) {
        String stored;
        try {
            stored = prefs.getString(key, null);
        } catch (ClassCastException e) {
            // Při neočekávaném typu nic nemažeme. Hodnota může být jedinou kopií
            // lokálních dat a její automatické odstranění by bylo nevratné.
            Log.w(TAG, "Uložená položka nemá očekávaný typ: " + key, e);
            return defaultValue;
        }

        if (stored == null) return defaultValue;
        if (stored.startsWith(PREFIX)) {
            try {
                return decrypt(spec(prefs), key, stored.substring(PREFIX.length()));
            } catch (Exception e) {
                // Ciphertext ponecháme. Může jít o dočasně nedostupný/obnovený
                // Android Keystore nebo o poškození úložiště; nesmíme data smazat.
                Log.e(TAG, "Citlivou položku se nepodařilo dešifrovat; data ponechávám: " + key, e);
                return defaultValue;
            }
        }

        // Kompatibilní migrace starého prostého textu. Při chybě se původní
        // hodnota ponechá a nikdy se nepoužije nešifrovaný fallback.
        if (!putString(context, prefs, key, stored)) {
            Log.w(TAG, "Migrace citlivé položky zatím nebyla dokončena: " + key);
            return defaultValue;
        }
        return stored;
    }

    /** Ověří čitelnost položky bez její změny; používá se před zpracováním historie oznámení. */
    static boolean canRead(Context context, SharedPreferences prefs, String key) {
        try {
            String stored = prefs.getString(key, null);
            if (stored == null || !stored.startsWith(PREFIX)) return true;
            decrypt(spec(prefs), key, stored.substring(PREFIX.length()));
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Kontrola čitelnosti citlivé položky selhala: " + key, e);
            return false;
        }
    }

    /** Uloží citlivou hodnotu pouze v zašifrované podobě. */
    static boolean putString(Context context, SharedPreferences prefs,
                             String key, String value) {
        if (value == null) {
            prefs.edit().remove(key).apply();
            return true;
        }

        try {
            String previous = prefs.getString(key, null);
            if (previous != null && previous.startsWith(PREFIX)) {
                // Pokud stávající ciphertext nelze dešifrovat, nepřepisujeme ho
                // novým ciphertextem pod nově vygenerovaným klíčem.
                decrypt(spec(prefs), key, previous.substring(PREFIX.length()));
            }
            String encrypted = PREFIX + encrypt(spec(prefs), key, value);
            prefs.edit().putString(key, encrypted).apply();
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Citlivou položku se nepodařilo bezpečně uložit; původní data ponechávám: " + key, e);
            return false;
        }
    }

    /** Při spuštění převede i staré cache, které ještě nebyly načteny konkrétní obrazovkou. */
    static void migrateLegacyData(Context context, SharedPreferences prefs) {
        Set<String> keys = new HashSet<>(prefs.getAll().keySet());
        for (String key : keys) {
            if (isSensitivePreferenceKey(key)) getString(context, prefs, key, null);
        }
    }

    private static boolean isSensitivePreferenceKey(String key) {
        return "username".equals(key)
                || "user_profile_cache".equals(key)
                || "marks_cache".equals(key)
                || "local_marks".equals(key)
                || "received_messages_html_cache".equals(key)
                || key.startsWith("apology_parent_signature_")
                || key.startsWith("timetable_cache_")
                || key.startsWith("timetable_attendance_")
                || key.startsWith("notif_known_")
                || "notif_news_widget".equals(key)
                || "absence_prediction_subject_overrides".equals(key)
                || "absence_prediction_selected_subject".equals(key);
    }

    /** Odstraní lokální data navázaná na účet, nikoli nastavení aplikace/serveru. */
    @android.annotation.SuppressLint("ApplySharedPref") // záměrně synchronní zápis
    static boolean clearAccountData(SharedPreferences prefs) {
        Map<String, ?> snapshot = prefs.getAll();
        Set<String> keys = new HashSet<>(snapshot.keySet());
        SharedPreferences.Editor editor = prefs.edit();
        Set<String> removedKeys = new HashSet<>();
        for (String key : keys) {
            if (isAccountDataKey(key)) {
                editor.remove(key);
                removedKeys.add(key);
            }
        }
        if (removedKeys.isEmpty()) return true;

        // Klíč nemažeme, dokud Android nepotvrdí zápis odstranění. Jinak by
        // při pádu procesu mohly na disku zůstat ciphertexty bez dostupného klíče.
        if (editor.commit()) return true;

        // commit() může změnit paměťovou kopii i při chybě zápisu na disk.
        // V takovém případě obnovíme původní hodnoty a ponecháme oba klíče.
        SharedPreferences.Editor rollback = prefs.edit();
        for (String key : removedKeys) {
            Object value = snapshot.get(key);
            if (value instanceof String) rollback.putString(key, (String) value);
            else if (value instanceof Boolean) rollback.putBoolean(key, (Boolean) value);
            else if (value instanceof Integer) rollback.putInt(key, (Integer) value);
            else if (value instanceof Long) rollback.putLong(key, (Long) value);
            else if (value instanceof Float) rollback.putFloat(key, (Float) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> stringSet = (Set<String>) value;
                rollback.putStringSet(key, stringSet);
            }
        }
        rollback.commit();
        return false;
    }

    /** Zneplatní šifrovací klíč daného účtu (souboru) po odhlášení; ostatní účty se nemění. */
    static void deleteKey(SharedPreferences prefs) {
        deleteKeyAlias(spec(prefs).keyAlias);
    }

    /** Odstraní klíč Android Keystore s daným aliasem (data nebo obnovovací token účtu). */
    static void deleteKeyAlias(String alias) {
        if (alias == null || alias.isEmpty()) return;
        synchronized (KEY_LOCK) {
            try {
                KeyStore store = KeyStore.getInstance("AndroidKeyStore");
                store.load(null);
                if (store.containsAlias(alias)) store.deleteEntry(alias);
            } catch (Exception e) {
                Log.w(TAG, "Šifrovací klíč lokálních dat se nepodařilo odstranit.", e);
            }
        }
    }

    private static boolean isAccountDataKey(String key) {
        return "refresh_token".equals(key)
                || "username".equals(key)
                || "user_profile_cache".equals(key)
                || "marks_cache".equals(key)
                || "local_marks".equals(key)
                || "received_messages_html_cache".equals(key)
                || "notifications_enabled".equals(key)
                || key.startsWith("apology_parent_signature_")
                || key.startsWith("timetable_cache_")
                || key.startsWith("timetable_attendance_")
                || key.startsWith("absence_prediction_")
                || key.startsWith("notif_known_")
                || "notif_news_widget".equals(key)
                || key.startsWith("notif_baseline_")
                || key.startsWith("notif_last_");
    }

    private static String encrypt(Spec spec, String preferenceKey, String value)
            throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        // Android Keystore vytvoří nový náhodný IV pro každou hodnotu.
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(spec.keyAlias));
        cipher.updateAAD(aad(spec, preferenceKey));
        byte[] ciphertext = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
        byte[] iv = cipher.getIV();
        if (iv == null || iv.length != IV_LENGTH) {
            throw new SecurityException("Android Keystore vrátil neplatný IV.");
        }
        byte[] payload = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, payload, 0, iv.length);
        System.arraycopy(ciphertext, 0, payload, iv.length, ciphertext.length);
        return Base64.encodeToString(payload, Base64.NO_WRAP);
    }

    private static String decrypt(Spec spec, String preferenceKey, String encoded)
            throws Exception {
        byte[] payload = Base64.decode(encoded, Base64.NO_WRAP);
        if (payload.length < IV_LENGTH + 16) {
            throw new SecurityException("Neplatná délka zašifrované hodnoty.");
        }
        byte[] iv = Arrays.copyOfRange(payload, 0, IV_LENGTH);
        byte[] ciphertext = Arrays.copyOfRange(payload, IV_LENGTH, payload.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getExistingKey(spec.keyAlias), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
        cipher.updateAAD(aad(spec, preferenceKey));
        return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
    }

    private static byte[] aad(Spec spec, String preferenceKey) {
        return (spec.prefsName + ":" + preferenceKey).getBytes(StandardCharsets.UTF_8);
    }

    /** Existující klíč s daným aliasem; nikdy ho nevytváří (chybějící klíč = nečitelná data). */
    static SecretKey getExistingKey(String alias) throws Exception {
        synchronized (KEY_LOCK) {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            java.security.Key existing = store.getKey(alias, null);
            if (existing instanceof SecretKey) return (SecretKey) existing;
            throw new SecurityException("Šifrovací klíč lokálních dat není dostupný.");
        }
    }

    /** Klíč AES-256-GCM v Android Keystore s daným aliasem; vytvoří ho, pokud chybí. */
    static SecretKey getOrCreateKey(String alias) throws Exception {
        synchronized (KEY_LOCK) {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            java.security.Key existing = store.getKey(alias, null);
            if (existing instanceof SecretKey) return (SecretKey) existing;

            KeyGenerator generator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build());
            return generator.generateKey();
        }
    }
}
