package cz.bakaprumery.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Výtah z aktuálního rozvrhu Bakalářů (/api/3/timetable/actual): změny pro oznámení
 * a hodiny po dnech pro widget. Bez Android API, aby šel testovat unit testy.
 */
final class TimetableDigest {
    private TimetableDigest() { }

    private static final String[] WEEKDAYS = {"Po", "Út", "St", "Čt", "Pá", "So", "Ne"};

    /** Jedna změna v rozvrhu (suplování, zrušená / přidaná hodina, změna učebny…). */
    static final class Change {
        final String identity; // stabilní identita změny – když se změní popis, je to nová změna
        final String date;     // yyyy-MM-dd
        final String title;    // „Zítra · 3. hodina“
        final String text;     // „Matematika odpadá“ / popis změny ze serveru

        Change(String identity, String date, String title, String text) {
            this.identity = identity; this.date = date; this.title = title; this.text = text;
        }
    }

    /** Změny ode dneška (todayIso a dál) seřazené podle dne a hodiny. */
    static List<Change> changes(JSONObject timetable, String todayIso, String tomorrowIso) {
        ArrayList<Change> result = new ArrayList<>();
        if (timetable == null) return result;
        Map<String, JSONObject> hours = byId(timetable.optJSONArray("Hours"));
        Map<String, JSONObject> subjects = byId(timetable.optJSONArray("Subjects"));
        JSONArray days = timetable.optJSONArray("Days");
        if (days == null) return result;
        for (int d = 0; d < days.length(); d++) {
            JSONObject day = days.optJSONObject(d);
            if (day == null) continue;
            String date = isoDate(day.optString("Date", ""));
            if (date.isEmpty() || date.compareTo(todayIso) < 0) continue;
            JSONArray atoms = day.optJSONArray("Atoms");
            if (atoms == null) continue;
            for (int a = 0; a < atoms.length(); a++) {
                JSONObject atom = atoms.optJSONObject(a);
                JSONObject change = atom == null ? null : atom.optJSONObject("Change");
                if (change == null) continue;
                String type = change.optString("ChangeType", "").trim();
                String description = change.optString("Description", "").trim();
                String hourId = atom.optString("HourId", "");
                String subject = subjectName(atom, subjects);
                if (subject.isEmpty()) subject = change.optString("ChangeSubject", "").trim();

                String text;
                if ("Canceled".equalsIgnoreCase(type) || "Removed".equalsIgnoreCase(type)) {
                    text = (subject.isEmpty() ? "Hodina" : subject) + " odpadá";
                } else if (!description.isEmpty()) {
                    text = description;
                } else if ("Substitution".equalsIgnoreCase(type)) {
                    text = "Suplování" + (subject.isEmpty() ? "" : ": " + subject);
                } else if ("Added".equalsIgnoreCase(type)) {
                    text = "Přidaná hodina" + (subject.isEmpty() ? "" : ": " + subject);
                } else if ("RoomChanged".equalsIgnoreCase(type)) {
                    text = "Změna učebny" + (subject.isEmpty() ? "" : ": " + subject);
                } else {
                    String typeName = change.optString("TypeName", "").trim();
                    text = typeName.isEmpty() ? "Změna v rozvrhu" : typeName;
                }

                String caption = hourCaption(hours.get(hourId));
                String title = dayLabel(date, todayIso, tomorrowIso)
                        + (caption.isEmpty() ? "" : " · " + caption + ". hodina");
                String identity = date + "|" + hourId + "|" + type + "|" + description
                        + "|" + atom.optString("SubjectId", "");
                result.add(new Change(identity, date, title, text));
            }
        }
        result.sort((x, y) -> x.date.equals(y.date) ? 0 : x.date.compareTo(y.date));
        return result;
    }

    /** „Dnes“, „Zítra“, jinak „St 26. 11.“ */
    static String dayLabel(String date, String todayIso, String tomorrowIso) {
        if (date.equals(todayIso)) return "Dnes";
        if (date.equals(tomorrowIso)) return "Zítra";
        try {
            java.time.LocalDate parsed = java.time.LocalDate.parse(date);
            return WEEKDAYS[parsed.getDayOfWeek().getValue() - 1] + " "
                    + parsed.getDayOfMonth() + ". " + parsed.getMonthValue() + ".";
        } catch (Exception e) {
            return date;
        }
    }

    static String isoDate(String raw) {
        return raw != null && raw.length() >= 10 && raw.charAt(4) == '-' ? raw.substring(0, 10) : "";
    }

    private static String hourCaption(JSONObject hour) {
        return hour == null ? "" : hour.optString("Caption", "").trim();
    }

    private static String subjectName(JSONObject atom, Map<String, JSONObject> subjects) {
        JSONObject subject = subjects.get(atom.optString("SubjectId", ""));
        String name = subject == null ? "" : subject.optString("Name", "").trim();
        if (name.isEmpty()) name = atom.optString("SubjectName", "").trim();
        return name;
    }

    private static Map<String, JSONObject> byId(JSONArray array) {
        Map<String, JSONObject> map = new HashMap<>();
        for (int i = 0; array != null && i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null) map.put(item.optString("Id", "").trim(), item);
        }
        return map;
    }
}
