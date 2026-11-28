package snowride.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Domaine skiable, représenté par un graphe orienté.
 * <p>
 * Représentation mémoire : listes d'adjacence. Pour chaque point, on conserve la liste des
 * tronçons qui en partent ({@link #sortants(Point)}) et celle des tronçons qui y arrivent
 * ({@link #entrants(Point)}). Un domaine skiable est un graphe peu dense (quelques tronçons
 * par point) : les listes d'adjacence occupent O(n + m) en mémoire et permettent d'énumérer
 * les voisins d'un point en temps proportionnel à leur nombre, là où une matrice d'adjacence
 * coûterait O(n²) en mémoire et O(n) par énumération.
 */
public final class Domaine {
    private final String nom;
    private final Map<String, Point> points = new LinkedHashMap<>();
    private final Map<String, Troncon> troncons = new LinkedHashMap<>();
    private final Map<Point, List<Troncon>> sortants = new LinkedHashMap<>();
    private final Map<Point, List<Troncon>> entrants = new LinkedHashMap<>();

    public Domaine(String nom) {
        this.nom = nom;
    }

    public String nom() {
        return nom;
    }

    /**
     * Ajoute un sommet au graphe.
     *
     * @throws IllegalArgumentException si l'identifiant est déjà utilisé
     */
    public void ajouterPoint(Point p) {
        if (points.containsKey(p.id())) {
            throw new IllegalArgumentException("identifiant de point en double : " + p.id());
        }
        points.put(p.id(), p);
        sortants.put(p, new ArrayList<>());
        entrants.put(p, new ArrayList<>());
    }

    /**
     * Ajoute un arc au graphe. Ses deux extrémités doivent déjà appartenir au domaine.
     *
     * @throws IllegalArgumentException si l'identifiant est déjà utilisé ou si une extrémité est inconnue
     */
    public void ajouterTroncon(Troncon t) {
        if (troncons.containsKey(t.id())) {
            throw new IllegalArgumentException("identifiant de tronçon en double : " + t.id());
        }
        if (!sortants.containsKey(t.depart()) || !entrants.containsKey(t.arrivee())) {
            throw new IllegalArgumentException("tronçon " + t.id() + " relié à un point inconnu");
        }
        troncons.put(t.id(), t);
        sortants.get(t.depart()).add(t);
        entrants.get(t.arrivee()).add(t);
    }

    /** @return le point portant cet identifiant, ou {@code null} */
    public Point point(String id) {
        return points.get(id);
    }

    /** @return le tronçon portant cet identifiant, ou {@code null} */
    public Troncon troncon(String id) {
        return troncons.get(id);
    }

    public Collection<Point> points() {
        return Collections.unmodifiableCollection(points.values());
    }

    public Collection<Troncon> troncons() {
        return Collections.unmodifiableCollection(troncons.values());
    }

    /** @return les tronçons qui partent du point (successeurs dans le graphe) */
    public List<Troncon> sortants(Point p) {
        return Collections.unmodifiableList(sortants.getOrDefault(p, List.of()));
    }

    /** @return les tronçons qui arrivent au point (prédécesseurs dans le graphe) */
    public List<Troncon> entrants(Point p) {
        return Collections.unmodifiableList(entrants.getOrDefault(p, List.of()));
    }

    /** @return les points d'entrée du domaine */
    public List<Point> entrees() {
        return points.values().stream().filter(Point::estEntree).toList();
    }

    /** @return les points équipés d'une borne */
    public List<Point> bornes() {
        return points.values().stream().filter(Point::aUneBorne).toList();
    }

    /** @return les pistes du domaine */
    public List<Piste> pistes() {
        return troncons.values().stream().filter(Troncon::estPiste).map(t -> (Piste) t).toList();
    }

    /** @return les remontées du domaine */
    public List<Remontee> remontees() {
        return troncons.values().stream().filter(t -> !t.estPiste()).map(t -> (Remontee) t).toList();
    }

    @Override
    public String toString() {
        return nom;
    }
}
