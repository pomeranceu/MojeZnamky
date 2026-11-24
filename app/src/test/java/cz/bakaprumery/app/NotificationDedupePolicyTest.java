package cz.bakaprumery.app;

import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public class NotificationDedupePolicyTest {
    @Test
    public void firstBaselineDoesNotProduceNotifications() {
        Set<String> known = new LinkedHashSet<>();
        assertFalse(NotificationDedupePolicy.isNew(false, known, "item-1"));
        assertTrue(known.isEmpty());
    }

    @Test
    public void undeliveredItemRemainsNewUntilExplicitlyCommitted() {
        Set<String> known = new LinkedHashSet<>(Arrays.asList("old-item"));
        assertTrue(NotificationDedupePolicy.isNew(true, known, "new-item"));
        // Detection is read-only; a failed notification must not consume the ID.
        assertFalse(known.contains("new-item"));
        assertTrue(NotificationDedupePolicy.isNew(true, known, "new-item"));
    }

    @Test
    public void committedItemStopsBeingNew() {
        Set<String> known = new LinkedHashSet<>(Arrays.asList("old-item"));
        List<String> delivered = Arrays.asList("new-item");
        LinkedHashSet<String> updated = NotificationDedupePolicy.mergeDelivered(known, delivered, 2500);
        assertTrue(updated.contains("new-item"));
        assertFalse(NotificationDedupePolicy.isNew(true, updated, "new-item"));
    }

    @Test
    public void historyIsBoundedAndKeepsNewestDeliveredIds() {
        Set<String> previous = new LinkedHashSet<>(Arrays.asList("a", "b", "c"));
        List<String> delivered = Arrays.asList("d", "e");
        LinkedHashSet<String> updated = NotificationDedupePolicy.mergeDelivered(previous, delivered, 4);
        assertEquals(4, updated.size());
        assertFalse(updated.contains("a"));
        assertTrue(updated.contains("e"));
    }
}
