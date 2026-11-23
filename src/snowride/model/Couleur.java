package snowride.model;

/**
 * Niveau de difficulté d'une piste selon la classification française.
 * Chaque couleur porte une vitesse moyenne de descente, utilisée pour estimer
 * la durée d'une piste (hypothèse H4 du cahier des charges).
 */
public enum Couleur {
    VERTE(1, "verte", 5.5),
    BLEUE(2, "bleue", 8.0),
    ROUGE(3, "rouge", 10.0),
    NOIRE(4, "noire", 9.0);

    private final int niveau;
    private final String libelle;
    private final double vitesse;

    Couleur(int niveau, String libelle, double vitesse) {
        this.niveau = niveau;
        this.libelle = libelle;
        this.vitesse = vitesse;
    }

    /** @return le rang de difficulté, de 1 (verte) à 4 (noire) */
    public int niveau() {
        return niveau;
    }

    /** @return le nom de la couleur en minuscules, pour l'affichage */
    public String libelle() {
        return libelle;
    }

    /** @return la vitesse moyenne de descente en mètres par seconde */
    public double vitesse() {
        return vitesse;
    }

    /**
     * Retrouve une couleur à partir de son nom, sans tenir compte de la casse.
     *
     * @param texte nom lu dans un fichier ou saisi par l'utilisateur
     * @return la couleur correspondante
     * @throws IllegalArgumentException si le nom ne correspond à aucune couleur
     */
    public static Couleur lire(String texte) {
        String t = texte.trim().toUpperCase();
        if (t.endsWith("E") || t.endsWith("R")) {
            for (Couleur c : values()) {
                if (c.name().equals(t) || c.name().startsWith(t)) {
                    return c;
                }
            }
        }
        // accepte aussi « VERT », « BLEU », « NOIR »
        for (Couleur c : values()) {
            if (c.name().startsWith(t) && t.length() >= 4) {
                return c;
            }
        }
        throw new IllegalArgumentException("couleur inconnue : " + texte);
    }
}
