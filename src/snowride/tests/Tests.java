package snowride.tests;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import snowride.algo.Preferences;
import snowride.algo.PlusCourtChemin;
import snowride.algo.Accessibilite;
import snowride.algo.Critere;
import snowride.algo.Itineraire;
import snowride.algo.NatureLimite;
import snowride.algo.ParcoursGlisse;
import snowride.algo.Saturation;
import snowride.controleur.AccesRefuseException;
import snowride.controleur.SnowRide;
import snowride.io.ChargeurDomaine;
import snowride.io.DonneesInvalidesException;
import snowride.model.Couleur;
import snowride.model.Domaine;
import snowride.model.NaturePoint;
import snowride.model.Piste;
import snowride.model.Point;
import snowride.model.Remontee;
import snowride.model.Troncon;
import snowride.model.TypeRemontee;
import snowride.model.TypeService;
import snowride.vue.console.ConsoleVue;

/** Tests automatiques, sans bibliothèque externe. java -cp out snowride.tests.Tests [dossierDonnees] Chaque test annonce son objectif ; le programme se termine avec le code 1 si un test échoue. */
public final class Tests {
    private static int reussis;
    private static int echoues;

    private Tests() {
    }

    private static void verifier(String objectif, boolean condition) {
        if (condition) {
            reussis++;
            System.out.println("  OK     " + objectif);
        } else {
            echoues++;
            System.out.println("  ECHEC  " + objectif);
        }
    }

    private static void egal(String objectif, Object attendu, Object obtenu) {
        boolean ok = attendu == null ? obtenu == null : attendu.equals(obtenu);
        verifier(objectif + (ok ? "" : "  [attendu : " + attendu + ", obtenu : " + obtenu + "]"), ok);
    }

    private static String ids(Itineraire it) {
        StringBuilder s = new StringBuilder();
        for (Troncon t : it.etapes()) {
            s.append(s.length() == 0 ? "" : ",").append(t.id());
        }
        return s.toString();
    }

    private static String idsPoints(List<Point> points) {
        return String.join(",", points.stream().map(Point::id).sorted().toList());
    }

    private static String idsTroncons(List<? extends Troncon> troncons) {
        return String.join(",", troncons.stream().map(Troncon::id).toList());
    }

    /** Vérifie que l'action est refusée par une IllegalArgumentException. */
    private static void refuse(String objectif, Runnable action) {
        try {
            action.run();
            verifier(objectif, false);
        } catch (IllegalArgumentException e) {
            verifier(objectif, true);
        }
    }

    public static void main(String[] args) throws Exception {
        Path source = Path.of(args.length > 0 ? args[0] : "data");
        Path donnees = copier(source);
        try {
            chargement(donnees);
            structure(donnees);
            itineraires(donnees);
            accessibilite(donnees);
            parcours(donnees);
            capacites(donnees);
            valEtoile(donnees);
            controleur(donnees);
            console(donnees);
            domaineReel(donnees);
            integration(donnees);
        } finally {
            supprimer(donnees);
        }
        System.out.println();
        System.out.println(reussis + " test(s) réussi(s), " + echoues + " échec(s).");
        if (echoues > 0) {
            System.exit(1);
        }
    }

    private static Path copier(Path source) throws IOException {
        Path cible = Files.createTempDirectory("snowride-tests");
        try (Stream<Path> s = Files.walk(source)) {
            for (Path p : s.toList()) {
                Path dest = cible.resolve(source.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(dest);
                } else if (!p.getFileName().toString().endsWith(".etat")) {
                    Files.copy(p, dest);
                }
            }
        }
        return cible;
    }

    private static void supprimer(Path dossier) throws IOException {
        try (Stream<Path> s = Files.walk(dossier)) {
            for (Path p : s.sorted((a, b) -> b.compareTo(a)).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }

    private static SnowRide app(Path donnees, String fichier) throws Exception {
        SnowRide app = new SnowRide(donnees);
        app.chargerDomaine(donnees.resolve("domaines").resolve(fichier));
        return app;
    }

    private static void capacites(Path donnees) throws Exception {
        System.out.println("Capacité des remontées et goulots d'étranglement");
        Domaine d = ChargeurDomaine.charger(donnees.resolve("domaines/trois-combes.txt")).domaine();
        egal("capacité lue dans le fichier (R3 : 800 skieurs/h)", 800.0, ((Remontee) d.troncon("R3")).capacite());
        Saturation.Flot f = Saturation.debitVersPointsHauts(d);
        egal("débit maximal vers les points hauts = 800 (R3) + 900 (R5)", 1700.0, f.valeur());
        egal("coupe minimale : R3 et R5", "R3,R5", String.join(",", f.coupe().stream().map(Troncon::id).toList()));
        double coupe = f.coupe().stream().mapToDouble(t -> ((Remontee) t).capacite()).sum();
        egal("capacité de la coupe = débit maximal (théorème flot max / coupe min)", f.valeur(), coupe);
        Point ca = d.point("CA");
        Saturation.Flot acces = Saturation.flotMaximal(d, d.entrees(), List.of(ca), Troncon::estOuvert,
                Saturation.CAPACITES_ACTUELLES);
        egal("Col des Aigles : débit d'accès limité par R2 (1800)", 1800.0, acces.valeur());
        Saturation.Flot vg = Saturation.flotMaximal(d, List.of(d.point("FN")), List.of(d.point("VG")),
                Troncon::estOuvert, Saturation.CAPACITES_ACTUELLES);
        verifier("Village des Granges depuis le Front de neige : accessible à ski, débit illimité", vg.illimite());
        Saturation.Flot double3 = Saturation.flotMaximal(d, d.entrees(), List.of(d.point("GR"), d.point("TC")),
                Troncon::estOuvert, Saturation.capacitesModifiees(Map.of("R3", 1600.0)));
        egal("R3 doublée : le débit vers les points hauts passe à 2500", 2500.0, double3.valeur());
        Saturation.Flot r6 = Saturation.flotMaximal(d, d.entrees(), List.of(d.point("GR"), d.point("TC")),
                Troncon::estOuvert, Saturation.capacitesModifiees(Map.of("R6", 3000.0)));
        egal("R6 renforcée (hors coupe) : aucun gain", 1700.0, r6.valeur());
        verifier("le calcul ne modifie pas le domaine", ((Remontee) d.troncon("R3")).capacite() == 800.0);

        List<Saturation.Charge> ch = Saturation.charges(d, Troncon::estOuvert, Troncon::duree,
                Saturation.CAPACITES_ACTUELLES, 6000);
        egal("une charge par remontée ouverte", 8, ch.size());
        egal("remontée la plus chargée : R2 (seul accès au Col des Aigles)", "R2", ch.get(0).remontee().id());
        verifier("taux = demande / capacité", Math.abs(ch.get(0).taux() - ch.get(0).demande() / 1800.0) < 1e-9);
        d.troncon("R2").setEtat(false, "test");
        egal("R2 fermée : le Col des Aigles n'est plus desservi (débit nul)", 0.0, Saturation.flotMaximal(d,
                d.entrees(), List.of(ca), Troncon::estOuvert, Saturation.CAPACITES_ACTUELLES).valeur());
        verifier("R2 fermée : elle n'a plus de charge", Saturation.charges(d, Troncon::estOuvert, Troncon::duree,
                Saturation.CAPACITES_ACTUELLES, 6000).stream().noneMatch(c -> c.remontee().id().equals("R2")));

        Path ancien = donnees.resolve("ancien.txt");
        Files.writeString(ancien, "DOMAINE;Ancien\nPOINT;A;Bas;1000;ENTREE;0;0\nPOINT;B;Haut;1500;POINT_HAUT;0;0\n"
                + "REMONTEE;R;Montée;A;B;TELESKI;800;5;1\nPISTE;P;Descente;B;A;BLEUE;900\n", StandardCharsets.UTF_8);
        ChargeurDomaine.Resultat r = ChargeurDomaine.charger(ancien);
        egal("fichier sans capacité : valeur typique du type (téléski 900)", 900.0,
                ((Remontee) r.domaine().troncon("R")).capacite());
        verifier("fichier sans capacité : un avertissement le signale",
                r.avertissements().stream().anyMatch(a -> a.contains("capacité")));
        Files.writeString(ancien, "DOMAINE;Faux\nPOINT;A;Bas;1000;ENTREE;0;0\nPOINT;B;Haut;1500;POINT_HAUT;0;0\n"
                + "REMONTEE;R;Montée;A;B;TELESKI;800;5;1;-10\n", StandardCharsets.UTF_8);
        try {
            ChargeurDomaine.charger(ancien);
            verifier("capacité négative refusée", false);
        } catch (DonneesInvalidesException e) {
            verifier("capacité négative refusée", String.join(" ", e.erreurs()).contains("capacité négative"));
        }
    }

    private static void chargement(Path donnees) throws Exception {
        System.out.println("Chargement et validation des données");
        ChargeurDomaine.Resultat r = ChargeurDomaine.charger(donnees.resolve("domaines/trois-combes.txt"));
        Domaine d = r.domaine();
        egal("Trois Combes : 11 points", 11, d.points().size());
        egal("Trois Combes : 17 pistes", 17, d.pistes().size());
        egal("Trois Combes : 8 remontées", 8, d.remontees().size());
        egal("Trois Combes : aucun avertissement", 0, r.avertissements().size());
        egal("Trois Combes : 2 points d'entrée", 2, d.entrees().size());
        egal("Grand Roc est un point haut", NaturePoint.POINT_HAUT, d.point("GR").nature());
        verifier("au chargement, tous les services sont ouverts",
                d.points().stream().allMatch(p -> p.services().stream().allMatch(p::serviceOuvert)));
        egal("durée d'une piste = longueur / vitesse (S1 : 1800 m à 8 m/s)", 225.0, d.troncon("S1").duree());
        egal("durée d'une remontée = trajet + attente (R1 : 6 + 2 min)", 480.0, d.troncon("R1").duree());

        try {
            ChargeurDomaine.charger(donnees.resolve("tests/invalide.txt"));
            verifier("fichier erroné : chargement refusé", false);
        } catch (DonneesInvalidesException e) {
            String tout = String.join("\n", e.erreurs());
            verifier("fichier erroné : chargement refusé", true);
            verifier("erreur signalée : altitude non numérique (ligne 4)", tout.contains("ligne 4 : altitude non numérique"));
            verifier("erreur signalée : identifiant en double (ligne 5)", tout.contains("ligne 5 : identifiant de point en double"));
            verifier("erreur signalée : nature inconnue (ligne 6)", tout.contains("ligne 6 : nature de point inconnue"));
            verifier("erreur signalée : piste qui monte (ligne 7)", tout.contains("ligne 7 : la piste monte"));
            verifier("erreur signalée : point inexistant (ligne 8)", tout.contains("ligne 8 : point inexistant"));
            verifier("erreurs signalées : couleur inconnue et longueur négative (ligne 9)",
                    tout.contains("ligne 9 : couleur de piste inconnue") && tout.contains("ligne 9 : longueur négative"));
            verifier("erreur signalée : ligne incomplète (ligne 10)", tout.contains("ligne 10 : ligne REMONTEE incomplète"));
            verifier("erreur signalée : type de ligne inconnu (ligne 11)", tout.contains("ligne 11 : type de ligne inconnu"));
        }
        try {
            ChargeurDomaine.charger(donnees.resolve("domaines/absent.txt"));
            verifier("fichier introuvable : IOException", false);
        } catch (IOException e) {
            verifier("fichier introuvable : IOException", true);
        }
    }

    private static void itineraires(Path donnees) throws Exception {
        System.out.println("Recherche d'itinéraires (Dijkstra)");
        SnowRide app = app(donnees, "trois-combes.txt");
        Domaine d = app.domaine();
        Point fn = d.point("FN"), ca = d.point("CA"), gr = d.point("GR"), pl = d.point("PL"), be = d.point("BE");

        Itineraire rapide = app.itineraire(fn, ca).orElseThrow();
        egal("le plus rapide Front de neige -> Col des Aigles passe par R8 puis R2", "R8,R2", ids(rapide));
        egal("sa durée est de 21 min (10 + 11)", 1260.0, rapide.duree());

        app.preferences().setCritere(Critere.DISTANCE);
        egal("le plus court Front de neige -> Col des Aigles fait 3800 m", 3800.0, app.itineraire(fn, ca).orElseThrow().distance());

        app.preferences().setCritere(Critere.MOINS_REMONTEES);
        egal("Front de neige -> Belvédère demande 2 remontées au minimum", 2, app.itineraire(fn, be).orElseThrow().nbRemontees());

        app.preferences().setCritere(Critere.PLUS_FACILE);
        Itineraire facile = app.itineraire(gr, fn).orElseThrow();
        egal("le plus facile depuis Grand Roc ne dépasse pas le rouge", Couleur.ROUGE, facile.couleurLaPlusDifficile());
        app.preferences().setCritere(Critere.DUREE);
        egal("le plus rapide depuis Grand Roc emprunte une noire", Couleur.NOIRE, app.itineraire(gr, fn).orElseThrow().couleurLaPlusDifficile());

        app.preferences().setCouleurMax(Couleur.BLEUE);
        verifier("aucun itinéraire depuis Grand Roc si l'on refuse rouges et noires", app.itineraire(gr, fn).isEmpty());
        verifier("la cause annoncée est : vos critères", app.causeAbsenceItineraire(gr, fn).contains("critères"));
        app.preferences().setCouleurMax(Couleur.NOIRE);

        app.preferences().remonteesRefusees().add(TypeRemontee.TELECABINE);
        verifier("sans télécabine, le Col des Aigles est hors de portée", app.itineraire(fn, ca).isEmpty());
        app.preferences().remonteesRefusees().clear();

        app.preferences().tronconsEvites().add("R8");
        egal("en évitant R8, l'itinéraire passe par R1, S1, R2", "R1,S1,R2", ids(app.itineraire(fn, ca).orElseThrow()));
        app.preferences().tronconsEvites().clear();

        app.preferences().setCritere(Critere.PERSONNALISE);
        app.preferences().setPoids(0, 0, 10);
        egal("multicritère, poids sur les remontées seulement : 2 remontées vers le Belvédère", 2,
                app.itineraire(fn, be).orElseThrow().nbRemontees());
        app.preferences().setPoids(0, 10, 0);
        egal("multicritère, poids sur la difficulté seulement : pas de noire depuis Grand Roc", Couleur.ROUGE,
                app.itineraire(gr, fn).orElseThrow().couleurLaPlusDifficile());
        try {
            app.preferences().setPoids(0, 0, 0);
            verifier("poids tous nuls refusés", false);
        } catch (IllegalArgumentException e) {
            verifier("poids tous nuls refusés", true);
        }
        app.preferences().setCritere(Critere.DUREE);

        try {
            app.itineraire(pl, pl);
            verifier("départ = arrivée refusé", false);
        } catch (IllegalArgumentException e) {
            verifier("départ = arrivée refusé", true);
        }

        Optional<Itineraire> resto = app.serviceLePlusProche(fn, TypeService.RESTAURANT);
        egal("restaurant le plus proche du Front de neige : Plateau", "PL", resto.orElseThrow().arrivee().id());
        verifier("sanitaires au Front de neige : sur place", app.serviceLePlusProche(fn, TypeService.SANITAIRES).orElseThrow().estVide());
        app.preferences().setCouleurMax(Couleur.VERTE);
        egal("zone accessible en pistes vertes depuis le Front de neige : 9 points (dont le départ)", 9, app.zoneAccessible(fn).size());
    }

    private static void accessibilite(Path donnees) throws Exception {
        System.out.println("Accessibilité et fermetures (parcours en largeur)");
        SnowRide app = app(donnees, "trois-combes.txt");
        Domaine d = app.domaine();
        Accessibilite.Etat etat = app.accessibilite();
        verifier("tout ouvert : tous les points sont accessibles", d.points().stream().allMatch(etat::accessible));

        Accessibilite.Consequences c = app.simulerFermeture(List.of(d.troncon("R2")));
        egal("fermer la télécabine R2 isole CA, CN, GR et VB", "CA,CN,GR,VB", idsPoints(c.inaccessibles()));
        verifier("la simulation ne modifie pas le domaine", d.troncon("R2").estOuvert());
        verifier("fermer la piste S2 n'a aucune conséquence", app.simulerFermeture(List.of(d.troncon("S2"))).aucune());
        verifier("R2 et R3 sont des tronçons critiques (seuls accès au Col des Aigles et au Grand Roc)",
                app.tronconsCritiques().contains(d.troncon("R2")) && app.tronconsCritiques().contains(d.troncon("R3")));
        verifier("R4 n'est pas critique : Les Mélèzes restent accessibles par le Belvédère",
                !app.tronconsCritiques().contains(d.troncon("R4")));
        verifier("la piste S2 n'est pas critique", !app.tronconsCritiques().contains(d.troncon("S2")));

        SnowRide val = app(donnees, "val-etoile.txt");
        Domaine v = val.domaine();
        Accessibilite.Consequences c2 = val.simulerFermeture(List.of(v.troncon("P5")));
        egal("Val Étoile : fermer P5 laisse le Chalet sans retour", "CH", idsPoints(c2.sansRetour()));
        egal("Val Étoile : la piste P4 devient inutilisable", "P4", c2.inutilisables().get(0).id());
        verifier("Val Étoile : les services du Chalet sont perdus", c2.servicesPerdus().size() == 2);
        Accessibilite.Consequences c3 = val.simulerFermeture(List.of(v.troncon("P1"), v.troncon("P2")));
        verifier("Val Étoile : fermer P1 et P2 ensemble reste sans conséquence (retour par P4, P5)", c3.aucune());
        egal("Val Étoile : fermer T1 isole CH, HA et MI", "CH,HA,MI", idsPoints(val.simulerFermeture(List.of(v.troncon("T1"))).inaccessibles()));
    }

    private static void parcours(Path donnees) throws Exception {
        System.out.println("Parcours de glisse (heuristique gloutonne)");
        SnowRide app = app(donnees, "trois-combes.txt");
        Domaine d = app.domaine();
        Point fn = d.point("FN");

        ParcoursGlisse.Resultat r = app.parcours(fn, 120 * 60.0, NatureLimite.DUREE, true);
        verifier("2 h avec retour : un parcours est trouvé", r.trouve());
        egal("il revient au point de départ", fn, r.parcours().arrivee());
        verifier("il respecte la limite de durée", r.parcours().duree() <= 120 * 60.0);
        verifier("il comporte au moins 4 descentes", r.parcours().nbDescentes() >= 4);
        boolean continu = true;
        Point p = fn;
        for (Troncon t : r.parcours().etapes()) {
            continu &= t.depart() == p && t.estOuvert();
            p = t.arrivee();
        }
        verifier("ses étapes s'enchaînent et sont toutes ouvertes", continu);

        ParcoursGlisse.Resultat court = app.parcours(fn, 10 * 60.0, NatureLimite.DUREE, true);
        verifier("10 min avec retour : impossible, la durée minimale est annoncée", !court.trouve() && court.message().contains("au moins"));
        ParcoursGlisse.Resultat libre = app.parcours(fn, 45 * 60.0, NatureLimite.DUREE, false);
        verifier("45 min sans retour : parcours trouvé dans la limite", libre.trouve() && libre.parcours().duree() <= 45 * 60.0);

        ParcoursGlisse.Resultat km = app.parcours(fn, 12000, NatureLimite.DISTANCE, true);
        verifier("12 km avec retour : parcours trouvé, revenu au départ",
                km.trouve() && km.parcours().arrivee() == fn && km.parcours().nbDescentes() >= 1);
        verifier("il respecte la limite de distance", km.trouve() && km.parcours().distance() <= 12000);
        ParcoursGlisse.Resultat kmCourt = app.parcours(fn, 500, NatureLimite.DISTANCE, true);
        verifier("500 m avec retour : impossible, la distance minimale est annoncée",
                !kmCourt.trouve() && kmCourt.message().contains("au moins"));
        ParcoursGlisse.Resultat trois = app.parcours(fn, 3, NatureLimite.DESCENTES, true);
        verifier("3 descentes avec retour : parcours trouvé, revenu au départ",
                trois.trouve() && trois.parcours().arrivee() == fn);
        verifier("il comporte entre 1 et 3 descentes",
                trois.trouve() && trois.parcours().nbDescentes() >= 1 && trois.parcours().nbDescentes() <= 3);
        ParcoursGlisse.Resultat longueur = app.parcours(fn, 8000, NatureLimite.LONGUEUR_DESCENTES, true);
        verifier("8 km de descente avec retour : parcours trouvé, revenu au départ, dans la limite",
                longueur.trouve() && longueur.parcours().arrivee() == fn && longueur.parcours().nbDescentes() >= 1
                        && longueur.parcours().distanceDescente() <= 8000);
        ParcoursGlisse.Resultat courte = app.parcours(fn, 5000, NatureLimite.LONGUEUR_DESCENTES, false);
        verifier("5 km de descente sans retour : limite respectée, le parcours finit par une piste",
                courte.trouve() && courte.parcours().distanceDescente() <= 5000
                        && courte.parcours().etapes().get(courte.parcours().etapes().size() - 1).estPiste());
        ParcoursGlisse.Resultat deux = app.parcours(fn, 2, NatureLimite.DESCENTES, false);
        verifier("2 descentes sans retour : au plus 2 pistes, sans remontée inutile à la fin",
                deux.trouve() && deux.parcours().nbDescentes() <= 2 && deux.parcours().nbDescentes() >= 1
                        && deux.parcours().etapes().get(deux.parcours().etapes().size() - 1).estPiste());

        app.preferences().setCouleurMax(Couleur.BLEUE);
        ParcoursGlisse.Resultat bleu = app.parcours(fn, 120 * 60.0, NatureLimite.DUREE, true);
        Couleur max = bleu.parcours().couleurLaPlusDifficile();
        verifier("niveau limité au bleu : aucune piste rouge ou noire", max != null && max.niveau() <= Couleur.BLEUE.niveau());
    }

    private static void controleur(Path donnees) throws Exception {
        System.out.println("Contrôleur : profils, changement d'état, sauvegarde");
        SnowRide app = app(donnees, "trois-combes.txt");
        Domaine d = app.domaine();
        Point fn = d.point("FN"), ca = d.point("CA");
        try {
            app.changerEtat(d.troncon("R2"), false, "vent");
            verifier("un usager ne peut pas fermer un tronçon", false);
        } catch (AccesRefuseException e) {
            verifier("un usager ne peut pas fermer un tronçon", true);
        }
        verifier("mot de passe incorrect refusé", !app.authentifier("admin", "faux"));
        verifier("identifiants corrects acceptés", app.authentifier("admin", "snow2026"));
        int[] notifications = {0};
        app.ajouterEcouteur(() -> notifications[0]++);
        verifier("fermeture de R2 par le gestionnaire", app.changerEtat(d.troncon("R2"), false, "vent"));
        verifier("fermer un tronçon déjà fermé ne change rien", !app.changerEtat(d.troncon("R2"), false, ""));
        verifier("les vues sont prévenues du changement", notifications[0] >= 1);
        verifier("après la fermeture, plus d'itinéraire vers le Col des Aigles", app.itineraire(fn, ca).isEmpty());
        verifier("la cause annoncée est : des fermetures", app.causeAbsenceItineraire(fn, ca).contains("fermetures"));

        SnowRide autre = app(donnees, "trois-combes.txt");
        verifier("l'état est retrouvé au lancement suivant", !autre.domaine().troncon("R2").estOuvert());
        egal("le motif est conservé", "vent", autre.domaine().troncon("R2").motif());
        autre.authentifier("admin", "snow2026");
        autre.changerEtat(autre.domaine().troncon("R2"), true, "");
        verifier("après réouverture, l'itinéraire existe de nouveau", autre.itineraire(autre.domaine().point("FN"), autre.domaine().point("CA")).isPresent());

        // État des services (H12 révisée)
        Point pl = autre.domaine().point("PL");
        SnowRide usager = app(donnees, "trois-combes.txt");
        try {
            usager.changerEtatService(usager.domaine().point("PL"), TypeService.RESTAURANT, false);
            verifier("un usager ne peut pas fermer un service", false);
        } catch (AccesRefuseException e) {
            verifier("un usager ne peut pas fermer un service", true);
        }
        verifier("fermeture du restaurant du Plateau", autre.changerEtatService(pl, TypeService.RESTAURANT, false));
        egal("restaurant le plus proche du Front de neige, Plateau fermé : Belvédère", "BE",
                autre.serviceLePlusProche(autre.domaine().point("FN"), TypeService.RESTAURANT).orElseThrow().arrivee().id());
        try {
            autre.changerEtatService(pl, TypeService.SANITAIRES, false);
            verifier("fermer un service absent du point est refusé", false);
        } catch (IllegalArgumentException e) {
            verifier("fermer un service absent du point est refusé", true);
        }
        SnowRide relu = app(donnees, "trois-combes.txt");
        verifier("l'état des services est retrouvé au lancement suivant",
                !relu.domaine().point("PL").serviceOuvert(TypeService.RESTAURANT)
                        && relu.domaine().point("BE").serviceOuvert(TypeService.RESTAURANT));
        autre.changerEtatService(pl, TypeService.RESTAURANT, true);
        egal("après réouverture, le restaurant le plus proche est de nouveau le Plateau", "PL",
                autre.serviceLePlusProche(autre.domaine().point("FN"), TypeService.RESTAURANT).orElseThrow().arrivee().id());
        autre.changerEtatService(autre.domaine().point("FN"), TypeService.SANITAIRES, false);
        verifier("sanitaires du Front de neige fermés : ils ne sont plus « sur place »",
                !autre.serviceLePlusProche(autre.domaine().point("FN"), TypeService.SANITAIRES).orElseThrow().estVide());
        autre.changerEtatService(autre.domaine().point("FN"), TypeService.SANITAIRES, true);

        try {
            autre.chargerDomaine(donnees.resolve("tests/invalide.txt"));
            verifier("chargement refusé d'un fichier erroné", false);
        } catch (DonneesInvalidesException e) {
            egal("après un chargement refusé, le domaine précédent reste actif", "Les Trois Combes", autre.domaine().nom());
        }
    }

    private static void structure(Path donnees) throws Exception {
        System.out.println("Structure du graphe (classe Domaine)");
        Domaine d = ChargeurDomaine.charger(donnees.resolve("domaines/trois-combes.txt")).domaine();
        egal("successeurs du Front de neige : R1, R8, S17", "R1,R8,S17", idsTroncons(d.sortants(d.point("FN"))));
        egal("prédécesseurs du Col des Aigles : R2, R7", "R2,R7", idsTroncons(d.entrants(d.point("CA"))));
        egal("prédécesseurs du Belvédère : R6, S8, S16", "R6,S8,S16", idsTroncons(d.entrants(d.point("BE"))));
        int sortants = 0;
        int entrants = 0;
        for (Point p : d.points()) {
            sortants += d.sortants(p).size();
            entrants += d.entrants(p).size();
        }
        verifier("somme des demi-degrés extérieurs = somme des demi-degrés intérieurs = 25 arcs",
                sortants == 25 && entrants == 25);

        Domaine v = ChargeurDomaine.charger(donnees.resolve("domaines/val-etoile.txt")).domaine();
        Point st = v.point("ST");
        Point mi = v.point("MI");
        long descentes = v.sortants(mi).stream().filter(t -> t.arrivee() == st).count();
        long montees = v.sortants(st).stream().filter(t -> t.arrivee() == mi).count();
        egal("Val Étoile (p-graphe) : deux arcs de Mi-pente vers la Station, P1 et P2", 2L, descentes);
        egal("Val Étoile (p-graphe) : trois arcs entre la Station et Mi-pente", 3L, descentes + montees);

        Domaine n = new Domaine("Essai");
        Point a = new Point("A", "Bas", 1000, NaturePoint.ENTREE, 0, 0);
        Point b = new Point("B", "Haut", 1500, NaturePoint.POINT_HAUT, 0, 0);
        Point z = new Point("Z", "Hors domaine", 1100, NaturePoint.CROISEMENT, 0, 0);
        n.ajouterPoint(a);
        n.ajouterPoint(b);
        n.ajouterTroncon(new Piste("P", "Descente", b, a, 900, Couleur.BLEUE));
        refuse("construction : point en double refusé",
                () -> n.ajouterPoint(new Point("A", "Autre", 1200, NaturePoint.CROISEMENT, 0, 0)));
        refuse("construction : tronçon en double refusé",
                () -> n.ajouterTroncon(new Piste("P", "Bis", b, a, 800, Couleur.VERTE)));
        refuse("construction : tronçon relié à un point inconnu refusé",
                () -> n.ajouterTroncon(new Piste("Q", "Fantôme", b, z, 700, Couleur.VERTE)));
        egal("après les refus, le graphe garde 2 sommets et 1 arc", "2/1",
                n.points().size() + "/" + n.troncons().size());
    }

    private static void valEtoile(Path donnees) throws Exception {
        System.out.println("Algorithmes sur un second domaine : Val Étoile");
        SnowRide app = app(donnees, "val-etoile.txt");
        Domaine v = app.domaine();
        Point st = v.point("ST");
        Point ha = v.point("HA");

        Itineraire monte = app.itineraire(st, ha).orElseThrow();
        egal("Station -> Les Hauts : T1 puis T2", "T1,T2", ids(monte));
        egal("sa durée est de 18 min (9 + 9)", 1080.0, monte.duree());
        egal("sa distance est de 2500 m", 2500.0, monte.distance());
        egal("le plus rapide des Hauts à la Station : P3 puis P2 (noire)", "P3,P2", ids(app.itineraire(ha, st).orElseThrow()));
        app.preferences().setCritere(Critere.PLUS_FACILE);
        Itineraire facile = app.itineraire(ha, st).orElseThrow();
        egal("le plus facile des Hauts à la Station : P4 puis P5, rien au-dessus du bleu", "P4,P5/BLEUE",
                ids(facile) + "/" + facile.couleurLaPlusDifficile().name());
        app.preferences().setCritere(Critere.DUREE);

        app.preferences().setCouleurMax(Couleur.VERTE);
        verifier("en pistes vertes, aucun itinéraire depuis Les Hauts, cause : vos critères",
                app.itineraire(ha, st).isEmpty() && app.causeAbsenceItineraire(ha, st).contains("critères"));
        egal("zone accessible en pistes vertes depuis la Station : HA, JA, MI, ST", "HA,JA,MI,ST",
                idsPoints(List.copyOf(app.zoneAccessible(st))));
        app.preferences().setCouleurMax(Couleur.NOIRE);

        Itineraire resto = app.serviceLePlusProche(st, TypeService.RESTAURANT).orElseThrow();
        egal("restaurant le plus proche de la Station : Chalet, par T1, T2, P4", "CH/T1,T2,P4",
                resto.arrivee().id() + "/" + ids(resto));

        ParcoursGlisse.Resultat r = app.parcours(st, 30 * 60.0, NatureLimite.DUREE, true);
        verifier("30 min avec retour : parcours trouvé, revenu à la Station, dans la limite",
                r.trouve() && r.parcours().arrivee() == st && r.parcours().duree() <= 30 * 60.0);
        ParcoursGlisse.Resultat court = app.parcours(st, 60, NatureLimite.DUREE, true);
        verifier("1 min avec retour : impossible, il faut au moins 3 min (boucle T3, P6 de 2 min 36 s)",
                !court.trouve() && court.message().contains("au moins 3 min"));
        ParcoursGlisse.Resultat proche = app.parcours(st, 100, NatureLimite.DISTANCE, true);
        verifier("100 m avec retour : impossible, il faut au moins 400 m (boucle de 350 m arrondie)",
                !proche.trouve() && proche.message().contains("au moins 400 m"));

        Saturation.Flot f = Saturation.debitVersPointsHauts(v);
        egal("débit maximal vers Les Hauts : 700 (capacité de T2)", 700.0, f.valeur());
        egal("coupe minimale : T2", "T2", idsTroncons(f.coupe()));
        Saturation.Flot f2 = Saturation.flotMaximal(v, v.entrees(), List.of(ha), Troncon::estOuvert,
                Saturation.capacitesModifiees(Map.of("T2", 2000.0)));
        egal("T2 portée à 2000 : le débit passe à 1500 et la coupe devient T1", "1500.0/T1",
                f2.valeur() + "/" + idsTroncons(f2.coupe()));
    }

    private static void integration(Path donnees) throws Exception {
        System.out.println("Intégration : changement de domaine, fichier d'état, cohérence des algorithmes");
        SnowRide app = app(donnees, "trois-combes.txt");
        app.preferences().tronconsEvites().add("R8");
        app.preferences().setCouleurMax(Couleur.BLEUE);
        int[] notifications = {0};
        app.ajouterEcouteur(() -> notifications[0]++);
        app.chargerDomaine(donnees.resolve("domaines/val-etoile.txt"));
        verifier("changement de domaine : Val Étoile actif, borne à la Station, vues prévenues",
                "Val Étoile".equals(app.domaine().nom()) && app.borne().id().equals("ST") && notifications[0] >= 1);
        verifier("changement de domaine : préférences remises à zéro",
                app.preferences().tronconsEvites().isEmpty() && app.preferences().couleurMax() == Couleur.NOIRE);

        Path etat = donnees.resolve("domaines/trois-combes.etat");
        Files.writeString(etat, "R2;vent\nX9;panne\nSERVICE;PL;SANITAIRES\n", StandardCharsets.UTF_8);
        SnowRide relu = new SnowRide(donnees);
        List<String> avertissements = relu.chargerDomaine(donnees.resolve("domaines/trois-combes.txt"));
        verifier("fichier d'état incohérent : chargement accepté, R2 fermée", !relu.domaine().troncon("R2").estOuvert());
        verifier("fichier d'état incohérent : tronçon X9 et service inconnus signalés",
                avertissements.stream().anyMatch(a -> a.contains("X9"))
                        && avertissements.stream().anyMatch(a -> a.contains("service inconnu")));
        Accessibilite.Etat reel = relu.accessibilite();
        egal("état réel lu dans le fichier : CA, CN, GR et VB inaccessibles", "CA,CN,GR,VB",
                idsPoints(relu.domaine().points().stream().filter(p -> !reel.accessible(p)).toList()));
        Files.deleteIfExists(etat);

        SnowRide vert = app(donnees, "trois-combes.txt");
        vert.preferences().setCouleurMax(Couleur.VERTE);
        Point fn = vert.domaine().point("FN");
        Set<Point> zone = vert.zoneAccessible(fn);
        boolean coherent = true;
        for (Point p : vert.domaine().points()) {
            if (p != fn) {
                coherent &= zone.contains(p) == vert.itineraire(fn, p).isPresent();
            }
        }
        verifier("pistes vertes : un itinéraire existe vers chaque point de la zone accessible, et vers aucun autre",
                coherent);
    }

    private static void domaineReel(Path donnees) throws Exception {
        System.out.println("Domaine réel : Le Collet d'Allevard");
        ChargeurDomaine.Resultat r = ChargeurDomaine.charger(donnees.resolve("domaines/zone-reelle-collet-allevard.txt"));
        Domaine d = r.domaine();
        egal("49 points, 80 pistes, 10 remontées", "49/80/10",
                d.points().size() + "/" + d.pistes().size() + "/" + d.remontees().size());
        egal("aucun avertissement", 0, r.avertissements().size());
        Preferences p = new Preferences();
        verifier("depuis le Super Collet, tous les autres points sont atteignables", d.points().stream()
                .filter(x -> x != d.point("P22"))
                .allMatch(x -> PlusCourtChemin.chemin(d, d.point("P22"), x, p::accepte, Troncon::duree).isPresent()));
        ParcoursGlisse.Resultat g = ParcoursGlisse.construire(d, d.point("P22"), 7200, NatureLimite.DUREE, true, p);
        verifier("parcours de 2 h avec retour trouvé, dans la limite",
                g.trouve() && g.parcours().arrivee() == d.point("P22") && g.parcours().duree() <= 7200);
    }

    private static void console(Path donnees) throws Exception {
        System.out.println("Interface console : scénario complet avec saisies erronées");
        // Domaine 1, usager, itinéraire (saisies invalides comprises), profil gestionnaire avec un
        // mauvais mot de passe, fermeture de R2 confirmée, nouvelle recherche, quitter.
        String saisies = String.join("\n",
                "abc", "7", "1",                 // choix du domaine : texte, hors liste, puis 1
                "1",                             // usager
                "3", "", "Atlantide", "Col des Aigles", "n", "",  // itinéraire FN -> CA, point inconnu d'abord
                "9",                             // changer de profil
                "2", "admin", "faux", "admin", "snow2026",        // gestionnaire, un échec puis succès
                "10", "R2", "vent fort", "o",    // fermer R2
                "3", "", "Col des Aigles", "n", "n",              // plus d'itinéraire
                "10", "R2", "o",                 // rouvrir R2
                "15", "6000", "o", "R3", "1600", "",              // capacité des remontées
                "9", "0") + "\n";
        ByteArrayOutputStream tampon = new ByteArrayOutputStream();
        SnowRide app = new SnowRide(donnees);
        new ConsoleVue(app, new ByteArrayInputStream(saisies.getBytes(StandardCharsets.UTF_8)),
                new PrintStream(tampon, true, StandardCharsets.UTF_8), StandardCharsets.UTF_8).demarrer();
        String sortie = tampon.toString(StandardCharsets.UTF_8);
        verifier("menu capacité : débit vers les points hauts affiché", sortie.contains("points hauts : 1700 skieurs/h"));
        verifier("menu capacité : amélioration simulée", sortie.contains("2500 skieurs/h"));
        verifier("saisie non numérique signalée", sortie.contains("un nombre est attendu"));
        verifier("choix hors liste signalé", sortie.contains("Choix hors liste"));
        verifier("point inconnu signalé", sortie.contains("Ce point n'existe pas"));
        verifier("itinéraire affiché avec son total", sortie.contains("Total : 21 min"));
        verifier("échec d'authentification signalé", sortie.contains("incorrect (1/3)"));
        verifier("conséquences affichées avant la fermeture", sortie.contains("ne peuvent plus être atteints"));
        verifier("absence d'itinéraire expliquée par les fermetures", sortie.contains("Aucun itinéraire trouvé. Des fermetures"));
        verifier("le scénario se termine normalement", sortie.contains("À bientôt"));
        verifier("R2 est rouvert en fin de scénario", app.domaine().troncon("R2").estOuvert());
    }
}
