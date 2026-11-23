package snowride.util;

import java.util.Locale;

/** Mise en forme des durées et des distances, commune aux deux interfaces. */
public final class Formats {
    private Formats() {
    }

    /**
     * @param secondes durée en secondes
     * @return « 25 min » ou « 1 h 05 »
     */
    public static String duree(double secondes) {
        long minutes = Math.round(secondes / 60.0);
        if (minutes < 60) {
            return minutes + " min";
        }
        return String.format("%d h %02d", minutes / 60, minutes % 60);
    }

    /**
     * @param metres distance en mètres
     * @return « 850 m » ou « 4,1 km »
     */
    public static String distance(double metres) {
        if (metres < 1000) {
            return Math.round(metres) + " m";
        }
        return String.format(Locale.FRANCE, "%.1f km", metres / 1000.0);
    }

    /** @return le nom avec « s » si la quantité dépasse 1 */
    public static String pluriel(int n, String nom) {
        return n + " " + nom + (n > 1 ? "s" : "");
    }
}
