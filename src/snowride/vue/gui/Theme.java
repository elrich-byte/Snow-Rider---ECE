package snowride.vue.gui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JToggleButton;
import javax.swing.UIManager;

import snowride.model.Couleur;

/**
 * Charte graphique de l'interface : couleurs, polices et composants de base.
 * <p>
 * Palette « alpine » : un bleu nuit pour la navigation, un fond neige très clair pour le
 * contenu et un bleu glacier pour les actions. Les pistes gardent leurs couleurs réelles
 * (verte, bleue, rouge, noire), ce qui rend la carte lisible sans légende. L'orange est
 * réservé à la mise en évidence d'un itinéraire, le rouge aux alertes.
 * Polices : Bahnschrift (proche de la signalétique de montagne) pour les titres et les
 * chiffres, Segoe UI pour le texte ; à défaut, la police sans empattement du système.
 */
final class Theme {
    static final Color NUIT = new Color(0x0B2239);
    static final Color NUIT_CLAIR = new Color(0x163653);
    static final Color NUIT_TEXTE = new Color(0xA9BDD1);
    static final Color GLACIER = new Color(0x2F9BE8);
    static final Color GLACIER_FONCE = new Color(0x1C7FC9);
    static final Color NEIGE = new Color(0xF3F6F9);
    static final Color BLANC = Color.WHITE;
    static final Color ENCRE = new Color(0x18242F);
    static final Color GRIS = new Color(0x64778A);
    static final Color LIGNE = new Color(0xDCE3EA);
    static final Color ORANGE = new Color(0xFF7A1A);
    static final Color ALERTE = new Color(0xD64545);
    static final Color OK = new Color(0x2EAD5B);
    static final Color REMONTEE = new Color(0x6F7D8C);

    private static final String POLICE_TITRE;
    private static final String POLICE_TEXTE;

    static {
        Set<String> dispo = new HashSet<>(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        POLICE_TITRE = dispo.contains("Bahnschrift") ? "Bahnschrift" : dispo.contains("Segoe UI") ? "Segoe UI" : Font.SANS_SERIF;
        POLICE_TEXTE = dispo.contains("Segoe UI") ? "Segoe UI" : Font.SANS_SERIF;
    }

    private Theme() {
    }

    static Font titre(float taille) {
        return new Font(POLICE_TITRE, POLICE_TITRE.equals("Bahnschrift") ? Font.PLAIN : Font.BOLD, 1).deriveFont(taille);
    }

    static Font texte(float taille) {
        return new Font(POLICE_TEXTE, Font.PLAIN, 1).deriveFont(taille);
    }

    static Font gras(float taille) {
        return new Font(POLICE_TEXTE, Font.BOLD, 1).deriveFont(taille);
    }

    /** @return la couleur d'affichage d'une piste */
    static Color couleur(Couleur c) {
        return switch (c) {
            case VERTE -> new Color(0x2EAD5B);
            case BLEUE -> new Color(0x2B7FD9);
            case ROUGE -> new Color(0xE0433C);
            case NOIRE -> new Color(0x20262D);
        };
    }

    static Color alpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), a);
    }

    static void lisser(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    /** Applique l'apparence du système puis les polices et couleurs de la charte. */
    static void installer() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            // l'apparence par défaut de Java convient aussi
        }
        Font f = texte(13.5f);
        for (String cle : new String[] {"Label", "Button", "ComboBox", "CheckBox", "List", "TextField", "PasswordField",
                "Spinner", "OptionPane.message", "OptionPane.button", "MenuItem", "PopupMenu", "ToolTip", "Slider",
                "TextArea", "RadioButton", "FormattedTextField"}) {
            UIManager.put(cle + (cle.contains(".") ? "Font" : ".font"), f);
        }
        UIManager.put("ToolTip.background", NUIT);
        UIManager.put("ToolTip.foreground", BLANC);
        UIManager.put("ToolTip.border", BorderFactory.createEmptyBorder(6, 9, 6, 9));
        UIManager.put("OptionPane.background", BLANC);
        UIManager.put("Panel.background", BLANC);
        UIManager.put("OptionPane.messageForeground", ENCRE);
    }

    static JLabel label(String texte, Font police, Color couleur) {
        // Quelques pixels de marge : sans eux, Swing tronque parfois la dernière lettre.
        JLabel l = new JLabel(texte) {
            private static final long serialVersionUID = 1L;

            @Override
            public Dimension getPreferredSize() {
                Dimension d = super.getPreferredSize();
                return new Dimension(d.width + 8, d.height);
            }

            @Override
            public Dimension getMaximumSize() {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        l.setFont(police);
        l.setForeground(couleur);
        l.setAlignmentX(0f);
        return l;
    }

    /** Petit intitulé en capitales au-dessus d'un champ. */
    static JLabel intitule(String texte) {
        JLabel l = label(texte.toUpperCase(), gras(10.5f), GRIS);
        l.setBorder(BorderFactory.createEmptyBorder(0, 1, 4, 0));
        return l;
    }

    /** Bouton à coins arrondis. Primaire : plein, bleu glacier. Secondaire : contour. */
    static final class Bouton extends JButton {
        private static final long serialVersionUID = 1L;
        private final boolean primaire;
        private Color fond = GLACIER;

        Bouton(String texte, boolean primaire) {
            super(texte);
            this.primaire = primaire;
            setFont(gras(13.5f));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setForeground(primaire ? BLANC : ENCRE);
            setBorder(BorderFactory.createEmptyBorder(9, 16, 9, 16));
            setAlignmentX(0f);
        }

        /** Change la couleur de fond d'un bouton primaire (par exemple rouge pour « Fermer »). */
        void setFond(Color c) {
            fond = c;
            repaint();
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            lisser(g);
            int w = getWidth();
            int h = getHeight();
            boolean survol = getModel().isRollover() && isEnabled();
            boolean presse = getModel().isPressed();
            if (primaire) {
                Color c = !isEnabled() ? LIGNE : presse ? fond.darker() : survol ? melange(fond, Color.BLACK, 0.12) : fond;
                g.setColor(c);
                g.fillRoundRect(0, 0, w, h, 12, 12);
            } else {
                g.setColor(presse ? LIGNE : survol ? NEIGE : BLANC);
                g.fillRoundRect(0, 0, w - 1, h - 1, 12, 12);
                g.setColor(survol ? GRIS : LIGNE);
                g.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);
            }
            g.setFont(getFont());
            FontMetrics fm = g.getFontMetrics();
            g.setColor(!isEnabled() ? GRIS : getForeground());
            String t = getText();
            g.drawString(t, (w - fm.stringWidth(t)) / 2, (h + fm.getAscent() - fm.getDescent()) / 2);
            g.dispose();
        }
    }

    /** Entrée du menu latéral : texte clair sur fond nuit, pastille quand elle est sélectionnée. */
    static final class Onglet extends JToggleButton {
        private static final long serialVersionUID = 1L;

        Onglet(String texte) {
            super(texte);
            setFont(texte(14.5f));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 12));
            setAlignmentX(0f);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            lisser(g);
            int w = getWidth();
            int h = getHeight();
            if (isSelected()) {
                g.setColor(NUIT_CLAIR);
                g.fillRoundRect(0, 0, w, h, 12, 12);
                g.setColor(GLACIER);
                g.fillRoundRect(0, 9, 4, h - 18, 4, 4);
            } else if (getModel().isRollover()) {
                g.setColor(alpha(NUIT_CLAIR, 140));
                g.fillRoundRect(0, 0, w, h, 12, 12);
            }
            g.setFont(isSelected() ? gras(14.5f) : getFont());
            g.setColor(isSelected() ? BLANC : NUIT_TEXTE);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(getText(), 16, (h + fm.getAscent() - fm.getDescent()) / 2);
            g.dispose();
        }
    }

    static Color melange(Color a, Color b, double t) {
        return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    /** Dessine un texte entouré d'un halo, pour rester lisible sur la carte. */
    static void texteHalo(Graphics g, String s, int x, int y, Color couleur, Color halo) {
        g.setColor(halo);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (dx * dx + dy * dy <= 5 && (dx != 0 || dy != 0)) {
                    g.drawString(s, x + dx, y + dy);
                }
            }
        }
        g.setColor(couleur);
        g.drawString(s, x, y);
    }
}
