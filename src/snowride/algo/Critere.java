package snowride.algo;

/** Critère optimisé par une recherche d'itinéraire. */
public enum Critere {
    DUREE("Le plus rapide"),
    DISTANCE("Le plus court"),
    MOINS_REMONTEES("Le moins de remontées"),
    PLUS_FACILE("Le plus facile"),
    /** Extension multicritère : combinaison pondérée de la durée, de la difficulté et des remontées. */
    PERSONNALISE("Personnalisé (multicritère)");

    private final String libelle;

    Critere(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }

    @Override
    public String toString() {
        return libelle;
    }
}
