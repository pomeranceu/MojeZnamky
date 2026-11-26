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

    @Test public void rejectsAcronymAcrossCommaSeparatedParts() {
        // "Zlín, Školní" jsou dvě části názvu, ne "ZŠ".
        assertFalse(SchoolSearchMatcher.matches("Gymnázium Zlín, Školní 1", "ZŠ"));
    }

    @Test public void matchesCombinedAcronyms() {
        assertTrue(SchoolSearchMatcher.matches(
                "Střední odborná škola a Střední odborné učiliště, Kladno", "SOŠ a SOU Kladno"));
    }

    @Test public void matchesVosAcronym() {
        assertTrue(SchoolSearchMatcher.matches(
                "Vyšší odborná škola a Střední průmyslová škola elektrotechnická", "VOŠ"));
    }

    @Test public void matchesNameAlreadyAbbreviated() {
        assertTrue(SchoolSearchMatcher.matches("SPŠ stavební Plzeň", "sps plzen"));
    }

    @Test public void nullSafe() {
        assertFalse(SchoolSearchMatcher.matches(null, "sps"));
        assertFalse(SchoolSearchMatcher.matches("SPŠ", null));
    }

    @Test public void rejectsEmptyQuery() {
        assertFalse(SchoolSearchMatcher.matches("Gymnázium", "  "));
    }
}
