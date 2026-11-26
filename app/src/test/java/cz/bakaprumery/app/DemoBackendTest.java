package cz.bakaprumery.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

public class DemoBackendTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 26); // čtvrtek
    private static final String S = DemoBackend.SERVER;

    private DemoBackend backend() { return new DemoBackend(new DemoBackend.MemoryState(), TODAY); }

    @Test public void serverUsesReservedInvalidDomain() {
        assertTrue(S.startsWith("https://"));
        assertTrue(S.endsWith(".invalid"));
    }

    @Test public void loginReturnsTokensWithoutCredentials() throws Exception {
        JSONObject auth = backend().handle("POST", S + "/api/login", "client_id=ANDR&grant_type=refresh_token");
        assertEquals(DemoBackend.ACCESS_TOKEN, auth.getString("access_token"));
        assertFalse(auth.getString("refresh_token").isEmpty());
    }

    @Test public void marksHaveSubjectsWeightsAndAverages() throws Exception {
        JSONArray subjects = backend().handle("GET", S + "/api/3/marks", null).getJSONArray("Subjects");
        assertEquals(10, subjects.length());
        for (int i = 0; i < subjects.length(); i++) {
            JSONObject item = subjects.getJSONObject(i);
            assertFalse(item.getJSONObject("Subject").getString("Name").isEmpty());
            JSONArray marks = item.getJSONArray("Marks");
            assertTrue(marks.length() >= 2);
            assertTrue(item.getString("AverageText").matches("\\d,\\d\\d"));
            for (int j = 0; j < marks.length(); j++) {
                JSONObject mark = marks.getJSONObject(j);
                assertTrue(mark.getString("MarkText").matches("[1-5]"));
                assertTrue(mark.getInt("Weight") >= 1);
                assertTrue(mark.getString("MarkDate").startsWith("2026-"));
            }
        }
    }

    @Test public void czechAverageIsWeighted() throws Exception {
        // ČJL: 1×2, 2×1, 1×3, 3×1 → (2+2+3+3)/7 = 1,43
        JSONObject cjl = backend().handle("GET", S + "/api/3/marks", null)
                .getJSONArray("Subjects").getJSONObject(0);
        assertEquals("1,43", cjl.getString("AverageText"));
    }

    @Test public void actualTimetableIsTheRequestedWeekWithChanges() throws Exception {
        JSONObject t = backend().handle("GET", S + "/api/3/timetable/actual?date=2026-11-26", null);
        JSONArray days = t.getJSONArray("Days");
        assertEquals(5, days.length());
        assertTrue(days.getJSONObject(0).getString("Date").startsWith("2026-11-23"));
        assertTrue(days.getJSONObject(4).getString("Date").startsWith("2026-11-27"));
        String json = t.toString();
        assertTrue(json.contains("Substitution"));
        assertTrue(json.contains("Canceled"));
        assertEquals(7, t.getJSONArray("Hours").length());
    }

    @Test public void otherWeeksHaveNoChangesAndPermanentHasNoDates() throws Exception {
        JSONObject next = backend().handle("GET", S + "/api/3/timetable/actual?date=2026-12-02", null);
        assertFalse(next.toString().contains("Canceled"));
        JSONObject permanent = backend().handle("GET", S + "/api/3/timetable/permanent", null);
        assertTrue(permanent.getJSONArray("Days").getJSONObject(0).isNull("Date"));
    }

    @Test public void timetableReferencesExistingSubjectsTeachersRooms() throws Exception {
        JSONObject t = backend().handle("GET", S + "/api/3/timetable/actual?date=2026-11-26", null);
        Set<String> subjects = ids(t.getJSONArray("Subjects"));
        Set<String> teachers = ids(t.getJSONArray("Teachers"));
        Set<String> rooms = ids(t.getJSONArray("Rooms"));
        Set<String> hours = ids(t.getJSONArray("Hours"));
        JSONArray days = t.getJSONArray("Days");
        for (int d = 0; d < days.length(); d++) {
            JSONArray atoms = days.getJSONObject(d).getJSONArray("Atoms");
            for (int a = 0; a < atoms.length(); a++) {
                JSONObject atom = atoms.getJSONObject(a);
                assertTrue(subjects.contains(atom.getString("SubjectId")));
                assertTrue(teachers.contains(atom.getString("TeacherId")));
                assertTrue(rooms.contains(atom.getString("RoomId")));
                assertTrue(hours.contains(atom.optString("HourId")));
            }
        }
    }

    @Test public void absenceTotalsMatchPerSubject() throws Exception {
        JSONObject a = backend().handle("GET", S + "/api/3/absence/student", null);
        int days = 0;
        JSONArray absences = a.getJSONArray("Absences");
        for (int i = 0; i < absences.length(); i++) {
            days += absences.getJSONObject(i).getInt("Ok") + absences.getJSONObject(i).getInt("Unsolved");
        }
        int subjects = 0;
        JSONArray per = a.getJSONArray("AbsencesPerSubject");
        for (int i = 0; i < per.length(); i++) {
            JSONObject item = per.getJSONObject(i);
            subjects += item.getInt("Base");
            assertTrue(item.getInt("LessonsCount") > item.getInt("Base"));
        }
        assertEquals(subjects, days);
    }

    @Test public void finalMarksReferenceTheirSubjects() throws Exception {
        JSONArray terms = backend().handle("GET", S + "/api/3/marks/final", null).getJSONArray("CertificateTerms");
        assertEquals(2, terms.length());
        for (int i = 0; i < terms.length(); i++) {
            JSONObject term = terms.getJSONObject(i);
            Set<String> subjectIds = ids(term.getJSONArray("Subjects"));
            JSONArray finals = term.getJSONArray("FinalMarks");
            for (int j = 0; j < finals.length(); j++) {
                assertTrue(subjectIds.contains(finals.getJSONObject(j).getString("SubjectId")));
            }
            assertEquals("2025/2026", term.getString("SchoolYear"));
        }
    }

    @Test public void profileIsClearlyDemoParentWithApologyRights() throws Exception {
        JSONObject user = backend().handle("GET", S + "/api/3/user", null);
        assertEquals("parents", user.getString("UserType"));
        assertTrue(user.getString("SchoolOrganizationName").contains("DEMO"));
        assertTrue(user.toString().contains("SendMessages"));
        JSONObject types = backend().handle("GET", S + "/api/3/komens/message-types", null);
        assertTrue(types.toString().contains("OMLUVENKA"));
    }

    @Test public void markAsReadPersistsInDemoStateAndResetClearsIt() throws Exception {
        DemoBackend.MemoryState state = new DemoBackend.MemoryState();
        DemoBackend demo = new DemoBackend(state, TODAY);
        assertEquals(2, unread(demo.handle("POST", S + "/api/3/komens/messages/received", "")));
        demo.handle("PUT", S + "/api/3/komens/message/DEMO-R1/mark-as-read", null);
        assertEquals(1, unread(demo.handle("POST", S + "/api/3/komens/messages/received", "")));
        // Nová instance se stejným stavem (restart aplikace) si stav pamatuje.
        assertEquals(1, unread(new DemoBackend(state, TODAY)
                .handle("POST", S + "/api/3/komens/messages/received", "")));
        state.save(""); // „Obnovit demo data“
        assertEquals(2, unread(new DemoBackend(state, TODAY)
                .handle("POST", S + "/api/3/komens/messages/received", "")));
    }

    @Test public void messageDetailIsAvailable() throws Exception {
        JSONObject detail = backend().handle("GET", S + "/api/3/komens/messages/received/DEMO-R3", null);
        assertEquals("Opravná písemná práce z matematiky", detail.getJSONObject("Message").getString("Title"));
    }

    @Test public void sendingApologyIsOnlySimulated() throws Exception {
        DemoBackend.MemoryState state = new DemoBackend.MemoryState();
        DemoBackend demo = new DemoBackend(state, TODAY);
        int before = demo.handle("POST", S + "/api/3/komens/messages/sent", "").getJSONArray("Messages").length();
        JSONObject result = demo.handlePayload("POST", S + "/api/3/komens/message",
                new JSONObject().put("MessageType", "OMLUVENKA").put("Text", "Test"));
        assertTrue(result.getString("Message").startsWith("DEMO"));
        assertEquals(before + 1, demo.handle("POST", S + "/api/3/komens/messages/sent", "")
                .getJSONArray("Messages").length());
    }

    @Test(expected = Exception.class)
    public void unknownEndpointFails() throws Exception {
        backend().handle("GET", S + "/api/3/neexistuje", null);
    }

    private static int unread(JSONObject response) throws Exception {
        JSONArray messages = response.getJSONArray("Messages");
        int count = 0;
        for (int i = 0; i < messages.length(); i++) if (!messages.getJSONObject(i).getBoolean("Read")) count++;
        return count;
    }

    private static Set<String> ids(JSONArray array) throws Exception {
        Set<String> result = new HashSet<>();
        for (int i = 0; i < array.length(); i++) result.add(array.getJSONObject(i).optString("Id"));
        return result;
    }
}
