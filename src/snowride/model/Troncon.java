package snowride.model;

/**
 * Piste ou remontée reliant deux points, parcourue dans un seul sens :
 * c'est un arc du graphe orienté (hypothèse H3).
 */
public abstract class Troncon {
    private final String id;
    private final String nom;
    private final Point depart;
    private final Point arrivee;
    private final double longueur;
    private boolean ouvert = true;
    private String motif = "";

    /**
     * @param id       identifiant unique dans le domaine
     * @param nom      nom affiché
     * @param depart   point de départ
     * @param arrivee  point d'arrivée
     * @param longueur longueur en mètres
     */
    protected Troncon(String id, String nom, Point depart, Point arrivee, double longueur) {
        this.id = id;
        this.nom = nom;
        this.depart = depart;
        this.arrivee = arrivee;
        this.longueur = longueur;
    }

    public String id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    public Point depart() {
        return depart;
    }

    public Point arrivee() {
        return arrivee;
    }

    /** @return la longueur en mètres */
    public double longueur() {
        return longueur;
    }

    /** @return la différence d'altitude entre l'arrivée et le départ, en mètres */
    public int denivele() {
        return arrivee.altitude() - depart.altitude();
    }

    public boolean estOuvert() {
        return ouvert;
    }

    /** @return le motif de la fermeture, ou une chaîne vide */
    public String motif() {
        return motif;
    }

    /**
     * Change l'état du tronçon.
     *
     * @param ouvert nouvel état
     * @param motif  motif de fermeture (ignoré à l'ouverture)
     */
    public void setEtat(boolean ouvert, String motif) {
        this.ouvert = ouvert;
        this.motif = ouvert || motif == null ? "" : motif.trim();
    }

    /** @return la durée de parcours estimée, en secondes */
    public abstract double duree();

    /** @return vrai pour une piste, faux pour une remontée */
    public abstract boolean estPiste();

    /** @return « Piste » ou le type de remontée, pour l'affichage */
    public abstract String categorie();

    /** @return un détail court : couleur de la piste ou type de remontée */
    public abstract String detail();

    @Override
    public String toString() {
        return categorie() + " " + nom;
    }
}
