package snowride.vue.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.QuadCurve2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

import javax.swing.JPanel;
import javax.swing.ToolTipManager;

import snowride.algo.Itineraire;
import snowride.controleur.SnowRide;
import snowride.model.Couleur;
import snowride.model.Domaine;
import snowride.model.Piste;
import snowride.model.Point;
import snowride.model.Troncon;
import snowride.model.TypeService;
import snowride.util.Formats;

/** Carte du domaine : dessin du graphe. */
final class CartePanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final Stroke TRAIT_PISTE = new BasicStroke(4.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke TRAIT_REMONTEE = new BasicStroke(2.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f,
            new float[] {9f, 6f}, 0f);
    private static final Stroke TRAIT_FERME = new BasicStroke(2.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f,
            new float[] {3f, 6f}, 0f);
    private static final Stroke TRAIT_SURLIGNE = new BasicStroke(13f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

    private final transient SnowRide app;
    private final transient Map<Point, Point2D.Double> positions = new HashMap<>();
    private final transient Map<Troncon, QuadCurve2D.Double> courbes = new LinkedHashMap<>();
    private transient Itineraire surligne;
    private transient Set<Point> pointsAlerte = Set.of();
    private transient Set<Troncon> tronconsAlerte = Set.of();
    private transient Set<Point> zone;
    private transient Point depart;
    private transient Point arrivee;
    private transient BufferedImage relief;
    private transient int reliefW = -1;
    private transient int reliefH = -1;
    private transient Domaine reliefDomaine;
    private transient Point survolPoint;
    private transient Troncon survolTroncon;
    private transient BiConsumer<Point, MouseEvent> clicPoint = (p, e) -> { };
    private transient BiConsumer<Troncon, MouseEvent> clicTroncon = (t, e) -> { };

    CartePanel(SnowRide app) {
        this.app = app;
        setBackground(Theme.NEIGE);
        ToolTipManager.sharedInstance().registerComponent(this);
        ToolTipManager.sharedInstance().setInitialDelay(250);
        MouseAdapter souris = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                Point p = pointSous(e.getX(), e.getY());
                Troncon t = p == null ? tronconSous(e.getX(), e.getY()) : null;
                if (p != survolPoint || t != survolTroncon) {
                    survolPoint = p;
                    survolTroncon = t;
                    setCursor(Cursor.getPredefinedCursor(p != null || t != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
                    repaint();
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                survolPoint = null;
                survolTroncon = null;
                repaint();
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                Point p = pointSous(e.getX(), e.getY());
                if (p != null) {
                    clicPoint.accept(p, e);
                    return;
                }
                Troncon t = tronconSous(e.getX(), e.getY());
                if (t != null) {
                    clicTroncon.accept(t, e);
                }
            }
        };
        addMouseListener(souris);
        addMouseMotionListener(souris);
    }

    void surClicPoint(BiConsumer<Point, MouseEvent> action) {
        clicPoint = action;
    }

    void surClicTroncon(BiConsumer<Troncon, MouseEvent> action) {
        clicTroncon = action;
    }

    /** Met un chemin en évidence (ou aucun si null). */
    void setSurligne(Itineraire it) {
        surligne = it;
        repaint();
    }

    /** Signale en rouge des points et des tronçons (conséquences d'une fermeture). */
    void setAlertes(Set<Point> points, Set<Troncon> troncons) {
        pointsAlerte = points == null ? Set.of() : points;
        tronconsAlerte = troncons == null ? Set.of() : troncons;
        repaint();
    }

    /** Grise les points hors de la zone donnée (null : aucun grisé). */
    void setZone(Set<Point> zone) {
        this.zone = zone;
        repaint();
    }

    void setExtremites(Point depart, Point arrivee) {
        this.depart = depart;
        this.arrivee = arrivee;
        repaint();
    }

    void effacerMarques() {
        surligne = null;
        pointsAlerte = Set.of();
        tronconsAlerte = Set.of();
        zone = null;
        repaint();
    }

    /** Recalcule la position à l'écran des points et la courbe de chaque tronçon. */
    private void calculer() {
        positions.clear();
        courbes.clear();
        Domaine d = app.domaine();
        if (d == null || d.points().isEmpty()) {
            return;
        }
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (Point p : d.points()) {
            minX = Math.min(minX, p.x());
            maxX = Math.max(maxX, p.x());
            minY = Math.min(minY, p.y());
            maxY = Math.max(maxY, p.y());
        }
        double mg = 90, md = 90, mh = 110, mb = 80;
        double lx = Math.max(1, maxX - minX), ly = Math.max(1, maxY - minY);
        double echelle = Math.min((getWidth() - mg - md) / lx, (getHeight() - mh - mb) / ly);
        echelle = Math.max(echelle, 0.05);
        double ox = mg + (getWidth() - mg - md - lx * echelle) / 2;
        double oy = mh + (getHeight() - mh - mb - ly * echelle) / 2;
        for (Point p : d.points()) {
            positions.put(p, new Point2D.Double(ox + (p.x() - minX) * echelle, oy + (p.y() - minY) * echelle));
        }
        Map<String, Integer> rangs = new HashMap<>();
        for (Troncon t : d.troncons()) {
            Point2D.Double a = positions.get(t.depart());
            Point2D.Double b = positions.get(t.arrivee());
            int rang = rangs.merge(t.depart().id() + ">" + t.arrivee().id(), 1, Integer::sum) - 1;
            double dx = b.x - a.x, dy = b.y - a.y;
            double len = Math.max(1, Math.hypot(dx, dy));
            double bombe = 2 * (11 + 13 * rang); // le point de contrôle est deux fois plus loin que la flèche de la courbe
            double cx = (a.x + b.x) / 2 + dy / len * bombe;
            double cy = (a.y + b.y) / 2 - dx / len * bombe;
            courbes.put(t, new QuadCurve2D.Double(a.x, a.y, cx, cy, b.x, b.y));
        }
    }

    private static Point2D.Double surCourbe(QuadCurve2D.Double c, double t) {
        double u = 1 - t;
        return new Point2D.Double(u * u * c.x1 + 2 * u * t * c.ctrlx + t * t * c.x2,
                u * u * c.y1 + 2 * u * t * c.ctrly + t * t * c.y2);
    }

    private static Point2D.Double tangente(QuadCurve2D.Double c, double t) {
        double u = 1 - t;
        double x = 2 * u * (c.ctrlx - c.x1) + 2 * t * (c.x2 - c.ctrlx);
        double y = 2 * u * (c.ctrly - c.y1) + 2 * t * (c.y2 - c.ctrly);
        double n = Math.max(1e-6, Math.hypot(x, y));
        return new Point2D.Double(x / n, y / n);
    }

    private Point pointSous(int x, int y) {
        for (Map.Entry<Point, Point2D.Double> e : positions.entrySet()) {
            if (e.getValue().distance(x, y) <= 15) {
                return e.getKey();
            }
        }
        return null;
    }

    private Troncon tronconSous(int x, int y) {
        Troncon meilleur = null;
        double dMin = 9;
        for (Map.Entry<Troncon, QuadCurve2D.Double> e : courbes.entrySet()) {
            for (int i = 1; i < 30; i++) {
                double dist = surCourbe(e.getValue(), i / 30.0).distance(x, y);
                if (dist < dMin) {
                    dMin = dist;
                    meilleur = e.getKey();
                }
            }
        }
        return meilleur;
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        Point p = pointSous(e.getX(), e.getY());
        if (p != null) {
            StringBuilder s = new StringBuilder("<html><b>" + p.nom() + "</b> &nbsp;" + p.altitude() + " m<br>" + p.nature().libelle());
            if (p.aUneBorne()) {
                s.append(" · borne");
            }
            for (TypeService ts : p.services()) {
                s.append("<br>").append(ts.libelle()).append(p.serviceOuvert(ts) ? "" : " <b>(fermé)</b>");
            }
            return s.append("</html>").toString();
        }
        Troncon t = tronconSous(e.getX(), e.getY());
        if (t != null) {
            String type = t instanceof Piste pi ? "Piste " + pi.couleur().libelle() : t.categorie();
            return "<html><b>" + t.nom() + "</b> &nbsp;" + type + "<br>" + t.depart().nom() + " → " + t.arrivee().nom()
                    + "<br>" + Formats.distance(t.longueur()) + " · " + Formats.duree(t.duree())
                    + (t.estOuvert() ? "" : "<br><b>Fermé</b>" + (t.motif().isEmpty() ? "" : " : " + t.motif())) + "</html>";
        }
        return null;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0.create();
        Theme.lisser(g);
        int w = getWidth();
        int h = getHeight();
        g.setPaint(new GradientPaint(0, 0, new Color(0xFBFDFE), 0, h, new Color(0xE6EEF5)));
        g.fillRect(0, 0, w, h);

        Domaine d = app.domaine();
        if (d == null) {
            g.setFont(Theme.titre(22f));
            g.setColor(Theme.GRIS);
            g.drawString("Aucun domaine chargé", 40, 70);
            g.dispose();
            return;
        }
        calculer();
        dessinerRelief(g, d, w, h);

        Set<Troncon> enEvidence = new HashSet<>();
        if (surligne != null) {
            enEvidence.addAll(surligne.etapes());
            g.setStroke(TRAIT_SURLIGNE);
            g.setColor(Theme.alpha(Theme.ORANGE, 95));
            for (Troncon t : enEvidence) {
                g.draw(courbes.get(t));
            }
        }
        g.setStroke(TRAIT_SURLIGNE);
        g.setColor(Theme.alpha(Theme.ALERTE, 70));
        for (Troncon t : tronconsAlerte) {
            if (courbes.containsKey(t)) {
                g.draw(courbes.get(t));
            }
        }

        // tronçons fermés d'abord, puis remontées, puis pistes
        for (int passe = 0; passe < 3; passe++) {
            for (Map.Entry<Troncon, QuadCurve2D.Double> e : courbes.entrySet()) {
                Troncon t = e.getKey();
                int rang = !t.estOuvert() ? 0 : t.estPiste() ? 2 : 1;
                if (rang == passe) {
                    dessinerTroncon(g, t, e.getValue(), surligne != null && !enEvidence.contains(t));
                }
            }
        }
        if (surligne != null) {
            dessinerNumeros(g);
        }
        for (Point p : d.points()) {
            dessinerPoint(g, p);
        }
        dessinerTitre(g, d);
        dessinerLegende(g, h);
        g.dispose();
    }

    /** Pas (en pixels) de la grille d'altitude du fond. */
    private static final int PAS_RELIEF = 2;
    /** Équidistance des courbes de niveau, en mètres. */
    private static final int EQUIDISTANCE = 100;

    /** Fond en relief : l'altitude est interpolée entre les points du domaine (pondération inverse à la distance), le fond fonce avec l'altitude, un ombrage venu du nord-ouest marque les pentes et des courbes de niveau sont tracées tous les 100 m. */
    private void dessinerRelief(Graphics2D g, Domaine d, int w, int h) {
        if (relief == null || reliefW != w || reliefH != h || reliefDomaine != d) {
            relief = calculerRelief(w, h);
            reliefW = w;
            reliefH = h;
            reliefDomaine = d;
        }
        if (relief != null) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(relief, 0, 0, relief.getWidth() * PAS_RELIEF, relief.getHeight() * PAS_RELIEF, null);
            g2.dispose();
        }
    }

    private BufferedImage calculerRelief(int w, int h) {
        int n = positions.size();
        if (w <= 0 || h <= 0 || n == 0) {
            return null;
        }
        double[] px = new double[n];
        double[] py = new double[n];
        double[] pz = new double[n];
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        int k = 0;
        for (Map.Entry<Point, Point2D.Double> e : positions.entrySet()) {
            px[k] = e.getValue().x;
            py[k] = e.getValue().y;
            pz[k] = e.getKey().altitude();
            min = Math.min(min, pz[k]);
            max = Math.max(max, pz[k]);
            k++;
        }
        double etendue = Math.max(1, max - min);
        int gw = w / PAS_RELIEF + 2;
        int gh = h / PAS_RELIEF + 2;
        double[] z = new double[gw * gh];
        for (int j = 0; j < gh; j++) {
            for (int i = 0; i < gw; i++) {
                double x = i * PAS_RELIEF;
                double y = j * PAS_RELIEF;
                double somme = 0;
                double poids = 0;
                for (int q = 0; q < n; q++) {
                    double dx = x - px[q];
                    double dy = y - py[q];
                    double d2 = dx * dx + dy * dy + 400;
                    double wq = 1 / (d2 * Math.sqrt(d2));
                    somme += wq * pz[q];
                    poids += wq;
                }
                z[j * gw + i] = somme / poids;
            }
        }
        // lumière venant du nord-ouest (haut gauche), un peu rasante
        double lx = -1;
        double ly = -1;
        double lz = 1.2;
        double ln = Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx /= ln;
        ly /= ln;
        lz /= ln;
        double exageration = 2.5 * 1000 / etendue;
        BufferedImage img = new BufferedImage(gw, gh, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < gh; j++) {
            for (int i = 0; i < gw; i++) {
                double zc = z[j * gw + i];
                double t = (zc - min) / etendue;
                t = Math.max(0, Math.min(1, t));
                // bas : blanc bleuté ; haut : bleu ardoise
                double r = 0xF6 + (0x8C - 0xF6) * t;
                double v = 0xF9 + (0xA6 - 0xF9) * t;
                double b = 0xFC + (0xBF - 0xFC) * t;
                double zg = z[j * gw + Math.max(0, i - 1)];
                double zd = z[j * gw + Math.min(gw - 1, i + 1)];
                double zh = z[Math.max(0, j - 1) * gw + i];
                double zb = z[Math.min(gh - 1, j + 1) * gw + i];
                double nx = -(zd - zg) / (2.0 * PAS_RELIEF) * exageration / 1000;
                double ny = -(zb - zh) / (2.0 * PAS_RELIEF) * exageration / 1000;
                double nn = Math.sqrt(nx * nx + ny * ny + 1);
                double eclairage = (nx * lx + ny * ly + lz) / nn - lz;
                double f = 1 + 0.9 * eclairage;
                r *= f;
                v *= f;
                b *= f;
                // courbes de niveau : changement de tranche avec un voisin
                int tranche = (int) Math.floor(zc / EQUIDISTANCE);
                if (tranche != (int) Math.floor(zd / EQUIDISTANCE) || tranche != (int) Math.floor(zb / EQUIDISTANCE)) {
                    boolean maitresse = Math.floorMod(Math.max(tranche, (int) Math.floor(Math.max(zd, zb) / EQUIDISTANCE)), 5) == 0;
                    double c = maitresse ? 0.80 : 0.90;
                    r *= c;
                    v *= c;
                    b *= c;
                }
                int ri = (int) Math.max(0, Math.min(255, r));
                int vi = (int) Math.max(0, Math.min(255, v));
                int bi = (int) Math.max(0, Math.min(255, b));
                img.setRGB(i, j, (ri << 16) | (vi << 8) | bi);
            }
        }
        return img;
    }

    private void dessinerTroncon(Graphics2D g, Troncon t, QuadCurve2D.Double c, boolean estompe) {
        boolean survol = t == survolTroncon;
        Color couleur = t instanceof Piste p ? Theme.couleur(p.couleur()) : Theme.REMONTEE;
        if (!t.estOuvert()) {
            g.setStroke(TRAIT_FERME);
            g.setColor(Theme.alpha(couleur, 120));
            g.draw(c);
            Point2D.Double m = surCourbe(c, 0.5);
            g.setColor(Theme.BLANC);
            g.fill(new Ellipse2D.Double(m.x - 8, m.y - 8, 16, 16));
            g.setColor(Theme.ALERTE);
            g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Ellipse2D.Double(m.x - 8, m.y - 8, 16, 16));
            g.drawLine((int) m.x - 3, (int) m.y - 3, (int) m.x + 3, (int) m.y + 3);
            g.drawLine((int) m.x - 3, (int) m.y + 3, (int) m.x + 3, (int) m.y - 3);
            return;
        }
        if (estompe) {
            couleur = Theme.alpha(couleur, 70);
        }
        if (survol) {
            g.setStroke(new BasicStroke(10f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(Theme.alpha(couleur, 60));
            g.draw(c);
        }
        g.setStroke(t.estPiste() ? TRAIT_PISTE : TRAIT_REMONTEE);
        g.setColor(couleur);
        g.draw(c);
        // flèche du sens de parcours
        Point2D.Double m = surCourbe(c, 0.56);
        Point2D.Double v = tangente(c, 0.56);
        double s = t.estPiste() ? 7.5 : 6.5;
        Path2D.Double f = new Path2D.Double();
        f.moveTo(m.x + v.x * s, m.y + v.y * s);
        f.lineTo(m.x - v.x * s - v.y * s * 0.8, m.y - v.y * s + v.x * s * 0.8);
        f.lineTo(m.x - v.x * s + v.y * s * 0.8, m.y - v.y * s - v.x * s * 0.8);
        f.closePath();
        g.setStroke(new BasicStroke(2f));
        g.setColor(Theme.BLANC);
        g.draw(f);
        g.setColor(estompe ? couleur : t.estPiste() ? couleur.darker() : Theme.ENCRE);
        g.fill(f);
    }

    /** Numérote les étapes du chemin mis en évidence. */
    private void dessinerNumeros(Graphics2D g) {
        Map<Troncon, String> numeros = new LinkedHashMap<>();
        int i = 1;
        for (Troncon t : surligne.etapes()) {
            numeros.merge(t, String.valueOf(i), (a, b) -> a.length() > 6 ? a : a + "·" + b);
            i++;
        }
        g.setFont(Theme.gras(11f));
        FontMetrics fm = g.getFontMetrics();
        for (Map.Entry<Troncon, String> e : numeros.entrySet()) {
            Point2D.Double m = surCourbe(courbes.get(e.getKey()), 0.40);
            int lw = Math.max(18, fm.stringWidth(e.getValue()) + 10);
            g.setColor(Theme.ORANGE);
            g.fillRoundRect((int) m.x - lw / 2, (int) m.y - 9, lw, 18, 18, 18);
            g.setColor(Theme.BLANC);
            g.drawString(e.getValue(), (int) m.x - fm.stringWidth(e.getValue()) / 2, (int) m.y + 4);
        }
    }

    private void dessinerPoint(Graphics2D g, Point p) {
        Point2D.Double c = positions.get(p);
        boolean horsZone = zone != null && !zone.contains(p);
        if (pointsAlerte.contains(p)) {
            g.setColor(Theme.alpha(Theme.ALERTE, 55));
            g.fill(new Ellipse2D.Double(c.x - 24, c.y - 24, 48, 48));
            g.setColor(Theme.ALERTE);
            g.setStroke(new BasicStroke(2f));
            g.draw(new Ellipse2D.Double(c.x - 24, c.y - 24, 48, 48));
        }
        if (p == app.borne()) {
            g.setColor(Theme.alpha(Theme.GLACIER, 50));
            g.fill(new Ellipse2D.Double(c.x - 19, c.y - 19, 38, 38));
        }
        double r = p.estEntree() ? 10.5 : 8.5;
        if (p == survolPoint) {
            r += 2;
        }
        Color bord = horsZone ? Theme.LIGNE : Theme.NUIT;
        g.setColor(p.estEntree() ? bord : Theme.BLANC);
        g.fill(new Ellipse2D.Double(c.x - r, c.y - r, 2 * r, 2 * r));
        g.setStroke(new BasicStroke(2.6f));
        g.setColor(bord);
        g.draw(new Ellipse2D.Double(c.x - r, c.y - r, 2 * r, 2 * r));
        if (p.estEntree()) {
            g.setColor(Theme.BLANC);
            g.fill(new Ellipse2D.Double(c.x - 3.5, c.y - 3.5, 7, 7));
        }

        if (p == depart || p == arrivee) {
            Color col = p == depart ? Theme.OK : Theme.ORANGE;
            g.setStroke(new BasicStroke(3f));
            g.setColor(col);
            g.draw(new Ellipse2D.Double(c.x - r - 5, c.y - r - 5, 2 * r + 10, 2 * r + 10));
            String lettre = p == depart && p == arrivee ? "A=B" : p == depart ? "A" : "B";
            g.setFont(Theme.gras(11.5f));
            FontMetrics fm = g.getFontMetrics();
            int lw = fm.stringWidth(lettre) + 12;
            int bx = (int) (c.x - r - 6 - lw);
            int by = (int) (c.y - r - 18);
            g.fillRoundRect(bx, by, lw, 18, 18, 18);
            g.setColor(Theme.BLANC);
            g.drawString(lettre, bx + 6, by + 13);
        }

        g.setFont(Theme.gras(12.5f));
        FontMetrics fm = g.getFontMetrics();
        int tx = (int) (c.x - fm.stringWidth(p.nom()) / 2.0);
        int ty = (int) (c.y + r + 17);
        Theme.texteHalo(g, p.nom(), tx, ty, horsZone ? Theme.GRIS : Theme.ENCRE, Theme.alpha(Theme.BLANC, 215));
        g.setFont(Theme.texte(10.8f));
        fm = g.getFontMetrics();
        String alt = p.altitude() + " m" + (p == app.borne() ? "  ·  vous êtes ici" : "");
        Theme.texteHalo(g, alt, (int) (c.x - fm.stringWidth(alt) / 2.0), ty + 13,
                p == app.borne() ? Theme.GLACIER_FONCE : Theme.GRIS, Theme.alpha(Theme.BLANC, 215));
    }

    private void dessinerTitre(Graphics2D g, Domaine d) {
        g.setFont(Theme.titre(27f));
        g.setColor(Theme.NUIT);
        g.drawString(d.nom(), 30, 46);
        long fermes = d.troncons().stream().filter(t -> !t.estOuvert()).count();
        String sous = Formats.pluriel(d.pistes().size(), "piste") + "  ·  " + Formats.pluriel(d.remontees().size(), "remontée")
                + "  ·  " + (fermes == 0 ? "tout est ouvert" : Formats.pluriel((int) fermes, "fermeture"));
        g.setFont(Theme.texte(13.5f));
        g.setColor(fermes == 0 ? Theme.GRIS : Theme.ALERTE);
        g.drawString(sous, 31, 68);
        if (fermes > 0) {
            dessinerFermetures(g, d);
        }
    }

    /** Encart listant les tronçons fermés et le motif de chaque fermeture, visible de tous. */
    private void dessinerFermetures(Graphics2D g, Domaine d) {
        final int max = 5;
        java.util.List<String> lignes = new java.util.ArrayList<>();
        for (Troncon t : d.troncons()) {
            if (!t.estOuvert()) {
                String type = t instanceof Piste p ? "piste " + p.couleur().libelle() : t.categorie().toLowerCase();
                lignes.add(t.nom() + " (" + type + ") : " + (t.motif().isEmpty() ? "motif non précisé" : t.motif()));
            }
        }
        int reste = lignes.size() - max;
        if (reste > 0) {
            lignes = new java.util.ArrayList<>(lignes.subList(0, max));
            lignes.add("+ " + reste + " de plus");
        }
        g.setFont(Theme.texte(12.5f));
        FontMetrics fm = g.getFontMetrics();
        int larg = 0;
        for (String l : lignes) {
            larg = Math.max(larg, fm.stringWidth(l));
        }
        larg = Math.min(larg + 34, Math.max(200, getWidth() - 60));
        int x = 30;
        int y = 82;
        int haut = 30 + lignes.size() * 18;
        g.setColor(Theme.alpha(Theme.BLANC, 225));
        g.fillRoundRect(x, y, larg, haut, 14, 14);
        g.setColor(Theme.alpha(Theme.ALERTE, 150));
        g.setStroke(new BasicStroke(1.4f));
        g.drawRoundRect(x, y, larg, haut, 14, 14);
        g.setFont(Theme.gras(12.5f));
        g.setColor(Theme.ALERTE);
        g.drawString("Fermetures en cours", x + 12, y + 19);
        g.setFont(Theme.texte(12.5f));
        g.setColor(Theme.ENCRE);
        int ly = y + 38;
        for (String l : lignes) {
            String s = l;
            while (s.length() > 1 && fm.stringWidth(s) > larg - 24) {
                s = s.substring(0, s.length() - 2) + "…";
            }
            g.drawString(s, x + 12, ly);
            ly += 18;
        }
    }

    private void dessinerLegende(Graphics2D g, int h) {
        int x = 30;
        int y = h - 30;
        g.setFont(Theme.texte(12f));
        FontMetrics fm = g.getFontMetrics();
        for (Couleur c : Couleur.values()) {
            g.setStroke(TRAIT_PISTE);
            g.setColor(Theme.couleur(c));
            g.drawLine(x, y, x + 22, y);
            g.setColor(Theme.GRIS);
            String s = "Piste " + c.libelle();
            g.drawString(s, x + 30, y + 4);
            x += 30 + fm.stringWidth(s) + 22;
        }
        g.setStroke(TRAIT_REMONTEE);
        g.setColor(Theme.REMONTEE);
        g.drawLine(x, y, x + 26, y);
        g.setColor(Theme.GRIS);
        g.drawString("Remontée", x + 34, y + 4);
        x += 34 + fm.stringWidth("Remontée") + 22;
        g.setStroke(TRAIT_FERME);
        g.setColor(Theme.ALERTE);
        g.drawLine(x, y, x + 26, y);
        g.setColor(Theme.GRIS);
        g.drawString("Fermé", x + 34, y + 4);
    }
}
