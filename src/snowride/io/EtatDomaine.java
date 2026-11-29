package snowride.io;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import snowride.model.Domaine;
import snowride.model.Point;
import snowride.model.Troncon;
import snowride.model.TypeService;

/**
 * Sauvegarde de l'état des tronçons et des services (F17, hypothèses H12 révisée et H13).
 * L'état est écrit dans un fichier distinct de la description du domaine : une ligne
 * {@code idTroncon;motif} par tronçon fermé et une ligne {@code SERVICE;idPoint;type} par
 * service fermé. Le fichier de description n'est jamais modifié.
 */
public final class EtatDomaine {
    private EtatDomaine() {
    }

    /** @return le fichier d'état associé à un fichier de domaine ({@code nom.etat}) */
    public static Path fichierEtat(Path fichierDomaine) {
        String nom = fichierDomaine.getFileName().toString();
        int point = nom.lastIndexOf('.');
        String base = point > 0 ? nom.substring(0, point) : nom;
        return fichierDomaine.resolveSibling(base + ".etat");
    }

    /**
     * Écrit la liste des tronçons et des services fermés.
     *
     * @throws IOException si le fichier ne peut pas être écrit
     */
    public static void sauver(Domaine d, Path fichierEtat) throws IOException {
        List<String> lignes = new ArrayList<>();
        lignes.add("# État du domaine « " + d.nom() + " » : tronçons fermés (identifiant;motif) "
                + "et services fermés (SERVICE;idPoint;type)");
        for (Troncon t : d.troncons()) {
            if (!t.estOuvert()) {
                lignes.add(t.id() + ";" + t.motif().replace(';', ','));
            }
        }
        for (Point p : d.points()) {
            for (TypeService s : p.services()) {
                if (!p.serviceOuvert(s)) {
                    lignes.add("SERVICE;" + p.id() + ";" + s.name());
                }
            }
        }
        Files.write(fichierEtat, lignes, StandardCharsets.UTF_8);
    }

    /**
     * Applique au domaine les fermetures enregistrées. Un fichier absent signifie « tout est ouvert ».
     *
     * @return les avertissements (identifiants ou services inconnus)
     * @throws IOException si le fichier existe mais ne peut pas être lu
     */
    public static List<String> appliquer(Domaine d, Path fichierEtat) throws IOException {
        List<String> avertissements = new ArrayList<>();
        if (!Files.exists(fichierEtat)) {
            return avertissements;
        }
        for (String ligne : Files.readAllLines(fichierEtat, StandardCharsets.UTF_8)) {
            String l = ligne.strip();
            if (l.isEmpty() || l.startsWith("#")) {
                continue;
            }
            String[] champs = l.split(";", 2);
            if (champs[0].trim().equalsIgnoreCase("SERVICE")) {
                fermerService(d, l, avertissements);
                continue;
            }
            Troncon t = d.troncon(champs[0].trim());
            if (t == null) {
                avertissements.add("fichier d'état : tronçon inconnu « " + champs[0].trim() + " » ignoré");
            } else {
                t.setEtat(false, champs.length > 1 ? champs[1] : "");
            }
        }
        return avertissements;
    }

    /** Applique une ligne {@code SERVICE;idPoint;type}. */
    private static void fermerService(Domaine d, String ligne, List<String> avertissements) {
        String[] champs = ligne.split(";", -1);
        Point p = champs.length == 3 ? d.point(champs[1].trim()) : null;
        TypeService s = null;
        if (champs.length == 3) {
            try {
                s = TypeService.valueOf(champs[2].trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                s = null;
            }
        }
        if (p == null || s == null || !p.services().contains(s)) {
            avertissements.add("fichier d'état : service inconnu « " + ligne + " » ignoré");
        } else {
            p.setServiceOuvert(s, false);
        }
    }
}
