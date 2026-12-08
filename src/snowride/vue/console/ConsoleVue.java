package snowride.vue.console;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Scanner;
import java.util.Set;

import snowride.algo.Accessibilite;
import snowride.algo.Critere;
import snowride.algo.Itineraire;
import snowride.algo.Saturation;
import snowride.algo.NatureLimite;
import snowride.algo.ParcoursGlisse;
import snowride.algo.Preferences;
import snowride.controleur.AccesRefuseException;
import snowride.controleur.SnowRide;
import snowride.io.DonneesInvalidesException;
import snowride.model.Couleur;
import snowride.model.Domaine;
import snowride.model.Piste;
import snowride.model.Point;
import snowride.model.Remontee;
import snowride.model.Troncon;
import snowride.model.TypeRemontee;
import snowride.model.TypeService;
import snowride.util.Formats;

/** Vue en mode console (patron MVC). */
public final class ConsoleVue {
    private final SnowRide app;
    private final Scanner clavier;
    private final PrintStream out;

    public ConsoleVue(SnowRide app, InputStream entree, PrintStream sortie, Charset charset) {
        this.app = app;
        this.clavier = new Scanner(entree, charset);
        this.out = sortie;
    }

    /** Boucle principale : choix du domaine, puis choix du profil jusqu'à « Quitter ». */
    public void demarrer() {
        try {
            out.println();
            out.println("==============================================");
            out.println("   SnowRide - Gestion d'un domaine skiable");
            out.println("==============================================");
            if (!choisirDomaine(true)) {
                return;
            }
            while (true) {
                out.println();
                out.println("=== SnowRide - Domaine : " + app.domaine().nom() + " ===");
                out.println("Vous êtes :  1. Usager   2. Gestionnaire   0. Quitter");
                int choix = lireEntier("> ", 0, 2);
                if (choix == 0) {
                    out.println("À bientôt sur les pistes !");
                    return;
                }
                if (choix == 1) {
                    app.passerUsager();
                    menu(false);
                } else if (authentifier()) {
                    menu(true);
                    app.passerUsager();
                }
            }
        } catch (NoSuchElementException e) {
            out.println();
            out.println("Fin des saisies : arrêt du programme.");
        }
    }

    private String lireLigne(String invite) {
        out.print(invite);
        out.flush();
        return clavier.nextLine().trim();
    }

    /** Lit un entier compris entre min et max ; repose la question tant que la saisie est invalide. */
    private int lireEntier(String invite, int min, int max) {
        while (true) {
            String s = lireLigne(invite);
            try {
                int v = Integer.parseInt(s);
                if (v >= min && v <= max) {
                    return v;
                }
                out.println("  Choix hors liste : entrez un nombre entre " + min + " et " + max + ".");
            } catch (NumberFormatException e) {
                out.println("  Saisie invalide : un nombre est attendu.");
            }
        }
    }

    private boolean lireOuiNon(String invite) {
        while (true) {
            String s = lireLigne(invite + " (o/n) : ").toLowerCase();
            if (s.equals("o") || s.equals("oui")) {
                return true;
            }
            if (s.equals("n") || s.equals("non")) {
                return false;
            }
            out.println("  Répondez par o ou n.");
        }
    }

    private void pause() {
        lireLigne("(Entrée pour continuer) ");
    }

    /** Fait choisir un point par son numéro ou son nom. */
    private Point choisirPoint(String titre, Point defaut) {
        List<Point> points = new ArrayList<>(app.domaine().points());
        out.println(titre);
        for (int i = 0; i < points.size(); i++) {
            Point p = points.get(i);
            out.printf("  %2d. %-22s %4d m%s%n", i + 1, p.nom(), p.altitude(), p == defaut ? "  (par défaut)" : "");
        }
        while (true) {
            String s = lireLigne(defaut != null ? "Numéro ou nom (Entrée = " + defaut.nom() + ") : " : "Numéro ou nom : ");
            if (s.isEmpty() && defaut != null) {
                return defaut;
            }
            try {
                int v = Integer.parseInt(s);
                if (v >= 1 && v <= points.size()) {
                    return points.get(v - 1);
                }
            } catch (NumberFormatException e) {
                for (Point p : points) {
                    if (p.nom().equalsIgnoreCase(s) || p.id().equalsIgnoreCase(s)) {
                        return p;
                    }
                }
            }
            out.println("  Ce point n'existe pas. Choisissez dans la liste ci-dessus.");
        }
    }

    /** Fait choisir un tronçon dans la liste complète ; renvoie null si l'utilisateur renonce (0). */
    private Troncon choisirTroncon(String titre) {
        List<Troncon> ts = new ArrayList<>(app.domaine().troncons());
        out.println(titre);
        for (int i = 0; i < ts.size(); i++) {
            out.printf("  %2d. %s%n", i + 1, ligneTroncon(ts.get(i)));
        }
        while (true) {
            String s = lireLigne("Numéro ou nom (0 = annuler) : ");
            if (s.equals("0")) {
                return null;
            }
            try {
                int v = Integer.parseInt(s);
                if (v >= 1 && v <= ts.size()) {
                    return ts.get(v - 1);
                }
            } catch (NumberFormatException e) {
                for (Troncon t : ts) {
                    if (t.nom().equalsIgnoreCase(s) || t.id().equalsIgnoreCase(s)) {
                        return t;
                    }
                }
            }
            out.println("  Ce tronçon n'existe pas. Choisissez dans la liste ci-dessus.");
        }
    }

    /** @return faux si aucun domaine n'a pu être chargé au lancement */
    private boolean choisirDomaine(boolean initial) {
        while (true) {
            List<Path> fichiers;
            try {
                fichiers = app.domainesDisponibles();
            } catch (IOException e) {
                out.println("Impossible de lire le dossier des domaines : " + e.getMessage());
                return false;
            }
            if (fichiers.isEmpty()) {
                out.println("Aucun domaine disponible : placez un fichier .txt dans data/domaines.");
                return false;
            }
            out.println();
            out.println("Domaines disponibles :");
            for (int i = 0; i < fichiers.size(); i++) {
                out.printf("  %d. %s%n", i + 1, fichiers.get(i).getFileName());
            }
            int choix = lireEntier(initial ? "Votre choix : " : "Votre choix (0 = annuler) : ", initial ? 1 : 0, fichiers.size());
            if (choix == 0) {
                return true;
            }
            if (charger(fichiers.get(choix - 1))) {
                return true;
            }
        }
    }

    private boolean charger(Path fichier) {
        try {
            List<String> avertissements = app.chargerDomaine(fichier);
            Domaine d = app.domaine();
            out.println("Domaine « " + d.nom() + " » chargé : " + Formats.pluriel(d.points().size(), "point") + ", "
                    + Formats.pluriel(d.pistes().size(), "piste") + ", " + Formats.pluriel(d.remontees().size(), "remontée") + ".");
            for (String a : avertissements) {
                out.println("  Avertissement : " + a);
            }
            return true;
        } catch (DonneesInvalidesException e) {
            out.println(e.getMessage() + ". Chargement refusé :");
            for (String err : e.erreurs()) {
                out.println("  - " + err);
            }
        } catch (IOException e) {
            out.println("Fichier introuvable ou illisible : " + e.getMessage());
        }
        if (app.domaineCharge()) {
            out.println("Le domaine « " + app.domaine().nom() + " » reste actif.");
        }
        return false;
    }

    private boolean authentifier() {
        for (int essai = 1; essai <= SnowRide.ESSAIS_MAX; essai++) {
            String id = lireLigne("Identifiant : ");
            String mdp = lireLigne("Mot de passe : ");
            try {
                if (app.authentifier(id, mdp)) {
                    out.println("Bienvenue, " + id + ".");
                    return true;
                }
            } catch (IOException e) {
                out.println("Fichier des comptes illisible : " + e.getMessage());
                return false;
            }
            out.println("  Identifiant ou mot de passe incorrect (" + essai + "/" + SnowRide.ESSAIS_MAX + ").");
        }
        out.println("Trop d'essais : retour au choix du profil.");
        return false;
    }

    private void menu(boolean gestionnaire) {
        while (true) {
            out.println();
            out.println("--- Menu " + (gestionnaire ? "gestionnaire" : "usager") + " (borne : " + app.borne().nom() + ") ---");
            out.println(" 1. Consulter le domaine");
            out.println(" 2. Pistes et remontées : état");
            out.println(" 3. Rechercher un itinéraire");
            out.println(" 4. Rechercher un parcours de glisse");
            out.println(" 5. Mes critères et préférences");
            out.println(" 6. Trouver un service");
            out.println(" 7. Zone accessible depuis ma borne");
            out.println(" 8. Changer de borne");
            if (gestionnaire) {
                out.println("10. Ouvrir ou fermer une piste ou une remontée");
                out.println("11. Simuler une fermeture");
                out.println("12. Tronçons critiques");
                out.println("13. Charger un autre domaine");
                out.println("14. Ouvrir ou fermer un service");
                out.println("15. Capacité des remontées");
            }
            out.println(" 9. Changer de profil");
            int choix = lireEntier("> ", 1, gestionnaire ? 15 : 9);
            switch (choix) {
                case 1 -> consulterDomaine();
                case 2 -> consulterEtat();
                case 3 -> rechercherItineraire();
                case 4 -> rechercherParcours();
                case 5 -> reglerPreferences();
                case 6 -> trouverService();
                case 7 -> zoneAccessible();
                case 8 -> app.setBorne(choisirPoint("Où se trouve la borne ?", app.borne()));
                case 9 -> {
                    return;
                }
                case 10 -> modifierEtat();
                case 11 -> simulerFermeture();
                case 12 -> tronconsCritiques();
                case 13 -> choisirDomaine(false);
                case 14 -> modifierEtatService();
                case 15 -> capaciteRemontees();
                default -> {
                }
            }
        }
    }

    private static String debit(Saturation.Flot f) {
        return f.illimite() ? "illimité (une piste suffit)" : Math.round(f.valeur()) + " skieurs/h";
    }

    private static String coupe(Saturation.Flot f) {
        return f.coupe().isEmpty() ? "-" : String.join(", ", f.coupe().stream().map(Troncon::id).toList());
    }

    /** Indicateurs de capacité et simulation d'une amélioration (F19, F20). */
    private void capaciteRemontees() {
        try {
            Saturation.Flot hauts = app.debitPointsHauts(Map.of());
            out.println();
            out.println("Débit maximal vers les points hauts : " + debit(hauts) + " - goulot : " + coupe(hauts));
            out.println("Débit d'accès à chaque point :");
            for (Map.Entry<Point, Saturation.Flot> e : app.debitsAcces().entrySet()) {
                out.printf("  %-22s %-28s goulot : %s%n", e.getKey().nom(), debit(e.getValue()), coupe(e.getValue()));
            }
            int frequentation = lireEntier("Fréquentation en trajets par heure (0 = passer) : ", 0, 100000);
            if (frequentation > 0) {
                out.println("Charge estimée des remontées :");
                for (Saturation.Charge c : app.chargesRemontees(frequentation)) {
                    out.printf("  %-4s %-20s demande %6d  capacité %6d  taux %.2f%n", c.remontee().id(),
                            c.remontee().nom(), Math.round(c.demande()), Math.round(c.capacite()), c.taux());
                }
            }
            if (lireOuiNon("Simuler une nouvelle capacité ?")) {
                String id = lireLigne("Identifiant de la remontée : ").trim().toUpperCase();
                if (app.domaine().remontees().stream().noneMatch(r -> r.id().equals(id))) {
                    out.println("Cette remontée n'existe pas.");
                } else {
                    double nouvelle = lireEntier("Capacité simulée (skieurs/h) : ", 1, 100000);
                    Saturation.Flot f = app.debitPointsHauts(Map.of(id, nouvelle));
                    out.println("Débit vers les points hauts : " + debit(hauts) + " -> " + debit(f) + " - goulot : "
                            + coupe(f) + " (le domaine n'est pas modifié)");
                }
            }
            pause();
        } catch (AccesRefuseException e) {
            out.println(e.getMessage());
        }
    }

    private String ligneTroncon(Troncon t) {
        String type = t instanceof Piste p ? "Piste " + p.couleur().libelle() : t.categorie();
        String etat = t.estOuvert() ? "ouvert" : "FERMÉ" + (t.motif().isEmpty() ? "" : " (" + t.motif() + ")");
        return String.format("%-18s %-20s %-20s -> %-20s %7s  %6s  %s", type, t.nom(), t.depart().nom(),
                t.arrivee().nom(), Formats.distance(t.longueur()), Formats.duree(t.duree()), etat);
    }

    private void consulterDomaine() {
        Domaine d = app.domaine();
        out.println();
        out.println("Domaine « " + d.nom() + " »");
        out.println("Points :");
        for (Point p : d.points()) {
            StringBuilder s = new StringBuilder();
            for (TypeService ts : p.services()) {
                s.append(s.length() == 0 ? "" : ", ").append(ts.libelle()).append(p.serviceOuvert(ts) ? "" : " (fermé)");
            }
            out.printf("  %-22s %4d m  %-15s %s%s%n", p.nom(), p.altitude(), p.nature().libelle(),
                    p.aUneBorne() ? "[borne] " : "", s);
        }
        out.println("Pistes :");
        for (Piste p : d.pistes()) {
            out.println("  " + ligneTroncon(p));
        }
        out.println("Remontées :");
        for (Remontee r : d.remontees()) {
            out.println("  " + ligneTroncon(r));
        }
        StringBuilder totaux = new StringBuilder("Totaux : ");
        for (Couleur c : Couleur.values()) {
            long n = d.pistes().stream().filter(p -> p.couleur() == c).count();
            totaux.append(n).append(' ').append(c.libelle()).append(n > 1 ? "s" : "").append(", ");
        }
        double km = d.pistes().stream().mapToDouble(Troncon::longueur).sum();
        totaux.append(Formats.distance(km)).append(" de pistes, ").append(Formats.pluriel(d.remontees().size(), "remontée")).append('.');
        out.println(totaux);
        pause();
    }

    private void consulterEtat() {
        out.println("Afficher :  1. Tout   2. Ouverts   3. Fermés   4. Pistes d'une couleur   5. Remontées   6. Services");
        int f = lireEntier("> ", 1, 6);
        if (f == 6) {
            consulterServices();
            return;
        }
        Couleur couleur = null;
        if (f == 4) {
            out.println("Couleur :  1. Verte   2. Bleue   3. Rouge   4. Noire");
            couleur = Couleur.values()[lireEntier("> ", 1, 4) - 1];
        }
        int n = 0;
        int ouverts = 0;
        for (Troncon t : app.domaine().troncons()) {
            boolean garder = switch (f) {
                case 2 -> t.estOuvert();
                case 3 -> !t.estOuvert();
                case 4 -> t instanceof Piste p && p.couleur() == couleur;
                case 5 -> !t.estPiste();
                default -> true;
            };
            if (garder) {
                out.println("  " + ligneTroncon(t));
                n++;
                ouverts += t.estOuvert() ? 1 : 0;
            }
        }
        out.println(n == 0 ? "  Aucun tronçon ne correspond." : "  " + ouverts + " ouvert(s) sur " + n + ".");
        pause();
    }

    /** Liste les services et leur état (H12 révisée). */
    private void consulterServices() {
        int n = 0;
        int ouverts = 0;
        for (Point p : app.domaine().points()) {
            for (TypeService ts : p.services()) {
                out.printf("  %-20s %-22s %s%n", ts.libelle(), p.nom(), p.serviceOuvert(ts) ? "ouvert" : "FERMÉ");
                n++;
                ouverts += p.serviceOuvert(ts) ? 1 : 0;
            }
        }
        out.println(n == 0 ? "  Aucun service n'est déclaré." : "  " + ouverts + " ouvert(s) sur " + n + ".");
        pause();
    }

    private void afficherPreferences() {
        Preferences p = app.preferences();
        StringBuilder s = new StringBuilder("Critères : " + p.critere().libelle().toLowerCase()
                + " ; pistes jusqu'à la " + p.couleurMax().libelle());
        if (!p.remonteesRefusees().isEmpty()) {
            s.append(" ; sans ");
            int i = 0;
            for (TypeRemontee t : p.remonteesRefusees()) {
                s.append(i++ == 0 ? "" : ", ").append(t.libelle().toLowerCase());
            }
        }
        if (!p.tronconsEvites().isEmpty()) {
            s.append(" ; ").append(Formats.pluriel(p.tronconsEvites().size(), "tronçon")).append(" à éviter");
        }
        if (p.critere() == Critere.PERSONNALISE) {
            s.append(" ; poids durée/difficulté/remontées = ").append(p.poidsDuree()).append('/')
                    .append(p.poidsDifficulte()).append('/').append(p.poidsRemontees());
        }
        out.println(s);
    }

    private void reglerPreferences() {
        Preferences p = app.preferences();
        while (true) {
            out.println();
            afficherPreferences();
            out.println(" 1. Critère à optimiser");
            out.println(" 2. Couleur de piste la plus difficile acceptée");
            out.println(" 3. Types de remontées refusés");
            out.println(" 4. Éviter ou ne plus éviter un tronçon");
            out.println(" 0. Retour");
            switch (lireEntier("> ", 0, 4)) {
                case 0 -> {
                    return;
                }
                case 1 -> {
                    Critere[] cs = Critere.values();
                    for (int i = 0; i < cs.length; i++) {
                        out.printf("  %d. %s%n", i + 1, cs[i].libelle());
                    }
                    p.setCritere(cs[lireEntier("> ", 1, cs.length) - 1]);
                    if (p.critere() == Critere.PERSONNALISE) {
                        out.println("Donnez un poids de 0 (indifférent) à 10 (très important) à chaque critère.");
                        while (true) {
                            int a = lireEntier("  Aller vite : ", 0, 10);
                            int b = lireEntier("  Éviter les pistes difficiles : ", 0, 10);
                            int c = lireEntier("  Éviter les remontées : ", 0, 10);
                            try {
                                p.setPoids(a, b, c);
                                break;
                            } catch (IllegalArgumentException e) {
                                out.println("  " + e.getMessage() + ".");
                            }
                        }
                    }
                }
                case 2 -> {
                    out.println("  1. Verte   2. Bleue   3. Rouge   4. Noire");
                    p.setCouleurMax(Couleur.values()[lireEntier("> ", 1, 4) - 1]);
                }
                case 3 -> {
                    TypeRemontee[] ts = TypeRemontee.values();
                    for (int i = 0; i < ts.length; i++) {
                        out.printf("  %d. %-13s %s%n", i + 1, ts[i].libelle(),
                                p.remonteesRefusees().contains(ts[i]) ? "refusé" : "accepté");
                    }
                    int c = lireEntier("Type à basculer (0 = aucun) : ", 0, ts.length);
                    if (c > 0 && !p.remonteesRefusees().remove(ts[c - 1])) {
                        p.remonteesRefusees().add(ts[c - 1]);
                    }
                }
                case 4 -> {
                    Troncon t = choisirTroncon("Tronçon à éviter (ou à ne plus éviter) :");
                    if (t != null && !p.tronconsEvites().remove(t.id())) {
                        p.tronconsEvites().add(t.id());
                    }
                }
                default -> {
                }
            }
        }
    }

    /** Affiche les étapes d'un chemin puis son bilan (F9). */
    private void afficherChemin(String titre, Itineraire it) {
        out.println();
        out.println(titre + " : " + it.depart().nom() + " -> " + it.arrivee().nom());
        int i = 1;
        for (Troncon t : it.etapes()) {
            String nom = t.nom() + (t instanceof Piste p ? " (" + p.couleur().libelle() + ")" : "");
            out.printf(" %2d. %-13s%-28s%-44s%7s%n", i++, t.categorie(), nom,
                    t.depart().nom() + " -> " + t.arrivee().nom(), Formats.duree(t.duree()));
        }
        StringBuilder bilan = new StringBuilder("Total : " + Formats.duree(it.duree()) + " - "
                + Formats.distance(it.distance()) + " - " + Formats.pluriel(it.nbRemontees(), "remontée") + ", "
                + Formats.pluriel(it.nbDescentes(), "descente"));
        bilan.append(" - dénivelé +").append(it.denivelePositif()).append(" m / -").append(it.deniveleNegatif()).append(" m");
        out.println(bilan);
        Map<Couleur, Integer> rep = it.repartition();
        if (!rep.isEmpty()) {
            StringBuilder s = new StringBuilder("Pistes : ");
            int k = 0;
            for (Map.Entry<Couleur, Integer> e : rep.entrySet()) {
                s.append(k++ == 0 ? "" : ", ").append(e.getValue()).append(' ').append(e.getKey().libelle())
                        .append(e.getValue() > 1 ? "s" : "");
            }
            s.append(" - ").append(Formats.distance(it.distanceDescente())).append(" de descente");
            out.println(s);
        }
    }

    private void rechercherItineraire() {
        Point depart = choisirPoint("Point de départ :", app.borne());
        Point arrivee = choisirPoint("Point d'arrivée :", null);
        if (depart == arrivee) {
            out.println("Vous êtes déjà à destination.");
            pause();
            return;
        }
        while (true) {
            afficherPreferences();
            if (lireOuiNon("Modifier ces critères ?")) {
                reglerPreferences();
            }
            Optional<Itineraire> it = app.itineraire(depart, arrivee);
            if (it.isPresent()) {
                afficherChemin(app.preferences().critere().libelle(), it.get());
                pause();
                return;
            }
            out.println("Aucun itinéraire trouvé. " + app.causeAbsenceItineraire(depart, arrivee));
            if (!lireOuiNon("Assouplir vos critères et réessayer ?")) {
                return;
            }
            reglerPreferences();
        }
    }

    private void rechercherParcours() {
        Point depart = choisirPoint("Point de départ :", app.borne());
        boolean retour = lireOuiNon("Revenir au point de départ ?");
        NatureLimite[] natures = NatureLimite.values();
        out.println("Limiter le parcours par :");
        for (int i = 0; i < natures.length; i++) {
            out.printf("  %d. %s%n", i + 1, natures[i].libelle());
        }
        NatureLimite nature = natures[lireEntier("> ", 1, natures.length) - 1];
        int max = nature == NatureLimite.DUREE ? 600 : 100;
        while (true) {
            int saisie = lireEntier("Limite en " + nature.unite() + " (0 = annuler) : ", 0, max);
            if (saisie == 0) {
                return;
            }
            afficherPreferences();
            double limite = nature.depuisSaisie(saisie);
            ParcoursGlisse.Resultat r = app.parcours(depart, limite, nature, retour);
            if (r.trouve()) {
                Itineraire it = r.parcours();
                afficherChemin("Parcours de glisse", it);
                out.println("Temps de descente : " + Formats.duree(it.dureeDescente()) + " sur " + Formats.duree(it.duree())
                        + ", " + Formats.distance(it.distanceDescente()) + " de descente (limite : "
                        + nature.formater(limite) + ")");
                pause();
                return;
            }
            out.println(r.message());
        }
    }

    private void trouverService() {
        TypeService[] ts = TypeService.values();
        out.println("Quel service cherchez-vous ?");
        for (int i = 0; i < ts.length; i++) {
            out.printf("  %d. %s%n", i + 1, ts[i].libelle());
        }
        TypeService s = ts[lireEntier("> ", 1, ts.length) - 1];
        Optional<Itineraire> it = app.serviceLePlusProche(app.borne(), s);
        if (it.isEmpty()) {
            out.println("Aucun « " + s.libelle() + " » ouvert n'est accessible depuis " + app.borne().nom() + " actuellement.");
        } else if (it.get().estVide()) {
            out.println(s.libelle() + " : sur place, à " + app.borne().nom() + ".");
        } else {
            afficherChemin(s.libelle() + " le plus proche", it.get());
        }
        pause();
    }

    private void zoneAccessible() {
        Set<Point> zone = app.zoneAccessible(app.borne());
        afficherPreferences();
        out.println("Depuis " + app.borne().nom() + ", vous pouvez atteindre " + (zone.size() - 1) + " point(s) sur "
                + (app.domaine().points().size() - 1) + " :");
        for (Point p : app.domaine().points()) {
            if (p != app.borne()) {
                out.printf("  %-22s %s%n", p.nom(), zone.contains(p) ? "accessible" : "hors de portée");
            }
        }
        pause();
    }

    private void afficherConsequences(Accessibilite.Consequences c) {
        if (c.aucune()) {
            out.println("Aucune conséquence : tout le domaine reste accessible.");
            return;
        }
        if (!c.inaccessibles().isEmpty()) {
            out.println("Points qui ne peuvent plus être atteints : " + noms(c.inaccessibles()));
        }
        if (!c.sansRetour().isEmpty()) {
            out.println("Points d'où l'on ne peut plus regagner une entrée : " + noms(c.sansRetour()));
        }
        if (!c.inutilisables().isEmpty()) {
            StringBuilder s = new StringBuilder("Tronçons devenus inutilisables : ");
            int i = 0;
            for (Troncon t : c.inutilisables()) {
                s.append(i++ == 0 ? "" : ", ").append(t.nom());
            }
            out.println(s);
        }
        if (!c.servicesPerdus().isEmpty()) {
            out.println("Services devenus inaccessibles : " + String.join(", ", c.servicesPerdus()));
        }
    }

    private static String noms(List<Point> points) {
        StringBuilder s = new StringBuilder();
        for (Point p : points) {
            s.append(s.length() == 0 ? "" : ", ").append(p.nom());
        }
        return s.toString();
    }

    private void modifierEtat() {
        Troncon t = choisirTroncon("Tronçon à ouvrir ou à fermer :");
        if (t == null) {
            return;
        }
        boolean ouvrir = !t.estOuvert();
        out.println("« " + t.nom() + " » est actuellement " + (t.estOuvert() ? "ouvert" : "fermé") + ".");
        String motif = "";
        if (!ouvrir) {
            afficherConsequences(app.simulerFermeture(List.of(t)));
            motif = lireLigne("Motif de la fermeture (facultatif) : ");
        }
        if (!lireOuiNon("Confirmer " + (ouvrir ? "l'ouverture" : "la fermeture") + " ?")) {
            out.println("Annulé : l'état reste inchangé.");
            return;
        }
        try {
            app.changerEtat(t, ouvrir, motif);
            out.println("« " + t.nom() + " » est maintenant " + (ouvrir ? "ouvert" : "fermé") + ".");
        } catch (AccesRefuseException e) {
            out.println(e.getMessage());
        } catch (IOException e) {
            out.println("État modifié, mais la sauvegarde a échoué : " + e.getMessage());
        }
    }

    /** Ouvre ou ferme un service (H12 révisée). */
    private void modifierEtatService() {
        List<Point> points = new ArrayList<>();
        List<TypeService> types = new ArrayList<>();
        out.println("Service à ouvrir ou à fermer :");
        for (Point p : app.domaine().points()) {
            for (TypeService ts : p.services()) {
                points.add(p);
                types.add(ts);
                out.printf("  %2d. %-20s %-22s %s%n", points.size(), ts.libelle(), p.nom(),
                        p.serviceOuvert(ts) ? "ouvert" : "FERMÉ");
            }
        }
        if (points.isEmpty()) {
            out.println("  Aucun service n'est déclaré dans ce domaine.");
            return;
        }
        int v = lireEntier("Numéro (0 = annuler) : ", 0, points.size());
        if (v == 0) {
            return;
        }
        Point p = points.get(v - 1);
        TypeService ts = types.get(v - 1);
        boolean ouvrir = !p.serviceOuvert(ts);
        if (!lireOuiNon((ouvrir ? "Ouvrir" : "Fermer") + " « " + ts.libelle() + " » à " + p.nom() + " ?")) {
            out.println("Annulé : l'état reste inchangé.");
            return;
        }
        try {
            app.changerEtatService(p, ts, ouvrir);
            out.println("« " + ts.libelle() + " » à " + p.nom() + " est maintenant " + (ouvrir ? "ouvert" : "fermé") + ".");
        } catch (AccesRefuseException e) {
            out.println(e.getMessage());
        } catch (IOException e) {
            out.println("État modifié, mais la sauvegarde a échoué : " + e.getMessage());
        }
    }

    private void simulerFermeture() {
        List<Troncon> choisis = new ArrayList<>();
        while (true) {
            Troncon t = choisirTroncon(choisis.isEmpty() ? "Tronçon à fermer (simulation) :" : "Autre tronçon à fermer (0 = terminer) :");
            if (t == null) {
                break;
            }
            if (!t.estOuvert()) {
                out.println("  « " + t.nom() + " » est déjà fermé : ignoré.");
            } else if (!choisis.contains(t)) {
                choisis.add(t);
            }
        }
        if (choisis.isEmpty()) {
            return;
        }
        out.println();
        out.println("Simulation de la fermeture de " + Formats.pluriel(choisis.size(), "tronçon") + " :");
        afficherConsequences(app.simulerFermeture(choisis));
        if (lireOuiNon("Appliquer cette fermeture ?")) {
            for (Troncon t : choisis) {
                try {
                    app.changerEtat(t, false, "");
                } catch (AccesRefuseException | IOException e) {
                    out.println(e.getMessage());
                }
            }
            out.println("Fermeture appliquée.");
        }
    }

    private void tronconsCritiques() {
        List<Troncon> critiques = app.tronconsCritiques();
        if (critiques.isEmpty()) {
            out.println("Aucun tronçon critique : aucune fermeture isolée ne coupe le domaine.");
        } else {
            out.println("Tronçons dont la fermeture isolerait une partie du domaine :");
            for (Troncon t : critiques) {
                out.println("  " + ligneTroncon(t));
            }
        }
        pause();
    }
}
