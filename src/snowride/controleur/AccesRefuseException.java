package snowride.controleur;

/** Levée quand une action réservée aux gestionnaires est demandée sans authentification. */
public class AccesRefuseException extends Exception {
    private static final long serialVersionUID = 1L;

    public AccesRefuseException(String message) {
        super(message);
    }
}
