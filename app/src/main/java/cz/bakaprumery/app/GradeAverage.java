package cz.bakaprumery.app;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Vážený průměr známek – stejné pravidlo pro aplikaci i oznámení. */
final class GradeAverage {
    private GradeAverage() { }

    /** Jedna známka předmětu pro výpočet průměru. */
    static final class Entry {
        final String key;
        final String value;
        final double weight;
        final boolean points;

        Entry(String key, String value, double weight, boolean points) {
            this.key = key;
            this.value = value == null ? "" : value;
            this.weight = weight <= 0 ? 1 : weight;
            this.points = points;
        }
    }

    /** „1“ až „5“, „1-“ až „4-“ (mínus = +0,5). Jinak IllegalArgumentException. */
    static double gradeToNumber(String raw) {
        String value = raw.trim()
                .replace('−', '-')
                .replace('–', '-');
        if (value.matches("[1-4]-")) {
            return Character.getNumericValue(value.charAt(0)) + 0.5;
        }
        if (value.matches("[1-5]")) {
            return Double.parseDouble(value);
        }
        throw new IllegalArgumentException("Zadej známku 1–5, případně s mínusem.");
    }

    /** Vážený průměr bez bodových a nečíselných známek a bez známek s klíči v exclude. */
    static double of(List<Entry> entries, Set<String> exclude) {
        double sum = 0;
        double weights = 0;
        for (Entry entry : entries) {
            if (entry.points || (exclude != null && exclude.contains(entry.key))) continue;
            try {
                sum += gradeToNumber(entry.value) * entry.weight;
                weights += entry.weight;
            } catch (IllegalArgumentException ignored) {
                // Nečíselnou známku (např. „N“, „A“) přeskočíme.
            }
        }
        return weights == 0 ? Double.NaN : sum / weights;
    }

    /** „průměr 1,80 → 2,10“, „průměr 2,10“ (první známka), nebo "" když průměr nejde spočítat. */
    static String change(List<Entry> entries, Set<String> newKeys) {
        double after = of(entries, null);
        if (Double.isNaN(after)) return "";
        double before = of(entries, newKeys);
        if (Double.isNaN(before) || format(before).equals(format(after))) {
            return "průměr " + format(after);
        }
        return "průměr " + format(before) + " → " + format(after);
    }

    static String format(double value) {
        return new DecimalFormat("0.00",
                DecimalFormatSymbols.getInstance(Locale.forLanguageTag("cs-CZ"))).format(value);
    }
}
