package snowride.model;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** Lieu du domaine où l'on peut choisir une direction : c'est un sommet du graphe. */
public final class Point {
    private final String id;
    private final String nom;
    private final int altitude;
    private final NaturePoint nature;
    private final double x;
    private final double y;
    private final Set<TypeService> services = EnumSet.noneOf(TypeService.class);
    private final Set<TypeService> servicesFermes = EnumSet.noneOf(TypeService.class);
    private boolean borne;

    public Point(String id, String nom, int altitude, NaturePoint nature, double x, double y) {
        this.id = id;
        this.nom = nom;
        this.altitude = altitude;
        this.nature = nature;
        this.x = x;
        this.y = y;
    }

    public String id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    public int altitude() {
        return altitude;
    }

    public NaturePoint nature() {
        return nature;
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    /** @return vrai si le point est une entrée du domaine */
    public boolean estEntree() {
        return nature == NaturePoint.ENTREE;
    }

    /** @return les services présents, en lecture seule */
    public Set<TypeService> services() {
        return Collections.unmodifiableSet(services);
    }

    /** Ajoute un service à ce point. */
    public void ajouterService(TypeService service) {
        services.add(service);
    }

    /** @return vrai si ce service est présent ici et ouvert */
    public boolean serviceOuvert(TypeService service) {
        return services.contains(service) && !servicesFermes.contains(service);
    }

    /** Ouvre ou ferme un service présent à ce point. */
    public void setServiceOuvert(TypeService service, boolean ouvert) {
        if (!services.contains(service)) {
            throw new IllegalArgumentException(service.libelle() + " : service absent de « " + nom + " »");
        }
        if (ouvert) {
            servicesFermes.remove(service);
        } else {
            servicesFermes.add(service);
        }
    }

    /** @return vrai si une borne de consultation est installée ici */
    public boolean aUneBorne() {
        return borne;
    }

    public void setBorne(boolean borne) {
        this.borne = borne;
    }

    @Override
    public String toString() {
        return nom;
    }
}
