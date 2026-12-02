package snowride.io;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import snowride.algo.Accessibilite;
import snowride.model.Couleur;
import snowride.model.Domaine;
import snowride.model.NaturePoint;
import snowride.model.Piste;
import snowride.model.Point;
import snowride.model.Remontee;
import snowride.model.TypeRemontee;
import snowride.model.TypeService;

/**
 * Lecture d'un domaine skiable depuis un fichier texte (F16, UC9).
 * <p>
 * Format : une information par ligne, champs séparés par des points-virgules. Les lignes vides
 * et celles qui commencent par {@code #} sont ignorées. L'ordre des lignes est libre.
 * <pre>
 * DOMAINE;nom
 * POINT;id;nom;altitude;nature;x;y            nature : ENTREE, POINT_HAUT ou CROISEMENT
 * SERVICE;idPoint;type                        type : SANITAIRES, SALLE_HORS_SAC, RESTAURANT, POSTE_SECOURS
 * BORNE;idPoint
 * PISTE;id;nom;depart;arrivee;couleur;longueur                    longueur en mètres
 * REMONTEE;id;nom;depart;arrivee;type;longueur;duree;attente[;capacite]
 *                                     durée et attente en minutes, capacité en skieurs par heure
 * </pre>
 * La capacité d'une remontée (dixième champ) a été ajoutée avec l'évolution des besoins du
 * livrable 3. Elle est facultative pour que les fichiers plus anciens restent valides : si elle
 * manque, la remontée reçoit la capacité typique de son type et un avertissement le signale.
 * Ce format a été retenu parce qu'il est lisible et modifiable à la main, qu'il se lit ligne
 * par ligne sans bibliothèque externe et qu'une erreur se localise par son numéro de ligne.
 */
public final class ChargeurDomaine {
    private ChargeurDomaine() {
    }

    /**
     * Résultat d'un chargement réussi.
     *
     * @param domaine        le domaine construit
     * @param avertissements anomalies non bloquantes
     */
    public record Resultat(Domaine domaine, List<String> avertissements) {
    }

    /** Ligne utile du fichier, découpée en champs. */
    private record Ligne(int numero, String[] champs) {
        String mot() {
            return champs[0].trim().toUpperCase();
        }

        String champ(int i) {
            return champs[i].trim();
        }
    }

    /**
     * Charge et valide un fichier de domaine.
     *
     * @param fichier chemin du fichier
     * @return le domaine et les avertissements éventuels
     * @throws IOException               si le fichier est introuvable ou illisible
     * @throws DonneesInvalidesException si le fichier est mal formé ou incohérent
     */
    public static Resultat charger(Path fichier) throws IOException, DonneesInvalidesException {
        List<String> brutes = Files.readAllLines(fichier, StandardCharsets.UTF_8);
        List<String> erreurs = new ArrayList<>();
        List<Ligne> lignes = new ArrayList<>();
        for (int i = 0; i < brutes.size(); i++) {
            String l = brutes.get(i).strip();
            if (i == 0 && l.startsWith("﻿")) {
                l = l.substring(1); // marque d'ordre d'octets ajoutée par certains éditeurs
            }
            if (!l.isEmpty() && !l.startsWith("#")) {
                lignes.add(new Ligne(i + 1, l.split(";", -1)));
            }
        }

        String nom = null;
        for (Ligne l : lignes) {
            if (l.mot().equals("DOMAINE")) {
                if (l.champs().length < 2 || l.champ(1).isEmpty()) {
                    erreurs.add(msg(l, "nom du domaine manquant"));
                } else if (nom != null) {
                    erreurs.add(msg(l, "le domaine est déclaré deux fois"));
                } else {
                    nom = l.champ(1);
                }
            }
        }
        if (nom == null) {
            if (erreurs.isEmpty()) {
                erreurs.add("ligne DOMAINE;nom absente");
            }
            nom = fichier.getFileName().toString();
        }
        Domaine d = new Domaine(nom);

        // Les points d'abord : les autres lignes y font référence.
        for (Ligne l : lignes) {
            if (l.mot().equals("POINT")) {
                lirePoint(d, l, erreurs);
            }
        }
        for (Ligne l : lignes) {
            switch (l.mot()) {
                case "DOMAINE", "POINT" -> {
                }
                case "SERVICE" -> lireService(d, l, erreurs);
                case "BORNE" -> lireBorne(d, l, erreurs);
                case "PISTE" -> lirePiste(d, l, erreurs);
                case "REMONTEE" -> lireRemontee(d, l, erreurs);
                default -> erreurs.add(msg(l, "type de ligne inconnu « " + l.champ(0) + " »"));
            }
        }
        if (d.points().isEmpty() && erreurs.isEmpty()) {
            erreurs.add("le domaine ne contient aucun point");
        }
        if (!erreurs.isEmpty()) {
            throw new DonneesInvalidesException(fichier.getFileName().toString(), erreurs);
        }
        long sansCapacite = lignes.stream().filter(l -> l.mot().equals("REMONTEE") && l.champs().length == 9).count();
        return new Resultat(d, avertissements(d, sansCapacite));
    }

    private static String msg(Ligne l, String texte) {
        return "ligne " + l.numero() + " : " + texte;
    }

    /** Vérifie le nombre de champs ; ajoute une erreur et renvoie faux s'il est incorrect. */
    private static boolean nbChamps(Ligne l, int attendu, List<String> erreurs) {
        if (l.champs().length != attendu) {
            erreurs.add(msg(l, "ligne " + l.mot() + " incomplète ou trop longue : " + attendu
                    + " champs attendus, " + l.champs().length + " trouvés"));
            return false;
        }
        return true;
    }

    private static Double nombre(Ligne l, int i, String quoi, List<String> erreurs) {
        try {
            return Double.valueOf(l.champ(i).replace(',', '.'));
        } catch (NumberFormatException e) {
            erreurs.add(msg(l, quoi + " non numérique : « " + l.champ(i) + " »"));
            return null;
        }
    }

    private static void lirePoint(Domaine d, Ligne l, List<String> erreurs) {
        if (!nbChamps(l, 7, erreurs)) {
            return;
        }
        Double alt = nombre(l, 3, "altitude", erreurs);
        Double x = nombre(l, 5, "abscisse", erreurs);
        Double y = nombre(l, 6, "ordonnée", erreurs);
        NaturePoint nature = null;
        try {
            nature = NaturePoint.valueOf(l.champ(4).toUpperCase());
        } catch (IllegalArgumentException e) {
            erreurs.add(msg(l, "nature de point inconnue « " + l.champ(4) + " »"));
        }
        if (l.champ(1).isEmpty()) {
            erreurs.add(msg(l, "identifiant de point vide"));
            return;
        }
        if (d.point(l.champ(1)) != null) {
            erreurs.add(msg(l, "identifiant de point en double « " + l.champ(1) + " »"));
            return;
        }
        if (alt != null && alt < 0) {
            erreurs.add(msg(l, "altitude négative"));
        }
        // Le point est ajouté même s'il comporte une erreur, pour ne pas en déclencher d'autres
        // (« point inexistant ») sur les lignes qui le citent.
        d.ajouterPoint(new Point(l.champ(1), l.champ(2), alt == null ? 0 : (int) Math.round(alt),
                nature == null ? NaturePoint.CROISEMENT : nature, x == null ? 0 : x, y == null ? 0 : y));
    }

    private static Point pointCite(Domaine d, Ligne l, int i, List<String> erreurs) {
        Point p = d.point(l.champ(i));
        if (p == null) {
            erreurs.add(msg(l, "point inexistant « " + l.champ(i) + " »"));
        }
        return p;
    }

    private static void lireService(Domaine d, Ligne l, List<String> erreurs) {
        if (!nbChamps(l, 3, erreurs)) {
            return;
        }
        Point p = pointCite(d, l, 1, erreurs);
        try {
            TypeService s = TypeService.valueOf(l.champ(2).toUpperCase());
            if (p != null) {
                p.ajouterService(s);
            }
        } catch (IllegalArgumentException e) {
            erreurs.add(msg(l, "type de service inconnu « " + l.champ(2) + " »"));
        }
    }

    private static void lireBorne(Domaine d, Ligne l, List<String> erreurs) {
        if (!nbChamps(l, 2, erreurs)) {
            return;
        }
        Point p = pointCite(d, l, 1, erreurs);
        if (p != null) {
            p.setBorne(true);
        }
    }

    /** Contrôles communs aux pistes et aux remontées. @return vrai si l'en-tête est valide */
    private static boolean enTeteTroncon(Domaine d, Ligne l, Point dep, Point arr, List<String> erreurs) {
        boolean ok = dep != null && arr != null;
        if (l.champ(1).isEmpty()) {
            erreurs.add(msg(l, "identifiant de tronçon vide"));
            ok = false;
        } else if (d.troncon(l.champ(1)) != null) {
            erreurs.add(msg(l, "identifiant de tronçon en double « " + l.champ(1) + " »"));
            ok = false;
        }
        if (dep != null && dep == arr) {
            erreurs.add(msg(l, "le départ et l'arrivée sont identiques"));
            ok = false;
        }
        return ok;
    }

    private static void lirePiste(Domaine d, Ligne l, List<String> erreurs) {
        if (!nbChamps(l, 7, erreurs)) {
            return;
        }
        Point dep = pointCite(d, l, 3, erreurs);
        Point arr = pointCite(d, l, 4, erreurs);
        boolean ok = enTeteTroncon(d, l, dep, arr, erreurs);
        Couleur couleur = null;
        try {
            couleur = Couleur.lire(l.champ(5));
        } catch (IllegalArgumentException e) {
            erreurs.add(msg(l, "couleur de piste inconnue « " + l.champ(5) + " »"));
            ok = false;
        }
        Double longueur = nombre(l, 6, "longueur", erreurs);
        if (longueur == null) {
            ok = false;
        } else if (longueur <= 0) {
            erreurs.add(msg(l, "longueur négative ou nulle"));
            ok = false;
        }
        if (dep != null && arr != null && dep != arr && arr.altitude() > dep.altitude()) {
            erreurs.add(msg(l, "la piste monte : l'arrivée (" + arr.altitude() + " m) est plus haute que le départ ("
                    + dep.altitude() + " m)"));
            ok = false;
        }
        if (ok) {
            d.ajouterTroncon(new Piste(l.champ(1), l.champ(2), dep, arr, longueur, couleur));
        }
    }

    private static void lireRemontee(Domaine d, Ligne l, List<String> erreurs) {
        int n = l.champs().length;
        if (n != 9 && n != 10) {
            erreurs.add(msg(l, "ligne REMONTEE incomplète ou trop longue : 9 ou 10 champs attendus, "
                    + n + " trouvés"));
            return;
        }
        Point dep = pointCite(d, l, 3, erreurs);
        Point arr = pointCite(d, l, 4, erreurs);
        boolean ok = enTeteTroncon(d, l, dep, arr, erreurs);
        TypeRemontee type = null;
        try {
            type = TypeRemontee.valueOf(l.champ(5).toUpperCase());
        } catch (IllegalArgumentException e) {
            erreurs.add(msg(l, "type de remontée inconnu « " + l.champ(5) + " »"));
            ok = false;
        }
        Double longueur = nombre(l, 6, "longueur", erreurs);
        Double duree = nombre(l, 7, "durée", erreurs);
        Double attente = nombre(l, 8, "attente", erreurs);
        if (longueur == null || duree == null || attente == null) {
            ok = false;
        } else {
            if (longueur <= 0) {
                erreurs.add(msg(l, "longueur négative ou nulle"));
                ok = false;
            }
            if (duree <= 0) {
                erreurs.add(msg(l, "durée négative ou nulle"));
                ok = false;
            }
            if (attente < 0) {
                erreurs.add(msg(l, "attente négative"));
                ok = false;
            }
        }
        Double capacite = null;
        if (n == 10) {
            capacite = nombre(l, 9, "capacité", erreurs);
            if (capacite == null) {
                ok = false;
            } else if (capacite <= 0) {
                erreurs.add(msg(l, "capacité négative ou nulle"));
                ok = false;
            }
        }
        if (ok) {
            d.ajouterTroncon(capacite == null
                    ? new Remontee(l.champ(1), l.champ(2), dep, arr, longueur, type, duree * 60, attente * 60)
                    : new Remontee(l.champ(1), l.champ(2), dep, arr, longueur, type, duree * 60, attente * 60,
                    capacite));
        }
    }

    /** Anomalies qui n'empêchent pas le chargement. */
    private static List<String> avertissements(Domaine d, long sansCapacite) {
        List<String> a = new ArrayList<>();
        if (d.entrees().isEmpty()) {
            a.add("le domaine n'a aucun point d'entrée : l'étude d'accessibilité est impossible");
        }
        if (sansCapacite > 0) {
            a.add(sansCapacite + " remontée(s) avec la capacité typique de leur type : vérifiez les capacités réelles");
        }
        if (d.bornes().isEmpty()) {
            a.add("aucune borne n'est déclarée");
        }
        for (Point p : d.points()) {
            if (d.sortants(p).isEmpty() && d.entrants(p).isEmpty()) {
                a.add("le point « " + p.nom() + " » n'est relié à aucun tronçon");
            }
        }
        if (!d.entrees().isEmpty()) {
            Accessibilite.Etat e = Accessibilite.analyser(d, t -> true);
            for (Point p : d.points()) {
                boolean isole = d.sortants(p).isEmpty() && d.entrants(p).isEmpty();
                if (!isole && !e.atteignables().contains(p)) {
                    a.add("le point « " + p.nom() + " » ne peut être atteint depuis aucune entrée");
                } else if (!isole && !e.retour().contains(p)) {
                    a.add("on ne peut pas revenir à une entrée depuis « " + p.nom() + " »");
                }
            }
        }
        return a;
    }
}
