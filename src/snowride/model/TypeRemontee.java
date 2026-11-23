package snowride.model;

/** Types de remontées mécaniques qu'un usager peut accepter ou refuser. */
public enum TypeRemontee {
    TELESKI("Téléski"),
    TELESIEGE("Télésiège"),
    TELECABINE("Télécabine"),
    TELEPHERIQUE("Téléphérique"),
    TAPIS("Tapis");

    private final String libelle;

    TypeRemontee(String libelle) {
        this.libelle = libelle;
    }

    /** @return le nom du type, avec accents, pour l'affichage */
    public String libelle() {
        return libelle;
    }
}
