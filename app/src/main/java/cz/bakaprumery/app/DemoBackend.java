package cz.bakaprumery.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Lokální „školní server“ demonstračního režimu.
 *
 * Odpovídá na stejné cesty a ve stejném formátu jako API Bakalářů v3, takže všechny
 * obrazovky aplikace běží na skutečném kódu – nejde o maketu. Nikdy nekomunikuje se sítí.
 * Všechna jména, známky, zprávy i škola jsou smyšlené.
 *
 * Proměnlivý stav (přečtené zprávy, ukázkové omluvenky) se ukládá jen do úložiště
 * demo režimu přes {@link State}; „Obnovit demo data“ ho smaže.
 */
final class DemoBackend {
    /** Doména .invalid je rezervovaná (RFC 2606) a nikdy se nepřeloží – pojistka proti úniku požadavku. */
    static final String SERVER = "https://demo.mojeznamky.invalid";
    static final String ACCESS_TOKEN = "demo-access-token";
    static final String REFRESH_TOKEN = "demo-refresh-token";

    interface State {
        String load();
        void save(String json);
    }

    /** Stav v paměti – pro testy. */
    static final class MemoryState implements State {
        private String value = "";
        @Override public String load() { return value; }
        @Override public void save(String json) { value = json; }
    }

    private static final String OFFSET = "+01:00";
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    // Id, zkratka, název, učitel, učebna, hodin týdně (podle šablony rozvrhu níže)
    private static final String[][] SUBJECTS = {
            {"S1", "ČJL", "Český jazyk a literatura", "T1", "R1"},
            {"S2", "AJ", "Anglický jazyk", "T2", "R2"},
            {"S3", "M", "Matematika", "T3", "R1"},
            {"S4", "F", "Fyzika", "T4", "R3"},
            {"S5", "CH", "Chemie", "T5", "R4"},
            {"S6", "D", "Dějepis", "T6", "R1"},
            {"S7", "Z", "Zeměpis", "T6", "R1"},
            {"S8", "BI", "Biologie", "T5", "R4"},
            {"S9", "IVT", "Informatika", "T7", "R5"},
            {"S10", "TV", "Tělesná výchova", "T8", "R6"},
    };
    private static final String[][] TEACHERS = {
            {"T1", "Nov", "Mgr. Jana Nováková"},
            {"T2", "Dvo", "Mgr. Petr Dvořák"},
            {"T3", "Svo", "Ing. Lucie Svobodová"},
            {"T4", "Čer", "Mgr. Tomáš Černý"},
            {"T5", "Pro", "Mgr. Eva Procházková"},
            {"T6", "Kuč", "Mgr. Martin Kučera"},
            {"T7", "Hor", "Ing. Jakub Horák"},
            {"T8", "Ves", "Mgr. Hana Veselá"},
    };
    private static final String[][] ROOMS = {
            {"R1", "U12", "Kmenová učebna 2.B"},
            {"R2", "J3", "Jazyková učebna 3"},
            {"R3", "F1", "Laboratoř fyziky"},
            {"R4", "CH2", "Laboratoř chemie a biologie"},
            {"R5", "PC1", "Počítačová učebna"},
            {"R6", "TĚL", "Tělocvična"},
    };
    private static final String[][] HOURS = {
            {"1", "8:00", "8:45"}, {"2", "8:55", "9:40"}, {"3", "10:00", "10:45"},
            {"4", "10:55", "11:40"}, {"5", "11:50", "12:35"}, {"6", "12:45", "13:30"},
            {"7", "13:40", "14:25"},
    };
    /** Týdenní šablona: index předmětu v SUBJECTS pro hodiny 1–7, -1 = volno. */
    private static final int[][] WEEK = {
            {0, 2, 1, 3, 5, 9, 9},
            {2, 0, 4, 1, 6, 8, -1},
            {1, 2, 3, 0, 7, 5, -1},
            {4, 0, 2, 8, 8, 6, -1},
            {2, 1, 0, 7, 3, -1, -1},
    };
    private static final String[] THEMES = {
            "Větné členy", "Past simple – procvičování", "Kvadratické rovnice", "Newtonovy zákony",
            "Chemické vazby", "Raný středověk", "Klimatické pásy Země", "Stavba buňky",
            "Cykly a podmínky", "Volejbal – odbití obouruč",
    };
    // Známky: předmět, hodnota, váha, druh, téma, před kolika dny
    private static final Object[][] MARKS = {
            {0, "1", 2, "Diktát", "Vyjmenovaná slova", 40}, {0, "2", 1, "Ústní zkoušení", "Romantismus", 30},
            {0, "1", 3, "Slohová práce", "Popis pracovního postupu", 18}, {0, "3", 1, "Test", "Větné členy", 6},
            {1, "2", 2, "Vocabulary test", "Unit 3", 35}, {1, "1", 1, "Speaking", "Daily routine", 21},
            {1, "1", 2, "Grammar test", "Past simple", 9}, {1, "2", 1, "Homework", "Essay", 2},
            {2, "3", 3, "Písemná práce", "Lineární rovnice", 42}, {2, "2", 1, "Desetiminutovka", "Mocniny", 28},
            {2, "1", 2, "Test", "Funkce", 14}, {2, "2", 1, "Ústní zkoušení", "Kvadratické rovnice", 3},
            {3, "2", 2, "Test", "Rovnoměrný pohyb", 33}, {3, "1", 1, "Laboratorní práce", "Měření hustoty", 19},
            {3, "2", 2, "Písemná práce", "Newtonovy zákony", 5},
            {4, "1", 1, "Test", "Periodická soustava prvků", 31}, {4, "2", 2, "Písemná práce", "Chemické vazby", 16},
            {4, "1", 1, "Referát", "Alkalické kovy", 4},
            {5, "2", 1, "Test", "Starověký Řím", 27}, {5, "1", 2, "Referát", "Velká Morava", 12},
            {6, "1", 1, "Slepá mapa", "Evropa", 24}, {6, "2", 2, "Test", "Klimatické pásy", 8},
            {7, "1", 2, "Test", "Buňka", 29}, {7, "1", 1, "Herbář", "Byliny", 11},
            {8, "1", 2, "Projekt", "Vlastní webová stránka", 20}, {8, "1", 1, "Test", "Algoritmy", 7},
            {9, "1", 1, "Atletika", "Běh na 60 m", 26}, {9, "1", 1, "Míčové hry", "Volejbal", 10},
    };
    /** Zameškané hodiny podle předmětu (součet = omluvené + neomluvené dny níže). */
    private static final int[] ABSENT_BY_SUBJECT = {3, 2, 4, 2, 1, 1, 0, 1, 2, 5};

    private final State state;
    private final LocalDate today;

    DemoBackend(State state, LocalDate today) {
        this.state = state == null ? new MemoryState() : state;
        this.today = today;
    }

    // ------------------------------------------------------------------ směrování

    /** Odpověď na požadavek, který by jinak šel na školní server. */
    JSONObject handle(String method, String address, String body) throws Exception {
        String path = pathOf(address);
        String query = queryOf(address);
        String m = method == null ? "GET" : method.toUpperCase(Locale.ROOT);

        if (path.equals("/api/login") || path.equals("/api/3/login")) {
            return new JSONObject().put("access_token", ACCESS_TOKEN)
                    .put("refresh_token", REFRESH_TOKEN).put("token_type", "Bearer");
        }
        switch (path) {
            case "/api/3/user": return user();
            case "/api/3/marks": return marks();
            case "/api/3/marks/final": return finalMarks();
            case "/api/3/marks/measures": return measures();
            case "/api/3/subjects": return subjects();
            case "/api/3/timetable/permanent": return timetable(null);
            case "/api/3/timetable/actual": return timetable(parseDate(param(query, "date")));
            case "/api/3/absence/student": return absence();
            case "/api/3/komens/messages/received": return received();
            case "/api/3/komens/messages/noticeboard": return noticeboard();
            case "/api/3/komens/messages/sent": return sent();
            case "/api/3/komens/message-types": return messageTypes();
            default: break;
        }
        if (path.startsWith("/api/3/komens/messages/received/")) {
            return new JSONObject().put("Message", findMessage(lastSegment(path)));
        }
        if (path.startsWith("/api/3/komens/message/") && path.endsWith("/mark-as-read")) {
            markRead(path.substring("/api/3/komens/message/".length(),
                    path.length() - "/mark-as-read".length()));
            return new JSONObject();
        }
        throw new Exception("Tato část není v demo režimu dostupná (" + m + " " + path + ").");
    }

    /** Odeslání zprávy (omluvenky): nic neodchází, ukázková omluvenka se uloží jen do historie dema. */
    JSONObject handlePayload(String method, String address, JSONObject payload) throws Exception {
        String path = pathOf(address);
        if (!"/api/3/komens/message".equals(path) || payload == null) {
            throw new Exception("Tato akce není v demo režimu dostupná.");
        }
        JSONObject root = loadState();
        JSONArray sent = root.optJSONArray("sent");
        if (sent == null) sent = new JSONArray();
        JSONObject message = new JSONObject()
                .put("Id", "DEMO-SENT-" + (sent.length() + 2))
                .put("Type", payload.optString("MessageType", "OMLUVENKA"))
                .put("Title", "Omluvenka")
                .put("Text", payload.optString("Text", ""))
                .put("SentDate", LocalDateTime.now().withNano(0) + OFFSET)
                .put("DateFrom", payload.optString("DateFrom", ""))
                .put("DateTo", payload.optString("DateTo", ""))
                .put("RelevantName", "Mgr. Jana Nováková")
                .put("Confirmed", false);
        sent.put(message);
        root.put("sent", sent);
        state.save(root.toString());
        return new JSONObject().put("Message",
                "DEMO: omluvenka se nikam neodeslala – uložila se jen do ukázkové historie.");
    }

    // ------------------------------------------------------------------ data

    JSONObject user() throws JSONException {
        JSONArray modules = new JSONArray()
                .put(module("Komens", "ShowReceivedMessages", "SendMessages", "ShowNoticeBoardMessages"))
                .put(module("Absence", "ShowAbsence"))
                .put(module("Marks", "ShowMarks", "ShowFinalMarks"))
                .put(module("Timetable", "ShowTimetable"));
        return new JSONObject()
                .put("UserUID", "DEMO-0001")
                .put("FullName", "Ukázková Tereza, 2.B")
                .put("ParentFullName", "Jana Ukázková")
                .put("UserType", "parents")
                .put("UserTypeText", "rodič (DEMO)")
                .put("StudyYear", 2)
                .put("Class", new JSONObject().put("Id", "C2B").put("Abbrev", "2.B").put("Name", "2.B"))
                .put("SchoolOrganizationName", "Ukázková střední škola (DEMO)")
                .put("EnabledModules", modules);
    }

    JSONObject marks() throws JSONException {
        JSONArray list = new JSONArray();
        for (int s = 0; s < SUBJECTS.length; s++) {
            JSONArray marks = new JSONArray();
            double sum = 0, weights = 0;
            int n = 0;
            for (Object[] mark : MARKS) {
                if ((int) mark[0] != s) continue;
                int weight = (int) mark[2];
                LocalDate date = today.minusDays((int) mark[5]);
                marks.put(new JSONObject()
                        .put("Id", "DEMO-M" + s + "-" + (n++))
                        .put("MarkText", mark[1])
                        .put("Caption", mark[3])
                        .put("Theme", mark[4])
                        .put("Weight", weight)
                        .put("IsPoints", false)
                        .put("MarkDate", dateTime(date))
                        .put("EditDate", date.plusDays(1).atTime(14, 10) + ":00" + OFFSET)
                        .put("TeacherId", SUBJECTS[s][3]));
                sum += Integer.parseInt((String) mark[1]) * weight;
                weights += weight;
            }
            list.put(new JSONObject()
                    .put("Subject", subject(s))
                    .put("AverageText", weights == 0 ? "" : String.format(Locale.forLanguageTag("cs-CZ"),
                            "%.2f", sum / weights))
                    .put("Marks", marks));
        }
        return new JSONObject().put("Subjects", list);
    }

    JSONObject subjects() throws JSONException {
        JSONArray list = new JSONArray();
        for (int s = 0; s < SUBJECTS.length; s++) {
            String[] teacher = teacher(SUBJECTS[s][3]);
            list.put(new JSONObject()
                    .put("SubjectID", SUBJECTS[s][0])
                    .put("SubjectAbbrev", SUBJECTS[s][1])
                    .put("SubjectName", SUBJECTS[s][2])
                    .put("TeacherID", teacher[0])
                    .put("TeacherAbbrev", teacher[1])
                    .put("TeacherName", teacher[2]));
        }
        return new JSONObject().put("Subjects", list);
    }

    /** @param date libovolný den týdne; null = stálý rozvrh */
    JSONObject timetable(LocalDate date) throws JSONException {
        boolean permanent = date == null;
        LocalDate monday = permanent ? null : date.with(DayOfWeek.MONDAY);
        boolean currentWeek = !permanent && monday.equals(today.with(DayOfWeek.MONDAY));

        JSONArray hours = new JSONArray();
        for (String[] hour : HOURS) {
            hours.put(new JSONObject().put("Id", Integer.parseInt(hour[0]))
                    .put("Caption", hour[0]).put("BeginTime", hour[1]).put("EndTime", hour[2]));
        }
        JSONArray days = new JSONArray();
        for (int d = 0; d < WEEK.length; d++) {
            JSONArray atoms = new JSONArray();
            for (int h = 0; h < WEEK[d].length; h++) {
                int s = WEEK[d][h];
                if (s < 0) continue;
                JSONObject atom = new JSONObject()
                        .put("HourId", Integer.parseInt(HOURS[h][0]))
                        .put("GroupIds", new JSONArray().put("G1"))
                        .put("SubjectId", SUBJECTS[s][0])
                        .put("TeacherId", SUBJECTS[s][3])
                        .put("RoomId", SUBJECTS[s][4])
                        .put("CycleIds", new JSONArray())
                        .put("Change", JSONObject.NULL)
                        .put("HomeworkIds", new JSONArray())
                        .put("Theme", permanent ? "" : THEMES[s]);
                if (currentWeek && d == 2 && h == 2) {
                    atom.put("TeacherId", "T6").put("Change", new JSONObject()
                            .put("ChangeType", "Substitution")
                            .put("Description", "Suplování – Mgr. Martin Kučera")
                            .put("TypeName", "Suplování"));
                } else if (currentWeek && d == 4 && h == 4) {
                    atom.put("Change", new JSONObject()
                            .put("ChangeType", "Canceled")
                            .put("Description", "Odpadá – exkurze do planetária")
                            .put("TypeName", "Zrušeno"));
                }
                atoms.put(atom);
            }
            JSONObject day = new JSONObject().put("DayOfWeek", d + 1).put("Atoms", atoms)
                    .put("DayType", "WorkDay").put("DayDescription", "");
            day.put("Date", permanent ? JSONObject.NULL : dateTime(monday.plusDays(d)));
            days.put(day);
        }
        JSONArray subjects = new JSONArray();
        for (int s = 0; s < SUBJECTS.length; s++) subjects.put(subject(s));
        JSONArray teachers = new JSONArray();
        for (String[] t : TEACHERS) {
            teachers.put(new JSONObject().put("Id", t[0]).put("Abbrev", t[1]).put("Name", t[2]));
        }
        JSONArray rooms = new JSONArray();
        for (String[] r : ROOMS) {
            rooms.put(new JSONObject().put("Id", r[0]).put("Abbrev", r[1]).put("Name", r[2]));
        }
        JSONArray groups = new JSONArray().put(new JSONObject()
                .put("Id", "G1").put("ClassId", "C2B").put("Abbrev", "2.B").put("Name", "celá třída"));
        JSONArray classes = new JSONArray().put(new JSONObject()
                .put("Id", "C2B").put("Abbrev", "2.B").put("Name", "2.B"));
        return new JSONObject().put("Hours", hours).put("Days", days).put("Subjects", subjects)
                .put("Teachers", teachers).put("Rooms", rooms).put("Groups", groups)
                .put("Classes", classes).put("Cycles", new JSONArray());
    }

    JSONObject absence() throws JSONException {
        // Den: před kolika dny, omluvené, neomluvené, pozdní příchody
        int[][] daysData = {{58, 6, 0, 0}, {44, 5, 0, 0}, {30, 4, 0, 0}, {21, 0, 0, 1},
                {15, 3, 0, 0}, {9, 2, 0, 0}, {3, 0, 1, 0}};
        JSONArray absences = new JSONArray();
        for (int[] day : daysData) {
            LocalDate date = today.minusDays(day[0]);
            while (date.getDayOfWeek().getValue() > 5) date = date.minusDays(1);
            absences.put(new JSONObject()
                    .put("Date", dateTime(date))
                    .put("Unsolved", day[2]).put("Ok", day[1]).put("Missed", 0)
                    .put("Late", day[3]).put("Soon", 0).put("School", 0).put("DistanceTeaching", 0));
        }
        JSONArray perSubject = new JSONArray();
        for (int s = 0; s < SUBJECTS.length; s++) {
            int weekly = 0;
            for (int[] day : WEEK) for (int subject : day) if (subject == s) weekly++;
            perSubject.put(new JSONObject()
                    .put("SubjectName", SUBJECTS[s][2])
                    .put("LessonsCount", weekly * 12)
                    .put("Base", ABSENT_BY_SUBJECT[s])
                    .put("Late", s == 2 ? 1 : 0).put("Soon", 0).put("School", 0).put("DistanceTeaching", 0));
        }
        return new JSONObject().put("PercentageThreshold", 0.25)
                .put("Absences", absences).put("AbsencesPerSubject", perSubject);
    }

    JSONObject finalMarks() throws JSONException {
        int startYear = today.getMonthValue() >= 9 ? today.getYear() - 1 : today.getYear() - 2;
        String schoolYear = startYear + "/" + (startYear + 1);
        String[][] grades = {
                {"1", "2", "2", "2", "1", "1", "1", "1", "1", "1"},
                {"1", "1", "2", "2", "1", "2", "1", "1", "1", "1"},
        };
        int[] absentHours = {38, 26};
        JSONArray terms = new JSONArray();
        for (int semester = 0; semester < 2; semester++) {
            JSONArray finals = new JSONArray();
            JSONArray subjects = new JSONArray();
            double sum = 0;
            for (int s = 0; s < SUBJECTS.length; s++) {
                finals.put(new JSONObject().put("MarkText", grades[semester][s])
                        .put("SubjectId", SUBJECTS[s][0]).put("MarkDate", JSONObject.NULL));
                subjects.put(new JSONObject().put("Id", SUBJECTS[s][0])
                        .put("Abbrev", SUBJECTS[s][1]).put("Name", SUBJECTS[s][2]));
                sum += Integer.parseInt(grades[semester][s]);
            }
            LocalDate certificateDate = semester == 0
                    ? LocalDate.of(startYear + 1, 1, 30) : LocalDate.of(startYear + 1, 6, 30);
            terms.put(new JSONObject()
                    .put("FinalMarks", finals)
                    .put("Subjects", subjects)
                    .put("GradeName", "1. ročník")
                    .put("YearInSchool", 1)
                    .put("SchoolYear", schoolYear)
                    .put("Semester", String.valueOf(semester + 1))
                    .put("CertificateDate", dateTime(certificateDate))
                    .put("Achievement", "PV")
                    .put("AchievementText", "prospěl(a) s vyznamenáním")
                    .put("MarksAverage", Math.round(sum / SUBJECTS.length * 100) / 100.0)
                    .put("AbsentHours", absentHours[semester])
                    .put("NotExcusedHours", 0));
        }
        return new JSONObject().put("CertificateTerms", terms);
    }

    JSONObject measures() throws JSONException {
        int startYear = today.getMonthValue() >= 9 ? today.getYear() - 1 : today.getYear() - 2;
        return new JSONObject().put("PedagogicalMeasures", new JSONArray().put(new JSONObject()
                .put("SchoolYear", startYear + "/" + (startYear + 1))
                .put("Semester", "2")
                .put("Date", dateTime(LocalDate.of(startYear + 1, 6, 26)))
                .put("TypeLabel", "Pochvala třídního učitele")
                .put("Text", "Pochvala třídního učitele za vzornou reprezentaci školy "
                        + "v krajském kole matematické olympiády.")));
    }

    JSONObject received() throws JSONException {
        JSONArray messages = new JSONArray()
                .put(message("DEMO-R1", "Třídní schůzky", "Mgr. Jana Nováková",
                        "Vážení rodiče,<br>srdečně Vás zvu na třídní schůzky, které proběhnou ve čtvrtek "
                                + "od 17:00 v učebně U12. Prosím o potvrzení účasti odpovědí na tuto zprávu.",
                        1, 16, 20))
                .put(message("DEMO-R2", "Exkurze do planetária", "Mgr. Tomáš Černý",
                        "V pátek pojedeme s třídou 2.B na exkurzi do planetária. Sraz v 7:45 před školou, "
                                + "návrat okolo 13:00. Vstupné 120 Kč vybírá třídní učitelka.",
                        3, 10, 5))
                .put(message("DEMO-R3", "Opravná písemná práce z matematiky", "Ing. Lucie Svobodová",
                        "Opravnou písemnou práci z lineárních rovnic je možné napsat v úterý 7. hodinu "
                                + "v učebně U12.", 8, 13, 40))
                .put(message("DEMO-R4", "Lyžařský výcvikový kurz", "Mgr. Hana Veselá",
                        "Přihlášky na lyžařský kurz odevzdejte do konce měsíce. Podrobné informace "
                                + "najdete v příloze na webu školy.", 15, 9, 0))
                .put(message("DEMO-R5", "Pochvala", "Mgr. Jana Nováková",
                        "Tereza vzorně reprezentovala školu v matematické olympiádě. Děkujeme!", 26, 11, 30));
        applyReadFlags(messages, "DEMO-R1", "DEMO-R2");
        return new JSONObject().put("Messages", messages);
    }

    JSONObject noticeboard() throws JSONException {
        JSONArray messages = new JSONArray()
                .put(message("DEMO-N1", "Ředitelské volno", "Vedení školy",
                        "V pondělí bude vyhlášeno ředitelské volno z provozních důvodů.", 2, 8, 0))
                .put(message("DEMO-N2", "Den otevřených dveří", "Vedení školy",
                        "Zveme vás na Den otevřených dveří od 8:00 do 16:00.", 12, 14, 30))
                .put(message("DEMO-N3", "Soutěž v programování", "Ing. Jakub Horák",
                        "Škola se zapojuje do krajské soutěže v programování. Zájemci se mohou "
                                + "přihlásit u vyučujícího informatiky.", 20, 17, 5));
        applyReadFlags(messages, "DEMO-N1");
        return new JSONObject().put("Messages", messages);
    }

    JSONObject sent() throws JSONException {
        JSONArray messages = new JSONArray().put(new JSONObject()
                .put("Id", "DEMO-SENT-1")
                .put("Type", "OMLUVENKA")
                .put("Title", "Omluvenka")
                .put("Text", "Dobrý den, omlouvám nepřítomnost Terezy z důvodu nemoci. Jana Ukázková")
                .put("SentDate", today.minusDays(29).atTime(7, 12) + ":00" + OFFSET)
                .put("DateFrom", dateTime(today.minusDays(30)))
                .put("DateTo", today.minusDays(30).atTime(23, 59) + ":00" + OFFSET)
                .put("RelevantName", "Mgr. Jana Nováková")
                .put("Confirmed", true));
        JSONArray extra = loadState().optJSONArray("sent");
        if (extra != null) for (int i = 0; i < extra.length(); i++) messages.put(extra.get(i));
        return new JSONObject().put("Messages", messages);
    }

    JSONObject messageTypes() throws JSONException {
        JSONObject recipient = new JSONObject().put("Code", "DEMO-T1")
                .put("Name", "Mgr. Jana Nováková").put("IsDefault", true);
        JSONObject recipientType = new JSONObject().put("Code", "G").put("Name", "Třídní učitel")
                .put("Recipients", new JSONArray().put(recipient));
        return new JSONObject().put("MessageTypes", new JSONArray().put(new JSONObject()
                .put("Abbreviation", "OMLUVENKA").put("Name", "Omluvenka")
                .put("RecipientsTypes", new JSONArray().put(recipientType))));
    }

    // ------------------------------------------------------------------ pomocné

    private JSONObject message(String id, String title, String sender, String text,
                               int daysAgo, int hour, int minute) throws JSONException {
        return new JSONObject()
                .put("Id", id)
                .put("Title", title)
                .put("Text", text)
                .put("SentDate", today.minusDays(daysAgo).atTime(hour, minute) + ":00" + OFFSET)
                .put("Sender", new JSONObject().put("Id", "DEMO-" + Math.abs(sender.hashCode()))
                        .put("Type", "teacher").put("Name", sender))
                .put("Type", "OBECNA")
                .put("RelevantName", sender)
                .put("Attachments", new JSONArray())
                .put("Hidden", false)
                .put("CanConfirm", false)
                .put("Read", true);
    }

    private void applyReadFlags(JSONArray messages, String... unreadIds) throws JSONException {
        JSONArray read = loadState().optJSONArray("read");
        for (int i = 0; i < messages.length(); i++) {
            JSONObject message = messages.getJSONObject(i);
            String id = message.optString("Id");
            boolean unread = false;
            for (String candidate : unreadIds) if (candidate.equals(id)) unread = true;
            if (unread && read != null) {
                for (int j = 0; j < read.length(); j++) if (id.equals(read.optString(j))) unread = false;
            }
            message.put("Read", !unread);
        }
    }

    private void markRead(String id) throws JSONException {
        JSONObject root = loadState();
        JSONArray read = root.optJSONArray("read");
        if (read == null) read = new JSONArray();
        for (int i = 0; i < read.length(); i++) if (id.equals(read.optString(i))) return;
        read.put(id);
        root.put("read", read);
        state.save(root.toString());
    }

    private JSONObject findMessage(String id) throws Exception {
        for (JSONObject source : new JSONObject[]{received(), noticeboard()}) {
            JSONArray list = source.getJSONArray("Messages");
            for (int i = 0; i < list.length(); i++) {
                if (id.equals(list.getJSONObject(i).optString("Id"))) return list.getJSONObject(i);
            }
        }
        throw new Exception("Zpráva v demo režimu neexistuje.");
    }

    private JSONObject loadState() {
        try {
            String stored = state.load();
            return stored == null || stored.isEmpty() ? new JSONObject() : new JSONObject(stored);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private JSONObject subject(int s) throws JSONException {
        return new JSONObject().put("Id", SUBJECTS[s][0]).put("Abbrev", SUBJECTS[s][1])
                .put("Name", SUBJECTS[s][2]);
    }

    private static String[] teacher(String id) {
        for (String[] t : TEACHERS) if (t[0].equals(id)) return t;
        return new String[]{id, id, id};
    }

    private static JSONObject module(String name, String... rights) throws JSONException {
        JSONArray list = new JSONArray();
        for (String right : rights) list.put(right);
        return new JSONObject().put("Module", name).put("Rights", list);
    }

    private static String dateTime(LocalDate date) {
        return date.format(ISO_DATE) + "T00:00:00" + OFFSET;
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.length() < 10) return today;
        try {
            return LocalDate.parse(value.substring(0, 10));
        } catch (Exception e) {
            return today;
        }
    }

    private static String pathOf(String address) {
        try {
            String path = URI.create(address).getPath();
            return path == null ? "" : path;
        } catch (Exception e) {
            return "";
        }
    }

    private static String queryOf(String address) {
        try {
            String query = URI.create(address).getRawQuery();
            return query == null ? "" : query;
        } catch (Exception e) {
            return "";
        }
    }

    private static String param(String query, String name) {
        for (String part : query.split("&")) {
            int eq = part.indexOf('=');
            if (eq > 0 && part.substring(0, eq).equals(name)) {
                try {
                    return URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8.name());
                } catch (Exception e) {
                    return part.substring(eq + 1);
                }
            }
        }
        return null;
    }

    private static String lastSegment(String path) {
        String value = path.substring(path.lastIndexOf('/') + 1);
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return value;
        }
    }
}
