package cz.bakaprumery.app;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

public class AccountRegistryTest {
    private static final String SERVER_A = "https://bakalari.skola-a.example";
    private static final String SERVER_B = "https://bakalari.skola-b.example";

    @Test public void accountIdIsStableAndIgnoresCaseAndTrailingSlash() {
        String id = AccountRegistry.accountId(SERVER_A, "Novak123");
        assertEquals(id, AccountRegistry.accountId(SERVER_A.toUpperCase() + "/", " novak123 "));
        assertTrue(id.matches("a[0-9a-f]{20}"));
    }

    @Test public void accountIdDiffersByServerAndUser() {
        Set<String> ids = new HashSet<>();
        ids.add(AccountRegistry.accountId(SERVER_A, "jan"));
        ids.add(AccountRegistry.accountId(SERVER_A, "eva"));
        ids.add(AccountRegistry.accountId(SERVER_B, "jan"));
        assertEquals(3, ids.size());
    }

    @Test public void firstAccountOnFreshInstallReusesFreeLegacyFile() {
        AccountRegistry r = new AccountRegistry();
        AccountRegistry.Account first = r.upsert(SERVER_A, "jan", "Škola A", true, 1L);
        assertEquals(AccountRegistry.LEGACY_PREFS, first.prefsName);
        assertEquals(AccountRegistry.LEGACY_TOKEN_ALIAS, first.tokenKeyAlias);
    }

    @Test public void secondAccountGetsOwnStorageAndKeys() {
        AccountRegistry r = new AccountRegistry();
        AccountRegistry.Account first = r.upsert(SERVER_A, "jan", "Škola A", true, 1L);
        AccountRegistry.Account second = r.upsert(SERVER_B, "eva", "Škola B", true, 2L);
        assertNotEquals(first.id, second.id);
        assertNotEquals(first.prefsName, second.prefsName);
        assertNotEquals(first.dataKeyAlias, second.dataKeyAlias);
        assertNotEquals(first.tokenKeyAlias, second.tokenKeyAlias);
        assertEquals(2, r.accounts().size());
    }

    @Test public void sameAccountAgainDoesNotDuplicateOrOverwriteOthers() {
        AccountRegistry r = new AccountRegistry();
        AccountRegistry.Account a = r.upsert(SERVER_A, "jan", "Škola A", false, 1L);
        r.upsert(SERVER_B, "eva", "Škola B", false, 2L);
        AccountRegistry.Account again = r.upsert(SERVER_A + "/", "JAN", "Škola A – nový název", false, 3L);
        assertSame(a, again);
        assertEquals("Škola A – nový název", again.schoolName);
        assertEquals(2, r.accounts().size());
    }

    @Test public void legacyFileIsNotReusedWhenNotFree() {
        AccountRegistry r = new AccountRegistry();
        AccountRegistry.Account a = r.upsert(SERVER_A, "jan", "", false, 1L);
        assertNotEquals(AccountRegistry.LEGACY_PREFS, a.prefsName);
    }

    @Test public void migrationAdoptsLegacyAccountAsActive() {
        AccountRegistry r = new AccountRegistry();
        AccountRegistry.Account legacy = r.adoptLegacy(SERVER_A, "jan", "Škola A", 1L);
        assertEquals(AccountRegistry.LEGACY_PREFS, legacy.prefsName);
        assertEquals(AccountRegistry.LEGACY_DATA_ALIAS, legacy.dataKeyAlias);
        assertEquals(AccountRegistry.LEGACY_TOKEN_ALIAS, legacy.tokenKeyAlias);
        assertEquals(legacy.id, r.activeId());
        // Nové přihlášení stejného uživatele najde stejný účet.
        assertSame(legacy, r.upsert(SERVER_A, "jan", "", true, 2L));
    }

    @Test public void migrationWithoutReadableUsernameMatchesSameServerLater() {
        AccountRegistry r = new AccountRegistry();
        AccountRegistry.Account legacy = r.adoptLegacy(SERVER_A, "", "", 1L);
        AccountRegistry.Account login = r.upsert(SERVER_A, "jan", "Škola A", false, 2L);
        assertSame(legacy, login);
        assertEquals("jan", login.username);
        assertEquals(1, r.accounts().size());
    }

    @Test public void removingActiveAccountSwitchesToRemainingAccount() {
        AccountRegistry r = new AccountRegistry();
        AccountRegistry.Account a = r.upsert(SERVER_A, "jan", "", true, 1L);
        AccountRegistry.Account b = r.upsert(SERVER_B, "eva", "", true, 2L);
        r.setActive(a.id);
        assertEquals(b.id, r.remove(a.id));
        assertNull(r.find(a.id));
        assertNotNull(r.find(b.id));
    }

    @Test public void removingInactiveAccountKeepsActive() {
        AccountRegistry r = new AccountRegistry();
        AccountRegistry.Account a = r.upsert(SERVER_A, "jan", "", true, 1L);
        AccountRegistry.Account b = r.upsert(SERVER_B, "eva", "", true, 2L);
        r.setActive(a.id);
        assertEquals(a.id, r.remove(b.id));
    }

    @Test public void removingLastAccountSwitchesToDemo() {
        AccountRegistry r = new AccountRegistry();
        AccountRegistry.Account a = r.upsert(SERVER_A, "jan", "", true, 1L);
        r.setActive(a.id);
        assertEquals(AccountRegistry.DEMO_ID, r.remove(a.id));
        assertTrue(r.active().isDemo());
    }

    @Test public void demoIsSpecialAndNeverStored() throws Exception {
        AccountRegistry r = new AccountRegistry();
        r.upsert(SERVER_A, "jan", "", true, 1L);
        r.setActive(AccountRegistry.DEMO_ID);
        AccountRegistry.Account demo = r.active();
        assertTrue(demo.isDemo());
        assertEquals(AccountRegistry.DEMO_PREFS, demo.prefsName);
        assertFalse(r.toJson().contains("\"id\":\"demo\""));
        // Demo nesdílí úložiště ani klíče se skutečnými účty.
        for (AccountRegistry.Account account : r.accounts()) {
            assertNotEquals(demo.prefsName, account.prefsName);
            assertNotEquals(demo.dataKeyAlias, account.dataKeyAlias);
        }
    }

    @Test public void serializationRoundTripPreservesAccountsAndActive() throws Exception {
        AccountRegistry r = new AccountRegistry();
        AccountRegistry.Account a = r.adoptLegacy(SERVER_A, "jan", "Škola A", 1L);
        AccountRegistry.Account b = r.upsert(SERVER_B, "eva", "Škola B", false, 2L);
        r.setActive(b.id);

        AccountRegistry copy = AccountRegistry.fromJson(r.toJson());
        assertEquals(2, copy.accounts().size());
        assertEquals(b.id, copy.activeId());
        assertEquals(a.prefsName, copy.find(a.id).prefsName);
        assertEquals(b.tokenKeyAlias, copy.find(b.id).tokenKeyAlias);
        assertEquals("Škola B", copy.find(b.id).schoolName);
    }

    @Test public void corruptedJsonGivesEmptyRegistry() {
        assertTrue(AccountRegistry.fromJson("{nonsense").isEmpty());
        assertNull(AccountRegistry.fromJson(null).active());
    }

    @Test public void launchWithDemoAndNoAccountShowsLogin() {
        AccountRegistry r = new AccountRegistry();
        r.setActive(AccountRegistry.DEMO_ID);
        assertTrue(r.leaveDemoOnLaunch());
        assertNull(r.active());
    }

    @Test public void launchWithDemoAndRealAccountOpensRealAccount() {
        AccountRegistry r = new AccountRegistry();
        AccountRegistry.Account a = r.upsert(SERVER_A, "jan", "", true, 1L);
        r.setActive(AccountRegistry.DEMO_ID);
        assertTrue(r.leaveDemoOnLaunch());
        assertEquals(a.id, r.activeId());
    }

    @Test public void launchWithRealAccountKeepsIt() {
        AccountRegistry r = new AccountRegistry();
        r.upsert(SERVER_A, "jan", "", true, 1L);
        AccountRegistry.Account b = r.upsert(SERVER_B, "eva", "", true, 2L);
        r.setActive(b.id);
        assertFalse(r.leaveDemoOnLaunch());
        assertEquals(b.id, r.activeId());
    }

    @Test public void setActiveIgnoresUnknownId() {
        AccountRegistry r = new AccountRegistry();
        AccountRegistry.Account a = r.upsert(SERVER_A, "jan", "", true, 1L);
        r.setActive(a.id);
        r.setActive("neexistuje");
        assertEquals(a.id, r.activeId());
    }
}
