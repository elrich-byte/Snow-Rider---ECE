package snowride.algo;

import snowride.model.Troncon;
import snowride.util.Formats;

/**
 * Grandeur sur laquelle porte la limite d'un parcours de glisse (hypothèse H17) : la durée,
 * la distance ou le nombre de descentes. Chaque valeur associe à un tronçon sa consommation
 * de la limite, c'est-à-dire la valuation de l'arc utilisée par le parcours.
 */
public enum NatureLimite {
    /** Durée totale, en secondes. */
    DUREE("Durée", "minutes"),
    /** Distance totale, en mètres. */
    DISTANCE("Distance", "kilomètres"),
    /** Nombre de pistes empruntées. */
    DESCENTES("Nombre de descentes", "descentes");

    private final String libelle;
    private final String unite;

    NatureLimite(String libelle, String unite) {
        this.libelle = libelle;
        this.unite = unite;
    }

    public String libelle() {
        return libelle;
    }

    /** @return l'unité dans laquelle l'usager saisit la limite */
    public String unite() {
        return unite;
    }

    /** @return la valeur interne (secondes, mètres ou descentes) d'une limite saisie dans {@link #unite()} */
    public double depuisSaisie(double saisie) {
        return switch (this) {
            case DUREE -> saisie * 60.0;
            case DISTANCE -> saisie * 1000.0;
            case DESCENTES -> saisie;
        };
    }

    /** @return ce que le tronçon consomme de la limite : sa durée, sa longueur, ou 1 pour une piste */
    public double cout(Troncon t) {
        return switch (this) {
            case DUREE -> t.duree();
            case DISTANCE -> t.longueur();
            case DESCENTES -> t.estPiste() ? 1.0 : 0.0;
        };
    }

    /** @return une valeur interne mise en forme pour l'affichage, arrondie vers le haut */
    public String formater(double valeur) {
        return switch (this) {
            case DUREE -> Formats.duree(Math.ceil(valeur / 60.0) * 60.0);
            case DISTANCE -> Formats.distance(Math.ceil(valeur / 100.0) * 100.0);
            case DESCENTES -> Formats.pluriel((int) Math.ceil(valeur), "descente");
        };
    }

    @Override
    public String toString() {
        return libelle;
    }
}
