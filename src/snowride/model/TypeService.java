package snowride.model;

/** Infrastructures rattachées à un point du domaine (hypothèse H12). */
public enum TypeService {
    SANITAIRES("Sanitaires"),
    SALLE_HORS_SAC("Salle hors-sac"),
    RESTAURANT("Restaurant"),
    POSTE_SECOURS("Poste de secours");

    private final String libelle;

    TypeService(String libelle) {
        this.libelle = libelle;
    }

    /** @return le nom du service pour l'affichage */
    public String libelle() {
        return libelle;
    }
}
