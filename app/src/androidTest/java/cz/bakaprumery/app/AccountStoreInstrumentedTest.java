package cz.bakaprumery.app;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

/**
 * Ověřuje skutečné šifrování v Android Keystore, migraci z verze 1.0.1 a izolaci účtů.
 * Běží na zařízení/emulátoru (connectedAndroidTest). Před i po testu maže testovací data.
 */
@RunWith(AndroidJUnit4.class)
public class AccountStoreInstrumentedTest {
    private static final String SERVER_A = "https://bakalari.skola-a.example";
    private static final String SERVER_B = "https://bakalari.skola-b.example";
    private Context context;

    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        wipe();
    }

    @After public void tearDown() { wipe(); }

    private void wipe() {
        for (String name : new String[]{"mz_accounts", AccountRegistry.LEGACY_PREFS, AccountRegistry.DEMO_PREFS}) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit();
        }
        for (String user : new String[]{"jan", "eva"}) {
            for (String server : new String[]{SERVER_A, SERVER_B}) {
                String id = AccountRegistry.accountId(server, user);
                context.getSharedPreferences("mz_acc_" + id, Context.MODE_PRIVATE).edit().clear().commit();
                SecurePreferences.deleteKeyAlias("MojeZnamkyData_" + id);
                SecurePreferences.deleteKeyAlias("MojeZnamkyToken_" + id);
            }
        }
        SecurePreferences.deleteKeyAlias(AccountRegistry.LEGACY_DATA_ALIAS);
        SecurePreferences.deleteKeyAlias(AccountRegistry.LEGACY_TOKEN_ALIAS);
        SecurePreferences.deleteKeyAlias("MojeZnamkyAccountsKeyV1");
        AccountStore.invalidateCache();
    }

    @Test public void updateFrom101KeepsExistingLogin() throws Exception {
        // Stav po verzi 1.0.1: jediný soubor baka_preferences s tokenem a šifrovanými daty.
        SharedPreferences legacy = AccountStore.legacyPrefs(context);
        legacy.edit().putString(AccountStore.SERVER_KEY, SERVER_A).commit();
        assertTrue(SecurePreferences.putString(context, legacy, AccountStore.USER_KEY, "jan"));
        assertTrue(SecurePreferences.putString(context, legacy, "marks_cache", "{\"Subjects\":[]}"));
        AccountStore.writeToken(legacy, AccountRegistry.LEGACY_TOKEN_ALIAS, "refresh-1");

        AccountStore.ensureMigrated(context);
        AccountRegistry.Account active = AccountStore.active(context);
        assertNotNull(active);
        assertTrue(active.usesLegacyStorage());
        assertEquals("jan", active.username);
        SharedPreferences prefs = AccountStore.prefs(context, active);
        assertEquals("refresh-1", AccountStore.readToken(prefs, active.tokenKeyAlias));
        assertEquals("{\"Subjects\":[]}", SecurePreferences.getString(context, prefs, "marks_cache", null));
    }

    @Test public void freshInstallHasNoAccount() {
        AccountStore.ensureMigrated(context);
        assertNull(AccountStore.active(context));
    }

    @Test public void twoAccountsAreCryptographicallyIsolated() throws Exception {
        AccountRegistry registry = AccountStore.load(context);
        AccountRegistry.Account a = registry.upsert(SERVER_A, "jan", "A", false, 1L);
        AccountRegistry.Account b = registry.upsert(SERVER_B, "eva", "B", false, 2L);
        registry.setActive(a.id);
        assertTrue(AccountStore.save(context, registry));

        SharedPreferences prefsA = AccountStore.prefs(context, a);
        SharedPreferences prefsB = AccountStore.prefs(context, b);
        assertNotSame(prefsA, prefsB);
        assertTrue(SecurePreferences.putString(context, prefsA, "marks_cache", "známky A"));
        assertTrue(SecurePreferences.putString(context, prefsB, "marks_cache", "známky B"));
        AccountStore.writeToken(prefsA, a.tokenKeyAlias, "token-A");
        AccountStore.writeToken(prefsB, b.tokenKeyAlias, "token-B");

        assertEquals("známky A", SecurePreferences.getString(context, prefsA, "marks_cache", null));
        assertEquals("známky B", SecurePreferences.getString(context, prefsB, "marks_cache", null));
        assertEquals("token-A", AccountStore.readToken(prefsA, a.tokenKeyAlias));
        assertEquals("token-B", AccountStore.readToken(prefsB, b.tokenKeyAlias));

        // Zašifrovaná data účtu A nejde přečíst v úložišti účtu B (jiný klíč i AAD).
        prefsB.edit().putString("marks_cache", prefsA.getString("marks_cache", null)).commit();
        assertNull(SecurePreferences.getString(context, prefsB, "marks_cache", null));
        assertNull(AccountStore.readToken(prefsA, b.tokenKeyAlias));
    }

    @Test public void removingOneAccountKeepsTheOtherReadable() throws Exception {
        AccountRegistry registry = AccountStore.load(context);
        AccountRegistry.Account a = registry.upsert(SERVER_A, "jan", "A", false, 1L);
        AccountRegistry.Account b = registry.upsert(SERVER_B, "eva", "B", false, 2L);
        registry.setActive(a.id);
        AccountStore.save(context, registry);
        SharedPreferences prefsA = AccountStore.prefs(context, a);
        SharedPreferences prefsB = AccountStore.prefs(context, b);
        SecurePreferences.putString(context, prefsA, "marks_cache", "A");
        SecurePreferences.putString(context, prefsB, "marks_cache", "B");
        AccountStore.writeToken(prefsB, b.tokenKeyAlias, "token-B");

        assertTrue(SecurePreferences.clearAccountData(prefsA));
        SecurePreferences.deleteKey(prefsA);
        SecurePreferences.deleteKeyAlias(a.tokenKeyAlias);
        registry = AccountStore.load(context);
        assertEquals(b.id, registry.remove(a.id));
        AccountStore.save(context, registry);

        assertEquals("B", SecurePreferences.getString(context, prefsB, "marks_cache", null));
        assertEquals("token-B", AccountStore.readToken(prefsB, b.tokenKeyAlias));
        assertEquals(b.id, AccountStore.active(context).id);
    }

    @Test public void activeAccountSurvivesRestart() throws Exception {
        AccountRegistry registry = AccountStore.load(context);
        AccountRegistry.Account b = registry.upsert(SERVER_B, "eva", "B", false, 1L);
        registry.setActive(b.id);
        AccountStore.save(context, registry);

        AccountStore.invalidateCache(); // jako nový proces po restartu
        assertEquals(b.id, AccountStore.active(context).id);

        registry = AccountStore.load(context);
        registry.setActive(AccountRegistry.DEMO_ID);
        AccountStore.save(context, registry);
        AccountStore.invalidateCache();
        assertTrue(AccountStore.active(context).isDemo());
    }

    @Test public void accountListIsEncryptedAtRest() throws Exception {
        AccountRegistry registry = AccountStore.load(context);
        registry.upsert(SERVER_A, "jan", "A", false, 1L);
        AccountStore.save(context, registry);
        String raw = context.getSharedPreferences("mz_accounts", Context.MODE_PRIVATE)
                .getString("registry_v1", "");
        assertTrue(raw.startsWith("enc:v1:"));
        assertFalse(raw.contains("jan"));
        assertFalse(raw.contains("skola-a"));
    }

    @Test public void invalidSessionIsRecognized() {
        assertTrue(AccountStore.isInvalidSessionError(new Exception("HTTP 400")));
        assertTrue(AccountStore.isInvalidSessionError(new Exception("HTTP 401")));
        assertFalse(AccountStore.isInvalidSessionError(new Exception("HTTP 500")));
        assertFalse(AccountStore.isInvalidSessionError(new java.io.IOException("timeout")));
    }
}
