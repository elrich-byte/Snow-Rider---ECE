package snowride.model;

/** Piste de ski : arc orienté vers le bas, caractérisé par sa couleur. */
public final class Piste extends Troncon {
    private final Couleur couleur;

    public Piste(String id, String nom, Point depart, Point arrivee, double longueur, Couleur couleur) {
        super(id, nom, depart, arrivee, longueur);
        this.couleur = couleur;
    }

    public Couleur couleur() {
        return couleur;
    }

    /** Durée = longueur / vitesse moyenne de la couleur (hypothèse H4). */
    @Override
    public double duree() {
        return longueur() / couleur.vitesse();
    }

    @Override
    public boolean estPiste() {
        return true;
    }

    @Override
    public String categorie() {
        return "Piste";
    }

    @Override
    public String detail() {
        return couleur.libelle();
    }
}
