package cz.bakaprumery.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class TimetableDigestTest {
    /** Zmenšená odpověď /api/3/timetable/actual: úterý (minulost), středa a čtvrtek. */
    private static JSONObject sample() throws Exception {
        return new JSONObject("{"
                + "\"Hours\":[{\"Id\":\"3\",\"Caption\":\"1\",\"BeginTime\":\"8:00\",\"EndTime\":\"8:45\"},"
                + "{\"Id\":\"5\",\"Caption\":\"3\",\"BeginTime\":\"9:50\",\"EndTime\":\"10:35\"},"
                + "{\"Id\":\"9\",\"Caption\":\"7\",\"BeginTime\":\"13:45\",\"EndTime\":\"14:30\"}],"
                + "\"Subjects\":[{\"Id\":\"M\",\"Abbrev\":\"M\",\"Name\":\"Matematika\"},"
                + "{\"Id\":\"CJ\",\"Abbrev\":\"ČJ\",\"Name\":\"Český jazyk\"}],"
                + "\"Rooms\":[{\"Id\":\"r1\",\"Abbrev\":\"214\"}],"
                + "\"Days\":["
                + "{\"Date\":\"2026-11-24T00:00:00+01:00\",\"Atoms\":[{\"HourId\":\"5\",\"SubjectId\":\"M\","
                + "\"Change\":{\"ChangeType\":\"Canceled\",\"Description\":\"\"}}]},"
                + "{\"Date\":\"2026-11-25T00:00:00+01:00\",\"Atoms\":["
                + "{\"HourId\":\"9\",\"SubjectId\":\"CJ\",\"RoomId\":\"r1\"},"
                + "{\"HourId\":\"3\",\"SubjectId\":\"M\",\"RoomId\":\"r1\"}]},"
                + "{\"Date\":\"2026-11-26T00:00:00+01:00\",\"Atoms\":["
                + "{\"HourId\":\"5\",\"SubjectId\":\"M\",\"Change\":{\"ChangeType\":\"Canceled\",\"Description\":\"Zrušeno\"}},"
                + "{\"HourId\":\"9\",\"SubjectId\":\"CJ\",\"Change\":{\"ChangeType\":\"Substitution\","
                + "\"Description\":\"Suplování: ČJ, Novák, 214\"}}]}]}");
    }

    @Test public void changesSkipPastDaysAndDescribeEachChange() throws Exception {
        List<TimetableDigest.Change> changes =
                TimetableDigest.changes(sample(), "2026-11-25", "2026-11-26");
        assertEquals(2, changes.size());
        assertEquals("Zítra · 3. hodina", changes.get(0).title);
        assertEquals("Matematika odpadá", changes.get(0).text);
        assertEquals("Zítra · 7. hodina", changes.get(1).title);
        assertEquals("Suplování: ČJ, Novák, 214", changes.get(1).text);
        assertEquals("2026-11-26", changes.get(1).date);
    }

    @Test public void changedDescriptionIsANewChange() throws Exception {
        JSONObject first = sample();
        JSONObject second = sample();
        second.getJSONArray("Days").getJSONObject(2).getJSONArray("Atoms").getJSONObject(1)
                .getJSONObject("Change").put("Description", "Suplování: ČJ, Dvořák, 101");
        String a = TimetableDigest.changes(first, "2026-11-25", "2026-11-26").get(1).identity;
        String b = TimetableDigest.changes(second, "2026-11-25", "2026-11-26").get(1).identity;
        assertNotEquals(a, b);
    }

    @Test public void dayLabelUsesCzechWeekday() {
        assertEquals("Dnes", TimetableDigest.dayLabel("2026-11-25", "2026-11-25", "2026-11-26"));
        assertEquals("Po 30. 11.", TimetableDigest.dayLabel("2026-11-30", "2026-11-25", "2026-11-26"));
    }
}
