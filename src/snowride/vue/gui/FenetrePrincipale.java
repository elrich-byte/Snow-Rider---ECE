package snowride.vue.gui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JPopupMenu;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

import snowride.algo.Accessibilite;
import snowride.algo.Itineraire;
import snowride.algo.NatureLimite;
import snowride.algo.ParcoursGlisse;
import snowride.controleur.AccesRefuseException;
import snowride.controleur.SnowRide;
import snowride.io.DonneesInvalidesException;
import snowride.model.Domaine;
import snowride.model.Point;
import snowride.model.Troncon;
import snowride.model.TypeService;
import snowride.util.Formats;
import snowride.vue.gui.Composants.CelluleTroncon;
import snowride.vue.gui.Composants.PanneauResultat;
import snowride.vue.gui.Composants.Tuiles;
import snowride.vue.gui.Theme.Bouton;
import snowride.vue.gui.Theme.Onglet;

/** Vue graphique (patron MVC) : extension « interface graphique interactive ». */
public final class FenetrePrincipale extends JFrame {
    private static final long serialVersionUID = 1L;
    /** Sections du panneau de droite. */
    public static final String CARTE = "carte", ITINERAIRE = "itineraire", PARCOURS = "parcours",
            SERVICES = "services", GESTION = "gestion";

    private final transient SnowRide app;
    private final CartePanel carte;
    private final CardLayout pile = new CardLayout();
    private final JPanel droite = new JPanel(pile);
    private final transient Map<String, Onglet> onglets = new LinkedHashMap<>();
    private transient Domaine domaineAffiche;
    private boolean maj;

    private final JComboBox<Point> cbBorne = new JComboBox<>();
    private final JLabel lblProfil = Theme.label("Usager", Theme.gras(14f), Theme.BLANC);
    private final Bouton btProfil = new Bouton("Espace gestionnaire", true);

    // section « Carte et état »
    private final Tuiles tuilesEtat = new Tuiles();
    private final JComboBox<String> cbFiltre = new JComboBox<>(new String[] {
            "Tout afficher", "Ouverts", "Fermés", "Pistes", "Remontées"});
    private final DefaultListModel<Troncon> modeleEtat = new DefaultListModel<>();
    private final JList<Troncon> listeEtat = new JList<>(modeleEtat);

    // section « Itinéraire »
    private final JComboBox<Point> cbDepart = new JComboBox<>();
    private final JComboBox<Point> cbArrivee = new JComboBox<>();
    private final PanneauPreferences prefsItineraire;
    private final PanneauResultat resItineraire = new PanneauResultat();

    // section « Parcours de glisse »
    private final JComboBox<Point> cbDepartParcours = new JComboBox<>();
    private final JComboBox<NatureLimite> cbLimite = new JComboBox<>(NatureLimite.values());
    private final JLabel lblLimite = Theme.intitule("Limite (minutes)");
    private final JSpinner spLimite = new JSpinner(new SpinnerNumberModel(120, 10, 600, 10));
    private final JCheckBox chRetour = new JCheckBox("Revenir au point de départ", true);
    private final PanneauPreferences prefsParcours;
    private final PanneauResultat resParcours = new PanneauResultat();

    // section « Services »
    private final PanneauResultat resServices = new PanneauResultat();

    // section « Gestion »
    private final DefaultListModel<Troncon> modeleGestion = new DefaultListModel<>();
    private final JList<Troncon> listeGestion = new JList<>(modeleGestion);
    private final Bouton btBascule = new Bouton("Fermer", true);
    private final PanneauResultat resGestion = new PanneauResultat();

    /** Lance l'interface graphique et charge le premier domaine disponible. */
    public static void lancer(SnowRide app) {
        SwingUtilities.invokeLater(() -> {
            Theme.installer();
            FenetrePrincipale f = new FenetrePrincipale(app);
            f.setVisible(true);
            f.chargerPremierDomaine();
        });
    }

    /** Construit la fenêtre sans l'afficher. */
    public FenetrePrincipale(SnowRide app) {
        super("SnowRide");
        this.app = app;
        this.carte = new CartePanel(app);
        this.prefsItineraire = new PanneauPreferences(app, true);
        this.prefsParcours = new PanneauPreferences(app, false);
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1120, 700));
        setSize(1380, 840);
        setLocationRelativeTo(null);

        JPanel racine = new JPanel(new BorderLayout());
        racine.add(construireMenu(), BorderLayout.WEST);
        racine.add(carte, BorderLayout.CENTER);
        droite.setPreferredSize(new Dimension(400, 100));
        droite.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, Theme.LIGNE));
        droite.add(sectionCarte(), CARTE);
        droite.add(sectionItineraire(), ITINERAIRE);
        droite.add(sectionParcours(), PARCOURS);
        droite.add(sectionServices(), SERVICES);
        droite.add(sectionGestion(), GESTION);
        racine.add(droite, BorderLayout.EAST);
        setContentPane(racine);

        carte.surClicPoint(this::menuPoint);
        carte.surClicTroncon(this::menuTroncon);
        app.ajouterEcouteur(this::rafraichir);
        afficherSection(CARTE);
        rafraichir();
    }

    /** Charge le premier domaine du dossier ; en cas d'échec, affiche l'erreur. */
    public void chargerPremierDomaine() {
        try {
            List<Path> fichiers = app.domainesDisponibles();
            if (fichiers.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Aucun domaine disponible : placez un fichier .txt dans data/domaines.",
                        "SnowRide", JOptionPane.WARNING_MESSAGE);
            } else {
                charger(fichiers.get(0));
            }
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Dossier des domaines illisible : " + e.getMessage(), "SnowRide",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private JComponent construireMenu() {
        JPanel m = new JPanel();
        m.setBackground(Theme.NUIT);
        m.setLayout(new BoxLayout(m, BoxLayout.Y_AXIS));
        m.setBorder(BorderFactory.createEmptyBorder(24, 16, 18, 16));
        m.setPreferredSize(new Dimension(244, 100));

        JLabel logo = Theme.label("SnowRide", Theme.titre(30f), Theme.BLANC);
        logo.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        m.add(logo);
        JLabel sous = Theme.label("Votre domaine skiable", Theme.texte(12.5f), Theme.NUIT_TEXTE);
        sous.setBorder(BorderFactory.createEmptyBorder(2, 9, 0, 0));
        m.add(sous);
        m.add(Composants.espace(28));

        ButtonGroup groupe = new ButtonGroup();
        String[][] entrees = {{CARTE, "Carte et état"}, {ITINERAIRE, "Itinéraire"}, {PARCOURS, "Parcours de glisse"},
                {SERVICES, "Services et zone"}, {GESTION, "Gestion du domaine"}};
        for (String[] e : entrees) {
            Onglet o = new Onglet(e[1]);
            o.addActionListener(ev -> afficherSection(e[0]));
            groupe.add(o);
            onglets.put(e[0], o);
            m.add(o);
            m.add(Composants.espace(4));
        }
        m.add(Box.createVerticalGlue());

        JLabel lb = Theme.intitule("Ma borne");
        lb.setForeground(Theme.NUIT_TEXTE);
        lb.setBorder(BorderFactory.createEmptyBorder(0, 6, 5, 0));
        m.add(lb);
        cbBorne.setAlignmentX(0f);
        cbBorne.setMaximumSize(new Dimension(Integer.MAX_VALUE, cbBorne.getPreferredSize().height + 4));
        cbBorne.addActionListener(e -> {
            if (!maj && cbBorne.getSelectedItem() != null) {
                app.setBorne((Point) cbBorne.getSelectedItem());
            }
        });
        m.add(cbBorne);
        m.add(Composants.espace(20));

        JLabel lp = Theme.intitule("Profil");
        lp.setForeground(Theme.NUIT_TEXTE);
        lp.setBorder(BorderFactory.createEmptyBorder(0, 6, 2, 0));
        m.add(lp);
        lblProfil.setBorder(BorderFactory.createEmptyBorder(0, 6, 9, 0));
        m.add(lblProfil);
        btProfil.addActionListener(e -> changerProfil());
        m.add(btProfil);
        return m;
    }

    /** Gabarit commun des sections : titre, sous-titre, formulaire en haut, contenu extensible. */
    private static JPanel section(String titre, String sousTitre, JComponent haut, JComponent centre) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(Theme.BLANC);
        p.setBorder(BorderFactory.createEmptyBorder(24, 22, 18, 22));
        JPanel nord = new JPanel();
        nord.setOpaque(false);
        nord.setLayout(new BoxLayout(nord, BoxLayout.Y_AXIS));
        nord.add(Theme.label(titre, Theme.titre(23f), Theme.NUIT));
        JLabel st = Theme.label("<html><div style='width:270px'>" + sousTitre + "</div></html>", Theme.texte(12.5f), Theme.GRIS);
        st.setBorder(BorderFactory.createEmptyBorder(3, 0, 14, 0));
        nord.add(st);
        if (haut != null) {
            nord.add(haut);
            nord.add(Composants.espace(14));
        }
        p.add(nord, BorderLayout.NORTH);
        if (centre != null) {
            p.add(centre, BorderLayout.CENTER);
        }
        return p;
    }

    private static JPanel colonne() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setAlignmentX(0f);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        return p;
    }

    private static void ajouterChamp(JPanel colonne, String intitule, JComponent champ) {
        colonne.add(Theme.intitule(intitule));
        champ.setAlignmentX(0f);
        champ.setMaximumSize(new Dimension(Integer.MAX_VALUE, champ.getPreferredSize().height + 4));
        colonne.add(champ);
        colonne.add(Composants.espace(10));
    }

    private JPanel sectionCarte() {
        JPanel haut = colonne();
        haut.add(tuilesEtat);
        haut.add(Composants.espace(12));
        ajouterChamp(haut, "Afficher", cbFiltre);
        cbFiltre.addActionListener(e -> remplirListeEtat());
        listeEtat.setCellRenderer(new CelluleTroncon(false));
        listeEtat.setFixedCellHeight(52);
        listeEtat.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        listeEtat.addListSelectionListener(e -> {
            Troncon t = listeEtat.getSelectedValue();
            if (!e.getValueIsAdjusting() && t != null) {
                carte.effacerMarques();
                carte.setSurligne(new Itineraire(t.depart(), List.of(t)));
            }
        });
        return section("Carte et état", "Cliquez sur un point ou un tronçon de la carte pour agir.",
                haut, Composants.defilement(listeEtat));
    }

    private JPanel sectionItineraire() {
        JPanel haut = colonne();
        ajouterChamp(haut, "Départ", cbDepart);
        ajouterChamp(haut, "Arrivée", cbArrivee);
        haut.add(prefsItineraire);
        haut.add(Composants.espace(14));
        JPanel boutons = new JPanel(new GridLayout(1, 2, 8, 0));
        boutons.setOpaque(false);
        boutons.setAlignmentX(0f);
        Bouton inverser = new Bouton("Inverser", false);
        inverser.addActionListener(e -> {
            Object a = cbDepart.getSelectedItem();
            cbDepart.setSelectedItem(cbArrivee.getSelectedItem());
            cbArrivee.setSelectedItem(a);
        });
        Bouton chercher = new Bouton("Rechercher", true);
        chercher.addActionListener(e -> chercherItineraire());
        boutons.add(inverser);
        boutons.add(chercher);
        boutons.setMaximumSize(new Dimension(Integer.MAX_VALUE, boutons.getPreferredSize().height));
        haut.add(boutons);
        resItineraire.surSelection(t -> carte.setExtremites(t.depart(), t.arrivee()));
        return section("Itinéraire", "Le meilleur trajet entre deux points, selon vos critères et l'état du domaine.",
                haut, resItineraire);
    }

    private JPanel sectionParcours() {
        JPanel haut = colonne();
        ajouterChamp(haut, "Départ", cbDepartParcours);
        ajouterChamp(haut, "Limiter le parcours par", cbLimite);
        haut.add(lblLimite);
        spLimite.setAlignmentX(0f);
        spLimite.setMaximumSize(new Dimension(Integer.MAX_VALUE, spLimite.getPreferredSize().height + 4));
        haut.add(spLimite);
        haut.add(Composants.espace(10));
        cbLimite.addActionListener(e -> majLimite());
        chRetour.setOpaque(false);
        chRetour.setFont(Theme.texte(13f));
        chRetour.setAlignmentX(0f);
        haut.add(chRetour);
        haut.add(Composants.espace(12));
        haut.add(prefsParcours);
        haut.add(Composants.espace(14));
        Bouton composer = new Bouton("Composer mon parcours", true);
        composer.addActionListener(e -> chercherParcours());
        haut.add(composer);
        return section("Parcours de glisse", "Un parcours limité en durée, en distance, en nombre ou en longueur de descentes, "
                + "avec le plus de descente possible.", haut, resParcours);
    }

    /** Adapte l'unité et les bornes de la limite à la nature choisie (H17). */
    private void majLimite() {
        NatureLimite n = (NatureLimite) cbLimite.getSelectedItem();
        lblLimite.setText(("Limite (" + n.unite() + ")").toUpperCase());
        spLimite.setModel(switch (n) {
            case DUREE -> new SpinnerNumberModel(120, 10, 600, 10);
            case DISTANCE, LONGUEUR_DESCENTES -> new SpinnerNumberModel(15, 1, 100, 1);
            case DESCENTES -> new SpinnerNumberModel(6, 1, 100, 1);
        });
    }

    private JPanel sectionServices() {
        JPanel haut = colonne();
        haut.add(Theme.intitule("Le plus proche de ma borne"));
        JPanel grille = new JPanel(new GridLayout(2, 2, 8, 8));
        grille.setOpaque(false);
        grille.setAlignmentX(0f);
        for (TypeService s : TypeService.values()) {
            Bouton b = new Bouton(s.libelle(), false);
            b.addActionListener(e -> chercherService(s));
            grille.add(b);
        }
        grille.setMaximumSize(new Dimension(Integer.MAX_VALUE, grille.getPreferredSize().height));
        haut.add(grille);
        haut.add(Composants.espace(16));
        haut.add(Theme.intitule("Où puis-je aller ?"));
        Bouton zone = new Bouton("Voir ma zone accessible", true);
        zone.addActionListener(e -> montrerZone());
        haut.add(zone);
        return section("Services et zone", "Trouvez un service ou voyez les points que vous pouvez atteindre avec vos critères.",
                haut, resServices);
    }

    private JPanel sectionGestion() {
        listeGestion.setCellRenderer(new CelluleTroncon(false));
        listeGestion.setFixedCellHeight(52);
        listeGestion.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        listeGestion.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                majBoutonBascule();
            }
        });
        JPanel bas = colonne();
        bas.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
        JPanel l1 = new JPanel(new GridLayout(1, 2, 8, 0));
        l1.setOpaque(false);
        l1.setAlignmentX(0f);
        btBascule.addActionListener(e -> basculerSelection());
        Bouton simuler = new Bouton("Simuler", false);
        simuler.addActionListener(e -> simulerSelection());
        l1.add(simuler);
        l1.add(btBascule);
        JPanel l2 = new JPanel(new GridLayout(1, 2, 8, 0));
        l2.setOpaque(false);
        l2.setAlignmentX(0f);
        Bouton critiques = new Bouton("Tronçons critiques", false);
        critiques.addActionListener(e -> montrerCritiques());
        Bouton chargerBt = new Bouton("Charger un domaine", false);
        chargerBt.addActionListener(e -> choisirDomaine());
        l2.add(critiques);
        l2.add(chargerBt);
        JPanel l3 = new JPanel(new GridLayout(1, 1, 8, 0));
        l3.setOpaque(false);
        l3.setAlignmentX(0f);
        Bouton servicesBt = new Bouton("Ouvrir ou fermer un service", false);
        servicesBt.addActionListener(e -> gererServices());
        l3.add(servicesBt);
        bas.add(l1);
        bas.add(Composants.espace(8));
        bas.add(l2);
        bas.add(Composants.espace(8));
        bas.add(l3);
        bas.add(Composants.espace(12));
        resGestion.setPreferredSize(new Dimension(100, 150));
        bas.add(resGestion);
        JPanel p = section("Gestion du domaine", "Sélectionnez un ou plusieurs tronçons, simulez la fermeture, puis appliquez-la.",
                null, Composants.defilement(listeGestion));
        p.add(bas, BorderLayout.SOUTH);
        return p;
    }

    /** Affiche une section du panneau de droite. */
    public void afficherSection(String nom) {
        if (GESTION.equals(nom) && !app.estGestionnaire()) {
            nom = CARTE;
        }
        pile.show(droite, nom);
        onglets.get(nom).setSelected(true);
        carte.effacerMarques();
        carte.setExtremites(null, null);
        if (ITINERAIRE.equals(nom)) {
            carte.setExtremites((Point) cbDepart.getSelectedItem(), (Point) cbArrivee.getSelectedItem());
        }
    }

    /** Remet l'affichage en accord avec le modèle. */
    private void rafraichir() {
        maj = true;
        Domaine d = app.domaine();
        if (d != domaineAffiche) {
            domaineAffiche = d;
            List<Point> points = d == null ? List.of() : new ArrayList<>(d.points());
            for (JComboBox<Point> cb : List.of(cbDepart, cbArrivee, cbDepartParcours, cbBorne)) {
                cb.setModel(new DefaultComboBoxModel<>(points.toArray(new Point[0])));
            }
            if (d != null) {
                cbDepart.setSelectedItem(app.borne());
                cbDepartParcours.setSelectedItem(app.borne());
                cbArrivee.setSelectedIndex(points.size() > 1 ? (points.get(0) == app.borne() ? 1 : 0) : 0);
            }
            modeleGestion.clear();
            if (d != null) {
                d.troncons().forEach(modeleGestion::addElement);
            }
            resItineraire.vider();
            resParcours.vider();
            resServices.vider();
            resGestion.vider();
            carte.effacerMarques();
            carte.setExtremites(null, null);
        }
        if (d != null) {
            cbBorne.setSelectedItem(app.borne());
            remplirListeEtat();
            long po = d.pistes().stream().filter(Troncon::estOuvert).count();
            long ro = d.remontees().stream().filter(Troncon::estOuvert).count();
            double km = d.pistes().stream().filter(Troncon::estOuvert).mapToDouble(Troncon::longueur).sum();
            tuilesEtat.set(new String[][] {{po + "/" + d.pistes().size(), "pistes"}, {ro + "/" + d.remontees().size(), "remontées"},
                    {Formats.distance(km), "ouverts"}});
        }
        boolean g = app.estGestionnaire();
        onglets.get(GESTION).setVisible(g);
        lblProfil.setText(g ? "Gestionnaire" : "Usager");
        btProfil.setText(g ? "Revenir en usager" : "Espace gestionnaire");
        prefsItineraire.lire();
        prefsParcours.lire();
        listeGestion.repaint();
        majBoutonBascule();
        carte.repaint();
        maj = false;
    }

    private void remplirListeEtat() {
        Domaine d = app.domaine();
        Troncon selection = listeEtat.getSelectedValue();
        modeleEtat.clear();
        if (d == null) {
            return;
        }
        int f = cbFiltre.getSelectedIndex();
        for (Troncon t : d.troncons()) {
            boolean garder = switch (f) {
                case 1 -> t.estOuvert();
                case 2 -> !t.estOuvert();
                case 3 -> t.estPiste();
                case 4 -> !t.estPiste();
                default -> true;
            };
            if (garder) {
                modeleEtat.addElement(t);
            }
        }
        if (selection != null && modeleEtat.contains(selection)) {
            listeEtat.setSelectedValue(selection, false);
        }
    }

    private void changerProfil() {
        if (app.estGestionnaire()) {
            app.passerUsager();
            afficherSection(CARTE);
            return;
        }
        JTextField id = new JTextField(14);
        JPasswordField mdp = new JPasswordField(14);
        JPanel p = new JPanel(new GridLayout(0, 1, 0, 4));
        p.add(new JLabel("Identifiant"));
        p.add(id);
        p.add(new JLabel("Mot de passe"));
        p.add(mdp);
        for (int essai = 1; essai <= SnowRide.ESSAIS_MAX; essai++) {
            int r = JOptionPane.showConfirmDialog(this, p, "Espace gestionnaire", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) {
                return;
            }
            try {
                if (app.authentifier(id.getText().trim(), new String(mdp.getPassword()))) {
                    afficherSection(GESTION);
                    return;
                }
            } catch (IOException e) {
                erreur("Fichier des comptes illisible : " + e.getMessage());
                return;
            }
            mdp.setText("");
            JOptionPane.showMessageDialog(this, "Identifiant ou mot de passe incorrect (" + essai + "/" + SnowRide.ESSAIS_MAX + ").",
                    "Espace gestionnaire", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void choisirDomaine() {
        try {
            List<Path> fichiers = app.domainesDisponibles();
            List<Object> choix = new ArrayList<>();
            for (Path f : fichiers) {
                choix.add(f.getFileName().toString());
            }
            choix.add("Parcourir…");
            Object r = JOptionPane.showInputDialog(this, "Domaine à charger :", "Charger un domaine",
                    JOptionPane.PLAIN_MESSAGE, null, choix.toArray(), choix.get(0));
            if (r == null) {
                return;
            }
            int i = choix.indexOf(r);
            if (i < fichiers.size()) {
                charger(fichiers.get(i));
            } else {
                JFileChooser fc = new JFileChooser(Path.of("data").toFile());
                if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                    charger(fc.getSelectedFile().toPath());
                }
            }
        } catch (IOException e) {
            erreur("Dossier des domaines illisible : " + e.getMessage());
        }
    }

    private void charger(Path fichier) {
        try {
            List<String> avertissements = app.chargerDomaine(fichier);
            if (!avertissements.isEmpty()) {
                JOptionPane.showMessageDialog(this, "<html><b>Domaine chargé avec des avertissements</b><br>• "
                        + String.join("<br>• ", avertissements) + "</html>", "SnowRide", JOptionPane.WARNING_MESSAGE);
            }
        } catch (DonneesInvalidesException e) {
            StringBuilder s = new StringBuilder("<html><b>" + e.getMessage() + ". Chargement refusé.</b>");
            for (String err : e.erreurs()) {
                s.append("<br>• ").append(err);
            }
            if (app.domaineCharge()) {
                s.append("<br><br>Le domaine « ").append(app.domaine().nom()).append(" » reste actif.");
            }
            JOptionPane.showMessageDialog(this, s.append("</html>").toString(), "Fichier invalide", JOptionPane.ERROR_MESSAGE);
        } catch (IOException e) {
            erreur("Fichier introuvable ou illisible : " + e.getMessage());
        }
    }

    private void erreur(String message) {
        JOptionPane.showMessageDialog(this, message, "SnowRide", JOptionPane.ERROR_MESSAGE);
    }

    private static String[][] bilan(Itineraire it) {
        return new String[][] {{Formats.duree(it.duree()), "durée"}, {Formats.distance(it.distance()), "distance"},
                {String.valueOf(it.nbRemontees()), it.nbRemontees() > 1 ? "remontées" : "remontée"},
                {String.valueOf(it.nbDescentes()), it.nbDescentes() > 1 ? "descentes" : "descente"}};
    }

    private static String detail(Itineraire it) {
        String rep = Composants.repartition(it.repartition());
        return "Dénivelé +" + it.denivelePositif() + " m / −" + it.deniveleNegatif() + " m"
                + (rep.isEmpty() ? "" : " &nbsp;·&nbsp; pistes : " + rep);
    }

    /** Lance la recherche d'itinéraire entre les deux points choisis (UC3). */
    public void chercherItineraire() {
        Point a = (Point) cbDepart.getSelectedItem();
        Point b = (Point) cbArrivee.getSelectedItem();
        carte.effacerMarques();
        carte.setExtremites(a, b);
        if (a == null || b == null) {
            return;
        }
        if (a == b) {
            resItineraire.message("Vous y êtes déjà", "Le départ et l'arrivée sont identiques : choisissez deux points différents.", false);
            return;
        }
        Optional<Itineraire> it = app.itineraire(a, b);
        if (it.isEmpty()) {
            resItineraire.message("Aucun itinéraire", app.causeAbsenceItineraire(a, b), true);
            return;
        }
        resItineraire.afficher(app.preferences().critere().libelle(), it.get(), bilan(it.get()), detail(it.get()));
        carte.setSurligne(it.get());
    }

    /** Fixe le départ et l'arrivée de la section Itinéraire. */
    public void choisirExtremites(Point depart, Point arrivee) {
        if (depart != null) {
            cbDepart.setSelectedItem(depart);
        }
        if (arrivee != null) {
            cbArrivee.setSelectedItem(arrivee);
        }
    }

    /** Compose un parcours de glisse avec les réglages de la section (UC4). */
    public void chercherParcours() {
        Point a = (Point) cbDepartParcours.getSelectedItem();
        carte.effacerMarques();
        carte.setExtremites(a, null);
        if (a == null) {
            return;
        }
        NatureLimite nature = (NatureLimite) cbLimite.getSelectedItem();
        double limite = nature.depuisSaisie((Integer) spLimite.getValue());
        ParcoursGlisse.Resultat r = app.parcours(a, limite, nature, chRetour.isSelected());
        if (!r.trouve()) {
            resParcours.message("Parcours impossible", r.message(), true);
            return;
        }
        Itineraire it = r.parcours();
        String[][] tuiles = {{Formats.duree(it.duree()), "durée"}, {Formats.distance(it.distanceDescente()), "de descente"},
                {String.valueOf(it.nbDescentes()), it.nbDescentes() > 1 ? "descentes" : "descente"},
                {Math.round(100 * it.dureeDescente() / Math.max(1, it.duree())) + " %", "à skier"}};
        resParcours.afficher("Votre parcours", it, tuiles, detail(it));
        carte.setSurligne(it);
    }

    private void chercherService(TypeService s) {
        carte.effacerMarques();
        carte.setExtremites(null, null);
        Optional<Itineraire> it = app.serviceLePlusProche(app.borne(), s);
        if (it.isEmpty()) {
            resServices.message(s.libelle(), "Aucun n'est ouvert et accessible depuis " + app.borne().nom() + " actuellement.", true);
        } else if (it.get().estVide()) {
            resServices.message(s.libelle(), "C'est sur place, à " + app.borne().nom() + ".", false);
            carte.setExtremites(null, app.borne());
        } else {
            resServices.afficher(s.libelle() + " : " + it.get().arrivee().nom(), it.get(), bilan(it.get()), detail(it.get()));
            carte.setSurligne(it.get());
            carte.setExtremites(app.borne(), it.get().arrivee());
        }
    }

    private void montrerZone() {
        Set<Point> zone = app.zoneAccessible(app.borne());
        carte.effacerMarques();
        carte.setExtremites(null, null);
        carte.setZone(zone);
        int total = app.domaine().points().size() - 1;
        resServices.message("Zone accessible", "Depuis " + app.borne().nom() + ", vous pouvez atteindre <b>" + (zone.size() - 1)
                + " point" + (zone.size() - 1 > 1 ? "s" : "") + " sur " + total + "</b> avec vos critères. "
                + "Les points hors de portée sont grisés sur la carte.", false);
    }

    private void majBoutonBascule() {
        List<Troncon> sel = listeGestion.getSelectedValuesList();
        boolean tousFermes = !sel.isEmpty() && sel.stream().noneMatch(Troncon::estOuvert);
        btBascule.setText(tousFermes ? "Ouvrir" : "Fermer");
        btBascule.setFond(tousFermes ? Theme.OK : Theme.ALERTE);
        btBascule.setEnabled(!sel.isEmpty());
    }

    private static String texteConsequences(Accessibilite.Consequences c) {
        if (c.aucune()) {
            return "Aucune conséquence : tout le domaine reste accessible.";
        }
        StringBuilder s = new StringBuilder();
        if (!c.inaccessibles().isEmpty()) {
            s.append("<b>Ne peuvent plus être atteints :</b>&nbsp;").append(noms(c.inaccessibles())).append("<br>");
        }
        if (!c.sansRetour().isEmpty()) {
            s.append("<b>Sans retour vers une entrée :</b>&nbsp;").append(noms(c.sansRetour())).append("<br>");
        }
        if (!c.inutilisables().isEmpty()) {
            List<String> n = new ArrayList<>();
            c.inutilisables().forEach(t -> n.add(t.nom() + " (" + t.id() + ")"));
            s.append("<b>Tronçons inutilisables :</b>&nbsp;").append(String.join(", ", n)).append("<br>");
        }
        if (!c.servicesPerdus().isEmpty()) {
            s.append("<b>Services perdus :</b>&nbsp;").append(String.join(", ", c.servicesPerdus()));
        }
        return s.toString();
    }

    private static String noms(List<Point> points) {
        List<String> n = new ArrayList<>();
        points.forEach(p -> n.add(p.nom()));
        return String.join(", ", n);
    }

    private void montrerConsequences(List<Troncon> troncons, Accessibilite.Consequences c) {
        Set<Troncon> marques = new HashSet<>(troncons);
        marques.addAll(c.inutilisables());
        carte.effacerMarques();
        carte.setAlertes(c.pointsTouches(), marques);
        resGestion.message(c.aucune() ? "Sans conséquence" : "Conséquences de la fermeture", texteConsequences(c), !c.aucune());
    }

    private void simulerSelection() {
        List<Troncon> sel = listeGestion.getSelectedValuesList().stream().filter(Troncon::estOuvert).toList();
        if (sel.isEmpty()) {
            resGestion.message("Simulation", "Sélectionnez au moins un tronçon ouvert dans la liste.", false);
            return;
        }
        montrerConsequences(sel, app.simulerFermeture(sel));
    }

    private void basculerSelection() {
        List<Troncon> sel = listeGestion.getSelectedValuesList();
        if (sel.isEmpty()) {
            return;
        }
        boolean ouvrir = sel.stream().noneMatch(Troncon::estOuvert);
        changerEtat(ouvrir ? sel : sel.stream().filter(Troncon::estOuvert).toList(), ouvrir);
    }

    /** Ouvre ou ferme des tronçons, après affichage des conséquences et confirmation. */
    private void changerEtat(List<Troncon> troncons, boolean ouvrir) {
        if (troncons.isEmpty()) {
            return;
        }
        String motif = "";
        if (!ouvrir) {
            Accessibilite.Consequences c = app.simulerFermeture(troncons);
            montrerConsequences(troncons, c);
            List<String> n = new ArrayList<>();
            troncons.forEach(t -> n.add(t.nom()));
            JTextField champ = new JTextField(22);
            JPanel p = new JPanel(new BorderLayout(0, 8));
            p.add(new JLabel("<html><div style='width:330px'><b>Fermer : " + String.join(", ", n) + "</b><br><br>"
                    + texteConsequences(c) + "<br><br>Motif (facultatif) :</div></html>"), BorderLayout.NORTH);
            p.add(champ, BorderLayout.CENTER);
            int r = JOptionPane.showConfirmDialog(this, p, "Confirmer la fermeture", JOptionPane.OK_CANCEL_OPTION,
                    c.aucune() ? JOptionPane.QUESTION_MESSAGE : JOptionPane.WARNING_MESSAGE);
            if (r != JOptionPane.OK_OPTION) {
                carte.effacerMarques();
                resGestion.message("Annulé", "L'état reste inchangé.", false);
                return;
            }
            motif = champ.getText();
        }
        try {
            for (Troncon t : troncons) {
                app.changerEtat(t, ouvrir, motif);
            }
            carte.effacerMarques();
            resGestion.message(ouvrir ? "Ouverture enregistrée" : "Fermeture enregistrée",
                    Formats.pluriel(troncons.size(), "tronçon") + (ouvrir ? " rouvert" : " fermé") + (troncons.size() > 1 ? "s" : "")
                            + ". Les recherches en tiennent compte dès maintenant.", false);
        } catch (AccesRefuseException e) {
            erreur(e.getMessage());
        } catch (IOException e) {
            erreur("État modifié, mais la sauvegarde a échoué : " + e.getMessage());
        }
    }

    /** Choix d'un service à ouvrir ou à fermer (H12 révisée). */
    private void gererServices() {
        List<Point> points = new ArrayList<>();
        List<TypeService> types = new ArrayList<>();
        List<String> libelles = new ArrayList<>();
        for (Point p : app.domaine().points()) {
            for (TypeService s : p.services()) {
                points.add(p);
                types.add(s);
                libelles.add(s.libelle() + " – " + p.nom() + (p.serviceOuvert(s) ? " (ouvert)" : " (fermé)"));
            }
        }
        if (points.isEmpty()) {
            resGestion.message("Services", "Aucun service n'est déclaré dans ce domaine.", false);
            return;
        }
        JComboBox<String> choix = new JComboBox<>(libelles.toArray(new String[0]));
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.add(new JLabel("Service à ouvrir ou à fermer :"), BorderLayout.NORTH);
        p.add(choix, BorderLayout.CENTER);
        int r = JOptionPane.showConfirmDialog(this, p, "Services", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (r == JOptionPane.OK_OPTION && choix.getSelectedIndex() >= 0) {
            int i = choix.getSelectedIndex();
            basculerService(points.get(i), types.get(i));
        }
    }

    /** Ouvre un service fermé ou ferme un service ouvert. */
    private void basculerService(Point p, TypeService s) {
        boolean ouvrir = !p.serviceOuvert(s);
        try {
            app.changerEtatService(p, s, ouvrir);
            resGestion.message(ouvrir ? "Service ouvert" : "Service fermé", s.libelle() + " – " + p.nom()
                    + (ouvrir ? " est de nouveau ouvert." : " est fermé : il n'est plus proposé aux usagers."), false);
        } catch (AccesRefuseException e) {
            erreur(e.getMessage());
        } catch (IOException e) {
            erreur("État modifié, mais la sauvegarde a échoué : " + e.getMessage());
        }
    }

    private void montrerCritiques() {
        List<Troncon> critiques = app.tronconsCritiques();
        carte.effacerMarques();
        if (critiques.isEmpty()) {
            resGestion.message("Tronçons critiques", "Aucun : aucune fermeture isolée ne coupe le domaine.", false);
            return;
        }
        carte.setAlertes(Set.of(), new HashSet<>(critiques));
        List<String> n = new ArrayList<>();
        critiques.forEach(t -> n.add(t.nom()));
        resGestion.message("Tronçons critiques", "La fermeture de l'un de ces tronçons isolerait une partie du domaine : <b>"
                + String.join(", ", n) + "</b>. Ils sont signalés en rouge sur la carte.", true);
    }

    private static JMenuItem item(String texte, Runnable action) {
        JMenuItem i = new JMenuItem(texte);
        i.addActionListener(e -> action.run());
        return i;
    }

    private static JMenuItem enTete(String texte) {
        JMenuItem i = new JMenuItem(texte);
        i.setEnabled(false);
        i.setFont(Theme.gras(13f));
        return i;
    }

    private void menuPoint(Point p, MouseEvent e) {
        JPopupMenu m = new JPopupMenu();
        m.add(enTete(p.nom() + " · " + p.altitude() + " m"));
        m.addSeparator();
        m.add(item("Partir d'ici", () -> {
            afficherSection(ITINERAIRE);
            choisirExtremites(p, null);
            carte.setExtremites(p, (Point) cbArrivee.getSelectedItem());
        }));
        m.add(item("Aller ici", () -> {
            afficherSection(ITINERAIRE);
            choisirExtremites(null, p);
            chercherItineraire();
        }));
        m.add(item("Composer un parcours d'ici", () -> {
            afficherSection(PARCOURS);
            cbDepartParcours.setSelectedItem(p);
            chercherParcours();
        }));
        m.addSeparator();
        m.add(item("Placer ma borne ici", () -> app.setBorne(p)));
        if (app.estGestionnaire() && !p.services().isEmpty()) {
            m.addSeparator();
            for (TypeService s : p.services()) {
                m.add(item((p.serviceOuvert(s) ? "Fermer : " : "Rouvrir : ") + s.libelle(), () -> {
                    afficherSection(GESTION);
                    basculerService(p, s);
                }));
            }
        }
        m.show(carte, e.getX(), e.getY());
    }

    private void menuTroncon(Troncon t, MouseEvent e) {
        JPopupMenu m = new JPopupMenu();
        m.add(enTete(t.nom() + " · " + (t.estOuvert() ? "ouvert" : "fermé")));
        m.addSeparator();
        boolean evite = app.preferences().tronconsEvites().contains(t.id());
        m.add(item(evite ? "Ne plus éviter ce tronçon" : "Éviter ce tronçon dans mes recherches", () -> {
            if (!app.preferences().tronconsEvites().remove(t.id())) {
                app.preferences().tronconsEvites().add(t.id());
            }
        }));
        if (app.estGestionnaire()) {
            m.addSeparator();
            m.add(item(t.estOuvert() ? "Fermer…" : "Rouvrir", () -> {
                afficherSection(GESTION);
                listeGestion.setSelectedValue(t, true);
                changerEtat(List.of(t), !t.estOuvert());
            }));
            if (t.estOuvert()) {
                m.add(item("Simuler la fermeture", () -> {
                    afficherSection(GESTION);
                    listeGestion.setSelectedValue(t, true);
                    montrerConsequences(List.of(t), app.simulerFermeture(List.of(t)));
                }));
            }
        }
        m.show(carte, e.getX(), e.getY());
    }

    /** Sélectionne un tronçon et affiche les conséquences de sa fermeture (captures d'écran). */
    void demoSimulation(Troncon t) {
        listeGestion.setSelectedValue(t, true);
        montrerConsequences(List.of(t), app.simulerFermeture(List.of(t)));
    }
}
