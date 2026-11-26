package cz.bakaprumery.app;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class GradeAverageTest {
    private static GradeAverage.Entry e(String key, String value, double weight) {
        return new GradeAverage.Entry(key, value, weight, false);
    }

    @Test public void minusCountsAsHalf() {
        assertEquals(1.5, GradeAverage.gradeToNumber("1-"), 1e-9);
        assertEquals(3.5, GradeAverage.gradeToNumber("3–"), 1e-9);
    }

    @Test public void weightedAverageSkipsPointsAndNonNumeric() {
        List<GradeAverage.Entry> entries = Arrays.asList(
                e("a", "1", 2), e("b", "4", 1), e("c", "N", 1),
                new GradeAverage.Entry("d", "5", 10, true));
        assertEquals(2.0, GradeAverage.of(entries, null), 1e-9);
    }

    @Test public void changeShowsBeforeAndAfter() {
        List<GradeAverage.Entry> entries = Arrays.asList(e("a", "1", 1), e("b", "2", 1), e("new", "5", 1));
        assertEquals("průměr 1,50 → 2,67",
                GradeAverage.change(entries, Collections.singleton("new")));
    }

    @Test public void firstGradeShowsOnlyAverage() {
        List<GradeAverage.Entry> entries = Collections.singletonList(e("new", "2", 1));
        assertEquals("průměr 2,00", GradeAverage.change(entries, Collections.singleton("new")));
    }

    @Test public void noNumericGradesGivesEmptyText() {
        List<GradeAverage.Entry> entries = Collections.singletonList(e("new", "A", 1));
        assertEquals("", GradeAverage.change(entries, Collections.singleton("new")));
    }
}
