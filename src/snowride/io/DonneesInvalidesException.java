package snowride.io;

import java.util.List;

/** Levée quand un fichier de domaine est mal formé ou contient des données incohérentes. */
public class DonneesInvalidesException extends Exception {
    private static final long serialVersionUID = 1L;
    private final transient List<String> erreurs;

    public DonneesInvalidesException(String fichier, List<String> erreurs) {
        super("Le fichier « " + fichier + " » contient " + erreurs.size()
                + (erreurs.size() > 1 ? " erreurs" : " erreur"));
        this.erreurs = List.copyOf(erreurs);
    }

    /** @return les erreurs, dans l'ordre du fichier */
    public List<String> erreurs() {
        return erreurs;
    }
}
