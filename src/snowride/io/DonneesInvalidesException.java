package snowride.io;

import java.util.List;

/**
 * Levée quand un fichier de domaine est mal formé ou contient des données incohérentes.
 * Elle transporte la liste complète des erreurs relevées, pour les afficher en une fois.
 */
public class DonneesInvalidesException extends Exception {
    private static final long serialVersionUID = 1L;
    private final transient List<String> erreurs;

    /**
     * @param fichier nom du fichier en cause
     * @param erreurs erreurs relevées, chacune précédée de son numéro de ligne
     */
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
