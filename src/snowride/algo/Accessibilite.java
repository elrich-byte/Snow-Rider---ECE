package snowride.algo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import snowride.model.Domaine;
import snowride.model.Point;
import snowride.model.Troncon;
import snowride.model.TypeService;

/** Étude de l'accessibilité du domaine (UC8, hypothèse H10). */
public final class Accessibilite {
    private Accessibilite() {
    }

    /** État d'accessibilité du domaine. */
    public record Etat(Set<Point> atteignables, Set<Point> retour) {
        /** @return vrai si le point est atteignable et permet de revenir */
        public boolean accessible(Point p) {
            return atteignables.contains(p) && retour.contains(p);
        }

        /** @return vrai si le tronçon peut être emprunté sans rester bloqué à son arrivée */
        public boolean utilisable(Troncon t) {
            return atteignables.contains(t.depart()) && retour.contains(t.arrivee());
        }
    }

    /** Conséquences d'une ou plusieurs fermetures, par comparaison avec la situation courante. */
    public record Consequences(List<Point> inaccessibles, List<Point> sansRetour,
                               List<Troncon> inutilisables, List<String> servicesPerdus) {
        /** @return vrai si la fermeture ne change rien à l'accessibilité */
        public boolean aucune() {
            return inaccessibles.isEmpty() && sansRetour.isEmpty() && inutilisables.isEmpty();
        }

        /** @return tous les points touchés, pour les signaler sur la carte */
        public Set<Point> pointsTouches() {
            Set<Point> s = new LinkedHashSet<>(inaccessibles);
            s.addAll(sansRetour);
            return s;
        }
    }

    /** Parcours en largeur depuis plusieurs sources. */
    public static Set<Point> parcours(Domaine domaine, Collection<Point> sources,
                                      Predicate<Troncon> filtre, boolean inverse) {
        Set<Point> vus = new LinkedHashSet<>(sources);
        Deque<Point> file = new ArrayDeque<>(sources);
        while (!file.isEmpty()) {
            Point p = file.poll();
            for (Troncon t : inverse ? domaine.entrants(p) : domaine.sortants(p)) {
                if (!filtre.test(t)) {
                    continue;
                }
                Point voisin = inverse ? t.depart() : t.arrivee();
                if (vus.add(voisin)) {
                    file.add(voisin);
                }
            }
        }
        return vus;
    }

    /** Calcule l'état d'accessibilité en n'utilisant que les arcs acceptés par le filtre. */
    public static Etat analyser(Domaine domaine, Predicate<Troncon> filtre) {
        List<Point> entrees = domaine.entrees();
        return new Etat(parcours(domaine, entrees, filtre, false), parcours(domaine, entrees, filtre, true));
    }

    /** @return l'état d'accessibilité courant (tronçons ouverts) */
    public static Etat analyser(Domaine domaine) {
        return analyser(domaine, Troncon::estOuvert);
    }

    /** Simule la fermeture de tronçons sans modifier le domaine (F14). */
    public static Consequences simulerFermeture(Domaine domaine, Collection<Troncon> fermetures) {
        Set<Troncon> fermes = new HashSet<>(fermetures);
        Etat avant = analyser(domaine);
        Etat apres = analyser(domaine, t -> t.estOuvert() && !fermes.contains(t));

        List<Point> inaccessibles = new ArrayList<>();
        List<Point> sansRetour = new ArrayList<>();
        List<String> services = new ArrayList<>();
        for (Point p : domaine.points()) {
            if (!avant.accessible(p) || apres.accessible(p)) {
                continue;
            }
            if (!apres.atteignables().contains(p)) {
                inaccessibles.add(p);
            } else {
                sansRetour.add(p);
            }
            for (TypeService s : p.services()) {
                if (p.serviceOuvert(s)) {
                    services.add(s.libelle() + " – " + p.nom());
                }
            }
        }
        List<Troncon> inutilisables = new ArrayList<>();
        for (Troncon t : domaine.troncons()) {
            if (t.estOuvert() && !fermes.contains(t) && avant.utilisable(t) && !apres.utilisable(t)) {
                inutilisables.add(t);
            }
        }
        return new Consequences(inaccessibles, sansRetour, inutilisables, services);
    }

    /** Repère les tronçons critiques (F15) : ceux dont la fermeture, à elle seule, rendrait inaccessible au moins un point aujourd'hui accessible. */
    public static List<Troncon> tronconsCritiques(Domaine domaine) {
        List<Troncon> critiques = new ArrayList<>();
        for (Troncon t : domaine.troncons()) {
            if (!t.estOuvert()) {
                continue;
            }
            Consequences c = simulerFermeture(domaine, List.of(t));
            if (!c.inaccessibles().isEmpty() || !c.sansRetour().isEmpty()) {
                critiques.add(t);
            }
        }
        return critiques;
    }
}
