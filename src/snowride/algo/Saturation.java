package snowride.algo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import snowride.model.Domaine;
import snowride.model.NaturePoint;
import snowride.model.Point;
import snowride.model.Remontee;
import snowride.model.Troncon;

/** Prototype du livrable 3 : capacité des remontées et repérage des goulots d'étranglement. */
public final class Saturation {
    private Saturation() {
    }

    /** Tolérance des comparaisons entre réels. */
    private static final double EPS = 1e-9;

    /** Capacités actuelles : celle de la remontée, infinie pour une piste. */
    public static final ToDoubleFunction<Troncon> CAPACITES_ACTUELLES =
            t -> t instanceof Remontee r ? r.capacite() : Double.POSITIVE_INFINITY;

    /** Résultat d'un calcul de flot maximal. */
    public record Flot(double valeur, Map<Troncon, Double> flux, List<Troncon> coupe) {
        /** @return vrai si le débit n'est limité par aucune remontée */
        public boolean illimite() {
            return Double.isInfinite(valeur);
        }
    }

    /** Charge estimée d'une remontée. */
    public record Charge(Remontee remontee, double part, double demande, double capacite, double taux) {
        /** @return la fréquentation (trajets par heure) à partir de laquelle la remontée est saturée ; elle ne dépend pas de la fréquentation supposée */
        public double frequentationCritique() {
            return part == 0 ? Double.POSITIVE_INFINITY : capacite / part;
        }
    }

    /** Débit maximal des points d'entrée du domaine vers un ensemble de cibles, par l'algorithme d'Edmonds et Karp sur le graphe résiduel. */
    public static Flot flotMaximal(Domaine domaine, Collection<Point> sources, Collection<Point> cibles,
                                   Predicate<Troncon> filtre, ToDoubleFunction<Troncon> capacite) {
        // Numérotation des sommets : les points, puis une super-source s et un super-puits p.
        List<Point> pts = new ArrayList<>(domaine.points());
        Map<Point, Integer> num = new HashMap<>();
        for (int i = 0; i < pts.size(); i++) {
            num.put(pts.get(i), i);
        }
        int s = pts.size();
        int p = s + 1;
        Residuel g = new Residuel(p + 1);
        Map<Integer, Troncon> arcTroncon = new HashMap<>();
        for (Troncon t : domaine.troncons()) {
            if (filtre.test(t)) {
                int a = g.ajouter(num.get(t.depart()), num.get(t.arrivee()), capacite.applyAsDouble(t));
                arcTroncon.put(a, t);
            }
        }
        Set<Point> src = new LinkedHashSet<>(sources);
        for (Point x : src) {
            g.ajouter(s, num.get(x), Double.POSITIVE_INFINITY);
        }
        for (Point x : cibles) {
            if (!src.contains(x)) {
                g.ajouter(num.get(x), p, Double.POSITIVE_INFINITY);
            }
        }

        double total = 0;
        int[] arcParent = new int[p + 1];
        while (g.cheminAugmentant(s, p, arcParent)) {
            double b = Double.POSITIVE_INFINITY;
            for (int v = p; v != s; v = g.origine(arcParent[v])) {
                b = Math.min(b, g.residuel(arcParent[v]));
            }
            if (Double.isInfinite(b)) {
                return new Flot(Double.POSITIVE_INFINITY, Map.of(), List.of());
            }
            for (int v = p; v != s; v = g.origine(arcParent[v])) {
                g.pousser(arcParent[v], b);
            }
            total += b;
        }

        // Coupe minimale : arcs qui vont des sommets encore atteignables dans le graphe résiduel
        // vers les autres. Ils sont tous saturés ; ce sont forcément des remontées.
        boolean[] cote = g.atteignables(s);
        Map<Troncon, Double> flux = new LinkedHashMap<>();
        List<Troncon> coupe = new ArrayList<>();
        for (Map.Entry<Integer, Troncon> e : arcTroncon.entrySet()) {
            int a = e.getKey();
            if (g.flux(a) > EPS) {
                flux.put(e.getValue(), g.flux(a));
            }
            if (cote[g.origine(a)] && !cote[g.extremite(a)]) {
                coupe.add(e.getValue());
            }
        }
        coupe.sort(Comparator.comparing(Troncon::id));
        return new Flot(total, flux, coupe);
    }

    /** Débit maximal des entrées vers les points hauts, avec l'état et les capacités actuels. */
    public static Flot debitVersPointsHauts(Domaine domaine) {
        List<Point> hauts = domaine.points().stream().filter(x -> x.nature() == NaturePoint.POINT_HAUT).toList();
        return flotMaximal(domaine, domaine.entrees(), hauts, Troncon::estOuvert, CAPACITES_ACTUELLES);
    }

    /** Débit d'accès de chaque point : débit maximal des entrées vers ce point seul. */
    public static Map<Point, Flot> debitsAcces(Domaine domaine, Predicate<Troncon> filtre,
                                               ToDoubleFunction<Troncon> capacite) {
        Map<Point, Flot> r = new LinkedHashMap<>();
        for (Point x : domaine.points()) {
            if (!x.estEntree()) {
                r.put(x, flotMaximal(domaine, domaine.entrees(), List.of(x), filtre, capacite));
            }
        }
        return r;
    }

    /** Taux de charge estimé de chaque remontée. */
    public static List<Charge> charges(Domaine domaine, Predicate<Troncon> filtre, ToDoubleFunction<Troncon> duree,
                                       ToDoubleFunction<Troncon> capacite, double frequentation) {
        Map<Troncon, Double> passages = new HashMap<>();
        long couples = 0;
        for (Point source : domaine.points()) {
            PlusCourtChemin.Resultat r = PlusCourtChemin.dijkstra(domaine, source, filtre, duree, false);
            List<Point> ordre = new ArrayList<>(r.cout().keySet());
            ordre.sort(Comparator.comparingDouble((Point x) -> r.cout(x)).reversed());
            Map<Point, Integer> sousArbre = new HashMap<>();
            for (Point v : ordre) {
                if (v == source) {
                    continue;
                }
                int taille = sousArbre.merge(v, 1, Integer::sum);
                Troncon arc = r.pred().get(v);
                passages.merge(arc, (double) taille, Double::sum);
                sousArbre.merge(arc.depart(), taille, Integer::sum);
            }
            couples += ordre.size() - 1;
        }
        List<Charge> res = new ArrayList<>();
        for (Remontee rem : domaine.remontees()) {
            if (!filtre.test(rem)) {
                continue;
            }
            double part = couples == 0 ? 0 : passages.getOrDefault(rem, 0.0) / couples;
            double c = capacite.applyAsDouble(rem);
            double demande = part * frequentation;
            res.add(new Charge(rem, part, demande, c, demande / c));
        }
        res.sort(Comparator.comparingDouble(Charge::taux).reversed());
        return res;
    }

    /** @return les capacités actuelles, sauf pour les remontées citées qui reçoivent la valeur donnée */
    public static ToDoubleFunction<Troncon> capacitesModifiees(Map<String, Double> nouvelles) {
        return t -> nouvelles.containsKey(t.id()) ? nouvelles.get(t.id()) : CAPACITES_ACTUELLES.applyAsDouble(t);
    }

    /** @return les durées actuelles, sauf pour les tronçons cités qui reçoivent la valeur donnée (en secondes) */
    public static ToDoubleFunction<Troncon> dureesModifiees(Map<String, Double> nouvelles) {
        return t -> nouvelles.containsKey(t.id()) ? nouvelles.get(t.id()) : t.duree();
    }

    /** Graphe résiduel stocké en listes d'adjacence d'arcs numérotés. */
    private static final class Residuel {
        private final List<List<Integer>> adj = new ArrayList<>();
        private final List<Integer> dest = new ArrayList<>();
        private final List<Double> cap = new ArrayList<>();
        private final List<Double> flux = new ArrayList<>();

        Residuel(int n) {
            for (int i = 0; i < n; i++) {
                adj.add(new ArrayList<>());
            }
        }

        /** Ajoute l'arc u → v de capacité c et son inverse de capacité 0. */
        int ajouter(int u, int v, double c) {
            int a = dest.size();
            dest.add(v);
            cap.add(c);
            flux.add(0.0);
            adj.get(u).add(a);
            dest.add(u);
            cap.add(0.0);
            flux.add(0.0);
            adj.get(v).add(a + 1);
            return a;
        }

        int extremite(int a) {
            return dest.get(a);
        }

        int origine(int a) {
            return dest.get(a ^ 1);
        }

        double residuel(int a) {
            return cap.get(a) - flux.get(a);
        }

        double flux(int a) {
            return flux.get(a);
        }

        void pousser(int a, double b) {
            flux.set(a, flux.get(a) + b);
            flux.set(a ^ 1, flux.get(a ^ 1) - b);
        }

        /** Parcours en largeur dans le graphe résiduel. */
        boolean cheminAugmentant(int s, int p, int[] arcParent) {
            Arrays.fill(arcParent, -1);
            boolean[] vu = new boolean[adj.size()];
            vu[s] = true;
            ArrayDeque<Integer> file = new ArrayDeque<>();
            file.add(s);
            while (!file.isEmpty()) {
                int u = file.poll();
                for (int a : adj.get(u)) {
                    int v = dest.get(a);
                    if (!vu[v] && residuel(a) > EPS) {
                        vu[v] = true;
                        arcParent[v] = a;
                        if (v == p) {
                            return true;
                        }
                        file.add(v);
                    }
                }
            }
            return false;
        }

        /** @return les sommets atteignables depuis s par des arcs de capacité résiduelle positive */
        boolean[] atteignables(int s) {
            boolean[] vu = new boolean[adj.size()];
            vu[s] = true;
            ArrayDeque<Integer> file = new ArrayDeque<>();
            file.add(s);
            while (!file.isEmpty()) {
                int u = file.poll();
                for (int a : adj.get(u)) {
                    int v = dest.get(a);
                    if (!vu[v] && residuel(a) > EPS) {
                        vu[v] = true;
                        file.add(v);
                    }
                }
            }
            return vu;
        }
    }
}
