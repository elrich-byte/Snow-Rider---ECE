package snowride.vue.gui;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.EnumMap;
import java.util.Map;

import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JSlider;

import snowride.algo.Critere;
import snowride.algo.Preferences;
import snowride.controleur.SnowRide;
import snowride.model.Couleur;
import snowride.model.TypeRemontee;

/** Réglage des critères et préférences de l'usager (UC5) : critère à optimiser, niveau de piste maximal, types de remontées acceptés et, pour le critère personnalisé, les trois poids de l'extension multicritère. */
final class PanneauPreferences extends JPanel {
    private static final long serialVersionUID = 1L;
    private final transient SnowRide app;
    private final JComboBox<Critere> critere = new JComboBox<>(Critere.values());
    private final JComboBox<Couleur> niveau = new JComboBox<>(Couleur.values());
    private final transient Map<TypeRemontee, JCheckBox> cases = new EnumMap<>(TypeRemontee.class);
    private final JSlider poidsDuree = curseur();
    private final JSlider poidsDifficulte = curseur();
    private final JSlider poidsRemontees = curseur();
    private final JPanel poids = new JPanel();
    private boolean synchro;

    PanneauPreferences(SnowRide app, boolean avecCritere) {
        this.app = app;
        setOpaque(false);
        setAlignmentX(0f);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));

        niveau.setRenderer(new DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
                String texte = v instanceof Couleur c ? "Jusqu'à la " + c.libelle() : "";
                return super.getListCellRendererComponent(l, texte, i, s, f);
            }
        });

        JPanel ligne = new JPanel(new GridLayout(1, avecCritere ? 2 : 1, 10, 0));
        ligne.setOpaque(false);
        ligne.setAlignmentX(0f);
        if (avecCritere) {
            ligne.add(champ("Je veux", critere));
        }
        ligne.add(champ("Pistes", niveau));
        ligne.setMaximumSize(new Dimension(Integer.MAX_VALUE, ligne.getPreferredSize().height));
        add(ligne);
        add(Composants.espace(10));

        add(Theme.intitule("Remontées acceptées"));
        JPanel grille = new JPanel(new GridLayout(0, 3, 4, 0));
        grille.setOpaque(false);
        grille.setAlignmentX(0f);
        for (TypeRemontee t : TypeRemontee.values()) {
            JCheckBox c = new JCheckBox(t.libelle(), true);
            c.setOpaque(false);
            c.setFont(Theme.texte(12.5f));
            c.setForeground(Theme.ENCRE);
            c.addActionListener(e -> ecrire());
            cases.put(t, c);
            grille.add(c);
        }
        grille.setMaximumSize(new Dimension(Integer.MAX_VALUE, grille.getPreferredSize().height));
        add(grille);

        poids.setOpaque(false);
        poids.setAlignmentX(0f);
        poids.setLayout(new GridLayout(3, 2, 8, 2));
        poids.add(Theme.label("Aller vite", Theme.texte(12.5f), Theme.ENCRE));
        poids.add(poidsDuree);
        poids.add(Theme.label("Éviter le difficile", Theme.texte(12.5f), Theme.ENCRE));
        poids.add(poidsDifficulte);
        poids.add(Theme.label("Éviter les remontées", Theme.texte(12.5f), Theme.ENCRE));
        poids.add(poidsRemontees);
        poids.setMaximumSize(new Dimension(Integer.MAX_VALUE, poids.getPreferredSize().height));
        if (avecCritere) {
            add(Composants.espace(6));
            add(poids);
        }

        critere.addActionListener(e -> ecrire());
        niveau.addActionListener(e -> ecrire());
        poidsDuree.addChangeListener(e -> ecrire());
        poidsDifficulte.addChangeListener(e -> ecrire());
        poidsRemontees.addChangeListener(e -> ecrire());
        lire();
    }

    private static JSlider curseur() {
        JSlider s = new JSlider(0, 10, 5);
        s.setOpaque(false);
        s.setMajorTickSpacing(5);
        s.setSnapToTicks(false);
        return s;
    }

    private static JPanel champ(String intitule, JComboBox<?> combo) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        JLabel l = Theme.intitule(intitule);
        combo.setAlignmentX(0f);
        p.add(l);
        p.add(combo);
        return p;
    }

    void lire() {
        synchro = true;
        Preferences p = app.preferences();
        critere.setSelectedItem(p.critere());
        niveau.setSelectedItem(p.couleurMax());
        for (Map.Entry<TypeRemontee, JCheckBox> e : cases.entrySet()) {
            e.getValue().setSelected(!p.remonteesRefusees().contains(e.getKey()));
        }
        poidsDuree.setValue(p.poidsDuree());
        poidsDifficulte.setValue(p.poidsDifficulte());
        poidsRemontees.setValue(p.poidsRemontees());
        poids.setVisible(p.critere() == Critere.PERSONNALISE);
        synchro = false;
    }

    private void ecrire() {
        if (synchro) {
            return;
        }
        Preferences p = app.preferences();
        p.setCritere((Critere) critere.getSelectedItem());
        p.setCouleurMax((Couleur) niveau.getSelectedItem());
        p.remonteesRefusees().clear();
        for (Map.Entry<TypeRemontee, JCheckBox> e : cases.entrySet()) {
            if (!e.getValue().isSelected()) {
                p.remonteesRefusees().add(e.getKey());
            }
        }
        int a = poidsDuree.getValue();
        int b = poidsDifficulte.getValue();
        int c = poidsRemontees.getValue();
        if (a + b + c == 0) {
            a = 1; // tous les curseurs à zéro : on garde la durée comme critère minimal
        }
        p.setPoids(a, b, c);
        boolean perso = p.critere() == Critere.PERSONNALISE;
        if (poids.isVisible() != perso) {
            poids.setVisible(perso);
            revalidate();
        }
    }
}
