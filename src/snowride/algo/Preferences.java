package snowride.algo;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import snowride.model.Couleur;
import snowride.model.Piste;
import snowride.model.Remontee;
import snowride.model.Troncon;
import snowride.model.TypeRemontee;

/**
 * Critères et préférences d'un usager (cas d'utilisation UC5).
 * Les préférences servent de filtre sur les arcs du graphe : un tronçon refusé est
 * simplement ignoré par les algorithmes (hypothèse H11).
 */
public final class Preferences {
    private Couleur couleurMax = Couleur.NOIRE;
    private final Set<TypeRemontee> remonteesRefusees = EnumSet.noneOf(TypeRemontee.class);
    private final Set<String> tronconsEvites = new HashSet<>();
    private Critere critere = Critere.DUREE;
    private int poidsDuree = 5;
    private int poidsDifficulte = 5;
    private int poidsRemontees = 5;

    public Couleur couleurMax() {
        return couleurMax;
    }

    /** Fixe la couleur de piste la plus difficile acceptée. */
    public void setCouleurMax(Couleur couleurMax) {
        this.couleurMax = couleurMax;
    }

    /** @return les types de remontées refusés (modifiable) */
    public Set<TypeRemontee> remonteesRefusees() {
        return remonteesRefusees;
    }

    /** @return les identifiants des tronçons à éviter (modifiable) */
    public Set<String> tronconsEvites() {
        return tronconsEvites;
    }

    public Critere critere() {
        return critere;
    }

    public void setCritere(Critere critere) {
        this.critere = critere;
    }

    public int poidsDuree() {
        return poidsDuree;
    }

    public int poidsDifficulte() {
        return poidsDifficulte;
    }

    public int poidsRemontees() {
        return poidsRemontees;
    }

    /**
     * Fixe les poids du critère personnalisé, chacun entre 0 et 10.
     *
     * @throws IllegalArgumentException si un poids sort de l'intervalle ou si tous sont nuls
     */
    public void setPoids(int duree, int difficulte, int remontees) {
        if (duree < 0 || difficulte < 0 || remontees < 0 || duree > 10 || difficulte > 10 || remontees > 10) {
            throw new IllegalArgumentException("chaque poids doit être compris entre 0 et 10");
        }
        if (duree + difficulte + remontees == 0) {
            throw new IllegalArgumentException("au moins un poids doit être non nul");
        }
        this.poidsDuree = duree;
        this.poidsDifficulte = difficulte;
        this.poidsRemontees = remontees;
    }

    /**
     * @return vrai si le tronçon est ouvert et compatible avec les préférences
     */
    public boolean accepte(Troncon t) {
        return t.estOuvert() && compatible(t);
    }

    /**
     * @return vrai si le tronçon respecte les préférences, sans regarder s'il est ouvert
     */
    public boolean compatible(Troncon t) {
        if (tronconsEvites.contains(t.id())) {
            return false;
        }
        if (t instanceof Piste p) {
            return p.couleur().niveau() <= couleurMax.niveau();
        }
        return !remonteesRefusees.contains(((Remontee) t).type());
    }

    /**
     * Coût d'un tronçon pour le critère personnalisé (extension multicritère).
     * Somme pondérée de trois termes ramenés à des ordres de grandeur comparables :
     * la durée en minutes, la difficulté (0 pour une verte, 6 pour une noire) et une
     * pénalité fixe de 5 par remontée.
     */
    public double coutPersonnalise(Troncon t) {
        double minutes = t.duree() / 60.0;
        double difficulte = t instanceof Piste p ? (p.couleur().niveau() - 1) * 2.0 : 0.0;
        double remontee = t.estPiste() ? 0.0 : 5.0;
        return poidsDuree * minutes + poidsDifficulte * difficulte + poidsRemontees * remontee;
    }
}
