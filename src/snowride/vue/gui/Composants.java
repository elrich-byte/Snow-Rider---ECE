package snowride.vue.gui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;

import snowride.algo.Itineraire;
import snowride.model.Couleur;
import snowride.model.Piste;
import snowride.model.Troncon;
import snowride.util.Formats;

/** Composants réutilisés par les panneaux de la fenêtre principale. */
final class Composants {
    private Composants() {
    }

    /** Zone de défilement sans bordure, au fond blanc. */
    static JScrollPane defilement(JComponent c) {
        JScrollPane s = new JScrollPane(c);
        s.setBorder(BorderFactory.createEmptyBorder());
        s.getViewport().setBackground(Theme.BLANC);
        s.getVerticalScrollBar().setUnitIncrement(18);
        s.setAlignmentX(0f);
        return s;
    }

    /** Espace vertical fixe. */
    static Component espace(int hauteur) {
        return Box.createRigidArea(new Dimension(0, hauteur));
    }

    /**
     * Ligne d'une liste de tronçons : pastille de couleur, nom, trajet, durée et état.
     * En mode « étape », la ligne porte en plus son numéro dans le chemin.
     */
    static final class CelluleTroncon extends JComponent implements ListCellRenderer<Troncon> {
        private static final long serialVersionUID = 1L;
        private final boolean etape;
        private transient Troncon troncon;
        private int index;
        private boolean selectionne;

        CelluleTroncon(boolean etape) {
            this.etape = etape;
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Troncon> liste, Troncon valeur, int i,
                                                      boolean sel, boolean focus) {
            troncon = valeur;
            index = i;
            selectionne = sel;
            return this;
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(200, 52);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Theme.lisser(g);
            int w = getWidth();
            int h = getHeight();
            g.setColor(selectionne ? new Color(0xE4F1FC) : Theme.BLANC);
            g.fillRect(0, 0, w, h);
            g.setColor(Theme.LIGNE);
            g.drawLine(0, h - 1, w, h - 1);
            Troncon t = troncon;
            if (t == null) {
                g.dispose();
                return;
            }
            int x = 6;
            if (etape) {
                g.setColor(Theme.ORANGE);
                g.fillOval(x, h / 2 - 11, 22, 22);
                g.setColor(Theme.BLANC);
                g.setFont(Theme.gras(11.5f));
                String n = String.valueOf(index + 1);
                FontMetrics fm = g.getFontMetrics();
                g.drawString(n, x + 11 - fm.stringWidth(n) / 2, h / 2 + 4);
                x += 31;
            }
            // pastille : trait plein de la couleur de la piste, pointillé gris pour une remontée
            Color c = t instanceof Piste p ? Theme.couleur(p.couleur()) : Theme.REMONTEE;
            g.setColor(t.estOuvert() ? c : Theme.alpha(c, 90));
            if (t.estPiste()) {
                g.fillRoundRect(x, 11, 6, h - 22, 6, 6);
            } else {
                g.setStroke(new BasicStroke(3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f, new float[] {5f, 4f}, 0f));
                g.drawLine(x + 3, 11, x + 3, h - 11);
            }
            x += 16;

            // à droite : durée et distance, ou étiquette « Fermé »
            g.setFont(Theme.gras(13f));
            FontMetrics fm = g.getFontMetrics();
            String duree = Formats.duree(t.duree());
            int droite = w - 10;
            int largeurDroite;
            if (!t.estOuvert()) {
                String s = "Fermé";
                largeurDroite = fm.stringWidth(s) + 18;
                g.setColor(new Color(0xFBE6E6));
                g.fillRoundRect(droite - largeurDroite, h / 2 - 11, largeurDroite, 22, 22, 22);
                g.setColor(Theme.ALERTE);
                g.drawString(s, droite - largeurDroite + 9, h / 2 + 5);
            } else {
                largeurDroite = Math.max(fm.stringWidth(duree), 50);
                g.setColor(Theme.ENCRE);
                g.drawString(duree, droite - fm.stringWidth(duree), 22);
                g.setFont(Theme.texte(11.5f));
                g.setColor(Theme.GRIS);
                String dist = Formats.distance(t.longueur());
                g.drawString(dist, droite - g.getFontMetrics().stringWidth(dist), 39);
            }

            int place = droite - largeurDroite - 10 - x;
            g.setFont(Theme.gras(13.5f));
            g.setColor(t.estOuvert() ? Theme.ENCRE : Theme.GRIS);
            String type = t instanceof Piste p ? "Piste " + p.couleur().libelle() : t.categorie();
            g.drawString(couper(g.getFontMetrics(), t.nom(), place), x, 22);
            int lNom = g.getFontMetrics().stringWidth(couper(g.getFontMetrics(), t.nom(), place));
            g.setFont(Theme.texte(11.5f));
            g.setColor(Theme.GRIS);
            if (lNom + 8 + g.getFontMetrics().stringWidth(type) <= place) {
                g.drawString(type, x + lNom + 8, 22);
            }
            if (t.estOuvert()) {
                g.drawString(couper(g.getFontMetrics(), t.depart().nom() + "  →  " + t.arrivee().nom(), place), x, 39);
            } else {
                // le motif de fermeture est visible de tous, à la place du trajet
                g.setColor(Theme.ALERTE);
                String motif = t.motif().isEmpty() ? "motif non précisé" : t.motif();
                g.drawString(couper(g.getFontMetrics(), "Motif : " + motif, place), x, 39);
            }
            g.dispose();
        }

        private static String couper(FontMetrics fm, String s, int largeur) {
            if (fm.stringWidth(s) <= largeur) {
                return s;
            }
            String r = s;
            while (r.length() > 1 && fm.stringWidth(r + "…") > largeur) {
                r = r.substring(0, r.length() - 1);
            }
            return r + "…";
        }
    }

    /** Rangée de tuiles « valeur + légende » (durée, distance…). */
    static final class Tuiles extends JComponent {
        private static final long serialVersionUID = 1L;
        private transient String[][] items = new String[0][];

        Tuiles() {
            setAlignmentX(0f);
        }

        /** @param items couples {valeur, légende} */
        void set(String[][] items) {
            this.items = items;
            setVisible(items.length > 0);
            revalidate();
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(100, 60);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, 60);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            if (items.length == 0) {
                return;
            }
            Graphics2D g = (Graphics2D) g0.create();
            Theme.lisser(g);
            int ecart = 8;
            int lw = (getWidth() - ecart * (items.length - 1)) / items.length;
            for (int i = 0; i < items.length; i++) {
                int x = i * (lw + ecart);
                g.setColor(Theme.NEIGE);
                g.fillRoundRect(x, 0, lw, getHeight(), 14, 14);
                g.setFont(Theme.titre(19f));
                g.setColor(Theme.NUIT);
                FontMetrics fm = g.getFontMetrics();
                g.drawString(items[i][0], x + (lw - fm.stringWidth(items[i][0])) / 2, 27);
                g.setFont(Theme.gras(10f));
                g.setColor(Theme.GRIS);
                fm = g.getFontMetrics();
                String l = items[i][1].toUpperCase();
                g.drawString(l, x + (lw - fm.stringWidth(l)) / 2, 46);
            }
            g.dispose();
        }
    }

    /** Zone de résultat : titre, tuiles de bilan, détail, puis liste des étapes. */
    static final class PanneauResultat extends JPanel {
        private static final long serialVersionUID = 1L;
        private final JLabel titre = Theme.label(" ", Theme.titre(17f), Theme.NUIT);
        private final Tuiles tuiles = new Tuiles();
        private final JLabel detail = Theme.label(" ", Theme.texte(12.5f), Theme.GRIS);
        private final DefaultListModel<Troncon> modele = new DefaultListModel<>();
        private final JList<Troncon> liste = new JList<>(modele);
        private final JScrollPane defile;

        PanneauResultat() {
            super(new BorderLayout());
            setOpaque(false);
            setAlignmentX(0f);
            JPanel haut = new JPanel();
            haut.setOpaque(false);
            haut.setLayout(new BoxLayout(haut, BoxLayout.Y_AXIS));
            haut.add(titre);
            haut.add(espace(8));
            haut.add(tuiles);
            haut.add(espace(8));
            haut.add(detail);
            haut.add(espace(6));
            add(haut, BorderLayout.NORTH);
            liste.setCellRenderer(new CelluleTroncon(true));
            liste.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            liste.setFixedCellHeight(52);
            defile = defilement(liste);
            add(defile, BorderLayout.CENTER);
            vider();
        }

        void vider() {
            titre.setVisible(false);
            tuiles.set(new String[0][]);
            detail.setVisible(false);
            modele.clear();
            defile.setVisible(false);
        }

        /** Affiche un chemin : bilan en tuiles et étapes numérotées. */
        void afficher(String titreTexte, Itineraire it, String[][] bilan, String detailHtml) {
            titre.setText(titreTexte);
            titre.setForeground(Theme.NUIT);
            titre.setVisible(true);
            tuiles.set(bilan);
            detail.setText("<html><div style='width:262px'>" + detailHtml + "</div></html>");
            detail.setForeground(Theme.GRIS);
            detail.setVisible(true);
            modele.clear();
            for (Troncon t : it.etapes()) {
                modele.addElement(t);
            }
            defile.setVisible(!it.estVide());
            revalidate();
            repaint();
        }

        /** Affiche un message à la place d'un résultat. */
        void message(String titreTexte, String texteHtml, boolean alerte) {
            vider();
            titre.setText(titreTexte);
            titre.setForeground(alerte ? Theme.ALERTE : Theme.NUIT);
            titre.setVisible(true);
            detail.setText("<html><div style='width:250px'>" + texteHtml + "</div></html>");
            detail.setForeground(Theme.ENCRE);
            detail.setVisible(true);
            revalidate();
            repaint();
        }

        /** Action exécutée quand l'utilisateur sélectionne une étape. */
        void surSelection(Consumer<Troncon> action) {
            liste.addListSelectionListener(e -> {
                if (!e.getValueIsAdjusting() && liste.getSelectedValue() != null) {
                    action.accept(liste.getSelectedValue());
                }
            });
        }
    }

    /** @return « 1 bleue, 2 rouges » à partir d'une répartition par couleur */
    static String repartition(Map<Couleur, Integer> rep) {
        StringBuilder s = new StringBuilder();
        for (Map.Entry<Couleur, Integer> e : rep.entrySet()) {
            s.append(s.length() == 0 ? "" : ", ").append(e.getValue()).append(' ').append(e.getKey().libelle())
                    .append(e.getValue() > 1 ? "s" : "");
        }
        return s.toString();
    }
}
