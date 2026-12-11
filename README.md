# SnowRide

Gestion d'un domaine skiable modélisé par un graphe orienté. Projet ING2, théorie des graphes, Java.

## Lancer

Java 17 ou plus récent suffit ; aucune bibliothèque externe.

| Action | Windows | Ligne de commande (depuis ce dossier) |
|---|---|---|
| Compiler | `compiler.bat` | `javac -encoding UTF-8 -d out -sourcepath src src/snowride/Main.java src/snowride/tests/Tests.java src/snowride/vue/gui/CaptureEcran.java src/snowride/experimentation/ExperienceCapacite.java` |
| Interface graphique | `lancer.bat` | `java -cp out snowride.Main` |
| Interface console | `lancer-console.bat` | `java -cp out snowride.Main --console` |
| Tests automatiques | `tester.bat` | `java -cp out snowride.tests.Tests` |
| Captures d'écran | | `java -cp out snowride.vue.gui.CaptureEcran captures` |
| Expérience sur la capacité des remontées | | `java -cp out snowride.experimentation.ExperienceCapacite data/domaines/trois-combes.txt 6000 R3=1600 R5=2400/4` |

Compte gestionnaire de démonstration : `admin` / `snow2026` (fichier `data/gestionnaires.txt`).

## Organisation du code (MVC)

| Package | Rôle |
|---|---|
| `snowride.model` | Modèle : `Domaine` (graphe en listes d'adjacence), `Point` (sommet), `Troncon` (arc) et ses deux sous-classes `Piste` et `Remontee` |
| `snowride.algo` | Algorithmes : `PlusCourtChemin` (Dijkstra), `Accessibilite` (parcours en largeur), `ParcoursGlisse` (heuristique gloutonne), `Preferences`, `Itineraire` |
| `snowride.io` | Fichiers : `ChargeurDomaine` (lecture et validation), `EtatDomaine` (sauvegarde des fermetures), `Comptes` |
| `snowride.controleur` | Contrôleur : `SnowRide`, seul point d'accès des vues au modèle |
| `snowride.vue.console` | Vue console |
| `snowride.vue.gui` | Vue graphique (Swing), extension du projet |
| `snowride.tests` | Tests automatiques, sans bibliothèque externe |
| `snowride.experimentation` | Prototype du livrable 3 : capacité des remontées et goulots d'étranglement |

Les deux vues utilisent le même contrôleur et les mêmes classes métier : on change d'interface sans toucher au reste.

## Algorithmes

| Besoin | Algorithme | Complexité |
|---|---|---|
| Itinéraire (rapide, court, moins de remontées, multicritère) | Dijkstra avec tas binaire | O((n + m) log n) |
| Itinéraire le plus facile | Dijkstra répété par niveau de piste croissant (4 au plus) | O((n + m) log n) |
| Accessibilité, conséquences d'une fermeture | Deux parcours en largeur depuis les entrées, sur le graphe et sur le graphe inverse | O(n + m) |
| Tronçons critiques | Une simulation de fermeture par tronçon | O(m (n + m)) |
| Parcours de glisse (limite en durée, distance, nombre ou longueur de descentes) | Heuristique gloutonne guidée par un Dijkstra de retour | O((n + m) log n + k·d²) |
| Service ouvert le plus proche | Dijkstra depuis la borne, puis minimum | O((n + m) log n) |
| Goulots d'étranglement : débit maximal et coupe minimale (prototype) | Edmonds-Karp | O(n m²) |
| Taux de charge estimé des remontées (prototype) | Un Dijkstra par point de départ | O(n (n + m) log n) |

n : nombre de points, m : nombre de tronçons, k : nombre d'étapes du parcours, d : degré sortant maximal.
Les sources et les justifications figurent dans la javadoc de chaque classe.

## Données

Les domaines sont dans `data/domaines/*.txt`. Le format est décrit dans la javadoc de
`snowride.io.ChargeurDomaine`. Une ligne `REMONTEE` peut se terminer par la capacité de la remontée
(skieurs par heure) ; sans elle, la valeur typique du type est utilisée. L'état des tronçons et des services est sauvegardé à côté, dans `nom.etat`.

- `trois-combes.txt` : domaine fictif de 11 points, 17 pistes et 8 remontées.
- `val-etoile.txt` : petit domaine où une seule remontée dessert le haut, pour les cas limites.
- `data/tests/invalide.txt` : fichier volontairement erroné, pour tester la validation.
