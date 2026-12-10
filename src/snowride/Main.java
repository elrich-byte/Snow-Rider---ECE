package snowride;

import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;

import snowride.controleur.SnowRide;
import snowride.vue.console.ConsoleVue;
import snowride.vue.gui.FenetrePrincipale;

/** Point d'entrée de SnowRide. java -cp out snowride.Main interface graphique java -cp out snowride.Main --console interface console java -cp out snowride.Main --data D utilise le dossier de données D */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        boolean console = false;
        Path donnees = Path.of("data");
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--console")) {
                console = true;
            } else if (args[i].equals("--data") && i + 1 < args.length) {
                donnees = Path.of(args[++i]);
            } else {
                System.err.println("Option inconnue : " + args[i]);
                System.err.println("Usage : java -cp out snowride.Main [--console] [--data dossier]");
                return;
            }
        }
        if (!Files.isDirectory(donnees)) {
            System.err.println("Dossier de données introuvable : " + donnees.toAbsolutePath());
            System.err.println("Lancez le programme depuis le dossier SnowRide ou utilisez --data.");
            return;
        }
        SnowRide app = new SnowRide(donnees);
        if (console) {
            // Sous Windows, la console n'utilise pas forcément UTF-8 : on suit son encodage.
            Charset entree = charset("stdin.encoding");
            Charset sortie = charset("stdout.encoding");
            new ConsoleVue(app, System.in, new PrintStream(System.out, true, sortie), entree).demarrer();
        } else {
            FenetrePrincipale.lancer(app);
        }
    }

    private static Charset charset(String propriete) {
        String nom = System.getProperty(propriete, System.getProperty("native.encoding", "UTF-8"));
        try {
            return Charset.forName(nom);
        } catch (RuntimeException e) {
            return Charset.defaultCharset();
        }
    }
}
