package com.botree.admin.alert;

/**
 * Single source of truth for alert-card visuals. Both mobile + web use these
 * canonical hex + icon mappings so a CRITICAL is always the same red
 * everywhere. Status (OPEN/ACKED/RESOLVED) gets its own secondary chip color.
 */
public final class AlertDisplayStyle {

    private AlertDisplayStyle() {}

    /** Primary card color — drives the severity stripe on the left of the card. */
    public static String colorFor(String alertType) {
        if (alertType == null) return "#808080";
        return switch (alertType.toUpperCase()) {
            case "CRITICAL" -> "#D32F2F"; // red 700
            case "WARNING"  -> "#F57C00"; // orange 700
            case "INFO"     -> "#1976D2"; // blue 700
            default         -> "#616161"; // grey 700
        };
    }

    /** Short emoji / unicode icon for the severity — used in list cards + push bodies. */
    public static String iconFor(String alertType) {
        if (alertType == null) return "🔔";
        return switch (alertType.toUpperCase()) {
            case "CRITICAL" -> "🔥";
            case "WARNING"  -> "⚠️";
            case "INFO"     -> "ℹ️";
            default         -> "🔔";
        };
    }

    /** Secondary chip color for the alert status. */
    public static String statusColorFor(String status) {
        if (status == null) return "#616161";
        return switch (status.toUpperCase()) {
            case "OPEN"      -> "#D32F2F"; // red — needs attention
            case "ACKED"     -> "#F57C00"; // orange — picked up
            case "RESOLVED"  -> "#388E3C"; // green — done
            case "DISMISSED" -> "#616161"; // grey — won't fix / not applicable
            default          -> "#616161";
        };
    }

    /**
     * 0..3 severity rank so mobile can sort or filter numerically without
     * string comparisons.
     */
    public static int severityRank(String alertType) {
        if (alertType == null) return 0;
        return switch (alertType.toUpperCase()) {
            case "CRITICAL" -> 3;
            case "WARNING"  -> 2;
            case "INFO"     -> 1;
            default         -> 0;
        };
    }
}
