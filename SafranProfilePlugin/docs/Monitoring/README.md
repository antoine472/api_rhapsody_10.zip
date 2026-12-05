# Package Monitoring : page Home, page Analysis Tables et boutons de la barre d'outils

Version du profil : [v2026-12-01](../../../SafranArchitectureProfile/v2026-12-01.txt).

Le package `Monitoring` du profil SafranArchitectureProfile contient la page **Home**, la page **Analysis Tables** et les tables (layouts et vues) qu'elles ouvrent. Ce document décrit :

- les deux boutons de la barre d'outils qui ouvrent ces pages ;
- les deux programmes qui rangent le package, refont la page Home et mettent les tables à jour.

---

## 1. Boutons de la barre d'outils

Trois boutons du plugin Safran ouvrent une page, quel que soit le diagramme affiché :

| Bouton | Icône | Action | Entrée du `.hep` |
|---|---|---|---|
| Return home | ![Home](../../../SafranArchitectureProfile/Icons/home16.png) | ouvre la page Home | `name50` |
| Open Analysis Tables | ![Analysis Tables](../../../SafranArchitectureProfile/Icons/AnalysisTables16.png) | ouvre la page Monitoring::Analysis Tables | `name55` |
| Open Tool Documentation | ![Tool Documentation](../../../SafranArchitectureProfile/Icons/ToolDocumentation16.png) | ouvre dans le navigateur l'adresse de la vignette « Tool Documentation » de la page Home | `name56` |

Adresse de la documentation (mise par `OrganizeMonitoring`, voir 2.1) : [Safran System Factory - Support Rhapsody Profile V2](https://safrangroup.sharepoint.com/sites/SAF_SafranSystemFactory/SitePages/Support%20Rhapsody%20Profile%20V2.aspx).

- La page Home et la page Analysis Tables sont retrouvées par leur GUID au moment du clic : les boutons marchent encore après un rechargement du profil.
- L'adresse de la documentation est lue dans l'hyperlien de la vignette « Tool Documentation » : si l'adresse de la vignette change, le bouton suit.
- Si la page ou l'hyperlien manque, le bouton écrit un message dans le log Rhapsody et ne fait rien d'autre.

L'icône de Return home est la maison des Fluent Emoji de Microsoft, style Flat (licence MIT : `SafranArchitectureProfile/Icons/LICENSE-fluentui-emoji.txt`).

Classes : `tools.OpenAnalysisTables`, `tools.OpenToolDocumentation` (enregistrées dans `main.SafranProfilePlugin`). Tests : `test.unittest.ToolbarButtonsTest`.

Les boutons apparaissent après reconstruction de `safran_app.jar` et redémarrage de Rhapsody.

---

## 2. Programmes de mise à jour du profil

Les deux programmes sont dans `SafranProfilePlugin/src/test/java/test/manual`. Ils travaillent par l'API Rhapsody et non en éditant le fichier `.sbsx` : chaque élément créé reçoit ainsi son identifiant du serveur RMM.

**Utilisation** (dans cet ordre) :

1. ouvrir le profil SafranArchitectureProfile dans Rhapsody, connecté au serveur ;
2. dans Eclipse, lancer `OrganizeMonitoring` avec **Run As > Java Application**, d'abord avec l'argument `DRY` (la console liste ce qui serait fait, sans rien modifier), puis sans argument. Les images de la page Home sont lues dans `Icons/Home/Grid`, à côté du fichier `.rpyx` du profil ouvert ; si ce dossier ne les contient pas (profil ouvert depuis le bac à sable RMM), donner en argument le chemin du dossier `SafranArchitectureProfile/Icons/Home/Grid` du clone GitHub, par exemple `DRY C:\GitHub\api_rhapsody_10.zip\SafranArchitectureProfile\Icons\Home\Grid`. Si une image manque, la page Home n'est pas modifiée ;
3. faire de même avec `UpdateAnalysisTables` ; les images de la page Analysis Tables sont lues dans `Icons/AnalysisTables` (même règle pour l'argument : chemin du dossier `SafranArchitectureProfile/Icons/AnalysisTables` du clone GitHub si le profil est ouvert depuis le bac à sable RMM) ;
4. enregistrer le profil.

Chaque programme :

- fait toutes ses modifications dans une seule transaction : un Ctrl+Z les annule ;
- peut être relancé sans risque : ce qui est déjà fait est sauté ;
- écrit `ATTENTION` dans la console pour tout élément qu'il laisse tel quel (élément introuvable, colonne inattendue).

### 2.1 OrganizeMonitoring : rangement, page Home et documentation

Rangement des tables posées à la racine de `Monitoring` :

| Dossier | Contenu |
|---|---|
| `OK/Diagram Indexes/A - Operational` à `D - Technical` | une table par type de diagramme du profil (22 types) |
| `OK/Analysis Tables Page` | les tables de la page Analysis Tables |
| `OK/Other Tables` | autres tables qui fonctionnent, sans vignette |
| `NOK` | tables sans layout ou fondées sur des termes de l'ancien profil, ancienne copie de la page Home |
| `TBD` | layout sans vue « Safran Architecture Model » |

Ce qui était déjà rangé à la main dans `OK`, `NOK` et `TBD` n'est pas déplacé.

Une table « fonctionne » quand, vérifié sans Rhapsody :

- son layout existe ;
- ses types d'éléments ou son motif de contexte n'utilisent que des termes du profil actuel ;
- tous ses getters Java compilent.

Le contenu réel des tables reste à contrôler dans Rhapsody.

Page Home : une matrice **Viewpoints × Views**, d'après la grille de la méthode.

![Aperçu de la page Home](home_matrice.png)

| Viewpoint | Static Elements & Breakdowns | Interactions & Interfaces | States | Activities & Sequences |
|---|---|---|---|---|
| Operational | Domain Diagram, Use Case Diagram | Context Diagram, Environment Diagram | Lifecycle Diagram | Operational Sequence Diagram |
| Functional | Functional Breakdown Structure | Functional Behavior Diagram, System Functional Behavior | Operating Mode Chart | Functional Chain Diagram, Functional Sequence Diagram |
| Logical | Logical Breakdown Structure | Logical Architecture Diagram, Logical Interfaces Diagram, Flow Composition Diagram | (aucun type) | Logical Sequence Diagram |
| Technical | Technical Breakdown Structure | Technical Architecture Diagram, Technical Flows Diagram, Technical Interfaces Diagram | (aucun type) | (aucun type) |

- Chaque vignette ouvre la table d'index du type de diagramme. Elle est affichée par son image seule : le pictogramme et le libellé sont dans l'image, à la taille exacte de la vignette, donc aucun texte ne se chevauche. Le stéréotype n'est pas affiché (réglage *Display Options > Stereotype : None*) : un dessin posé par l'API montre au-dessus de l'image le New Term de l'hyperlien (`UseCaseDiagramTableViewHyperLink`…) ou, à défaut, le mot « Hyperlink ». Le programme pose ce réglage après l'image, par la propriété `ObjectModelGe::<métaclasse>::ShowStereotype` quand Rhapsody la définit (cas de `Comment` : le mot « Comment » disparaît du fond), par les propriétés graphiques `ShowStereotype` et `ShowStereotypeLabel` (c'est elle qui porte le libellé dans Rhapsody 10.0.3, `TRUE` par défaut), et par toute autre propriété graphique du dessin dont le nom contient « Stereotype ». Une erreur pendant ce réglage n'empêche jamais de poser le dessin. La console dit sur combien de dessins le réglage a pris et donne les propriétés graphiques d'une vignette, pour le cas où un libellé resterait visible.
- Les pictogrammes viennent de la grille de la méthode. Les types absents de la grille (System Functional Behavior, Logical Interfaces, Flow Composition, Technical Interfaces) sont dessinés dans le même style. Functional Chain reprend le style de l'image fournie, en plus simple : un seul chemin fonctionnel, de la boîte en bas à gauche jusqu'à la dernière boîte à droite, avec des flèches droites.
- Les cellules grises n'ont pas de type de diagramme dans le profil.
- Operational Flowchart n'a pas de vignette pour le moment (la table d'index est conservée).
- Le programme retire les anciennes vignettes et les anciennes bandes, pose l'image de fond (en-têtes et cellules), puis les vignettes par-dessus. La colonne de droite (Tool Documentation, Check Model, Analysis Tables) n'est pas touchée. Une erreur sur une vignette ne touche que celle-ci, et la page est rouverte dans tous les cas.
- Chaque vignette est l'hyperlien que la table d'index agrège. Si une table l'a perdu (05/12/2026 : les 22 hyperliens manquaient chez l'utilisateur, la page Home restait vide), le programme le recrée avant la mise en page : même cible, même affichage, et le New Term du profil pour les six tables qui en avaient un (`MonitoringPlan.INDEX_LINK_NEW_TERMS`). En DRY, la console l'annonce : « hyperlien a recreer pour la table … ».
- Le fond est un commentaire « Home Background » du package Monitoring, affiché par son image seule, comme le commentaire Check Model de la colonne de droite. Il est repris d'un passage à l'autre ; un doublon laissé par un passage précédent est supprimé. Pas d'image libre : Rhapsody 10.0.3 la refuse (« Cannot Create Object »), et elle garderait le chemin absolu du fichier, faux sur les autres postes.
- Toutes les images sont en JPEG : Rhapsody 10.0.3 ne charge pas le PNG (essai du 04/12/2026 : vignettes et fond restaient invisibles).
- Pendant la mise en page, le programme ferme la page Home, puis la rouvre à la fin : sur une page ouverte, Rhapsody ne redessine pas l'affichage par image posé par l'API (les vignettes restaient de simples boîtes).
- Rhapsody copie les images dans le diagramme : le profil reste autonome, sur tous les postes.
- Les images sont dans `SafranArchitectureProfile/Icons/Home/Grid` ; leurs positions sont dans `MonitoringPlan.HOME_TILES` (une image et une position vont ensemble : les régénérer ensemble).

Tables d'index créées si elles manquent : Environment, Operational Flowchart, System Functional Behavior, Functional Chain, Functional Sequence, Logical Interfaces, Flow Composition, Technical Interfaces, Technical Flows.

Vignette **Tool Documentation** : son hyperlien reçoit la nouvelle adresse de la page de documentation (voir section 1). Le bouton Open Tool Documentation lit cette adresse, il suit sans autre changement.

Plan : `MonitoringPlan`. La matrice prend la largeur des bandes de la page Home du profil (baseline du 01/12/2026 : x de 6 à 1055, colonne de droite de 1055 à 1325). Tests : `test.unittest.MonitoringPlanTest` (images JPEG présentes, à la taille des vignettes, chaque vignette dans une seule cellule, sans chevauchement ; géométrie lue dans le profil : la matrice couvre les anciennes bandes et s'arrête à la colonne de droite) et `test.unittest.OrganizeMonitoringTest` (Rhapsody simulé : page fermée puis rouverte, ordre fond puis vignettes, stéréotype des hyperliens masqué, commentaire de fond repris sans doublon, colonne de droite intacte, rien de modifié si une image manque, adresse de la documentation).

### 2.2 UpdateAnalysisTables : tables et page Analysis Tables

La page présente **20 tables** (demande du 04/12/2026) : les 12 tables d'origine et 8 tables qui fonctionnaient sans vignette. Toutes suivent la table de référence **Operational ICD** du profil SafranML v2 :

- noms avec le suffixe `_SafranMLv2_Layout` et `_SafranMLv2_View` ; le texte des vignettes ne change pas ;
- chaque lien de la page ouvre la table mise à jour : un lien qui ouvrait une autre vue est redirigé. C'était le cas de **Operational ICD**, qui ouvrait l'ancienne vue `Operational ICD View` du dossier `TBD`, et de **Logical ICD**, dont la vignette vient d'une table de l'ancien profil ;
- **Logical ICD** et **Technical ICD** : copies du layout Operational ICD (mêmes colonnes, mêmes getters), à partir du Logical Architecture Diagram (Logical Flow) et du Technical Architecture Diagram (Technical Connection, Technical Flow) ; les anciens layouts vont dans `NOK` ;
- les getters des trois ICD lisent les ports SysML (Flow Port) et les ports standards (Technical Port) ;
- termes du profil v2 dans les motifs : `OperatingMode`, `ActivatedFunction`, `Flow_Port`, `LogicalPortRealization`, fonctions des `FunctionalSystem` ;
- getters protégés : test `instanceof` avant tout cast, contrôle des valeurs nulles, sans doublon.

Les 8 tables ajoutées sont rangées dans `OK/Analysis Tables Page` ; une vignette (hyperlien vers la table) est créée pour chacune :

| Table | Alignement sur le profil v2 |
|---|---|
| Function | la colonne « Invokes Function » (stéréotype `Invokes`, absent du profil v2) devient « Referenced Functions » : les fonctions réutilisées par la fonction, via ses Function References (généralisation References Function) |
| Function Flow | la colonne « Function » donne les fonctions aux deux bouts du Functional Flow (elle cherchait des arguments typés par le flux) |
| System Flow | la colonne « Conceptual System » (`ContinuousPort`, `ConceptualSystem` de l'ancien profil) devient « System » : Logical System, Operational System ou Stakeholder aux deux bouts du flux |
| Functional ICD | ses 9 colonnes sont gardées (getters déjà conformes) |
| FICD | une ligne par Flow Port de fonction (motif `Package*,{fct}Function+,{port}Flow_Port`) : fonction, port, type, direction, stéréotypes ; les fonctions v2 n'ont plus d'Arguments |
| Functional Decomposition, Function Allocation, Acronym | déjà conformes : renommées ; Function Allocation quitte `TBD` |

La vue en double « Table Décomposition Fonctionnelle et Allocation Organique » (même layout que Functional Decomposition) est rangée dans `NOK`.

Page : une matrice **Viewpoints × nature de table**, dans le style de la page Home.

![Aperçu de la page Analysis Tables](analysis_tables_matrice.png)

- Colonnes : Elements & Breakdowns, Interfaces & Flows, Traceability & Allocation ; lignes : Operational, Functional, Logical, Technical.
- Même mécanisme que la Home : fond = commentaire « Analysis Tables Background » du package Monitoring affiché par son image ; une vignette image par table (stéréotype masqué) ; images JPEG ; page fermée pendant la mise en page puis rouverte. Code commun : `ImagePage`.
- La matrice part du coin de la page et recouvre les anciennes bandes, qui sont retirées.
- Le lien **Home** de la page est gardé (son dessin n'est pas recréé) : il est déplacé à droite de la matrice, aligné sur son bord haut, à la taille d'une vignette, et affiché par l'image `Home.jpg` : la maison des Fluent Emoji de Microsoft (style Flat, licence MIT), comme l'icône Return home de la barre d'outils, et le libellé Home, sur le gris du panneau de navigation de la page Home. L'ancienne maison au trait gris jurait avec les vignettes (demande du 05/12/2026). Position : `AnalysisTablesPlan.HOME_LINK`.
- Images dans `SafranArchitectureProfile/Icons/AnalysisTables`, positions dans `AnalysisTablesPlan.PAGE_TILES` (à régénérer ensemble).

Plan détaillé, table par table : `AnalysisTablesPlan`. Tests : `test.unittest.AnalysisTablesPlanTest` (getters compilés, colonnes visées, images de la page et du bouton Home) et `test.unittest.OrganizeMonitoringTest` (Rhapsody simulé : rangement, vignettes créées, FICD, Function, vue en double, page en matrice, bouton Home, stéréotype masqué après l'image).
