package test.manual;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Plan de rangement du package Monitoring, de la page Home et de la vignette
 * Tool Documentation. Donnees pures : aucune dependance a Rhapsody, ce qui
 * permet de tester le plan sans Rhapsody (voir MonitoringPlanTest).
 *
 * <p><b>Page Home</b> : matrice Viewpoints (Operational, Functional, Logical,
 * Technical) x Views (Static Elements and Breakdowns, Interactions and Interfaces,
 * States, Activities and Sequences), d'apres la grille de la methode. Une image de
 * fond porte les en-tetes et les cellules ; chaque table d'index y a une vignette
 * (pictogramme et libelle dans l'image). Images dans Icons/Home/Grid du profil.</p>
 *
 * <p><b>Rangement</b> (decide d'apres un controle statique des tables du profil) :</p>
 * <ul>
 *   <li>OK : tables dont le layout existe, dont les types d'elements ou le motif
 *       de contexte n'utilisent que des termes du profil actuel, et dont tous
 *       les getters Java compilent. Sous-dossiers : Diagram Indexes (une table
 *       par type de diagramme, rangees par niveau A a D), Analysis Tables Page
 *       (tables de la page Analysis Tables) et Other Tables ;</li>
 *   <li>NOK : tables sans layout ou fondees sur des termes de l'ancien profil
 *       (Logical Port, Continuous Link, Discrete Link, Context, State Diagram),
 *       et l'ancienne copie de la page Home ;</li>
 *   <li>les tables de la page Analysis Tables sont ensuite mises a jour et renommees
 *       (suffixe _SafranMLv2) par UpdateAnalysisTables ;</li>
 *   <li>TBD : contenu actuel inchange, plus le layout sans vue
 *       "Safran Architecture Model".</li>
 * </ul>
 * <p>Le contenu deja range a la main dans OK, NOK et TBD n'est pas deplace.</p>
 */
public final class MonitoringPlan {

	private MonitoringPlan() {
	}

	/** Dossier du package Monitoring qui recoit les tables qui fonctionnent. */
	public static final String OK = "OK";
	public static final String NOK = "NOK";
	public static final String TBD = "TBD";

	/** Sous-dossiers de OK. */
	public static final String DIAGRAM_INDEXES = "Diagram Indexes";
	public static final String ANALYSIS_PAGE = "Analysis Tables Page";
	public static final String OTHER_TABLES = "Other Tables";

	/** Vue modele des nouvelles tables : colonnes generiques "Owner" et "Name". */
	public static final String TEMPLATE_VIEW = "Logical Sequence diagrams";

	/** Nature d'un element a deplacer (pour le retrouver par son nom ET son type). */
	public enum Kind { VIEW, LAYOUT, DIAGRAM }

	/** Deplacement d'un element de la racine de Monitoring vers un dossier (chemin "OK/Other Tables"). */
	public record Move(String name, Kind kind, String folder) {
	}

	/**
	 * Table d'index d'un type de diagramme (sa vignette sur la page Home est decrite par HOME_TILES).
	 *
	 * @param level       dossier de niveau ("A - Operational"...)
	 * @param view        nom de la vue de table
	 * @param elementType libelle du New Term liste par la table
	 * @param created     true si la table n'existe pas encore et doit etre creee
	 */
	public record DiagramIndex(String level, String view, String elementType, boolean created) {

		/** Nom du layout cree pour une nouvelle table : libelle sans espaces + "Layout". */
		public String layoutName() {
			return elementType.replace(" ", "") + "Layout";
		}
	}

	/** Niveaux d'architecture : un dossier de Diagram Indexes par niveau. */
	public static final String[] LEVELS = {
			"A - Operational", "B - Functional", "C - Logical", "D - Technical" };

	/** Une table d'index par type de diagramme du profil, rangee dans le dossier de son niveau. */
	public static final List<DiagramIndex> DIAGRAM_INDEX_TABLES = List.of(
			// Niveau A : analyse operationnelle
			new DiagramIndex(LEVELS[0], "Lifecycle diagrams", "Lifecycle Diagram", false),
			new DiagramIndex(LEVELS[0], "Domain Diagram", "Domain Diagram", false),
			new DiagramIndex(LEVELS[0], "Use Case diagrams", "Use_Case Diagram", false),
			new DiagramIndex(LEVELS[0], "Context Diagram", "Context Diagram", false),
			new DiagramIndex(LEVELS[0], "Environment diagrams", "Environment Diagram", true),
			new DiagramIndex(LEVELS[0], "Operational Sequence diagrams", "Operational Sequence Diagram", false),
			// table conservee, mais pas de vignette sur la page Home pour le moment (demande du 03/12/2026)
			new DiagramIndex(LEVELS[0], "Operational Flowchart diagrams", "Operational Flowchart Diagram", true),
			// Niveau B : architecture fonctionnelle
			new DiagramIndex(LEVELS[1], "Modes diagram", "Operating Mode Chart", false),
			new DiagramIndex(LEVELS[1], "Functional Breakdown Structure", "Functional Breakdown Structure", false),
			new DiagramIndex(LEVELS[1], "System Functional Behavior diagrams", "System Functional Behavior", true),
			new DiagramIndex(LEVELS[1], "Functional Behavior diagrams", "Functional Behavior Diagram", false),
			new DiagramIndex(LEVELS[1], "Functional Chain diagrams", "Functional Chain Diagram", true),
			new DiagramIndex(LEVELS[1], "Functional Sequence diagrams", "Functional Sequence Diagram", true),
			// Niveau C : conception logique (les flux et leur composition y sont rattaches)
			new DiagramIndex(LEVELS[2], "Logical Breakdown Structure", "Logical Breakdown Structure", false),
			new DiagramIndex(LEVELS[2], "Logical Architecture Diagram", "Logical Architecture Diagram", false),
			new DiagramIndex(LEVELS[2], "Logical Interfaces diagrams", "Logical Interfaces Diagram", true),
			new DiagramIndex(LEVELS[2], "Logical Sequence diagrams", "Logical Sequence Diagram", false),
			new DiagramIndex(LEVELS[2], "Flow Composition diagrams", "Flow Composition Diagram", true),
			// Niveau D : conception technique
			new DiagramIndex(LEVELS[3], "Technical Breakdown Structure", "Technical Breakdown Structure", false),
			new DiagramIndex(LEVELS[3], "Technical Architecture diagrams", "Technical Architecture Diagram", false),
			new DiagramIndex(LEVELS[3], "Technical Interfaces diagrams", "Technical Interfaces Diagram", true),
			new DiagramIndex(LEVELS[3], "Technical Flows diagrams", "Technical Flows Diagram", true));

	/**
	 * New Term de l'hyperlien (vignette) de six tables d'index ; les autres tables ont un
	 * hyperlien simple. Releve dans le profil (baseline du 01/12/2026) : sert a recreer a
	 * l'identique un hyperlien perdu (voir OrganizeMonitoring.createMissingIndexes).
	 */
	public static final Map<String, String> INDEX_LINK_NEW_TERMS = Map.of(
			"Use Case diagrams", "UseCaseDiagramTableViewHyperLink",
			"Context Diagram", "ContextDiagramTableViewHyperLink",
			"Operational Sequence diagrams", "OperationalSequenceDiagramTableViewHyperLink",
			"Functional Behavior diagrams", "FunctionalBehaviorDiagramTableViewHyperLink",
			"Logical Architecture Diagram", "LogicalArchitectureDiagramTableViewHyperLink",
			"Technical Architecture diagrams", "TechnicalArchitectureDiagramTableViewHyperLink");

	/** Chemin du dossier d'un niveau : "OK/Diagram Indexes/A - Operational". */
	public static String levelFolder(String level) {
		return OK + "/" + DIAGRAM_INDEXES + "/" + level;
	}

	/** Deplacements des elements poses a la racine de Monitoring. */
	public static List<Move> moves() {
		List<Move> moves = new ArrayList<>();
		// Tables d'index existantes : dans le dossier de leur niveau
		for (DiagramIndex d : DIAGRAM_INDEX_TABLES) {
			if (!d.created()) moves.add(new Move(d.view(), Kind.VIEW, levelFolder(d.level())));
		}
		// Tables de la page Analysis Tables qui fonctionnent
		String page = OK + "/" + ANALYSIS_PAGE;
		for (String v : List.of("StakeholderView", "LogicalSystemView", "UseCaseView",
				"FunctionCoveredByUseCaseView", "Logical Technical Systems Realization", "Technical Ports Realization",
				"ModeAndFunctionTraceabilityView", "LogicalSystemFunctionView", "TechnicalComponentView",
				"TechnicalICDView", "OperationalICDNewProfile_View",
				// devient la table Logical ICD de la page (voir AnalysisTablesPlan)
				"LogicalICDLayout_2_NEWPROFILE_VIEW")) {
			moves.add(new Move(v, Kind.VIEW, page));
		}
		// Sous-requete de FunctionCoveredbyUseCaseLayout : rangee avec elle
		moves.add(new Move("FunctionQuery", Kind.LAYOUT, page));
		// Autres tables qui fonctionnent, sans vignette
		for (String v : List.of("FICD", "Acronym Table View", "Function", "Function Flow", "System Flow")) {
			moves.add(new Move(v, Kind.VIEW, OK + "/" + OTHER_TABLES));
		}
		// Tables qui ne fonctionnent pas avec le profil actuel
		for (String v : List.of("LICDView", "States Diagrams", "OperationalLogicalICDLayout", "Logical ICD",
				"Circuit diagrams", "OperationalICDView", "LogicalICDView")) {
			moves.add(new Move(v, Kind.VIEW, NOK));
		}
		// Ancienne copie de la page Home (13 vignettes, plus maintenue)
		moves.add(new Move("Home Page Diagram", Kind.DIAGRAM, NOK));
		// Layout sans vue : decision a prendre
		moves.add(new Move("Safran Architecture Model", Kind.LAYOUT, TBD));
		return moves;
	}

	// ---------------------------------------------------------------- page Home

	/**
	 * Vignette de la page Home : hyperlien de la table d'index, affiche par son image seule.
	 * L'image contient le pictogramme (decoupe dans la grille Views / Viewpoints) et le
	 * libelle du type de diagramme ; elle a exactement la taille de la vignette.
	 *
	 * @param view  nom de la vue de table ouverte par la vignette
	 * @param image fichier JPEG du dossier HOME_IMAGE_DIR
	 * @param x     bord gauche, en coordonnees du diagramme Home
	 * @param y     bord haut
	 * @param w     largeur en pixels (celle de l'image)
	 * @param h     hauteur en pixels (celle de l'image)
	 */
	public record HomeTile(String view, String image, int x, int y, int w, int h) {
	}

	/**
	 * Dossier des images de la page Home, relatif au dossier du projet profil (celui du
	 * fichier .rpyx). Separateur "/" : java.io.File le convertit sous Windows.
	 */
	public static final String HOME_IMAGE_DIR = "Icons/Home/Grid";

	/**
	 * Fond de la matrice : en-tetes Views / Viewpoints, en-tetes de ligne et cellules colorees.
	 * Toutes les images de la page Home sont en JPEG : Rhapsody 10.0.3 ne charge pas le PNG
	 * (essai a la main le 04/12/2026 : PNG refuse, JPEG affiche).
	 */
	public static final String HOME_BACKGROUND = "Background.jpg";

	/**
	 * Commentaire du package Monitoring qui porte l'image de fond, affiche par son image
	 * seule comme les vignettes (le commentaire Check Model de la colonne de droite est
	 * affiche de la meme facon).
	 */
	public static final String HOME_BACKGROUND_COMMENT = "Home Background";

	/**
	 * Emplacement du fond : la zone des anciennes bandes, telle que dans le profil (baseline du
	 * 01/12/2026 : bandes de x = 6 a 1055). La colonne de droite (fond gris, Tool Documentation,
	 * Check Model, Analysis Tables) commence a x = 1055 et n'est pas touchee.
	 */
	public static final int MATRIX_X = 6;
	public static final int MATRIX_Y = 5;
	public static final int MATRIX_W = 1049;
	public static final int MATRIX_H = 852;

	/**
	 * Vignettes de la matrice, ligne par ligne (Operational, Functional, Logical, Technical)
	 * et colonne par colonne (Static Elements and Breakdowns, Interactions and Interfaces,
	 * States, Activities and Sequences). Positions calculees avec les images (outil
	 * home_grid.py) : ne pas les modifier sans regenerer les images.
	 * Operational Flowchart n'a pas de vignette pour le moment.
	 */
	public static final List<HomeTile> HOME_TILES = List.of(
			new HomeTile("Domain Diagram", "DomainDiagram.jpg", 146, 101, 104, 103),
			new HomeTile("Use Case diagrams", "UseCaseDiagram.jpg", 258, 104, 107, 96),
			new HomeTile("Context Diagram", "ContextDiagram.jpg", 377, 107, 149, 89),
			new HomeTile("Environment diagrams", "EnvironmentDiagram.jpg", 533, 109, 149, 86),
			new HomeTile("Lifecycle diagrams", "LifecycleDiagram.jpg", 694, 121, 180, 61),
			new HomeTile("Operational Sequence diagrams", "OperationalSequenceDiagram.jpg", 896, 99, 145, 106),
			new HomeTile("Functional Breakdown Structure", "FunctionalBreakdownStructure.jpg", 151, 293, 208, 88),
			new HomeTile("Functional Behavior diagrams", "FunctionalBehaviorDiagram.jpg", 386, 285, 132, 104),
			new HomeTile("System Functional Behavior diagrams", "SystemFunctionalBehavior.jpg", 542, 285, 131, 104),
			new HomeTile("Modes diagram", "OperatingModeChart.jpg", 712, 293, 144, 89),
			new HomeTile("Functional Chain diagrams", "FunctionalChainDiagram.jpg", 906, 222, 124, 112),
			new HomeTile("Functional Sequence diagrams", "FunctionalSequenceDiagram.jpg", 899, 343, 138, 106),
			new HomeTile("Logical Breakdown Structure", "LogicalBreakdownStructure.jpg", 161, 514, 188, 88),
			new HomeTile("Logical Architecture Diagram", "LogicalArchitectureDiagram.jpg", 385, 464, 133, 91),
			new HomeTile("Logical Interfaces diagrams", "LogicalInterfacesDiagram.jpg", 548, 464, 118, 91),
			new HomeTile("Flow Composition diagrams", "FlowCompositionDiagram.jpg", 470, 561, 120, 91),
			new HomeTile("Logical Sequence diagrams", "LogicalSequenceDiagram.jpg", 908, 505, 119, 106),
			new HomeTile("Technical Breakdown Structure", "TechnicalBreakdownStructure.jpg", 154, 714, 202, 88),
			new HomeTile("Technical Architecture diagrams", "TechnicalArchitectureDiagram.jpg", 379, 664, 146, 91),
			new HomeTile("Technical Flows diagrams", "TechnicalFlowsDiagram.jpg", 554, 664, 107, 91),
			new HomeTile("Technical Interfaces diagrams", "TechnicalInterfacesDiagram.jpg", 464, 761, 132, 91));

	/** Vignette Home d'une table d'index, ou null si la table n'est pas sur la page. */
	public static HomeTile homeTileOf(String view) {
		for (HomeTile t : HOME_TILES) {
			if (t.view().equals(view)) return t;
		}
		return null;
	}

	// ---------------------------------------------------------------- documentation

	/**
	 * Adresse de la page de documentation du profil : vignette Tool Documentation de la
	 * page Home et bouton Open Tool Documentation (qui lit l'adresse de la vignette).
	 */
	public static final String TOOL_DOCUMENTATION_URL =
			"https://safrangroup.sharepoint.com/sites/SAF_SafranSystemFactory/SitePages/Support%20Rhapsody%20Profile%20V2.aspx";
}
