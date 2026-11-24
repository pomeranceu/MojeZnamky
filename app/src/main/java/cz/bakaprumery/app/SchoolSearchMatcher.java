package cz.bakaprumery.app;

import java.text.Normalizer;
import java.util.Locale;

/** Accent-insensitive partial-name matching for the public Bakaláři school directory. */
public final class SchoolSearchMatcher {
    private SchoolSearchMatcher() { }

    public static boolean matches(String schoolName, String query) {
        if (schoolName == null || query == null) return false;
        String normalizedName = normalize(schoolName);
        String normalizedQuery = normalize(query).trim();
        if (normalizedName.isEmpty() || normalizedQuery.isEmpty()) return false;

        String initials = initials(normalizedName);
        String[] terms = normalizedQuery.split("\\s+");
        for (String term : terms) {
            if (term.isEmpty() || normalizedName.contains(term)) continue;
            // zkratky typu "SPŠ" / "ZŠ" = počáteční písmena po sobě jdoucích slov názvu
            if (term.length() >= 2 && initials.contains(term)) continue;
            return false;
        }
        return true;
    }

    private static String initials(String normalizedName) {
        StringBuilder sb = new StringBuilder();
        for (String word : normalizedName.split(" ")) {
            if (!word.isEmpty()) sb.append(word.charAt(0));
        }
        return sb.toString();
    }

    public static String normalize(String value) {
        if (value == null) return "";
        String decomposed = Normalizer.normalize(value, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .trim()
                .replaceAll("\\s+", " ");
    }
}
