package snowride.model;

/**
 * Remontée mécanique : arc orienté de la gare de départ vers la gare d'arrivée.
 * <p>
 * Depuis l'évolution des besoins du livrable 3, une remontée a aussi une capacité : le nombre
 * maximal de skieurs qu'elle transporte en une heure (hypothèse H14 révisée). C'est la capacité
 * de l'arc dans le réseau de transport étudié par {@link snowride.algo.Saturation}.
 */
public final class Remontee extends Troncon {
    private final TypeRemontee type;
    private final double dureeTrajet;
    private final double attente;
    private final double capacite;

    /**
     * Remontée dont la capacité n'est pas connue : on prend la valeur typique de son type
     * ({@link #capaciteParDefaut(TypeRemontee)}).
     *
     * @param dureeTrajet durée du trajet en secondes
     * @param attente     attente moyenne au départ, en secondes
     */
    public Remontee(String id, String nom, Point depart, Point arrivee, double longueur,
                    TypeRemontee type, double dureeTrajet, double attente) {
        this(id, nom, depart, arrivee, longueur, type, dureeTrajet, attente, capaciteParDefaut(type));
    }

    /**
     * @param dureeTrajet durée du trajet en secondes
     * @param attente     attente moyenne au départ, en secondes
     * @param capacite    nombre maximal de skieurs transportés par heure, strictement positif
     */
    public Remontee(String id, String nom, Point depart, Point arrivee, double longueur,
                    TypeRemontee type, double dureeTrajet, double attente, double capacite) {
        super(id, nom, depart, arrivee, longueur);
        this.type = type;
        this.dureeTrajet = dureeTrajet;
        this.attente = attente;
        this.capacite = capacite;
    }

    /**
     * Capacité retenue quand le fichier de domaine ne la donne pas. Ce sont des ordres de
     * grandeur courants pour chaque type d'installation, à remplacer par les valeurs réelles
     * de la station.
     *
     * @return une capacité en skieurs par heure
     */
    public static double capaciteParDefaut(TypeRemontee type) {
        return switch (type) {
            case TELESKI -> 900;
            case TELESIEGE -> 2000;
            case TELECABINE -> 2000;
            case TELEPHERIQUE -> 1000;
            case TAPIS -> 800;
        };
    }

    public TypeRemontee type() {
        return type;
    }

    /** @return la durée du trajet seul, en secondes */
    public double dureeTrajet() {
        return dureeTrajet;
    }

    /** @return l'attente moyenne, en secondes */
    public double attente() {
        return attente;
    }

    /** @return le nombre maximal de skieurs transportés par heure */
    public double capacite() {
        return capacite;
    }

    /** Durée = trajet + attente moyenne (hypothèse H4). */
    @Override
    public double duree() {
        return dureeTrajet + attente;
    }

    @Override
    public boolean estPiste() {
        return false;
    }

    @Override
    public String categorie() {
        return type.libelle();
    }

    @Override
    public String detail() {
        return type.libelle().toLowerCase();
    }
}
