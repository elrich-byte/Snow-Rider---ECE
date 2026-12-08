package snowride.algo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import snowride.model.Couleur;
import snowride.model.Domaine;
import snowride.model.Piste;
import snowride.model.Point;
import snowride.model.Troncon;

/** Recherche de plus courts chemins par l'algorithme de Dijkstra. */
public final class PlusCourtChemin {
    private PlusCourtChemin() {
    }

    /** Entrée du tas : un point et le coût avec lequel il a été atteint. */
    private record Noeud(Point point, double cout) {
    }

    /** Résultat d'un Dijkstra depuis une source. */
    public record Resultat(Map<Point, Double> cout, Map<Point, Troncon> pred) {
        /** @return le coût pour atteindre le point, ou l'infini s'il est inatteignable */
        public double cout(Point p) {
            return cout.getOrDefault(p, Double.POSITIVE_INFINITY);
        }
    }

    /** Calcule les plus courts chemins depuis une source vers tous les points atteignables. */
    public static Resultat dijkstra(Domaine domaine, Point source, Predicate<Troncon> filtre,
                                    ToDoubleFunction<Troncon> cout, boolean inverse) {
        Map<Point, Double> dist = new HashMap<>();
        Map<Point, Troncon> pred = new HashMap<>();
        Set<Point> traites = new HashSet<>();
        PriorityQueue<Noeud> tas = new PriorityQueue<>((a, b) -> Double.compare(a.cout(), b.cout()));
        dist.put(source, 0.0);
        tas.add(new Noeud(source, 0.0));
        while (!tas.isEmpty()) {
            Noeud n = tas.poll();
            if (!traites.add(n.point())) {
                continue; // entrée périmée : le point a déjà été traité avec un meilleur coût
            }
            List<Troncon> arcs = inverse ? domaine.entrants(n.point()) : domaine.sortants(n.point());
            for (Troncon t : arcs) {
                if (!filtre.test(t)) {
                    continue;
                }
                Point voisin = inverse ? t.depart() : t.arrivee();
                double c = n.cout() + cout.applyAsDouble(t);
                if (c < dist.getOrDefault(voisin, Double.POSITIVE_INFINITY)) {
                    dist.put(voisin, c);
                    pred.put(voisin, t);
                    tas.add(new Noeud(voisin, c));
                }
            }
        }
        return new Resultat(dist, pred);
    }

    /** Plus court chemin entre deux points pour un coût donné. */
    public static Optional<Itineraire> chemin(Domaine domaine, Point depart, Point arrivee,
                                              Predicate<Troncon> filtre, ToDoubleFunction<Troncon> cout) {
        Resultat r = dijkstra(domaine, depart, filtre, cout, false);
        if (!r.cout().containsKey(arrivee)) {
            return Optional.empty();
        }
        List<Troncon> etapes = new ArrayList<>();
        Point p = arrivee;
        while (p != depart) {
            Troncon t = r.pred().get(p);
            etapes.add(t);
            p = t.depart();
        }
        Collections.reverse(etapes);
        return Optional.of(new Itineraire(depart, etapes));
    }

    /** Itinéraire entre deux points selon les préférences de l'usager (UC3). */
    public static Optional<Itineraire> itineraire(Domaine domaine, Point depart, Point arrivee, Preferences prefs) {
        Predicate<Troncon> filtre = prefs::accepte;
        switch (prefs.critere()) {
            case DISTANCE:
                return chemin(domaine, depart, arrivee, filtre, Troncon::longueur);
            case MOINS_REMONTEES:
                return chemin(domaine, depart, arrivee, filtre, t -> t.duree() + (t.estPiste() ? 0.0 : 1.0e7));
            case PLUS_FACILE:
                for (Couleur max : Couleur.values()) {
                    if (max.niveau() > prefs.couleurMax().niveau()) {
                        break;
                    }
                    Predicate<Troncon> f = filtre.and(t -> !(t instanceof Piste p) || p.couleur().niveau() <= max.niveau());
                    Optional<Itineraire> it = chemin(domaine, depart, arrivee, f, Troncon::duree);
                    if (it.isPresent()) {
                        return it;
                    }
                }
                return Optional.empty();
            case PERSONNALISE:
                return chemin(domaine, depart, arrivee, filtre, prefs::coutPersonnalise);
            case DUREE:
            default:
                return chemin(domaine, depart, arrivee, filtre, Troncon::duree);
        }
    }
}
