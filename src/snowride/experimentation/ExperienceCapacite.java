package snowride.experimentation;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

import snowride.algo.Accessibilite;
import snowride.algo.Saturation;
import snowride.io.ChargeurDomaine;
import snowride.model.Domaine;
import snowride.model.NaturePoint;
import snowride.model.Point;
import snowride.model.Remontee;
import snowride.model.Troncon;

/**
 * Première expérimentation sur la capacité des remontées (livrable 3).
 * <p>
 * Le programme charge un domaine, calcule les deux indicateurs de {@link Saturation} (débit
 * maximal avec coupe minimale, taux de charge estimé), puis rejoue les calculs pour des
 * scénarios d'amélioration donnés sur la ligne de commande.
 * <pre>
 * java -cp out snowride.experimentation.ExperienceCapacite fichier.txt frequentation [scenario...]
 *   scenario : ID=capacite            capacité modifiée (augmentation, doublement)
 *              ID=capacite/trajet     installation remplacée : capacité et durée de trajet (minutes)
 *   plusieurs modifications dans un même scénario sont séparées par des virgules
 * </pre>
 * Rien n'est modifié dans le domaine ni dans les fichiers.
 */
public final class ExperienceCapacite {
    private ExperienceCapacite() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.out.println("usage : ExperienceCapacite fichier.txt frequentation [ID=capacite[/trajet],...]...");
            return;
        }
        Domaine d = ChargeurDomaine.charger(Path.of(args[0])).domaine();
        double frequentation = Double.parseDouble(args[1]);
        System.out.println("Domaine : " + d.nom() + " (" + d.points().size() + " points, " + d.troncons().size()
                + " tronçons, " + d.remontees().size() + " remontées)");
        System.out.println("Fréquentation supposée : " + fmt(frequentation) + " trajets commencés par heure");

        titre("Capacités");
        for (Remontee r : d.remontees()) {
            System.out.printf("  %-4s %-14s %-13s %s -> %s  %s skieurs/h%n", r.id(), r.nom(), r.type().libelle(),
                    r.depart().id(), r.arrivee().id(), fmt(r.capacite()));
        }

        titre("Indicateur 1 : débit maximal des entrées vers les points hauts");
        Saturation.Flot global = Saturation.debitVersPointsHauts(d);
        System.out.println("  débit maximal : " + debit(global) + " skieurs/h, coupe minimale : " + ids(global.coupe()));

        titre("Indicateur 1 bis : débit d'accès de chaque point (entrées -> point)");
        Map<Point, Saturation.Flot> acces = Saturation.debitsAcces(d, Troncon::estOuvert,
                Saturation.CAPACITES_ACTUELLES);
        for (Map.Entry<Point, Saturation.Flot> e : acces.entrySet()) {
            System.out.printf("  %-4s %-20s %10s   coupe : %s%n", e.getKey().id(), e.getKey().nom(),
                    debit(e.getValue()), ids(e.getValue().coupe()));
        }

        titre("Indicateur 2 : taux de charge estimé");
        System.out.println("  remontée            part des trajets   demande (sk/h)   capacité   taux   saturée au-delà de");
        for (Saturation.Charge c : Saturation.charges(d, Troncon::estOuvert, Troncon::duree,
                Saturation.CAPACITES_ACTUELLES, frequentation)) {
            System.out.printf("  %-4s %-14s %12.1f %%  %15s  %9s   %4.2f   %s trajets/h%n", c.remontee().id(),
                    c.remontee().nom(), 100 * c.part(), fmt(c.demande()), fmt(c.capacite()), c.taux(),
                    c.part() == 0 ? "jamais" : fmt(c.frequentationCritique()));
        }

        titre("Rappel : tronçons critiques (fermeture qui isole une partie du domaine)");
        System.out.println("  " + ids(Accessibilite.tronconsCritiques(d)));

        titre("Sensibilité : gain de débit vers les points hauts pour +100 skieurs/h sur une remontée");
        for (Remontee r : d.remontees()) {
            Saturation.Flot f = Saturation.flotMaximal(d, d.entrees(), pointsHauts(d), Troncon::estOuvert,
                    Saturation.capacitesModifiees(Map.of(r.id(), r.capacite() + 100)));
            System.out.printf("  %-4s +%s%n", r.id(), fmt(f.valeur() - global.valeur()));
        }

        for (int i = 2; i < args.length; i++) {
            scenario(d, args[i], frequentation, global);
        }
    }

    /** Rejoue les indicateurs avec les capacités et durées d'un scénario. */
    private static void scenario(Domaine d, String texte, double frequentation, Saturation.Flot avant) {
        Map<String, Double> capacites = new LinkedHashMap<>();
        Map<String, Double> durees = new LinkedHashMap<>();
        for (String modif : texte.split(",")) {
            String[] kv = modif.split("=");
            Troncon t = d.troncon(kv[0].trim());
            if (!(t instanceof Remontee r)) {
                throw new IllegalArgumentException("remontée inconnue : " + kv[0]);
            }
            String[] val = kv[1].split("/");
            capacites.put(r.id(), Double.parseDouble(val[0]));
            if (val.length > 1) {
                durees.put(r.id(), Double.parseDouble(val[1]) * 60 + r.attente());
            }
        }
        ToDoubleFunction<Troncon> cap = Saturation.capacitesModifiees(capacites);
        ToDoubleFunction<Troncon> dur = Saturation.dureesModifiees(durees);
        titre("Scénario " + texte);
        Saturation.Flot f = Saturation.flotMaximal(d, d.entrees(), pointsHauts(d), Troncon::estOuvert, cap);
        System.out.println("  débit vers les points hauts : " + debit(avant) + " -> " + debit(f)
                + " skieurs/h, coupe minimale : " + ids(f.coupe()));
        List<String> lignes = new ArrayList<>();
        for (Saturation.Charge c : Saturation.charges(d, Troncon::estOuvert, dur, cap, frequentation)) {
            lignes.add(String.format("%s %.2f", c.remontee().id(), c.taux()));
        }
        System.out.println("  taux de charge : " + String.join(", ", lignes));
    }

    private static List<Point> pointsHauts(Domaine d) {
        return d.points().stream().filter(x -> x.nature() == NaturePoint.POINT_HAUT).toList();
    }

    private static void titre(String s) {
        System.out.println();
        System.out.println(s);
    }

    private static String debit(Saturation.Flot f) {
        return f.illimite() ? "illimité" : fmt(f.valeur());
    }

    private static String fmt(double v) {
        return String.format("%.0f", v);
    }

    private static String ids(List<? extends Troncon> l) {
        return l.isEmpty() ? "aucune" : l.stream().map(Troncon::id).collect(Collectors.joining(", "));
    }
}
