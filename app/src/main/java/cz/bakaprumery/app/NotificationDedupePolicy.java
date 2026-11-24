package cz.bakaprumery.app;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/** Pure helper for notification history; new IDs are committed only after delivery succeeds. */
final class NotificationDedupePolicy {
    private NotificationDedupePolicy() { }

    static boolean isNew(boolean baselineInitialized, Set<String> known, String key) {
        return baselineInitialized && key != null && !key.isEmpty() && !known.contains(key);
    }

    static LinkedHashSet<String> mergeDelivered(Collection<String> previouslyKnown,
                                                 Collection<String> delivered, int limit) {
        LinkedHashSet<String> merged = new LinkedHashSet<>();
        if (previouslyKnown != null) merged.addAll(previouslyKnown);
        if (delivered != null) merged.addAll(delivered);
        int safeLimit = Math.max(1, limit);
        while (merged.size() > safeLimit) {
            merged.remove(merged.iterator().next());
        }
        return merged;
    }
}
