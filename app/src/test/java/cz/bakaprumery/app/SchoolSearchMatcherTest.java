package cz.bakaprumery.app;

import org.junit.Test;
import static org.junit.Assert.*;

public class SchoolSearchMatcherTest {
    @Test public void matchesPanskaWithoutDiacritics() {
        assertTrue(SchoolSearchMatcher.matches(
                "Střední průmyslová škola sdělovací techniky Panská", "panska"));
    }

    @Test public void matchesMasnaWithoutDiacritics() {
        assertTrue(SchoolSearchMatcher.matches(
                "Střední škola gastronomie a hotelnictví, Praha 1, Masná", "masna"));
    }

    @Test public void matchesSeveralSeparateFragments() {
        assertTrue(SchoolSearchMatcher.matches(
                "Střední průmyslová škola sdělovací techniky Panská", "prumyslova panska"));
    }

    @Test public void ignoresPunctuationBetweenSearchTerms() {
        assertTrue(SchoolSearchMatcher.matches(
                "Střední průmyslová škola sdělovací techniky Panská", "SPŠ, Panská"));
    }

    @Test public void matchesCommonAcronym() {
        assertTrue(SchoolSearchMatcher.matches("Základní škola Praha 2, Londýnská", "ZŠ Londýnská"));
    }

    @Test public void rejectsAcronymOfNonAdjacentWords() {
        assertFalse(SchoolSearchMatcher.matches("Základní škola Praha 2, Londýnská", "ZL"));
    }

    @Test public void rejectsWhenOneFragmentIsMissing() {
        assertFalse(SchoolSearchMatcher.matches(
                "Střední průmyslová škola sdělovací techniky Panská", "panska masna"));
    }

    @Test public void rejectsEmptyQuery() {
        assertFalse(SchoolSearchMatcher.matches("Gymnázium", "  "));
    }
}
