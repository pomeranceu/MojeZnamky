package cz.bakaprumery.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Čistá logika seznamu účtů (bez Androidu), aby šla ověřit unit testy.
 *
 * Každý účet má:
 *  - stabilní identifikátor odvozený ze školního serveru a uživatelského jména,
 *  - vlastní soubor SharedPreferences (izolace cache, známek, rozvrhu, zpráv, nastavení),
 *  - vlastní klíč Android Keystore pro šifrovaná data a vlastní klíč pro obnovovací token.
 *
 * Účet přihlášený ve verzi 1.0.1 a starší si ponechá původní soubor „baka_preferences“
 * a původní aliasy klíčů – po aktualizaci se nic nekopíruje a uživatel zůstane přihlášený.
 */
final class AccountRegistry {
    static final String DEMO_ID = "demo";
    static final String LEGACY_PREFS = "baka_preferences";
    static final String LEGACY_DATA_ALIAS = "BakaPrumerySecureDataKeyV1";
    static final String LEGACY_TOKEN_ALIAS = "BakaPrumeryKey";
    static final String DEMO_PREFS = "mz_demo";
    static final String DEMO_DATA_ALIAS = "MojeZnamkyData_demo";
    private static final String ACCOUNT_PREFS_PREFIX = "mz_acc_";
    private static final String DATA_ALIAS_PREFIX = "MojeZnamkyData_";
    private static final String TOKEN_ALIAS_PREFIX = "MojeZnamkyToken_";

    static final class Account {
        final String id;
        final String prefsName;
        final String dataKeyAlias;
        final String tokenKeyAlias;
        final long addedAt;
        String server;
        String username;
        String schoolName;

        Account(String id, String server, String username, String schoolName,
                String prefsName, String dataKeyAlias, String tokenKeyAlias, long addedAt) {
            this.id = id;
            this.server = server == null ? "" : server;
            this.username = username == null ? "" : username;
            this.schoolName = schoolName == null ? "" : schoolName;
            this.prefsName = prefsName;
            this.dataKeyAlias = dataKeyAlias;
            this.tokenKeyAlias = tokenKeyAlias;
            this.addedAt = addedAt;
        }

        boolean isDemo() { return DEMO_ID.equals(id); }

        boolean usesLegacyStorage() { return LEGACY_PREFS.equals(prefsName); }

        JSONObject toJson() throws JSONException {
            return new JSONObject()
                    .put("id", id)
                    .put("server", server)
                    .put("username", username)
                    .put("school", schoolName)
                    .put("prefs", prefsName)
                    .put("dataAlias", dataKeyAlias)
                    .put("tokenAlias", tokenKeyAlias)
                    .put("addedAt", addedAt);
        }

        static Account fromJson(JSONObject o) {
            String id = o.optString("id", "");
            String prefs = o.optString("prefs", "");
            if (id.isEmpty() || prefs.isEmpty() || DEMO_ID.equals(id)) return null;
            return new Account(id, o.optString("server", ""), o.optString("username", ""),
                    o.optString("school", ""), prefs,
                    o.optString("dataAlias", DATA_ALIAS_PREFIX + id),
                    o.optString("tokenAlias", TOKEN_ALIAS_PREFIX + id),
                    o.optLong("addedAt", 0L));
        }
    }

    private final List<Account> accounts = new ArrayList<>();
    private String activeId = "";

    /** Speciální položka demonstračního režimu – nikdy se neukládá do seznamu účtů. */
    static Account demo() {
        return new Account(DEMO_ID, DemoBackend.SERVER, "demo", "Ukázková škola (DEMO)",
                DEMO_PREFS, DEMO_DATA_ALIAS, "", 0L);
    }

    /** Server bez koncového lomítka a s malými písmeny v názvu hostitele i schématu. */
    static String normalizeServer(String server) {
        String value = server == null ? "" : server.trim();
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        int schemeEnd = value.indexOf("://");
        if (schemeEnd < 0) return value.toLowerCase(Locale.ROOT);
        int pathStart = value.indexOf('/', schemeEnd + 3);
        String origin = pathStart < 0 ? value : value.substring(0, pathStart);
        String path = pathStart < 0 ? "" : value.substring(pathStart);
        return origin.toLowerCase(Locale.ROOT) + path;
    }

    /** Stabilní identifikátor účtu: SHA-256 ze serveru a uživatelského jména (bez rozlišení velikosti). */
    static String accountId(String server, String username) {
        String material = normalizeServer(server) + "\n"
                + (username == null ? "" : username.trim().toLowerCase(Locale.ROOT));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(material.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder("a");
            for (int i = 0; i < 10; i++) hex.append(String.format(Locale.ROOT, "%02x", digest[i]));
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 není dostupné.", e);
        }
    }

    List<Account> accounts() { return Collections.unmodifiableList(accounts); }

    String activeId() { return activeId; }

    boolean isEmpty() { return accounts.isEmpty(); }

    Account find(String id) {
        if (id == null) return null;
        if (DEMO_ID.equals(id)) return demo();
        for (Account account : accounts) if (account.id.equals(id)) return account;
        return null;
    }

    /** Aktivní účet; demo režim vrátí speciální položku, žádný účet vrátí null. */
    Account active() { return find(activeId); }

    void setActive(String id) {
        if (DEMO_ID.equals(id) || find(id) != null) activeId = id;
    }

    /** Žádný aktivní účet – aplikace zobrazí přihlášení (s nabídkou demo režimu). */
    void clearActive() { activeId = ""; }

    /**
     * Nové spuštění aplikace demo nepřebírá: místo dema se otevře první skutečný účet,
     * a když žádný není, přihlášení (kde lze demo znovu zvolit). Vrací true, pokud se
     * aktivní účet změnil a je potřeba ho uložit.
     */
    boolean leaveDemoOnLaunch() {
        if (!DEMO_ID.equals(activeId)) return false;
        activeId = accounts.isEmpty() ? "" : accounts.get(0).id;
        return true;
    }

    boolean isLegacyStorageClaimed() {
        for (Account account : accounts) if (account.usesLegacyStorage()) return true;
        return false;
    }

    /** Převezme účet přihlášený ve starší verzi (původní soubor i klíče). */
    Account adoptLegacy(String server, String username, String schoolName, long now) {
        String id = accountId(server, username == null || username.trim().isEmpty()
                ? "legacy" : username);
        Account existing = find(id);
        if (existing != null) return existing;
        Account legacy = new Account(id, normalizeServer(server), username, schoolName,
                LEGACY_PREFS, LEGACY_DATA_ALIAS, LEGACY_TOKEN_ALIAS, now);
        accounts.add(0, legacy);
        if (activeId.isEmpty()) activeId = id;
        return legacy;
    }

    /**
     * Najde existující účet (stejný server + jméno), nebo založí nový. Nový účet nikdy
     * nepřepíše jiný: dostane vlastní soubor a klíče. Volný původní soubor „baka_preferences“
     * (bez přihlášení, např. po odhlášení) se použije znovu, aby zůstalo nastavení vzhledu.
     */
    Account upsert(String server, String username, String schoolName,
                   boolean legacyStorageFree, long now) {
        String normalized = normalizeServer(server);
        String id = accountId(normalized, username);
        Account existing = find(id);
        if (existing == null) {
            // Účet převzatý ze starší verze bez čitelného jména: stejný server = stejný účet.
            for (Account account : accounts) {
                if (account.usesLegacyStorage() && account.username.isEmpty()
                        && account.server.equals(normalized)) {
                    existing = account;
                    break;
                }
            }
        }
        if (existing != null) {
            existing.server = normalized;
            if (username != null && !username.trim().isEmpty()) existing.username = username.trim();
            if (schoolName != null && !schoolName.trim().isEmpty()) existing.schoolName = schoolName.trim();
            return existing;
        }

        Account created;
        if (legacyStorageFree && !isLegacyStorageClaimed()) {
            created = new Account(id, normalized, username, schoolName,
                    LEGACY_PREFS, LEGACY_DATA_ALIAS, LEGACY_TOKEN_ALIAS, now);
        } else {
            created = new Account(id, normalized, username, schoolName,
                    ACCOUNT_PREFS_PREFIX + id, DATA_ALIAS_PREFIX + id, TOKEN_ALIAS_PREFIX + id, now);
        }
        accounts.add(created);
        return created;
    }

    /**
     * Odebere účet ze seznamu. Pokud byl aktivní, aktivuje první zbývající účet,
     * a když žádný nezbývá, demonstrační režim. Vrací nově aktivní identifikátor.
     */
    String remove(String id) {
        Account target = null;
        for (Account account : accounts) if (account.id.equals(id)) target = account;
        if (target == null) return activeId;
        accounts.remove(target);
        if (id.equals(activeId)) {
            activeId = accounts.isEmpty() ? DEMO_ID : accounts.get(0).id;
        }
        return activeId;
    }

    String toJson() throws JSONException {
        JSONArray list = new JSONArray();
        for (Account account : accounts) list.put(account.toJson());
        return new JSONObject().put("version", 1).put("active", activeId).put("accounts", list).toString();
    }

    static AccountRegistry fromJson(String json) {
        AccountRegistry registry = new AccountRegistry();
        if (json == null || json.trim().isEmpty()) return registry;
        try {
            JSONObject root = new JSONObject(json);
            JSONArray list = root.optJSONArray("accounts");
            if (list != null) {
                for (int i = 0; i < list.length(); i++) {
                    JSONObject item = list.optJSONObject(i);
                    Account account = item == null ? null : Account.fromJson(item);
                    if (account != null && registry.find(account.id) == null) registry.accounts.add(account);
                }
            }
            registry.setActive(root.optString("active", ""));
        } catch (JSONException ignored) {
            // Poškozený záznam: vrátíme prázdný seznam, ale data účtů na disku zůstanou.
        }
        return registry;
    }
}
