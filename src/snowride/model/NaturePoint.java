package snowride.model;

/** Nature d'un point du domaine. */
public enum NaturePoint {
    /** Point par lequel on entre dans le domaine et où l'on revient (village, parking). */
    ENTREE("Point d'entrée"),
    /** Point haut, sans piste qui y arrive. */
    POINT_HAUT("Point haut"),
    /** Point intermédiaire : gare de remontée, intersection de pistes. */
    CROISEMENT("Croisement");

    private final String libelle;

    NaturePoint(String libelle) {
        this.libelle = libelle;
    }

    /** @return le nom de la nature pour l'affichage */
    public String libelle() {
        return libelle;
    }
}
