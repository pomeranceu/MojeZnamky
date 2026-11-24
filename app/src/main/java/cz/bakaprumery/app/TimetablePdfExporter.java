package cz.bakaprumery.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.text.Normalizer;

/** Creates a compact, printable timetable PDF or high-resolution JPG. */
final class TimetablePdfExporter {
    private static final int PAGE_WIDTH = 842;
    private static final int PAGE_HEIGHT = 595;
    private static final int NAVY = Color.rgb(24, 42, 64);
    private static final int INK = Color.rgb(31, 45, 61);
    // Hlavička tabulky je záměrně jen o trochu tmavší než buňky dnů.
    private static final int HEADER_BG = Color.rgb(226, 233, 240);
    private static final int DAY_BG = Color.rgb(237, 243, 248);
    private static final int MUTED = Color.rgb(103, 117, 133);
    private static final int GRID = Color.rgb(218, 225, 232);
    private static final int PAPER = Color.WHITE;

    private TimetablePdfExporter() { }

    static final class Options {
        static final String FORMAT_PDF = "pdf";
        static final String FORMAT_JPG = "jpg";
        static final String COLOR = "color";
        static final String GRAYSCALE = "grayscale";
        static final String A4 = "A4";
        static final String A3 = "A3";

        final String format;
        final String colorMode;
        final String paperSize;
        final boolean showTeachers;
        final boolean showRooms;
        final boolean showSubjectNames;

        Options(String format, String colorMode, String paperSize,
                boolean showTeachers, boolean showRooms, boolean showSubjectNames) {
            this.format = FORMAT_JPG.equalsIgnoreCase(format) ? FORMAT_JPG : FORMAT_PDF;
            this.colorMode = GRAYSCALE.equalsIgnoreCase(colorMode) ? GRAYSCALE : COLOR;
            this.paperSize = A3.equalsIgnoreCase(paperSize) ? A3 : A4;
            this.showTeachers = showTeachers;
            this.showRooms = showRooms;
            this.showSubjectNames = showSubjectNames;
        }

        boolean isJpg() { return FORMAT_JPG.equals(format); }
        boolean isColor() { return COLOR.equals(colorMode); }
        boolean isA3() { return A3.equals(paperSize); }
    }

    static byte[] createPdf(JSONObject timetable, JSONObject subjectsData,
                            String mode, String selectedDate, Options options) throws Exception {
        if (timetable == null) throw new IllegalArgumentException("Rozvrh není načtený.");
        if (options == null) options = new Options(Options.FORMAT_PDF, Options.COLOR,
                Options.A4, true, true, true);

        RenderData data = prepareData(timetable, subjectsData);
        int pageWidth = options.isA3() ? 1191 : PAGE_WIDTH;
        int pageHeight = options.isA3() ? 842 : PAGE_HEIGHT;
        PdfDocument document = new PdfDocument();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(
                    pageWidth, pageHeight, 1).create();
            PdfDocument.Page page = document.startPage(info);
            Canvas canvas = page.getCanvas();
            canvas.scale(pageWidth / (float) PAGE_WIDTH, pageHeight / (float) PAGE_HEIGHT);
            drawPage(canvas, data, mode, selectedDate, options);
            document.finishPage(page);
            document.writeTo(output);
            return output.toByteArray();
        } finally {
            document.close();
            output.close();
        }
    }

    static byte[] createJpeg(JSONObject timetable, JSONObject subjectsData,
                             String mode, String selectedDate, Options options) throws Exception {
        if (timetable == null) throw new IllegalArgumentException("Rozvrh není načtený.");
        if (options == null) options = new Options(Options.FORMAT_JPG, Options.COLOR,
                Options.A4, true, true, true);

        RenderData data = prepareData(timetable, subjectsData);
        // Rozumná tisková kvalita bez zbytečně velké bitmapy a rizika vyčerpání paměti.
        float scale = options.isA3() ? 2.0f : 2.5f;
        int width = Math.round((options.isA3() ? 1191 : PAGE_WIDTH) * scale);
        int height = Math.round((options.isA3() ? 842 : PAGE_HEIGHT) * scale);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            Canvas canvas = new Canvas(bitmap);
            canvas.scale(width / (float) PAGE_WIDTH, height / (float) PAGE_HEIGHT);
            drawPage(canvas, data, mode, selectedDate, options);
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, output)) {
                throw new IllegalStateException("Obrázek JPG se nepodařilo zakódovat.");
            }
            return output.toByteArray();
        } finally {
            bitmap.recycle();
            output.close();
        }
    }

    private static final class RenderData {
        final ArrayList<JSONObject> hours;
        final ArrayList<JSONObject> days;
        final Map<String, String> subjectAbbrev;
        final Map<String, String> subjectNames;
        final Map<String, String> subjectNamesByAbbrev;
        final Map<String, String> teacherNames;
        final Map<String, String> roomNames;
        final Map<String, Integer> subjectColors;

        RenderData(ArrayList<JSONObject> hours, ArrayList<JSONObject> days,
                   Map<String, String> subjectAbbrev, Map<String, String> subjectNames,
                   Map<String, String> subjectNamesByAbbrev, Map<String, String> teacherNames,
                   Map<String, String> roomNames, Map<String, Integer> subjectColors) {
            this.hours = hours; this.days = days; this.subjectAbbrev = subjectAbbrev;
            this.subjectNames = subjectNames; this.subjectNamesByAbbrev = subjectNamesByAbbrev;
            this.teacherNames = teacherNames; this.roomNames = roomNames;
            this.subjectColors = subjectColors;
        }
    }

    private static RenderData prepareData(JSONObject timetable, JSONObject subjectsData) {
        ArrayList<JSONObject> hours = collect(timetable.optJSONArray("Hours"));
        ArrayList<JSONObject> days = collect(timetable.optJSONArray("Days"));
        hours.sort((a, b) -> Integer.compare(minutes(a.optString("BeginTime", "")),
                minutes(b.optString("BeginTime", ""))));
        days.sort((a, b) -> Integer.compare(a.optInt("DayOfWeek", 0), b.optInt("DayOfWeek", 0)));
        if (hours.isEmpty() || days.isEmpty()) {
            throw new IllegalArgumentException("Rozvrh neobsahuje žádné hodiny nebo dny.");
        }

        Map<String, String> subjectAbbrev = new HashMap<>();
        Map<String, String> subjectNames = new HashMap<>();
        Map<String, String> subjectNamesByAbbrev = new HashMap<>();
        Map<String, String> teacherNames = new HashMap<>();
        Map<String, String> roomNames = new HashMap<>();
        addSubjects(timetable.optJSONArray("Subjects"), subjectAbbrev,
                subjectNames, subjectNamesByAbbrev, false);
        if (subjectsData != null) {
            addSubjects(subjectsData.optJSONArray("Subjects"), subjectAbbrev,
                    subjectNames, subjectNamesByAbbrev, true);
        }
        addTeachers(timetable.optJSONArray("Teachers"), teacherNames);
        addRooms(timetable.optJSONArray("Rooms"), roomNames);
        Map<String, Integer> subjectColors = buildSubjectColors(
                timetable, subjectAbbrev, subjectNames);
        return new RenderData(hours, days, subjectAbbrev, subjectNames,
                subjectNamesByAbbrev, teacherNames, roomNames, subjectColors);
    }

    private static void drawPage(Canvas canvas, RenderData data, String mode,
                                 String selectedDate, Options options) {
        canvas.drawColor(PAPER);
        int layer = -1;
        if (!options.isColor()) {
            Paint grayscalePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            ColorMatrix matrix = new ColorMatrix();
            matrix.setSaturation(0f);
            grayscalePaint.setColorFilter(new ColorMatrixColorFilter(matrix));
            layer = canvas.saveLayer(new RectF(0, 0, PAGE_WIDTH, PAGE_HEIGHT), grayscalePaint);
        }
        // Export začíná přímo rozvrhem. Velký titulkový banner zde záměrně není.
        drawGrid(canvas, data.hours, data.days, data.subjectAbbrev, data.subjectNames,
                data.subjectNamesByAbbrev, data.teacherNames, data.roomNames,
                data.subjectColors, options);
        drawFooter(canvas, mode);
        if (layer >= 0) canvas.restoreToCount(layer);
    }

    private static void drawGrid(Canvas canvas, ArrayList<JSONObject> hours,
                                 ArrayList<JSONObject> days,
                                 Map<String, String> subjectAbbrev,
                                 Map<String, String> subjectNames,
                                 Map<String, String> subjectNamesByAbbrev,
                                 Map<String, String> teacherNames,
                                 Map<String, String> roomNames,
                                 Map<String, Integer> subjectColors, Options options) {
        final float left = 24f;
        final float top = 28f;
        final float tableWidth = PAGE_WIDTH - 48f;
        final float dayWidth = 82f;
        final float headerHeight = 42f;
        final float footerReserve = 48f;
        float availableRows = PAGE_HEIGHT - top - headerHeight - footerReserve;
        float rowHeight = Math.min(86f, availableRows / Math.max(1, days.size()));
        float colWidth = (tableWidth - dayWidth) / Math.max(1, hours.size());

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(HEADER_BG);
        canvas.drawRoundRect(new RectF(left, top, left + tableWidth, top + headerHeight),
                7, 7, p);

        drawCellText(canvas, "DEN", left + dayWidth / 2f, top + 25f,
                dayWidth - 8, 9.5f, INK, true, Paint.Align.CENTER);
        for (int i = 0; i < hours.size(); i++) {
            JSONObject hour = hours.get(i);
            float x = left + dayWidth + i * colWidth;
            String rawCaption = clean(hour.optString("Caption", String.valueOf(i + 1)));
            String caption = hourNumber(rawCaption, i + 1);
            String begin = clean(hour.optString("BeginTime", ""));
            String finish = clean(hour.optString("EndTime", ""));
            String time = begin.isEmpty() || finish.isEmpty() ? begin + finish : begin + "–" + finish;
            drawCellText(canvas, caption, x + colWidth / 2f,
                    top + 17f, colWidth - 6, 10f, INK, true, Paint.Align.CENTER);
            drawCellText(canvas, time, x + colWidth / 2f,
                    top + 32f, colWidth - 6, 7.2f,
                    MUTED, false, Paint.Align.CENTER);
        }
        p.setColor(Color.rgb(198, 210, 221));
        p.setStrokeWidth(0.6f);
        for (int i = 0; i <= hours.size(); i++) {
            float x = left + dayWidth + i * colWidth;
            canvas.drawLine(x, top + 5f, x, top + headerHeight - 1f, p);
        }

        String[] dayNames = {"", "PONDĚLÍ", "ÚTERÝ", "STŘEDA", "ČTVRTEK", "PÁTEK", "SOBOTA", "NEDĚLE"};
        float y = top + headerHeight;
        for (int dayIndex = 0; dayIndex < days.size(); dayIndex++) {
            JSONObject day = days.get(dayIndex);
            int dayNumber = day.optInt("DayOfWeek", 0);
            String dayName = dayNumber >= 1 && dayNumber <= 7 ? dayNames[dayNumber] : "DEN";
            String date = printableDate(day.optString("Date", ""));
            boolean alternate = dayIndex % 2 == 1;

            p.setColor(alternate ? Color.rgb(249, 251, 253) : Color.rgb(255, 255, 255));
            canvas.drawRect(left, y, left + tableWidth, y + rowHeight, p);
            p.setColor(GRID);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(0.7f);
            canvas.drawRect(left, y, left + tableWidth, y + rowHeight, p);
            p.setStyle(Paint.Style.FILL);

            p.setColor(DAY_BG);
            canvas.drawRect(left, y, left + dayWidth, y + rowHeight, p);
            drawCellText(canvas, dayName, left + dayWidth / 2f, y + rowHeight / 2f - 3f,
                    dayWidth - 7, 10.2f, NAVY, true, Paint.Align.CENTER);
            if (!date.isEmpty()) {
                drawCellText(canvas, date, left + dayWidth / 2f, y + rowHeight / 2f + 12f,
                        dayWidth - 7, 7.6f, MUTED, false, Paint.Align.CENTER);
            }

            JSONArray atoms = day.optJSONArray("Atoms");
            boolean hasLesson = false;
            for (int i = 0; i < hours.size(); i++) {
                JSONObject hour = hours.get(i);
                JSONObject atom = findAtom(atoms, hour.optString("Id", ""));
                if (atom != null) hasLesson = true;
                float x = left + dayWidth + i * colWidth;
                p.setColor(GRID);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.55f);
                canvas.drawRect(x, y, x + colWidth, y + rowHeight, p);
                p.setStyle(Paint.Style.FILL);
                if (atom != null) {
                    drawLessonCard(canvas, atom, x, y, colWidth, rowHeight,
                            subjectAbbrev, subjectNames, subjectNamesByAbbrev,
                            teacherNames, roomNames, subjectColors, options);
                }
            }

            if (!hasLesson) {
                String note = holidayName(date);
                if (note.isEmpty()) note = "Bez naplánované výuky";
                drawCellText(canvas, note, left + dayWidth + (tableWidth - dayWidth) / 2f,
                        y + rowHeight / 2f + 3f, tableWidth - dayWidth - 16f,
                        10f, MUTED, true, Paint.Align.CENTER);
            }
            y += rowHeight;
        }
    }

    private static void drawLessonCard(Canvas canvas, JSONObject atom,
                                       float x, float y, float width, float height,
                                       Map<String, String> subjectAbbrev,
                                       Map<String, String> subjectNames,
                                       Map<String, String> subjectNamesByAbbrev,
                                       Map<String, String> teacherNames,
                                       Map<String, String> roomNames,
                                       Map<String, Integer> subjectColors, Options options) {
        String subjectId = clean(atom.optString("SubjectId", ""));
        String abbrev = subjectAbbrev.getOrDefault(subjectId,
                clean(atom.optString("SubjectAbbrev", "")));
        String name = subjectNames.getOrDefault(subjectId,
                clean(atom.optString("SubjectName", "")));
        if (abbrev.isEmpty()) abbrev = name;
        if (name.isEmpty()) name = abbrev;
        if (abbrev.isEmpty()) abbrev = "Výuka";

        String teacher = teacherNames.getOrDefault(clean(atom.optString("TeacherId", "")),
                clean(atom.optString("TeacherAbbrev", atom.optString("TeacherName", ""))));
        String room = roomNames.getOrDefault(clean(atom.optString("RoomId", "")),
                clean(atom.optString("RoomAbbrev", atom.optString("RoomName", ""))));

        JSONObject change = atom.optJSONObject("Change");
        String changeType = change == null ? "" : clean(change.optString("ChangeType", ""));
        String changeText = change == null ? "" : clean(change.optString("Description", ""));
        if (change != null && changeText.isEmpty()) {
            changeText = clean(change.optString("TypeName", ""));
        }
        if (change != null && "Added".equalsIgnoreCase(changeType)) {
            String added = changeText;
            int colon = added.indexOf(':');
            if (colon >= 0) added = added.substring(colon + 1).trim();
            String[] parts = added.split(",");
            if (parts.length >= 3) {
                if (!parts[0].trim().isEmpty()) {
                    abbrev = parts[0].trim();
                    name = subjectNamesByAbbrev.getOrDefault(abbrev, abbrev);
                }
                if (!parts[1].trim().isEmpty()) teacher = parts[1].trim();
                if (!parts[2].trim().isEmpty()) room = parts[2].trim();
            }
        }
        boolean canceled = "Canceled".equalsIgnoreCase(changeType)
                || "Removed".equalsIgnoreCase(changeType);
        boolean changed = change != null && !changeType.isEmpty();
        int fill = canceled ? Color.rgb(255, 237, 238)
                : subjectColor(subjectColors, subjectId, name, abbrev);
        int stroke = canceled ? Color.rgb(210, 75, 82)
                : (changed ? Color.rgb(54, 157, 99) : Color.rgb(222, 229, 236));

        float inset = 2.4f;
        RectF card = new RectF(x + inset, y + inset, x + width - inset, y + height - inset);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(fill);
        canvas.drawRoundRect(card, 5, 5, p);
        p.setColor(stroke);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(changed || canceled ? 1.3f : 0.65f);
        canvas.drawRoundRect(card, 5, 5, p);
        p.setStyle(Paint.Style.FILL);

        float contentWidth = Math.max(14f, width - 10f);
        float centerX = x + width / 2f;
        float contentTop = y + 13f;
        if (canceled) {
            drawCellText(canvas, "ZRUŠENO", centerX, y + height / 2f + 3f,
                    contentWidth, 10f, Color.rgb(185, 48, 58), true, Paint.Align.CENTER);
            return;
        }

        if (height < 54f) {
            drawCellText(canvas, abbrev, centerX, y + height / 2f + 3f,
                    contentWidth, 11f, INK, true, Paint.Align.CENTER);
            return;
        }

        if (options.showRooms && !room.isEmpty()) {
            drawCellText(canvas, room, x + width - 6f, contentTop,
                    contentWidth * 0.62f, 7f, MUTED, true, Paint.Align.RIGHT);
        }
        drawCellText(canvas, abbrev, centerX, y + height * 0.47f,
                contentWidth, Math.min(16f, Math.max(11f, height * 0.22f)),
                INK, true, Paint.Align.CENTER);
        if (options.showSubjectNames && !name.isEmpty()
                && !name.equalsIgnoreCase(abbrev) && height >= 66f) {
            drawCellText(canvas, name, centerX, y + height * 0.47f + 12f,
                    contentWidth, 6.5f, MUTED, false, Paint.Align.CENTER);
        }
        if (options.showTeachers && !teacher.isEmpty()) {
            drawCellText(canvas, teacher, centerX, y + height - 8f,
                    contentWidth, 7f, MUTED, false, Paint.Align.CENTER);
        }
    }

    private static void drawFooter(Canvas canvas, String mode) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(GRID);
        p.setStrokeWidth(0.7f);
        canvas.drawLine(24, PAGE_HEIGHT - 34, PAGE_WIDTH - 24, PAGE_HEIGHT - 34, p);
        String stamp = new SimpleDateFormat("d. M. yyyy, HH:mm", Locale.forLanguageTag("cs-CZ"))
                .format(new Date());
        p.setColor(MUTED);
        p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        p.setTextSize(8);
        canvas.drawText("Vygenerováno v aplikaci Moje Známky  •  " + stamp,
                26, PAGE_HEIGHT - 19, p);
        p.setTextAlign(Paint.Align.RIGHT);
        p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        canvas.drawText("permanent".equals(mode) ? "STÁLÝ ROZVRH" : "ŠKOLNÍ ROZVRH",
                PAGE_WIDTH - 26, PAGE_HEIGHT - 19, p);
    }

    private static void addSubjects(JSONArray array, Map<String, String> abbrev,
                                   Map<String, String> names,
                                   Map<String, String> namesByAbbreviation,
                                   boolean fallback) {
        if (array == null) return;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            String id = fallback
                    ? item.optString("SubjectID", item.optString("Id", ""))
                    : item.optString("Id", "");
            String shortName = fallback
                    ? item.optString("Abbrev", item.optString("SubjectAbbrev", ""))
                    : item.optString("Abbrev", "");
            String fullName = fallback
                    ? item.optString("Name", item.optString("SubjectName", ""))
                    : item.optString("Name", "");
            id = clean(id);
            shortName = clean(shortName);
            fullName = clean(fullName);
            if (!id.isEmpty()) {
                if (!shortName.isEmpty()) abbrev.putIfAbsent(id, shortName);
                if (!fullName.isEmpty()) names.putIfAbsent(id, fullName);
            }
            if (!shortName.isEmpty() && !fullName.isEmpty()) {
                namesByAbbreviation.putIfAbsent(shortName, fullName);
            }
        }
    }

    private static void addTeachers(JSONArray array, Map<String, String> teachers) {
        if (array == null) return;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            String id = clean(item.optString("Id", ""));
            String value = clean(item.optString("Abbrev", item.optString("Name", "")));
            if (!id.isEmpty() && !value.isEmpty()) teachers.put(id, value);
        }
    }

    private static void addRooms(JSONArray array, Map<String, String> rooms) {
        if (array == null) return;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            String id = clean(item.optString("Id", ""));
            String value = clean(item.optString("Abbrev", item.optString("Name", "")));
            if (!id.isEmpty() && !value.isEmpty()) rooms.put(id, value);
        }
    }

    private static ArrayList<JSONObject> collect(JSONArray array) {
        ArrayList<JSONObject> result = new ArrayList<>();
        if (array == null) return result;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null) result.add(item);
        }
        return result;
    }

    private static JSONObject findAtom(JSONArray atoms, String hourId) {
        if (atoms == null || hourId == null) return null;
        for (int i = 0; i < atoms.length(); i++) {
            JSONObject atom = atoms.optJSONObject(i);
            if (atom != null && hourId.equals(atom.optString("HourId", ""))) return atom;
        }
        return null;
    }

    private static void drawCellText(Canvas canvas, String value, float x, float baseline,
                                     float maxWidth, float size, int color,
                                     boolean bold, Paint.Align align) {
        if (value == null || value.trim().isEmpty() || maxWidth <= 0) return;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        paint.setTextAlign(align);
        String line = value.replace('\n', ' ').trim();
        while (paint.measureText(line) > maxWidth && paint.getTextSize() > 5f) {
            paint.setTextSize(paint.getTextSize() - 0.5f);
        }
        if (paint.measureText(line) > maxWidth) {
            while (line.length() > 2 && paint.measureText(line + "…") > maxWidth) {
                line = line.substring(0, line.length() - 1);
            }
            line += "…";
        }
        canvas.drawText(line, x, baseline, paint);
    }

    // Dvanáct jemných, navzájem dobře rozlišitelných barev pro běžné školní předměty.
    private static final int[] SUBJECT_PALETTE = {
            Color.rgb(221, 235, 252), // matematika - modrá
            Color.rgb(250, 226, 229), // český jazyk - růžovočervená
            Color.rgb(235, 228, 250), // angličtina - levandulová
            Color.rgb(220, 241, 235), // němčina - mentolová
            Color.rgb(220, 239, 250), // fyzika - světle modrá
            Color.rgb(218, 242, 229), // chemie - mátová
            Color.rgb(228, 241, 214), // biologie - zelená
            Color.rgb(242, 239, 215), // zeměpis - olivová
            Color.rgb(249, 235, 213), // dějepis - písková
            Color.rgb(218, 239, 243), // informatika - tyrkysová
            Color.rgb(250, 229, 217), // výtvarná výchova - broskvová
            Color.rgb(243, 228, 240)  // tělesná výchova - růžovofialová
    };

    private static Map<String, Integer> buildSubjectColors(
            JSONObject timetable, Map<String, String> abbreviations,
            Map<String, String> names) {
        // TreeMap zajišťuje, že nerozpoznané předměty dostanou barvy ve stejném
        // pořadí i po opakovaném exportu, a to podle stabilního ID/názvu předmětu.
        TreeMap<String, SubjectDescriptor> descriptors = new TreeMap<>();
        for (String id : abbreviations.keySet()) {
            descriptors.put(id, new SubjectDescriptor(id,
                    names.getOrDefault(id, ""), abbreviations.getOrDefault(id, "")));
        }
        for (String id : names.keySet()) {
            SubjectDescriptor old = descriptors.get(id);
            descriptors.put(id, new SubjectDescriptor(id,
                    names.getOrDefault(id, old == null ? "" : old.name),
                    abbreviations.getOrDefault(id, old == null ? "" : old.abbreviation)));
        }
        JSONArray days = timetable.optJSONArray("Days");
        if (days != null) {
            for (int i = 0; i < days.length(); i++) {
                JSONObject day = days.optJSONObject(i);
                JSONArray atoms = day == null ? null : day.optJSONArray("Atoms");
                if (atoms == null) continue;
                for (int j = 0; j < atoms.length(); j++) {
                    JSONObject atom = atoms.optJSONObject(j);
                    if (atom == null) continue;
                    String id = clean(atom.optString("SubjectId", ""));
                    String name = clean(atom.optString("SubjectName", ""));
                    String abbreviation = clean(atom.optString("SubjectAbbrev", ""));
                    if (id.isEmpty()) id = "~" + normalizeSubject(name + " " + abbreviation);
                    if (id.equals("~")) continue;
                    SubjectDescriptor previous = descriptors.get(id);
                    if (previous == null || (previous.name.isEmpty() && !name.isEmpty())
                            || (previous.abbreviation.isEmpty() && !abbreviation.isEmpty())) {
                        descriptors.put(id, new SubjectDescriptor(id,
                                name.isEmpty() && previous != null ? previous.name : name,
                                abbreviation.isEmpty() && previous != null
                                        ? previous.abbreviation : abbreviation));
                    }
                }
            }
        }

        Map<String, Integer> result = new HashMap<>();
        Set<Integer> usedFallbackColors = new HashSet<>();
        ArrayList<SubjectDescriptor> unknown = new ArrayList<>();
        for (SubjectDescriptor descriptor : descriptors.values()) {
            int semantic = semanticSubjectColor(descriptor.name, descriptor.abbreviation);
            if (semantic != 0) {
                result.put(descriptor.id, semantic);
            } else {
                unknown.add(descriptor);
            }
        }

        // Přednostně se nerozpoznaným předmětům přidělí dosud nepoužitá barva z palety.
        // Pokud je předmětů více než 12, další barvy se odvodí jako pastelové odstíny
        // z jejich stabilního ID, s kontrolou kolizí v rámci celého rozvrhu.
        for (SubjectDescriptor descriptor : unknown) {
            int start = Math.floorMod((descriptor.id + "|" + descriptor.name + "|"
                    + descriptor.abbreviation).hashCode(), SUBJECT_PALETTE.length);
            int chosen = 0;
            for (int offset = 0; offset < SUBJECT_PALETTE.length; offset++) {
                int candidate = SUBJECT_PALETTE[(start + offset) % SUBJECT_PALETTE.length];
                if (!usedFallbackColors.contains(candidate)
                        && !containsColor(result, candidate)) {
                    chosen = candidate;
                    break;
                }
            }
            if (chosen == 0) {
                chosen = generatedPastelColor(descriptor.id + "|" + descriptor.name
                        + "|" + descriptor.abbreviation, result, usedFallbackColors);
            }
            result.put(descriptor.id, chosen);
            usedFallbackColors.add(chosen);
        }
        return result;
    }

    private static final class SubjectDescriptor {
        final String id;
        final String name;
        final String abbreviation;
        SubjectDescriptor(String id, String name, String abbreviation) {
            this.id = id;
            this.name = name == null ? "" : name;
            this.abbreviation = abbreviation == null ? "" : abbreviation;
        }
    }

    private static int semanticSubjectColor(String subjectName, String abbreviation) {
        String name = normalizeSubject(subjectName);
        String code = normalizeSubject(abbreviation);

        // Nejprve se vyhodnocuje celý název. Zabrání to záměně například
        // hudební výchovy se zkratkou M za matematiku.
        if (containsAny(name, "matematik", "mathemat", "algebra", "geometr")) return SUBJECT_PALETTE[0];
        if (containsAny(name, "cesky jazyk", "cesky", "cestina", "czech")) return SUBJECT_PALETTE[1];
        if (containsAny(name, "anglictina", "anglicky jazyk", "english")) return SUBJECT_PALETTE[2];
        if (containsAny(name, "nemcina", "nemecky jazyk", "german")) return SUBJECT_PALETTE[3];
        if (containsAny(name, "fyzika", "physics")) return SUBJECT_PALETTE[4];
        if (containsAny(name, "chemie", "chemistry")) return SUBJECT_PALETTE[5];
        if (containsAny(name, "biologie", "biology", "prirodopis", "prirodoved")) return SUBJECT_PALETTE[6];
        if (containsAny(name, "zemepis", "geografie", "geography")) return SUBJECT_PALETTE[7];
        if (containsAny(name, "dejepis", "historie", "history")) return SUBJECT_PALETTE[8];
        if (containsAny(name, "informatika", "programovani", "programming", "ict", "computer science", "digitalni technologie")) return SUBJECT_PALETTE[9];
        if (containsAny(name, "vytvarna", "vytvar", "kresleni", "design")
                || name.equals("art") || name.startsWith("art ")) return SUBJECT_PALETTE[10];
        if (containsAny(name, "telesna vychova", "telesna", "physical education", "sport")) return SUBJECT_PALETTE[11];

        // Zkratky se používají jako záloha, pokud server neposkytl celý název.
        if (name.isEmpty()) {
            if (code.equals("m")) return SUBJECT_PALETTE[0];
            if (code.equals("d")) return SUBJECT_PALETTE[8];
            if (code.equals("z")) return SUBJECT_PALETTE[7];
        }
        if (code.equals("cj") || code.equals("cjk") || code.equals("cest")) return SUBJECT_PALETTE[1];
        if (code.equals("aj") || code.equals("an")) return SUBJECT_PALETTE[2];
        if (code.equals("nj") || code.equals("ne")) return SUBJECT_PALETTE[3];
        if (code.equals("fy") || code.equals("fyz")) return SUBJECT_PALETTE[4];
        if (code.equals("ch") || code.equals("chem")) return SUBJECT_PALETTE[5];
        if (code.equals("bio") || code.equals("bi")) return SUBJECT_PALETTE[6];
        if (code.equals("zem")) return SUBJECT_PALETTE[7];
        if (code.equals("dej")) return SUBJECT_PALETTE[8];
        if (code.equals("inf") || code.equals("ict") || code.equals("it")) return SUBJECT_PALETTE[9];
        if (code.equals("vv") || code.equals("vyt")) return SUBJECT_PALETTE[10];
        if (code.equals("tv") || code.equals("tev")) return SUBJECT_PALETTE[11];
        return 0;
    }

    private static boolean containsAny(String value, String... needles) {
        for (String needle : needles) if (value.contains(needle)) return true;
        return false;
    }

    private static String normalizeSubject(String value) {
        if (value == null) return "";
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
        return normalized.replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static boolean containsColor(Map<String, Integer> colors, int candidate) {
        return colors.containsValue(candidate);
    }

    private static int generatedPastelColor(String key, Map<String, Integer> assigned,
                                            Set<Integer> usedFallback) {
        int hue = Math.floorMod(key == null ? 0 : key.hashCode(), 360);
        for (int step = 0; step < 360; step++) {
            float candidateHue = (hue + step * 137.508f) % 360f;
            int candidate = Color.HSVToColor(new float[]{candidateHue, 0.20f, 0.98f});
            if (!assigned.containsValue(candidate) && !usedFallback.contains(candidate)) {
                return candidate;
            }
        }
        // Prakticky nedosažitelná pojistka pro extrémně velký katalog předmětů.
        return Color.rgb(235, 235, 235);
    }

    private static int subjectColor(Map<String, Integer> colors, String subjectId,
                                    String name, String abbreviation) {
        if (subjectId != null && colors.containsKey(subjectId)) return colors.get(subjectId);
        String normalized = normalizeSubject((name == null ? "" : name) + " "
                + (abbreviation == null ? "" : abbreviation));
        if (colors.containsKey("~" + normalized)) return colors.get("~" + normalized);
        int semantic = semanticSubjectColor(name, abbreviation);
        if (semantic != 0) return semantic;
        return generatedPastelColor(normalized, colors, new HashSet<>(colors.values()));
    }

    private static String hourNumber(String caption, int fallback) {
        if (caption == null || caption.trim().isEmpty()) return String.valueOf(fallback);
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\d+").matcher(caption);
        return matcher.find() ? matcher.group() : caption.trim();
    }

    private static int minutes(String value) {
        try {
            String[] parts = value.split(":");
            return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
        } catch (Exception e) {
            return Integer.MAX_VALUE;
        }
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private static String printableDate(String raw) {
        if (raw == null) return "";
        String value = raw.trim();
        if (value.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
            return value.substring(8, 10) + ". " + value.substring(5, 7) + ".";
        }
        for (String pattern : new String[]{"d.M.yyyy", "dd.MM.yyyy", "d. M. yyyy"}) {
            try {
                SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.forLanguageTag("cs-CZ"));
                parser.setLenient(false);
                Date date = parser.parse(value);
                return new SimpleDateFormat("dd. MM.", Locale.forLanguageTag("cs-CZ")).format(date);
            } catch (Exception ignored) { }
        }
        return "";
    }

    private static String dateRange(ArrayList<JSONObject> days) {
        String first = "";
        String last = "";
        for (JSONObject day : days) {
            String date = printableDateLong(day.optString("Date", ""));
            if (date.isEmpty()) continue;
            if (first.isEmpty()) first = date;
            last = date;
        }
        if (first.isEmpty()) return "";
        if (first.equals(last)) return first;
        return first + " – " + last;
    }

    private static String printableDateLong(String raw) {
        if (raw == null) return "";
        String value = raw.trim();
        if (value.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
            return value.substring(8, 10) + ". " + value.substring(5, 7)
                    + ". " + value.substring(0, 4);
        }
        for (String pattern : new String[]{"d.M.yyyy", "dd.MM.yyyy", "d. M. yyyy"}) {
            try {
                SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.forLanguageTag("cs-CZ"));
                parser.setLenient(false);
                Date date = parser.parse(value);
                return new SimpleDateFormat("dd. MM. yyyy", Locale.forLanguageTag("cs-CZ")).format(date);
            } catch (Exception ignored) { }
        }
        return "";
    }

    private static String formatSelectedDate(String selectedDate) {
        if (selectedDate == null || !selectedDate.matches("\\d{4}-\\d{2}-\\d{2}")) return "ŠKOLNÍ ROZVRH";
        return selectedDate.substring(8, 10) + ". " + selectedDate.substring(5, 7)
                + ". " + selectedDate.substring(0, 4);
    }

    private static String holidayName(String dateLabel) {
        if (dateLabel == null) return "";
        String[] parts = dateLabel.trim().split("\\.");
        if (parts.length < 2) return "";
        int day;
        int month;
        try {
            day = Integer.parseInt(parts[0].trim());
            month = Integer.parseInt(parts[1].trim());
        } catch (NumberFormatException e) {
            return "";
        }
        String monthDay = String.format(Locale.US, "%02d-%02d", month, day);
        switch (monthDay) {
            case "01-01": return "Nový rok";
            case "05-01": return "Svátek práce";
            case "05-08": return "Den vítězství";
            case "07-05": return "Cyril a Metoděj";
            case "07-06": return "Mistr Jan Hus";
            case "09-28": return "Den české státnosti";
            case "10-28": return "Vznik Československa";
            case "11-17": return "Den boje za svobodu a demokracii";
            case "12-24": return "Štědrý den";
            case "12-25": return "1. svátek vánoční";
            case "12-26": return "2. svátek vánoční";
        }
        return "";
    }
}
