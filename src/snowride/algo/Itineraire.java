package snowride.algo;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import snowride.model.Couleur;
import snowride.model.Piste;
import snowride.model.Point;
import snowride.model.Troncon;

/**
 * Chemin dans le graphe : suite de tronçons consécutifs partant d'un point donné.
 * Sert aussi bien aux itinéraires qu'aux parcours de glisse.
 */
public final class Itineraire {
    private final Point depart;
    private final List<Troncon> etapes;

    /**
     * @param depart point de départ (utile quand la liste d'étapes est vide)
     * @param etapes tronçons dans l'ordre de parcours
     */
    public Itineraire(Point depart, List<Troncon> etapes) {
        this.depart = depart;
        this.etapes = List.copyOf(etapes);
    }

    public Point depart() {
        return depart;
    }

    /** @return le dernier point atteint */
    public Point arrivee() {
        return etapes.isEmpty() ? depart : etapes.get(etapes.size() - 1).arrivee();
    }

    public List<Troncon> etapes() {
        return etapes;
    }

    public boolean estVide() {
        return etapes.isEmpty();
    }

    /** @return la durée totale en secondes */
    public double duree() {
        return etapes.stream().mapToDouble(Troncon::duree).sum();
    }

    /** @return la distance totale en mètres */
    public double distance() {
        return etapes.stream().mapToDouble(Troncon::longueur).sum();
    }

    /** @return la distance parcourue sur les pistes, en mètres */
    public double distanceDescente() {
        return etapes.stream().filter(Troncon::estPiste).mapToDouble(Troncon::longueur).sum();
    }

    /** @return la durée passée sur les pistes, en secondes */
    public double dureeDescente() {
        return etapes.stream().filter(Troncon::estPiste).mapToDouble(Troncon::duree).sum();
    }

    /** @return le dénivelé descendu, en mètres (valeur positive) */
    public int deniveleNegatif() {
        return -etapes.stream().mapToInt(Troncon::denivele).filter(d -> d < 0).sum();
    }

    /** @return le dénivelé monté, en mètres */
    public int denivelePositif() {
        return etapes.stream().mapToInt(Troncon::denivele).filter(d -> d > 0).sum();
    }

    public int nbRemontees() {
        return (int) etapes.stream().filter(t -> !t.estPiste()).count();
    }

    public int nbDescentes() {
        return (int) etapes.stream().filter(Troncon::estPiste).count();
    }

    /** @return le nombre de pistes empruntées, par couleur */
    public Map<Couleur, Integer> repartition() {
        Map<Couleur, Integer> r = new EnumMap<>(Couleur.class);
        for (Troncon t : etapes) {
            if (t instanceof Piste p) {
                r.merge(p.couleur(), 1, Integer::sum);
            }
        }
        return r;
    }

    /** @return la piste la plus difficile du chemin, ou {@code null} s'il n'y a aucune piste */
    public Couleur couleurLaPlusDifficile() {
        Couleur max = null;
        for (Troncon t : etapes) {
            if (t instanceof Piste p && (max == null || p.couleur().niveau() > max.niveau())) {
                max = p.couleur();
            }
        }
        return max;
    }
}
