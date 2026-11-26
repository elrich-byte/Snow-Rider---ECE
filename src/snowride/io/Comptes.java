package snowride.io;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Comptes des gestionnaires (F11, hypothèse H2).
 * Le fichier contient une ligne {@code identifiant;motDePasse} par gestionnaire. Les mots de
 * passe y sont en clair : c'est suffisant pour une simulation, pas pour une application réelle.
 */
public final class Comptes {
    private Comptes() {
    }

    /**
     * @param fichier     fichier des comptes
     * @param identifiant identifiant saisi
     * @param motDePasse  mot de passe saisi
     * @return vrai si le couple figure dans le fichier
     * @throws IOException si le fichier est introuvable ou illisible
     */
    public static boolean verifier(Path fichier, String identifiant, String motDePasse) throws IOException {
        for (String ligne : Files.readAllLines(fichier, StandardCharsets.UTF_8)) {
            String l = ligne.strip();
            if (l.isEmpty() || l.startsWith("#")) {
                continue;
            }
            String[] champs = l.split(";", 2);
            if (champs.length == 2 && champs[0].trim().equals(identifiant) && champs[1].trim().equals(motDePasse)) {
                return true;
            }
        }
        return false;
    }
}
