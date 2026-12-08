package snowride.algo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import snowride.model.Domaine;
import snowride.model.Point;
import snowride.model.Troncon;

/** Construction d'un parcours de glisse (UC4, hypothèses H6 et H17). */
public final class ParcoursGlisse {
    private ParcoursGlisse() {
    }

    /** Résultat de la construction. */
    public record Resultat(Itineraire parcours, String message) {
        public boolean trouve() {
            return parcours != null;
        }
    }

    /** Nombre maximal d'étapes : garde-fou, car une remontée ne consomme rien d'une limite en descentes. */
    private static final int ETAPES_MAX = 500;
    /** Tolérance des comparaisons avec la limite (erreurs d'arrondi des sommes de réels). */
    private static final double EPS = 1e-9;

    /** @return le parcours ou la raison de l'échec */
    public static Resultat construire(Domaine domaine, Point depart, double limite, NatureLimite nature, boolean retour,
                                      Preferences prefs) {
        Predicate<Troncon> filtre = prefs::accepte;
        ToDoubleFunction<Troncon> cout = nature::cout;
        List<Troncon> departs = domaine.sortants(depart).stream().filter(filtre).toList();
        if (departs.isEmpty()) {
            return new Resultat(null, "Aucun tronçon utilisable ne part de « " + depart.nom()
                    + " » avec vos critères et l'état actuel du domaine.");
        }

        // Consommation minimale de la limite pour rentrer au départ depuis chaque point.
        PlusCourtChemin.Resultat rentrer = retour
                ? PlusCourtChemin.dijkstra(domaine, depart, filtre, cout, true)
                : null;

        if (retour) {
            double boucleMin = departs.stream()
                    .mapToDouble(t -> cout.applyAsDouble(t) + rentrer.cout(t.arrivee()))
                    .min().orElse(Double.POSITIVE_INFINITY);
            if (Double.isInfinite(boucleMin)) {
                return new Resultat(null, "Il est impossible de revenir à « " + depart.nom()
                        + " » avec vos critères et l'état actuel du domaine.");
            }
            if (boucleMin > limite + EPS) {
                return new Resultat(null, "La limite est trop faible pour revenir au départ : il faut au moins "
                        + nature.formater(boucleMin) + ".");
            }
        } else if (departs.stream().allMatch(t -> cout.applyAsDouble(t) > limite + EPS)) {
            double min = departs.stream().mapToDouble(cout).min().orElse(0);
            return new Resultat(null, "La limite est trop faible : le premier tronçon demande au moins "
                    + nature.formater(min) + ".");
        }

        List<Troncon> etapes = new ArrayList<>();
        Map<Troncon, Integer> usages = new HashMap<>();
        Point courant = depart;
        double consomme = 0;
        while (etapes.size() < ETAPES_MAX) {
            if (nature == NatureLimite.DESCENTES && consomme + 1 > limite + EPS) {
                break; // plus aucune piste possible : continuer à monter ne sert à rien
            }
            Troncon meilleur = null;
            double meilleurScore = Double.NEGATIVE_INFINITY;
            for (Troncon t : domaine.sortants(courant)) {
                if (!filtre.test(t)) {
                    continue;
                }
                double c = cout.applyAsDouble(t);
                double reste = retour ? rentrer.cout(t.arrivee()) : 0.0;
                if (consomme + c + reste > limite + EPS) {
                    continue;
                }
                double s = score(domaine, t, usages, filtre);
                if (c == 0 && s <= 0) {
                    continue; // un tronçon gratuit sans intérêt ferait tourner en rond
                }
                if (s > meilleurScore) {
                    meilleurScore = s;
                    meilleur = t;
                }
            }
            if (meilleur == null) {
                break;
            }
            etapes.add(meilleur);
            usages.merge(meilleur, 1, Integer::sum);
            consomme += cout.applyAsDouble(meilleur);
            courant = meilleur.arrivee();
        }

        // Sans retour, une remontée placée après la dernière piste ne sert à rien.
        while (!retour && !etapes.isEmpty() && !etapes.get(etapes.size() - 1).estPiste()) {
            etapes.remove(etapes.size() - 1);
        }

        if (retour && courant != depart) {
            // Retour le moins coûteux pour la limite, le plus rapide à égalité (départage par la durée).
            ToDoubleFunction<Troncon> coutRetour = nature == NatureLimite.DUREE
                    ? cout
                    : t -> cout.applyAsDouble(t) + t.duree() * 1e-7;
            Optional<Itineraire> fin = PlusCourtChemin.chemin(domaine, courant, depart, filtre, coutRetour);
            fin.ifPresent(it -> etapes.addAll(it.etapes()));
        }
        return new Resultat(new Itineraire(depart, etapes), "");
    }

    /** Score d'un tronçon candidat. */
    private static double score(Domaine domaine, Troncon t, Map<Troncon, Integer> usages, Predicate<Troncon> filtre) {
        int deja = usages.getOrDefault(t, 0);
        if (t.estPiste()) {
            return 100.0 + t.longueur() / 100.0 - 60.0 * deja;
        }
        long nouvelles = domaine.sortants(t.arrivee()).stream()
                .filter(filtre).filter(Troncon::estPiste).filter(s -> !usages.containsKey(s)).count();
        return 20.0 + 40.0 * nouvelles - 15.0 * deja;
    }
}
