package cz.bakaprumery.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import android.util.Log;

import java.nio.charset.StandardCharsets;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Trvalé uložení seznamu účtů a přístup k izolovanému úložišti aktivního účtu.
 *
 * Seznam účtů (servery a uživatelská jména) je šifrovaný vlastním klíčem Android Keystore.
 * Hesla se nikdy neukládají; každý účet má jen svůj zašifrovaný obnovovací token.
 * Používá ho aktivita i služba na pozadí – obě tak pracují vždy s aktivním účtem.
 */
final class AccountStore {
    private static final String TAG = "AccountStore";
    static final String DEFAULT_SERVER = "https://znamky.panska.cz";
    static final String TOKEN_KEY = "refresh_token";
    static final String SERVER_KEY = "server_url";
    static final String SCHOOL_NAME_KEY = "school_display_name";
    static final String USER_KEY = "username";
    /** Příznak, že obnovovací token účtu přestal platit (nutné nové přihlášení). */
    static final String SESSION_INVALID_KEY = "session_invalid";

    private static final String REGISTRY_PREFS = "mz_accounts";
    private static final String REGISTRY_KEY = "registry_v1";
    private static final String MIGRATED_KEY = "migrated_v1";
    private static final String REGISTRY_ALIAS = "MojeZnamkyAccountsKeyV1";
    private static final Object LOCK = new Object();
    private static AccountRegistry cached;

    private AccountStore() { }

    // ---------------------------------------------------------------- seznam účtů

    private static SharedPreferences registryPrefs(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(REGISTRY_PREFS, Context.MODE_PRIVATE);
        SecurePreferences.register(prefs, REGISTRY_PREFS, REGISTRY_ALIAS);
        return prefs;
    }

    /** Kopie seznamu účtů; změny je nutné uložit přes {@link #save}. */
    static AccountRegistry load(Context context) {
        synchronized (LOCK) {
            ensureMigratedLocked(context);
            if (cached == null) {
                cached = AccountRegistry.fromJson(SecurePreferences.getString(
                        context, registryPrefs(context), REGISTRY_KEY, null));
            }
            return copy(cached);
        }
    }

    static boolean save(Context context, AccountRegistry registry) {
        synchronized (LOCK) {
            try {
                if (!SecurePreferences.putString(context, registryPrefs(context),
                        REGISTRY_KEY, registry.toJson())) return false;
                cached = copy(registry);
                return true;
            } catch (Exception e) {
                Log.e(TAG, "Seznam účtů se nepodařilo uložit.", e);
                return false;
            }
        }
    }

    private static AccountRegistry copy(AccountRegistry registry) {
        try {
            return AccountRegistry.fromJson(registry.toJson());
        } catch (Exception e) {
            return new AccountRegistry();
        }
    }

    /**
     * Jednorázová migrace z verze ≤ 1.0.1: přihlášený účet z „baka_preferences“ se zapíše
     * do seznamu jako aktivní a ponechá si svůj soubor i klíče. Nic se nekopíruje ani nemaže.
     */
    static void ensureMigrated(Context context) {
        synchronized (LOCK) {
            ensureMigratedLocked(context);
        }
    }

    @android.annotation.SuppressLint("ApplySharedPref") // záměrně synchronní zápis
    private static void ensureMigratedLocked(Context context) {
        SharedPreferences registryPrefs = registryPrefs(context);
        if (registryPrefs.getBoolean(MIGRATED_KEY, false)) return;

        SharedPreferences legacy = legacyPrefs(context);
        AccountRegistry registry = AccountRegistry.fromJson(
                SecurePreferences.getString(context, registryPrefs, REGISTRY_KEY, null));
        String token = legacy.getString(TOKEN_KEY, null);
        if (token != null && !token.isEmpty() && !registry.isLegacyStorageClaimed()) {
            String server = legacy.getString(SERVER_KEY, DEFAULT_SERVER);
            if (server == null || server.trim().isEmpty()) server = DEFAULT_SERVER;
            String username = SecurePreferences.getString(context, legacy, USER_KEY, "");
            AccountRegistry.Account account = registry.adoptLegacy(server, username,
                    legacy.getString(SCHOOL_NAME_KEY, ""), System.currentTimeMillis());
            registry.setActive(account.id);
            try {
                if (!SecurePreferences.putString(context, registryPrefs, REGISTRY_KEY, registry.toJson())) {
                    Log.w(TAG, "Migraci účtu zatím nelze uložit; zkusím to při dalším spuštění.");
                    return;
                }
            } catch (Exception e) {
                Log.w(TAG, "Migraci účtu zatím nelze uložit.", e);
                return;
            }
        }
        cached = registry;
        registryPrefs.edit().putBoolean(MIGRATED_KEY, true).commit();
    }

    /** Pro testy a vývoj: zapomene mezipaměť seznamu (např. po změně z jiného procesu). */
    static void invalidateCache() {
        synchronized (LOCK) {
            cached = null;
        }
    }

    // ---------------------------------------------------------------- úložiště účtu

    /** Původní soubor verze ≤ 1.0.1 – používá se také jako úložiště, když není žádný účet. */
    static SharedPreferences legacyPrefs(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(AccountRegistry.LEGACY_PREFS, Context.MODE_PRIVATE);
        SecurePreferences.register(prefs, AccountRegistry.LEGACY_PREFS, AccountRegistry.LEGACY_DATA_ALIAS);
        return prefs;
    }

    /** Izolované úložiště účtu s vlastním šifrovacím klíčem. */
    static SharedPreferences prefs(Context context, AccountRegistry.Account account) {
        if (account == null) return legacyPrefs(context);
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(account.prefsName, Context.MODE_PRIVATE);
        SecurePreferences.register(prefs, account.prefsName, account.dataKeyAlias);
        return prefs;
    }

    /** Aktivní účet (demo je speciální položka), nebo null, když žádný není. */
    static AccountRegistry.Account active(Context context) {
        return load(context).active();
    }

    static SharedPreferences activePrefs(Context context) {
        return prefs(context, active(context));
    }

    static boolean isLegacyStorageFree(Context context, AccountRegistry registry) {
        if (registry.isLegacyStorageClaimed()) return false;
        String token = legacyPrefs(context).getString(TOKEN_KEY, null);
        return token == null || token.isEmpty();
    }

    // ---------------------------------------------------------------- obnovovací token

    /** Dešifruje obnovovací token účtu; null = chybí nebo není čitelný (data se nemažou). */
    static String readToken(SharedPreferences prefs, String tokenKeyAlias) {
        String stored = prefs == null ? null : prefs.getString(TOKEN_KEY, null);
        if (stored == null || stored.isEmpty() || tokenKeyAlias == null || tokenKeyAlias.isEmpty()) {
            return null;
        }
        try {
            String[] parts = stored.split(":", 2);
            if (parts.length != 2) return null;
            byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
            byte[] bytes = Base64.decode(parts[1], Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, SecurePreferences.getExistingKey(tokenKeyAlias),
                    new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(bytes), StandardCharsets.UTF_8);
        } catch (Exception e) {
            // Ciphertext ponecháme: Keystore může být jen dočasně nedostupný.
            Log.e(TAG, "Uložené přihlášení účtu nelze dešifrovat; data ponechávám.");
            return null;
        }
    }

    /** Zašifruje a trvale uloží obnovovací token do úložiště účtu (commit). */
    static void writeToken(SharedPreferences prefs, String tokenKeyAlias, String token) throws Exception {
        if (tokenKeyAlias == null || tokenKeyAlias.isEmpty()) {
            throw new IllegalStateException("Účet nemá klíč pro uložení přihlášení.");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, SecurePreferences.getOrCreateKey(tokenKeyAlias));
        byte[] bytes = cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));
        String stored = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + ":"
                + Base64.encodeToString(bytes, Base64.NO_WRAP);
        if (!prefs.edit().putString(TOKEN_KEY, stored).remove(SESSION_INVALID_KEY).commit()) {
            throw new java.io.IOException("Uložený token se nepodařilo trvale zapsat.");
        }
    }

    /** Je odpověď serveru při obnově tokenu známkou neplatné (vypršelé/odvolané) relace? */
    static boolean isInvalidSessionError(Exception e) {
        String message = e == null ? null : e.getMessage();
        return message != null && (message.equals("HTTP 400") || message.equals("HTTP 401"));
    }
}
