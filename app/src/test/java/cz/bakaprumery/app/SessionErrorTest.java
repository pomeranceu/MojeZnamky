package cz.bakaprumery.app;

import org.junit.Test;

import static org.junit.Assert.*;

/** Neplatná/vypršelá relace: server odmítne obnovovací token kódem 400 nebo 401. */
public class SessionErrorTest {
    @Test public void rejectedRefreshTokenMeansExpiredSession() {
        assertTrue(AccountStore.isInvalidSessionError(new Exception("HTTP 400")));
        assertTrue(AccountStore.isInvalidSessionError(new Exception("HTTP 401")));
    }

    @Test public void networkAndServerErrorsDoNotLogOut() {
        assertFalse(AccountStore.isInvalidSessionError(new Exception("HTTP 500")));
        assertFalse(AccountStore.isInvalidSessionError(new Exception("HTTP 503")));
        assertFalse(AccountStore.isInvalidSessionError(new java.net.SocketTimeoutException("timeout")));
        assertFalse(AccountStore.isInvalidSessionError(new Exception((String) null)));
        assertFalse(AccountStore.isInvalidSessionError(null));
    }
}
