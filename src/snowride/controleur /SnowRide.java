package snowride.controleur;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import snowride.algo.Accessibilite;
import snowride.algo.Itineraire;
import snowride.algo.NatureLimite;
import snowride.algo.ParcoursGlisse;
import snowride.algo.PlusCourtChemin;
import snowride.algo.Preferences;
import snowride.io.ChargeurDomaine;
import snowride.io.Comptes;
import snowride.io.DonneesInvalidesException;
import snowride.io.EtatDomaine;
import snowride.model.Domaine;
import snowride.model.Point;
import snowride.model.Troncon;
import snowride.model.TypeService;

/**
 * Contrôleur de l'application (patron MVC).
 * <p>
 * Il fait le lien entre les vues (console ou graphique) et le modèle : les vues n'appellent
 * que ses méthodes et ne modifient jamais le modèle directement. Il ne contient aucun
 * affichage : on peut donc changer d'interface sans toucher au contrôleur ni aux classes
 * métier. Les vues qui veulent être prévenues d'un changement s'inscrivent avec
 * {@link #ajouterEcouteur(Runnable)} (patron observateur).
 */
public final class SnowRide {
    /** Nombre d'essais d'authentification avant retour au choix du profil. */
    public static final int ESSAIS_MAX = 3;

    private final Path dossierDonnees;
    private final List<Runnable> ecouteurs = new ArrayList<>();
    private Domaine domaine;
    private Path fichierDomaine;
    private Point borne;
    private boolean gestionnaire;
    private Preferences preferences = new Preferences();

    /**
     * @param dossierDonnees dossier contenant {@code domaines/} et {@code gestionnaires.txt}
     */
    public SnowRide(Path dossierDonnees) {
        this.dossierDonnees = dossierDonnees;
    }

    // ------------------------------------------------------------------ observateurs

    /** Inscrit une action à exécuter après chaque changement du modèle ou de la session. */
    public void ajouterEcouteur(Runnable ecouteur) {
        ecouteurs.add(ecouteur);
    }

    private void prevenir() {
        for (Runnable r : List.copyOf(ecouteurs)) {
            r.run();
        }
    }

    // ------------------------------------------------------------------ domaines

    /**
     * @return les fichiers de domaines disponibles, triés par nom
     * @throws IOException si le dossier des domaines est illisible
     */
    public List<Path> domainesDisponibles() throws IOException {
        Path dossier = dossierDonnees.resolve("domaines");
        if (!Files.isDirectory(dossier)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(dossier)) {
            return s.filter(p -> p.getFileName().toString().endsWith(".txt"))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString())).toList();
        }
    }

    /**
     * Charge un domaine et en fait le domaine actif (F1, F16). En cas d'échec, le domaine
     * précédent reste actif.
     *
     * @return les avertissements non bloquants
     * @throws IOException               si le fichier est introuvable ou illisible
     * @throws DonneesInvalidesException si le fichier est mal formé ou incohérent
     */
    public List<String> chargerDomaine(Path fichier) throws IOException, DonneesInvalidesException {
        ChargeurDomaine.Resultat r = ChargeurDomaine.charger(fichier);
        List<String> avertissements = new ArrayList<>(r.avertissements());
        avertissements.addAll(EtatDomaine.appliquer(r.domaine(), EtatDomaine.fichierEtat(fichier)));
        domaine = r.domaine();
        fichierDomaine = fichier;
        List<Point> bornes = domaine.bornes();
        borne = bornes.isEmpty() ? domaine.points().iterator().next() : bornes.get(0);
        preferences = new Preferences();
        prevenir();
        return avertissements;
    }

    /** @return le domaine actif, ou {@code null} si aucun n'est chargé */
    public Domaine domaine() {
        return domaine;
    }

    public boolean domaineCharge() {
        return domaine != null;
    }

    // ------------------------------------------------------------------ session

    /** @return le point de la borne utilisée, départ par défaut des recherches (H7) */
    public Point borne() {
        return borne;
    }

    public void setBorne(Point borne) {
        this.borne = borne;
        prevenir();
    }

    /** @return les préférences de l'usager courant */
    public Preferences preferences() {
        return preferences;
    }

    public boolean estGestionnaire() {
        return gestionnaire;
    }

    /**
     * Tente d'ouvrir une session de gestionnaire (UC6).
     *
     * @return vrai si l'identifiant et le mot de passe sont reconnus
     * @throws IOException si le fichier des comptes est illisible
     */
    public boolean authentifier(String identifiant, String motDePasse) throws IOException {
        gestionnaire = Comptes.verifier(dossierDonnees.resolve("gestionnaires.txt"), identifiant, motDePasse);
        prevenir();
        return gestionnaire;
    }

    /** Revient au profil usager. Les préférences sont remises à zéro (UC5). */
    public void passerUsager() {
        gestionnaire = false;
        preferences = new Preferences();
        prevenir();
    }

    private void exigerGestionnaire() throws AccesRefuseException {
        if (!gestionnaire) {
            throw new AccesRefuseException("Cette action est réservée aux gestionnaires.");
        }
    }

    // ------------------------------------------------------------------ gestion (UC7, UC8)

    /**
     * Ouvre ou ferme un tronçon et sauvegarde l'état (F12, F13, F17).
     *
     * @return faux si le tronçon était déjà dans l'état demandé
     * @throws AccesRefuseException si l'utilisateur n'est pas gestionnaire
     * @throws IOException          si l'état n'a pas pu être sauvegardé (le changement reste appliqué)
     */
    public boolean changerEtat(Troncon t, boolean ouvert, String motif) throws AccesRefuseException, IOException {
        exigerGestionnaire();
        if (t.estOuvert() == ouvert) {
            return false;
        }
        t.setEtat(ouvert, motif);
        try {
            EtatDomaine.sauver(domaine, EtatDomaine.fichierEtat(fichierDomaine));
        } finally {
            prevenir();
        }
        return true;
    }

    /**
     * Ouvre ou ferme un service et sauvegarde l'état (hypothèse H12 révisée, F17).
     *
     * @return faux si le service était déjà dans l'état demandé
     * @throws AccesRefuseException     si l'utilisateur n'est pas gestionnaire
     * @throws IllegalArgumentException si le service n'existe pas à ce point
     * @throws IOException              si l'état n'a pas pu être sauvegardé (le changement reste appliqué)
     */
    public boolean changerEtatService(Point p, TypeService service, boolean ouvert)
            throws AccesRefuseException, IOException {
        exigerGestionnaire();
        if (!p.services().contains(service)) {
            throw new IllegalArgumentException(service.libelle() + " : service absent de « " + p.nom() + " »");
        }
        if (p.serviceOuvert(service) == ouvert) {
            return false;
        }
        p.setServiceOuvert(service, ouvert);
        try {
            EtatDomaine.sauver(domaine, EtatDomaine.fichierEtat(fichierDomaine));
        } finally {
            prevenir();
        }
        return true;
    }

    /** Simule des fermetures sans rien modifier (F14). */
    public Accessibilite.Consequences simulerFermeture(Collection<Troncon> troncons) {
        return Accessibilite.simulerFermeture(domaine, troncons);
    }

    /** @return les tronçons dont la fermeture isolerait une partie du domaine (F15) */
    public List<Troncon> tronconsCritiques() {
        return Accessibilite.tronconsCritiques(domaine);
    }

    /** @return l'état d'accessibilité courant du domaine */
    public Accessibilite.Etat accessibilite() {
        return Accessibilite.analyser(domaine);
    }

    // ------------------------------------------------------------------ recherches (UC3, UC4)

    /**
     * Recherche un itinéraire avec les préférences courantes (F5 à F7).
     *
     * @throws IllegalArgumentException si le départ et l'arrivée sont identiques
     */
    public Optional<Itineraire> itineraire(Point depart, Point arrivee) {
        if (depart == arrivee) {
            throw new IllegalArgumentException("Vous êtes déjà à destination.");
        }
        return PlusCourtChemin.itineraire(domaine, depart, arrivee, preferences);
    }

    /**
     * Explique pourquoi aucun itinéraire n'a été trouvé.
     *
     * @return une phrase indiquant si les critères ou les fermetures sont en cause
     */
    public String causeAbsenceItineraire(Point depart, Point arrivee) {
        if (PlusCourtChemin.chemin(domaine, depart, arrivee, Troncon::estOuvert, Troncon::duree).isPresent()) {
            return "Un itinéraire existe, mais pas avec vos critères. Essayez d'accepter des pistes plus "
                    + "difficiles ou d'autres types de remontées.";
        }
        if (PlusCourtChemin.chemin(domaine, depart, arrivee, preferences::compatible, Troncon::duree).isPresent()) {
            return "Des fermetures empêchent actuellement de relier ces deux points.";
        }
        if (PlusCourtChemin.chemin(domaine, depart, arrivee, t -> true, Troncon::duree).isPresent()) {
            return "Des fermetures et vos critères empêchent de relier ces deux points.";
        }
        return "Aucune piste ni remontée ne relie ces deux points, même quand tout est ouvert.";
    }

    /**
     * Construit un parcours de glisse (F8, H17).
     *
     * @param limite limite en secondes, en mètres ou en nombre de descentes, selon {@code nature}
     */
    public ParcoursGlisse.Resultat parcours(Point depart, double limite, NatureLimite nature, boolean retour) {
        return ParcoursGlisse.construire(domaine, depart, limite, nature, retour, preferences);
    }

    /**
     * Cherche le service ouvert le plus proche d'un point (F4) : un Dijkstra depuis le point,
     * puis le minimum parmi les points où ce service est ouvert.
     *
     * @return l'itinéraire vers le service (vide d'étapes si le service est sur place),
     *         ou vide si aucun n'est atteignable
     */
    public Optional<Itineraire> serviceLePlusProche(Point depart, TypeService service) {
        PlusCourtChemin.Resultat r = PlusCourtChemin.dijkstra(domaine, depart, preferences::accepte, Troncon::duree, false);
        Point meilleur = null;
        for (Point p : domaine.points()) {
            if (p.serviceOuvert(service) && r.cout().containsKey(p)
                    && (meilleur == null || r.cout(p) < r.cout(meilleur))) {
                meilleur = p;
            }
        }
        if (meilleur == null) {
            return Optional.empty();
        }
        if (meilleur == depart) {
            return Optional.of(new Itineraire(depart, List.of()));
        }
        return PlusCourtChemin.chemin(domaine, depart, meilleur, preferences::accepte, Troncon::duree);
    }

    /** @return les points que l'usager peut atteindre depuis un point avec ses préférences (F10) */
    public Set<Point> zoneAccessible(Point depart) {
        return Accessibilite.parcours(domaine, List.of(depart), preferences::accepte, false);
    }
}
