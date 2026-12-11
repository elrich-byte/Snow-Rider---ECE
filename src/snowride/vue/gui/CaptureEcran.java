package snowride.vue.gui;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

import snowride.controleur.SnowRide;
import snowride.model.Domaine;

/** Produit des captures d'écran de l'interface graphique sans l'afficher, pour le rapport et la soutenance. java -cp out snowride.vue.gui.CaptureEcran [dossierSortie] */
public final class CaptureEcran {
    private CaptureEcran() {
    }

    public static void main(String[] args) throws Exception {
        Path sortie = Path.of(args.length > 0 ? args[0] : "captures");
        Files.createDirectories(sortie);
        SwingUtilities.invokeAndWait(() -> {
            try {
                Theme.installer();
                SnowRide app = new SnowRide(Path.of("data"));
                FenetrePrincipale f = new FenetrePrincipale(app);
                f.chargerPremierDomaine();
                Domaine d = app.domaine();
                f.pack(); // crée les composants natifs sans afficher la fenêtre
                f.setSize(1380, 840);
                f.validate();

                capturer(f, sortie.resolve("1-carte.png"));

                f.afficherSection(FenetrePrincipale.ITINERAIRE);
                f.choisirExtremites(d.point("FN"), d.point("GR"));
                f.chercherItineraire();
                capturer(f, sortie.resolve("2-itineraire.png"));

                f.afficherSection(FenetrePrincipale.PARCOURS);
                f.chercherParcours();
                capturer(f, sortie.resolve("3-parcours.png"));

                app.authentifier("admin", "snow2026");
                f.afficherSection(FenetrePrincipale.GESTION);
                f.demoSimulation(d.troncon("R2"));
                capturer(f, sortie.resolve("4-gestion.png"));
                app.passerUsager();
                f.dispose();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        System.out.println("Captures écrites dans " + sortie.toAbsolutePath());
        System.exit(0);
    }

    private static void capturer(FenetrePrincipale f, Path fichier) throws Exception {
        f.validate();
        // deux passes de mise en page : certains panneaux changent de taille après un résultat
        f.getContentPane().doLayout();
        f.validate();
        BufferedImage img = new BufferedImage(f.getContentPane().getWidth(), f.getContentPane().getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        f.getContentPane().paint(g);
        g.dispose();
        ImageIO.write(img, "png", fichier.toFile());
    }
}
