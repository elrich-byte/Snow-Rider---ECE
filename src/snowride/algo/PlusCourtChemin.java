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

/**
 * Recherche de plus courts chemins par l'algorithme de Dijkstra.
 * <p>
 * Source : E. W. Dijkstra, « A note on two problems in connexion with graphs »,
 * Numerische Mathematik, 1959 ; version avec file de priorité décrite dans
 * Cormen, Leiserson, Rivest, Stein, « Introduction to Algorithms », chap. 24.
 * <p>
 * L'algorithme convient car tous les coûts utilisés (durée, distance, pénalités) sont
 * positifs ou nuls. Avec des listes d'adjacence et un tas binaire
 * ({@link PriorityQueue}), la complexité est O((n + m) log n) : chaque arc peut provoquer
 * une insertion dans le tas, et chaque extraction coûte O(log n). On utilise la variante
 * « à suppression paresseuse » : un sommet peut figurer plusieurs fois dans le tas et les
 * entrées périmées sont ignorées à l'extraction.
 */
public final class PlusCourtChemin {
    private PlusCourtChemin() {
    }

    /** Entrée du tas : un point et le coût avec lequel il a été atteint. */
    private record Noeud(Point point, double cout) {
    }

    /**
     * Résultat d'un Dijkstra depuis une source.
     *
     * @param cout coût minimal pour chaque point atteint
     * @param pred arc par lequel chaque point a été atteint au mieux
     */
    public record Resultat(Map<Point, Double> cout, Map<Point, Troncon> pred) {
        /** @return le coût pour atteindre le point, ou l'infini s'il est inatteignable */
        public double cout(Point p) {
            return cout.getOrDefault(p, Double.POSITIVE_INFINITY);
        }
    }

    /**
     * Calcule les plus courts chemins depuis une source vers tous les points atteignables.
     *
     * @param domaine graphe du domaine
     * @param source  point de départ
     * @param filtre  arcs utilisables (les autres sont ignorés)
     * @param cout    coût positif ou nul de chaque arc
     * @param inverse si vrai, les arcs sont parcourus à l'envers : on obtient alors le coût
     *                pour <em>rejoindre</em> la source depuis chaque point
     * @return les coûts et les prédécesseurs
     */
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

    /**
     * Plus court chemin entre deux points pour un coût donné.
     *
     * @return le chemin, ou vide si l'arrivée est inatteignable
     */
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

    /**
     * Itinéraire entre deux points selon les préférences de l'usager (UC3).
     * <ul>
     * <li>DUREE : coût = durée du tronçon ;</li>
     * <li>DISTANCE : coût = longueur ;</li>
     * <li>MOINS_REMONTEES : ordre lexicographique (nombre de remontées, puis durée), obtenu en
     * ajoutant une pénalité supérieure à toute durée possible pour chaque remontée ;</li>
     * <li>PLUS_FACILE : on cherche le niveau de piste le plus bas pour lequel un chemin existe
     * (au plus quatre Dijkstra), puis on prend le plus rapide à ce niveau ;</li>
     * <li>PERSONNALISE : somme pondérée, voir {@link Preferences#coutPersonnalise(Troncon)}.</li>
     * </ul>
     *
     * @return l'itinéraire, ou vide s'il n'en existe aucun avec ces préférences
     */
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
