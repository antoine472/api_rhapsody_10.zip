package test.manual;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Plan de mise a jour des tables posees en vignette sur la page Monitoring::Analysis Tables,
 * alignees sur la table de reference OperationalICD (ex OperationalICDNewProfile) du profil
 * SafranML v2. Donnees pures (aucune dependance a Rhapsody) : le programme
 * UpdateAnalysisTables les applique, AnalysisTablesPlanTest les verifie.
 *
 * <p><b>20 tables</b> (demande du 04/12/2026) : les 12 tables d'origine de la page et 8 tables
 * qui fonctionnaient sans vignette (Function, Function Flow, System Flow, Functional ICD, FICD,
 * Functional Decomposition, Function Allocation, Acronym). Elles sont rangees dans
 * OK/Analysis Tables Page et presentees en matrice, comme la page Home.</p>
 *
 * <p><b>Regles communes</b> :</p>
 * <ul>
 *   <li>noms : suffixe _SafranMLv2_Layout et _SafranMLv2_View ;</li>
 *   <li>termes du profil v2 uniquement dans les motifs de contexte ;</li>
 *   <li>getters : test instanceof avant tout cast, controle des null, pas de doublon ;</li>
 *   <li>les trois ICD (Operational, Logical, Technical) ont les memes colonnes et les memes
 *       getters : Logical et Technical sont des copies du layout Operational, partant
 *       respectivement du Logical Architecture Diagram et du Technical Architecture Diagram.</li>
 * </ul>
 */
public final class AnalysisTablesPlan {

	private AnalysisTablesPlan() {
	}

	/** Suffixes des noms SafranML v2. */
	public static final String LAYOUT_SUFFIX = "_SafranMLv2_Layout";
	public static final String VIEW_SUFFIX = "_SafranMLv2_View";

	/** Proprietes Rhapsody du motif de contexte (table) et du motif d'une sous-requete. */
	public static final String CONTEXT_PATTERN = "Model.TableLayout.ContextPattern";
	public static final String QUERY_CONTEXT_PATTERN = "Model.TableLayout.QueryContextPattern";

	/** Imports donnes a chaque getter (liste separee par des virgules, format de l'API). */
	public static final String IMPORTS = "com.telelogic.rhapsody.core.*,java.util.*";

	/** Types de cellule d'une colonne User Defined Method (constantes ImplementationCellType). */
	public static final String STRING = "String";
	public static final String MODEL_ELEMENT = "Model element";
	public static final String LIST = "List of model elements";

	/**
	 * Getter d'une colonne.
	 *
	 * @param header   nom de la colonne apres renommage, verifie avant modification
	 * @param cellType type de cellule
	 * @param code     corps Java du getter (variable d'entree : cellElement)
	 * @param convert  la colonne n'est pas encore une colonne User Defined Method : elle le devient
	 */
	public record Getter(String header, String cellType, String code, boolean convert) {

		/** Getter d'une colonne qui est deja une colonne User Defined Method. */
		public Getter(String header, String cellType, String code) {
			this(header, cellType, code, false);
		}
	}

	/**
	 * Lignes et colonnes reprises pour le profil v2, en plus du TableUpdate (FICD : lignes
	 * definies par un motif de contexte au lieu d'un type d'element).
	 *
	 * @param base              racine du nom de la table
	 * @param clearElementTypes types d'elements retires (le motif de contexte definit les lignes)
	 * @param columnContexts    labels du motif de contexte des colonnes, par indice
	 */
	public record Restructure(String base, boolean clearElementTypes, Map<Integer, String> columnContexts) {
	}

	/**
	 * Vignette de la page Analysis Tables.
	 *
	 * @param label libelle de la table (celui de TableUpdate), ecrit dans l'image
	 * @param image fichier JPEG du dossier PAGE_IMAGE_DIR
	 * @param x     bord gauche, en coordonnees de la page
	 * @param y     bord haut
	 * @param w     largeur en pixels (celle de l'image)
	 * @param h     hauteur en pixels (celle de l'image)
	 */
	public record PageTile(String label, String image, int x, int y, int w, int h) {
	}

	/** Type et propriete d'une colonne User Defined Method (constantes de IRPTableLayout.Column). */
	public static final String USER_DEFINED_METHOD = "User Defined Method";
	public static final String IMPLEMENTATION = "Implementation...";

	/**
	 * Mise a jour d'une table de la page Analysis Tables.
	 *
	 * @param label          texte de la vignette (inchange)
	 * @param oldView        nom actuel de la vue
	 * @param oldLayout      nom actuel du layout (null si le layout est remplace par une copie)
	 * @param base           racine du nouveau nom ("UseCase" donne UseCase_SafranMLv2_Layout / _View)
	 * @param cloneOf        racine de la table dont le layout est copie (null : layout modifie sur place)
	 * @param replacedLayout layout actuel remplace par la copie, range dans NOK (null si sans objet)
	 * @param contextPattern nouveau motif de contexte (null : inchange)
	 * @param columnNames    nouveaux noms de colonnes, par indice
	 * @param getters        nouveaux getters, par indice
	 * @param contextLabels  pour une copie : labels de contexte des colonnes a remplacer
	 *                       (label de la reference vers label du nouveau motif)
	 */
	public record TableUpdate(String label, String oldView, String oldLayout, String base, String cloneOf,
			String replacedLayout, String contextPattern, Map<Integer, String> columnNames,
			Map<Integer, Getter> getters, Map<String, String> contextLabels) {

		public String newLayout() {
			return base + LAYOUT_SUFFIX;
		}

		public String newView() {
			return base + VIEW_SUFFIX;
		}
	}

	// ------------------------------------------------------------------ getters

	/** Corps commun "diagrammes de New Term X qui referencent l'element de la ligne". */
	private static String diagramsReferencing(String instanceType, String newTerm) {
		return """
				// Diagrammes %2$s ou figure l'element de la ligne (sans doublon)
				if (!(cellElement instanceof %1$s)) {
				    return null;
				}
				ArrayList<IRPModelElement> diagrams = new ArrayList<IRPModelElement>();
				for (Object o : cellElement.getReferences().toList()) {
				    if (o instanceof IRPDiagram) {
				        IRPStereotype st = ((IRPDiagram) o).getNewTermStereotype();
				        if (st != null && "%2$s".equals(st.getName()) && !diagrams.contains(o)) {
				            diagrams.add((IRPDiagram) o);
				        }
				    }
				}
				return diagrams;
				""".formatted(instanceType, newTerm);
	}

	/** Direction du port d'une extremite (1 = A, 2 = B) : seul un port SysML en a une. */
	private static String icdDirection(int end) {
		return """
				// Direction du port %2$s (extremite end%1$d) du flux de la ligne.
				// Port SysML (Flow Port) : sa direction ; port standard (Technical Port) : pas de direction.
				if (!(cellElement instanceof IRPFlow)) {
				    return null;
				}
				IRPSysMLPort port = ((IRPFlow) cellElement).getEnd%1$dSysMLPort();
				return port != null ? port.getPortDirection() : null;
				""".formatted(end, end == 1 ? "A" : "B");
	}

	/** Type du port d'une extremite : getType() d'un port SysML, getOtherClass() d'un port standard. */
	private static String icdType(int end) {
		return """
				// Type du port %2$s (extremite end%1$d) du flux de la ligne
				if (!(cellElement instanceof IRPFlow)) {
				    return null;
				}
				IRPFlow flow = (IRPFlow) cellElement;
				IRPSysMLPort sysmlPort = flow.getEnd%1$dSysMLPort();
				if (sysmlPort != null) {
				    return sysmlPort.getType();
				}
				// Port standard (Technical Port) : son type est la classe de l'instance
				IRPPort port = flow.getEnd%1$dPort();
				return port != null ? port.getOtherClass() : null;
				""".formatted(end, end == 1 ? "A" : "B");
	}

	/** Stereotypes ajoutes (hors New Term) du port d'une extremite, SysML ou standard. */
	private static String icdStereotypes(int end) {
		return """
				// Stereotypes ajoutes (hors New Term) du port %2$s (extremite end%1$d) du flux
				if (!(cellElement instanceof IRPFlow)) {
				    return null;
				}
				IRPFlow flow = (IRPFlow) cellElement;
				IRPModelElement port = flow.getEnd%1$dSysMLPort();
				if (port == null) {
				    port = flow.getEnd%1$dPort();
				}
				if (port == null) {
				    return null;
				}
				ArrayList<IRPModelElement> stereotypeList = new ArrayList<IRPModelElement>();
				for (Object o : port.getStereotypes().toList()) {
				    // Le New Term du port (Flow Port, Technical Port) est deja visible : on ne garde que les autres
				    if (o instanceof IRPStereotype && ((IRPStereotype) o).getIsNewTerm() == 0) {
				        stereotypeList.add((IRPStereotype) o);
				    }
				}
				return stereotypeList;
				""".formatted(end, end == 1 ? "A" : "B");
	}

	/** Elements vehicules par le flux (inchange par rapport a la reference). */
	private static final String ICD_CONVEYED = """
			// Elements vehicules (conveyed) par le flux de la ligne
			if (!(cellElement instanceof IRPFlow)) {
			    return null;
			}
			IRPCollection conveyed = ((IRPFlow) cellElement).getConveyed();
			if (conveyed == null) {
			    return null;
			}
			// toList() renvoie une liste brute : conversion vers la liste attendue par la colonne
			@SuppressWarnings("unchecked")
			List<IRPModelElement> conveyedList = (List<IRPModelElement>) conveyed.toList();
			return conveyedList;
			""";

	/** Getters des colonnes 4 a 10 des trois ICD (memes colonnes que la reference). */
	private static Map<Integer, Getter> icdGetters() {
		Map<Integer, Getter> g = new LinkedHashMap<>();
		g.put(4, new Getter("Port A direction", STRING, icdDirection(1)));
		g.put(5, new Getter("Port A type", MODEL_ELEMENT, icdType(1)));
		g.put(6, new Getter("Port A stereotype", LIST, icdStereotypes(1)));
		g.put(7, new Getter("Conveyed flow", LIST, ICD_CONVEYED));
		g.put(8, new Getter("Port B stereotype", LIST, icdStereotypes(2)));
		g.put(9, new Getter("Port B type", MODEL_ELEMENT, icdType(2)));
		g.put(10, new Getter("Port B direction", STRING, icdDirection(2)));
		return g;
	}

	/** Use Case : phases de cycle de vie des Use_Case Diagrams qui le montrent. */
	private static final String UC_LIFECYCLE_PHASE = """
			// Phases de cycle de vie qui possedent un Use_Case Diagram ou figure le cas d'utilisation
			if (!(cellElement instanceof IRPUseCase)) {
			    return null;
			}
			ArrayList<IRPModelElement> phases = new ArrayList<IRPModelElement>();
			for (Object o : cellElement.getReferences().toList()) {
			    if (!(o instanceof IRPDiagram)) {
			        continue;
			    }
			    IRPDiagram diagram = (IRPDiagram) o;
			    IRPStereotype st = diagram.getNewTermStereotype();
			    if (st == null || !"Use_CaseDiagram".equals(st.getName())) {
			        continue;
			    }
			    IRPModelElement owner = diagram.getOwner();
			    IRPStereotype ownerSt = owner != null ? owner.getNewTermStereotype() : null;
			    if (ownerSt != null && "LifecyclePhase".equals(ownerSt.getName()) && !phases.contains(owner)) {
			        phases.add(owner);
			    }
			}
			return phases;
			""";

	/** Use Case : systemes operationnels et parties prenantes associes. */
	private static final String UC_OPERATIONAL_SYSTEMS = """
			// Operational Systems et Stakeholders relies au cas d'utilisation par une association
			if (!(cellElement instanceof IRPUseCase)) {
			    return null;
			}
			ArrayList<IRPModelElement> systems = new ArrayList<IRPModelElement>();
			for (Object o : cellElement.getReferences().toList()) {
			    if (!(o instanceof IRPRelation)) {
			        continue;
			    }
			    IRPRelation relation = (IRPRelation) o;
			    if (!"Association".equals(relation.getRelationType())) {
			        continue;
			    }
			    // Classe qui porte l'extremite d'association (l'acteur du cas d'utilisation)
			    IRPClassifier system = relation.getOfClass();
			    IRPStereotype st = system != null ? system.getNewTermStereotype() : null;
			    if (st != null && ("OperationalSystem".equals(st.getName()) || "Stakeholder".equals(st.getName()))
			            && !systems.contains(system)) {
			        systems.add(system);
			    }
			}
			return systems;
			""";

	/** Use Case : diagrammes de sequence qu'il contient. */
	private static final String UC_SEQUENCE_DIAGRAMS = """
			// Diagrammes de sequence contenus dans le cas d'utilisation (recursif)
			if (!(cellElement instanceof IRPUseCase)) {
			    return null;
			}
			ArrayList<IRPModelElement> diagrams = new ArrayList<IRPModelElement>();
			for (Object o : cellElement.getNestedElementsByMetaClass("SequenceDiagram", 1).toList()) {
			    if (o instanceof IRPSequenceDiagram && !diagrams.contains(o)) {
			        diagrams.add((IRPSequenceDiagram) o);
			    }
			}
			return diagrams;
			""";

	/** Use Case : fonctions qui en dependent (Satisfies). */
	private static final String UC_FUNCTIONS = """
			// Fonctions qui dependent du cas d'utilisation (dependance Satisfies d'une Function)
			if (!(cellElement instanceof IRPUseCase)) {
			    return null;
			}
			ArrayList<IRPModelElement> functions = new ArrayList<IRPModelElement>();
			for (Object o : cellElement.getReferences().toList()) {
			    if (!(o instanceof IRPDependency)) {
			        continue;
			    }
			    IRPModelElement source = ((IRPDependency) o).getDependent();
			    if (source instanceof IRPClass) {
			        IRPStereotype st = source.getNewTermStereotype();
			        if (st != null && "Function_".equals(st.getName()) && !functions.contains(source)) {
			            functions.add(source);
			        }
			    }
			}
			return functions;
			""";

	/** Stakeholder : cas d'utilisation associes. */
	private static final String STAKEHOLDER_USE_CASES = """
			// Cas d'utilisation (Use_Case) relies a la partie prenante par une association
			if (!(cellElement instanceof IRPClass)) {
			    return null;
			}
			ArrayList<IRPModelElement> useCases = new ArrayList<IRPModelElement>();
			for (Object o : ((IRPClass) cellElement).getRelations().toList()) {
			    if (!(o instanceof IRPRelation)) {
			        continue;
			    }
			    IRPRelation relation = (IRPRelation) o;
			    if (!"Association".equals(relation.getRelationType())) {
			        continue;
			    }
			    IRPClassifier other = relation.getOtherClass();
			    IRPStereotype st = other != null ? other.getNewTermStereotype() : null;
			    if (st != null && "Use_Case".equals(st.getName()) && !useCases.contains(other)) {
			        useCases.add(other);
			    }
			}
			return useCases;
			""";

	/** Logical System : ports standards et ports SysML (Flow Port). */
	private static final String LOGICAL_SYSTEM_PORTS = """
			// Ports du systeme logique : ports standards et ports SysML (Flow Port du profil v2)
			if (!(cellElement instanceof IRPClass)) {
			    return null;
			}
			IRPClass system = (IRPClass) cellElement;
			ArrayList<IRPModelElement> ports = new ArrayList<IRPModelElement>();
			for (Object o : system.getPorts().toList()) {
			    ports.add((IRPModelElement) o);
			}
			// getPorts() ne rend pas les ports SysML : lus parmi les elements contenus (niveau 0)
			for (Object o : system.getNestedElementsByMetaClass("SysMLPort", 0).toList()) {
			    if (!ports.contains(o)) {
			        ports.add((IRPModelElement) o);
			    }
			}
			return ports;
			""";

	/** Function : fonctions reutilisees (remplace "Invokes Function", stereotype absent du profil v2). */
	private static final String FUNCTION_REFERENCED = """
			// Fonctions reutilisees par la fonction de la ligne (profil v2) : chaque Function Reference
			// qu'elle contient pointe vers la fonction definie ailleurs par une generalisation References Function.
			// Remplace "Invokes Function" : le stereotype Invokes de l'ancien profil n'existe plus.
			if (!(cellElement instanceof IRPClass)) {
			    return null;
			}
			ArrayList<IRPModelElement> referenced = new ArrayList<IRPModelElement>();
			for (Object o : cellElement.getNestedElements().toList()) {
			    if (!(o instanceof IRPClass)) {
			        continue;
			    }
			    for (Object g : ((IRPClass) o).getGeneralizations().toList()) {
			        if (!(g instanceof IRPGeneralization)) {
			            continue;
			        }
			        IRPGeneralization generalization = (IRPGeneralization) g;
			        IRPStereotype st = generalization.getNewTermStereotype();
			        if (st != null && "ReferencesFunction".equals(st.getName())) {
			            IRPClassifier definition = generalization.getBaseClass();
			            if (definition != null && !referenced.contains(definition)) {
			                referenced.add(definition);
			            }
			        }
			    }
			}
			return referenced;
			""";

	/** Corps commun "elements de New Term donne aux deux extremites du flux de la ligne". */
	private static String flowEnds(String what, String terms) {
		return """
				// %1$s aux deux extremites du flux de la ligne : proprietaire du Flow Port,
				// ou element relie directement si le flux n'a pas de port (une partie : sa classe)
				if (!(cellElement instanceof IRPFlow)) {
				    return null;
				}
				IRPFlow flow = (IRPFlow) cellElement;
				List<String> terms = Arrays.asList(%2$s);
				ArrayList<IRPModelElement> found = new ArrayList<IRPModelElement>();
				for (int end = 1; end <= 2; end++) {
				    IRPSysMLPort port = end == 1 ? flow.getEnd1SysMLPort() : flow.getEnd2SysMLPort();
				    IRPModelElement element = port != null ? port.getOwner() : (end == 1 ? flow.getEnd1() : flow.getEnd2());
				    if (element instanceof IRPInstance) {
				        element = ((IRPInstance) element).getOtherClass();
				    }
				    IRPStereotype st = element != null ? element.getNewTermStereotype() : null;
				    if (st != null && terms.contains(st.getName()) && !found.contains(element)) {
				        found.add(element);
				    }
				}
				return found;
				""".formatted(what, terms);
	}

	/** FICD : type d'un Flow Port de fonction. */
	private static final String FICD_TYPE = """
			// Type du Flow Port de la ligne (port SysML d'une fonction)
			if (!(cellElement instanceof IRPSysMLPort)) {
			    return null;
			}
			return ((IRPSysMLPort) cellElement).getType();
			""";

	/** FICD : direction d'un Flow Port de fonction. */
	private static final String FICD_DIRECTION = """
			// Direction du Flow Port de la ligne : entree ou sortie de la fonction
			if (!(cellElement instanceof IRPSysMLPort)) {
			    return null;
			}
			return ((IRPSysMLPort) cellElement).getPortDirection();
			""";

	/** FICD : stereotypes ajoutes (hors New Term) d'un Flow Port de fonction. */
	private static final String FICD_STEREOTYPES = """
			// Stereotypes ajoutes au Flow Port de la ligne (son New Term Flow Port est deja connu)
			if (!(cellElement instanceof IRPSysMLPort)) {
			    return null;
			}
			ArrayList<IRPModelElement> stereotypeList = new ArrayList<IRPModelElement>();
			for (Object o : cellElement.getStereotypes().toList()) {
			    if (o instanceof IRPStereotype && ((IRPStereotype) o).getIsNewTerm() == 0) {
			        stereotypeList.add((IRPStereotype) o);
			    }
			}
			return stereotypeList;
			""";

	// ------------------------------------------------------------------ tables

	/** Motif du layout de reference, inchange. */
	public static final String OPERATIONAL_ICD_PATTERN = "Package*,{LcP}LifecyclePhase*,{CxD}ContextDiagram,"
			+ "{ref}references:.stereotype(OperationalSystem|Stakeholder),{OF}OperationalFlow,"
			+ "{refctxD}references:.stereotype(ContextDiagram)";

	/** Motif de la sous-requete des fonctions (ex FunctionQuery). */
	public static final String FUNCTION_QUERY_OLD = "FunctionQuery";
	public static final String FUNCTION_QUERY_PATTERN = "Package*,FunctionalSystem|OperationalSystem|Stakeholder,Function+";

	/** Tables de la page, dans l'ordre d'application (la reference d'abord : les ICD la copient). */
	public static final List<TableUpdate> TABLES = List.of(
			// Reference : renommee, getters communs aux trois ICD
			new TableUpdate("Operational ICD", "OperationalICDNewProfile_View", "OperationalICDNewProfile_Layout",
					"OperationalICD", null, null, null, Map.of(), icdGetters(), Map.of()),
			new TableUpdate("Use Case", "UseCaseView", "UseCaseLayout", "UseCase", null, null, null,
					Map.of(0, "Owner"),
					Map.of(1, new Getter("LifeCycle Phase", LIST, UC_LIFECYCLE_PHASE),
							3, new Getter("Operational System (Stakeholder)", LIST, UC_OPERATIONAL_SYSTEMS),
							4, new Getter("Operational Sequence Diagram", LIST, UC_SEQUENCE_DIAGRAMS),
							5, new Getter("Function", LIST, UC_FUNCTIONS),
							6, new Getter("UseCase Diagram references", LIST,
									diagramsReferencing("IRPUseCase", "Use_CaseDiagram"))), Map.of()),
			// Fonctions : sous-requete corrigee (fonctions des Functional Systems du profil v2)
			new TableUpdate("Function covered by Use Case", "FunctionCoveredByUseCaseView",
					"FunctionCoveredbyUseCaseLayout", "FunctionCoveredByUseCase", null, null, null,
					Map.of(0, "Owner"),
					Map.of(3, new Getter("Appears in Use Case Diagram", LIST,
							diagramsReferencing("IRPClass", "Use_CaseDiagram"))), Map.of()),
			new TableUpdate("Stakeholders", "StakeholderView", "StakeholderLayout", "Stakeholder", null, null, null,
					Map.of(),
					Map.of(2, new Getter("UseCase", LIST, STAKEHOLDER_USE_CASES),
							3, new Getter("UseCase diagram references", LIST,
									diagramsReferencing("IRPClass", "Use_CaseDiagram"))), Map.of()),
			// Modes : etats du New Term Operating Mode, fonctions activees (Activated Function)
			new TableUpdate("Mode and Function Traceability", "ModeAndFunctionTraceabilityView",
					"ModeAndFunctionTraceabilityLayout", "ModeAndFunctionTraceability", null, null,
					"Package*,{Sys}OperationalSystem|Stakeholder,OperatingModeChart,{State}OperatingMode,"
							+ "{dep}ActivatedFunction",
					Map.of(), Map.of(), Map.of()),
			new TableUpdate("Logical System", "LogicalSystemView", "LogicalSystemLayout", "LogicalSystem", null, null,
					null, Map.of(), Map.of(2, new Getter("Ports", LIST, LOGICAL_SYSTEM_PORTS)), Map.of()),
			// Fonctions des systemes logiques, a tous les niveaux de decomposition, et leurs ports
			new TableUpdate("Logical System Function", "LogicalSystemFunctionView", "LogicalSystemFunctionLayout",
					"LogicalSystemFunction", null, null,
					"Package+,{Ls}LogicalSystem+,{fct}Function,{arg}Flow_Port,{atype}type:",
					Map.of(3, "Function port", 4, "Port type"), Map.of(), Map.of()),
			// Logical ICD : copie de la reference, partant des Logical Architecture Diagrams
			new TableUpdate("Logical ICD", "LogicalICDLayout_2_NEWPROFILE_VIEW", null, "LogicalICD", "OperationalICD",
					"LogicalICDLayout_2_NEWPROFILE_layout",
					"Package*,{LS}LogicalSystem*,{LAD}LogicalArchitectureDiagram,"
							+ "{ref}references:.stereotype(LogicalSystem),{LF}LogicalFlow,"
							+ "{refLAD}references:.stereotype(LogicalArchitectureDiagram)",
					Map.of(0, "Logical System", 1, "Logical Architecture Diagram"), Map.of(),
					Map.of("OF", "LF", "refctxD", "refLAD")),
			new TableUpdate("Technical Component", "TechnicalComponentView", "TechnicalComponentLayout",
					"TechnicalComponent", null, null, null, Map.of(), Map.of(), Map.of()),
			// Technical ICD : copie de la reference, flux Technical Connection et Technical Flow
			new TableUpdate("Technical ICD", "TechnicalICDView", null, "TechnicalICD", "OperationalICD",
					"TechnicalICDLayout",
					"Package*,{TC}TechnicalComponent*,{TAD}TechnicalArchitectureDiagram,"
							+ "{ref}references:.stereotype(TechnicalComponent),{TF}TechnicalConnection|TechnicalFlow,"
							+ "{refTAD}references:.stereotype(TechnicalArchitectureDiagram)",
					Map.of(0, "Technical Component", 1, "Technical Architecture Diagram"), Map.of(),
					Map.of("OF", "TF", "refctxD", "refTAD")),
			new TableUpdate("Logical Technical Systems Realization", "Logical Technical Systems Realization",
					"Logical Technical Systems Realization", "LogicalTechnicalSystemsRealization", null, null, null,
					Map.of(), Map.of(), Map.of()),
			// Realisation de port : stereotype Realization (ancien profil) -> Logical Port Realization
			new TableUpdate("Technical Ports Realization", "Technical Ports Realization", "Technical Ports Realization",
					"TechnicalPortsRealization", null, null,
					"{pkg}Package+,{TC}TechnicalComponent+,{TP}TechnicalPort,"
							+ "{dep}references:.metaclass(Dependency).stereotype(LogicalPortRealization),"
							+ "{RealizedLP}to:,{LS}owner:",
					Map.of(3, "Logical System"), Map.of(), Map.of()),
			// ---- tables ajoutees a la page (04/12/2026), alignees sur le profil v2
			// Function : "Invokes Function" (stereotype absent du profil v2) -> fonctions reutilisees
			new TableUpdate("Function", "Function", "FunctionLayout", "Function", null, null, null,
					Map.of(2, "Referenced Functions"),
					Map.of(2, new Getter("Referenced Functions", LIST, FUNCTION_REFERENCED, true)), Map.of()),
			// Function Flow : un Functional Flow relie des Flow Ports ; la colonne donne les fonctions aux bouts
			new TableUpdate("Function Flow", "Function Flow", "FunctionFlowLayout", "FunctionFlow", null, null, null,
					Map.of(), Map.of(1, new Getter("Function", LIST,
							flowEnds("Fonctions", "\"Function_\", \"FunctionWithReference\""))), Map.of()),
			// System Flow : ContinuousPort / ConceptualSystem (ancien profil) -> systemes aux bouts du flux
			new TableUpdate("System Flow", "System Flow", "SystemFlowLayout", "SystemFlow", null, null, null,
					Map.of(2, "System"), Map.of(2, new Getter("System", LIST, flowEnds("Systemes",
							"\"LogicalSystem\", \"LogicalSystemWithReference\", \"OperationalSystem\", \"Stakeholder\""))),
					Map.of()),
			// Functional ICD : 9 colonnes gardees (getters deja conformes), renommee seulement
			new TableUpdate("Functional ICD", "Functional ICD View", "Functional ICD Layout", "FunctionalICD", null, null,
					null, Map.of(), Map.of(), Map.of()),
			// FICD : une ligne par Flow Port de fonction (les fonctions v2 n'ont plus d'Arguments)
			new TableUpdate("FICD", "FICD", "FICDLayout", "FICD", null, null, "Package*,{fct}Function+,{port}Flow_Port",
					Map.of(0, "Function", 1, "Flow Port"),
					Map.of(2, new Getter("Type", MODEL_ELEMENT, FICD_TYPE, true),
							3, new Getter("Direction", STRING, FICD_DIRECTION),
							4, new Getter("Stereotype", LIST, FICD_STEREOTYPES)), Map.of()),
			new TableUpdate("Functional Decomposition", "Functional Decomposition View", "Functional Decomposition Layout",
					"FunctionalDecomposition", null, null, null, Map.of(), Map.of(), Map.of()),
			// Function Allocation : rangee jusqu'ici dans TBD
			new TableUpdate("Function Allocation", "Table Functions components allocation",
					"Layout Functions Components allocation", "FunctionAllocation", null, null, null, Map.of(), Map.of(),
					Map.of()),
			new TableUpdate("Acronym", "Acronym Table View", "AcronymTableLayout", "Acronym", null, null, null, Map.of(),
					Map.of(), Map.of()));

	/** Restructurations (lignes et contextes de colonnes), par racine de nom. */
	public static final List<Restructure> RESTRUCTURES = List.of(
			// FICD : les lignes sont donnees par le motif de contexte ; chaque colonne lit le port
			new Restructure("FICD", true, Map.of(0, "port", 1, "port", 2, "port", 3, "port", 4, "port")));

	/** Restructuration d'une table, ou null. */
	public static Restructure restructureOf(String base) {
		return RESTRUCTURES.stream().filter(r -> r.base().equals(base)).findFirst().orElse(null);
	}

	/** Dossier des tables de la page, relatif a Monitoring. */
	public static final String PAGE_FOLDER = "OK/Analysis Tables Page";

	/**
	 * Vue en double de Functional Decomposition (meme layout), rangee dans NOK. Nom ecrit avec
	 * l'echappement \u00e9 : fichier source en ASCII.
	 */
	public static final String DUPLICATE_VIEW = "Table D\u00e9composition Fonctionnelle et Allocation Organique";

	// ------------------------------------------------------------------ page Analysis Tables

	/** Diagramme de la page. */
	public static final String PAGE = "Analysis Tables";

	/** Dossier des images de la page, relatif au dossier du projet profil (celui du .rpyx). */
	public static final String PAGE_IMAGE_DIR = "Icons/AnalysisTables";

	/** Fond de la matrice (en-tetes, cellules), en JPEG comme toutes les images de page. */
	public static final String PAGE_BACKGROUND = "Background.jpg";

	/** Commentaire du package Monitoring qui porte le fond, affiche par son image seule. */
	public static final String PAGE_BACKGROUND_COMMENT = "Analysis Tables Background";

	/**
	 * Emplacement du fond : depuis le coin de la page, comme les anciennes bandes (x de 0 a 1080,
	 * y de 0 a 639), qu'il recouvre donc entierement. Le lien Home reste a droite (HOME_LINK).
	 */
	public static final int MATRIX_X = 0;
	public static final int MATRIX_Y = 0;
	public static final int MATRIX_W = 1098;
	public static final int MATRIX_H = 686;

	/**
	 * Vignettes de la matrice, ligne par ligne (Operational, Functional, Logical, Technical) et
	 * colonne par colonne (Elements & Breakdowns, Interfaces & Flows, Traceability & Allocation).
	 * Positions calculees avec les images (outil analysis_grid.py) : ne pas les modifier sans
	 * regenerer les images.
	 */
	public static final List<PageTile> PAGE_TILES = List.of(
			new PageTile("Stakeholders", "Stakeholders.jpg", 162, 67, 97, 94),
			new PageTile("Use Case", "UseCase.jpg", 310, 67, 97, 94),
			new PageTile("Operational ICD", "OperationalIcd.jpg", 559, 67, 114, 94),
			new PageTile("Function covered by Use Case", "FunctionCoveredByUseCase.jpg", 876, 60, 143, 109),
			new PageTile("Function", "Function.jpg", 162, 253, 97, 94),
			new PageTile("Functional Decomposition", "FunctionalDecomposition.jpg", 304, 246, 109, 109),
			new PageTile("Function Flow", "FunctionFlow.jpg", 475, 195, 104, 94),
			new PageTile("System Flow", "SystemFlow.jpg", 656, 195, 97, 94),
			new PageTile("Functional ICD", "FunctionalIcd.jpg", 474, 311, 107, 94),
			new PageTile("FICD", "Ficd.jpg", 656, 311, 97, 94),
			new PageTile("Function Allocation", "FunctionAllocation.jpg", 880, 195, 136, 94),
			new PageTile("Mode and Function Traceability", "ModeAndFunctionTraceability.jpg", 880, 304, 135, 108),
			new PageTile("Logical System", "LogicalSystem.jpg", 154, 439, 111, 94),
			new PageTile("Acronym", "Acronym.jpg", 310, 439, 97, 94),
			new PageTile("Logical ICD", "LogicalIcd.jpg", 568, 439, 97, 94),
			new PageTile("Logical System Function", "LogicalSystemFunction.jpg", 892, 432, 111, 109),
			new PageTile("Technical Component", "TechnicalComponent.jpg", 209, 573, 150, 94),
			new PageTile("Technical ICD", "TechnicalIcd.jpg", 566, 573, 101, 94),
			new PageTile("Logical Technical Systems Realization", "LogicalTechnicalSystemsRealization.jpg", 812,
					560, 124, 120),
			new PageTile("Technical Ports Realization", "TechnicalPortsRealization.jpg", 966, 566, 111, 109));

	/**
	 * Lien Home de la page : son dessin, pose a la main hors de la matrice, est garde ; il est
	 * deplace a droite de la matrice, aligne sur son bord haut, a la taille d'une vignette, et
	 * affiche par l'image d'un bouton : maison des Fluent Emoji de Microsoft (style Flat, comme
	 * l'icone Return home de la barre d'outils) et libelle Home, sur le gris du panneau de
	 * navigation de la page Home. L'ancienne image, une maison au trait gris, jurait avec les
	 * vignettes (demande du 05/12/2026). Image produite par analysis_grid.py avec les vignettes.
	 */
	public static final PageTile HOME_LINK = new PageTile("Home", "Home.jpg", 1110, 0, 97, 94);

	/** Table d'un libelle de vignette (TABLES) ou null. */
	public static TableUpdate byLabel(String label) {
		return TABLES.stream().filter(t -> t.label().equals(label)).findFirst().orElse(null);
	}

	/** Labels utilises dans un motif : "{xx}" en tete d'un terme. */
	public static List<String> labels(String pattern) {
		return java.util.regex.Pattern.compile("\\{([^}]*)\\}").matcher(pattern).results().map(m -> m.group(1))
				.toList();
	}

	/** Table d'une racine de nom (TABLES) ou null. */
	public static TableUpdate byBase(String base) {
		return TABLES.stream().filter(t -> t.base().equals(base)).findFirst().orElse(null);
	}
}
