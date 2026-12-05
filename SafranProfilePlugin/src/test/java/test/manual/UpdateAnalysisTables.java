package test.manual;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.telelogic.rhapsody.core.HYPNameType;
import com.telelogic.rhapsody.core.IRPApplication;
import com.telelogic.rhapsody.core.IRPCollection;
import com.telelogic.rhapsody.core.IRPDiagram;
import com.telelogic.rhapsody.core.IRPHyperLink;
import com.telelogic.rhapsody.core.IRPModelElement;
import com.telelogic.rhapsody.core.IRPPackage;
import com.telelogic.rhapsody.core.IRPTableLayout;
import com.telelogic.rhapsody.core.IRPTableView;
import com.telelogic.rhapsody.core.RhapsodyAppServer;
import com.telelogic.rhapsody.core.RhapsodyRuntimeException;

import test.manual.AnalysisTablesPlan.Getter;
import test.manual.AnalysisTablesPlan.PageTile;
import test.manual.AnalysisTablesPlan.Restructure;
import test.manual.AnalysisTablesPlan.TableUpdate;
import test.manual.MonitoringPlan.Kind;

/**
 * Programme de test : met a jour les 20 tables de la page Monitoring::Analysis Tables, sur le
 * modele de la table de reference Operational ICD du profil SafranML v2 (plan et justification
 * dans AnalysisTablesPlan), puis refait la page en matrice, comme la page Home.
 *
 * <p><b>Pour chaque table</b> :</p>
 * <ol>
 *   <li>Logical ICD et Technical ICD : copie du layout de reference (memes colonnes, memes
 *       getters), nouveau motif de contexte, labels de contexte des colonnes ; l'ancien
 *       layout, remplace, est range dans NOK ;</li>
 *   <li>renommage du layout et de la vue avec le suffixe _SafranMLv2 ;</li>
 *   <li>motif de contexte, noms de colonnes et getters du plan ; un getter n'est remplace
 *       que si la colonne porte bien le nom attendu ;</li>
 *   <li>vignette : texte libre egal au texte actuel (le renommage de la vue ne le change pas).
 *       Son lien doit ouvrir la table mise a jour : il est redirige s'il ouvre une autre vue
 *       (cas de Operational ICD, qui ouvrait l'ancienne vue "Operational ICD View" du dossier
 *       TBD, et de Logical ICD, dont la vignette est reprise d'une table de l'ancien profil).</li>
 * </ol>
 * <p>Les 8 tables ajoutees le 04/12/2026 sont rangees dans OK/Analysis Tables Page ; FICD est
 * restructuree (une ligne par Flow Port de fonction) ; une vignette (hyperlien) est creee pour
 * chaque table qui n'en a pas. La vue en double de Functional Decomposition est rangee dans NOK.</p>
 * <p>Puis la sous-requete FunctionQuery (fonctions de la table Function covered by Use Case)
 * est renommee et son motif corrige.</p>
 * <p><b>Page</b> : anciennes bandes et anciennes vignettes retirees, fond pose (image du
 * commentaire "Analysis Tables Background"), une vignette image par table. Images lues dans
 * Icons/AnalysisTables a cote du .rpyx, ou dans le dossier donne en argument. Le lien Home de
 * la page n'est pas touche.</p>
 *
 * <p><b>Ordre</b> : lancer d'abord OrganizeMonitoring (rangement), puis ce programme.
 * Idempotent : une table deja mise a jour est retrouvee par son nouveau nom.</p>
 *
 * <p><b>Arguments</b> : DRY affiche ce qui serait fait sans rien modifier. Un autre argument
 * donne le dossier des images de la page (par defaut Icons/AnalysisTables a cote du .rpyx).</p>
 *
 * <p><b>Utilisation</b> : profil SafranArchitectureProfile ouvert dans Rhapsody, Run As,
 * Java Application (d'abord avec DRY). Une seule transaction : un Ctrl+Z annule tout.
 * Enregistrer ensuite le profil.</p>
 */
public class UpdateAnalysisTables {

	/** Vue de l'ancien profil qui porte aujourd'hui la vignette Logical ICD. */
	static final String OLD_LOGICAL_ICD_TILE_VIEW = "LogicalICDView";

	private final IRPApplication app;
	private final IRPPackage monitoring;
	private final boolean dryRun;
	/** Compte rendu : chaque ligne est affichee tout de suite (progression visible meme en cas d'arret). */
	private final List<String> report = new ArrayList<>();
	/** Nombre de tables laissees en l'etat a cause d'une erreur Rhapsody. */
	private int errors;

	public UpdateAnalysisTables(IRPApplication app, IRPPackage monitoring, boolean dryRun) {
		this.app = app;
		this.monitoring = monitoring;
		this.dryRun = dryRun;
	}

	/** Sans application Rhapsody : ni types d'elements retires, ni page refaite (tests). */
	public UpdateAnalysisTables(IRPPackage monitoring, boolean dryRun) {
		this(null, monitoring, dryRun);
	}

	public static void main(String[] args) {
		boolean dry = false;
		String imageDir = null;
		for (String a : args) {
			if ("DRY".equalsIgnoreCase(a)) dry = true;
			else imageDir = a;
		}
		IRPApplication app = RhapsodyAppServer.getActiveRhapsodyApplication();
		if (app == null) {
			System.out.println("Rhapsody n'est pas ouvert.");
			return;
		}
		IRPModelElement found = app.activeProject().findNestedElementRecursive("Monitoring", "Package");
		if (!(found instanceof IRPPackage)) {
			System.out.println("Package Monitoring introuvable : ouvrir le profil SafranArchitectureProfile.");
			return;
		}
		if (imageDir == null) {
			imageDir = new File(app.activeProject().getCurrentDirectory(), AnalysisTablesPlan.PAGE_IMAGE_DIR).getPath();
		}
		UpdateAnalysisTables job = new UpdateAnalysisTables(app, (IRPPackage) found, dry);
		System.out.println(dry ? "== DRY : aucune modification" : "== Modification du profil");
		System.out.println("Images de la page Analysis Tables : " + imageDir);
		if (!dry) app.startUndoTransaction();
		try {
			job.run(imageDir);
		} catch (RuntimeException e) {
			// erreur imprevue : le compte rendu deja affiche montre ou le programme s'est arrete
			job.log("ARRET : " + e);
			job.errors++;
		} finally {
			if (!dry) closeUndoTransaction(app);
		}
		System.out.println("== Termine : " + job.errors + " erreur(s). Relancer le programme reprend la ou il s'est arrete.");
	}

	/** Les tables et la sous-requete, sans refaire la page. */
	public void run() {
		run(null);
	}

	/**
	 * Toutes les tables du plan, la sous-requete, la vue en double, puis la page (si un dossier
	 * d'images est donne) ; une erreur sur une table n'arrete pas les autres.
	 */
	public void run(String imageDir) {
		for (TableUpdate t : AnalysisTablesPlan.TABLES) {
			try {
				update(t);
			} catch (RhapsodyRuntimeException e) {
				log("  ERREUR : " + e.getMessage() + " (la table '" + t.label() + "' est peut-etre a moitie mise a jour : relancer)");
				errors++;
			}
		}
		try {
			updateFunctionQuery();
		} catch (RhapsodyRuntimeException e) {
			log("  ERREUR sous-requete : " + e.getMessage());
			errors++;
		}
		try {
			storeDuplicateView();
		} catch (RhapsodyRuntimeException e) {
			log("  ERREUR vue en double : " + e.getMessage());
			errors++;
		}
		if (imageDir != null) layoutPage(imageDir);
	}

	/** Ajoute une ligne au compte rendu et l'affiche aussitot. */
	void log(String line) {
		report.add(line);
		System.out.println(line);
	}

	/** Lignes du compte rendu (pour les tests). */
	public List<String> report() {
		return report;
	}

	/** Nombre d'erreurs Rhapsody rencontrees. */
	public int errors() {
		return errors;
	}

	/** Applique le plan a une table. */
	void update(TableUpdate t) {
		log("== " + t.label());
		IRPTableView view = (IRPTableView) find(t.newView(), Kind.VIEW);
		if (view == null) view = (IRPTableView) find(t.oldView(), Kind.VIEW);
		if (view == null) {
			log("  ATTENTION vue introuvable : " + t.oldView());
			return;
		}
		IRPTableLayout layout = t.cloneOf() != null ? copiedLayout(t, view) : ownLayout(t, view);
		if (layout == null) return;
		rename(layout, t.newLayout());
		rename(view, t.newView());
		storeInPageFolder(view, layout);
		if (t.contextPattern() != null) {
			log("  motif : " + t.contextPattern());
			if (!dryRun) layout.setPropertyValue(AnalysisTablesPlan.CONTEXT_PATTERN, t.contextPattern());
		}
		restructure(AnalysisTablesPlan.restructureOf(t.base()), layout);
		for (Map.Entry<Integer, String> c : t.columnNames().entrySet()) {
			log("  colonne " + c.getKey() + " renommee '" + c.getValue() + "'");
			if (!dryRun) layout.setColumnName(c.getKey(), c.getValue());
		}
		for (Map.Entry<Integer, Getter> g : t.getters().entrySet()) {
			setGetter(layout, g.getKey(), g.getValue(), t.columnNames().get(g.getKey()));
		}
		tile(t, view);
	}

	/** Layout actuel de la vue, s'il porte le nom attendu (ancien ou nouveau). */
	private IRPTableLayout ownLayout(TableUpdate t, IRPTableView view) {
		// appel protege : une vue sans layout ne doit pas arreter le programme
		IRPTableLayout layout = OrganizeMonitoring.layoutOf(view);
		String name = layout == null ? null : layout.getName();
		if (name == null || !(name.equals(t.oldLayout()) || name.equals(t.newLayout()))) {
			log("  ATTENTION layout inattendu (" + name + ") : table non modifiee");
			return null;
		}
		return layout;
	}

	/**
	 * Layout copie de la reference : cree au premier passage (et l'ancien layout range
	 * dans NOK), retrouve par son nom ensuite. En DRY, rien n'est cree : null.
	 */
	private IRPTableLayout copiedLayout(TableUpdate t, IRPTableView view) {
		IRPTableLayout copy = (IRPTableLayout) find(t.newLayout(), Kind.LAYOUT);
		if (copy != null) return copy;
		String refName = AnalysisTablesPlan.byBase(t.cloneOf()).newLayout();
		log("  copie du layout " + refName + " -> " + t.newLayout());
		IRPTableLayout ref = (IRPTableLayout) find(refName, Kind.LAYOUT);
		if (dryRun) {
			log("  (la suite porte sur la copie, creee hors DRY)");
			return null;
		}
		if (ref == null) {
			log("  ATTENTION layout de reference introuvable : " + refName);
			return null;
		}
		copy = (IRPTableLayout) ref.clone(t.newLayout(), view.getOwner());
		view.setItsTableLayout(copy);
		// labels de contexte : ceux de la reference sont remplaces par ceux du nouveau motif
		for (int i = 0; i < copy.getColumnCount(); i++) {
			String label = t.contextLabels().get(copy.getColumnContext(i));
			if (label != null) copy.setColumnContext(i, label);
		}
		// l'ancien layout n'est plus utilise par la vue : range dans NOK
		IRPModelElement old = find(t.replacedLayout(), Kind.LAYOUT);
		IRPModelElement nok = monitoring.findNestedElement(MonitoringPlan.NOK, "Package");
		if (old != null && nok != null) {
			old.setOwner(nok);
			log("  ancien layout " + t.replacedLayout() + " range dans NOK");
		}
		return copy;
	}

	/**
	 * Remplace le getter d'une colonne apres verification de son nom (nom apres renommage si le
	 * plan renomme la colonne).
	 */
	private void setGetter(IRPTableLayout layout, int index, Getter g, String plannedName) {
		String header = layout.getColumnName(index);
		// en DRY, la colonne n'a pas ete renommee : le nom prevu par le plan tient lieu de nom actuel
		if (dryRun && g.header().equals(plannedName)) header = plannedName;
		if (header == null || !header.trim().equalsIgnoreCase(g.header().trim())) {
			log("  ATTENTION colonne " + index + " = '" + header + "', attendu '" + g.header()
					+ "' : getter non modifie");
			return;
		}
		log("  getter colonne " + index + " '" + g.header() + "' (" + g.cellType() + ")"
				+ (g.convert() ? ", colonne convertie en User Defined Method" : ""));
		if (dryRun) return;
		if (g.convert()) {
			layout.setColumnType(index, AnalysisTablesPlan.USER_DEFINED_METHOD);
			layout.setColumnProperty(index, AnalysisTablesPlan.IMPLEMENTATION);
		}
		layout.setColumnImplementationCellType(index, g.cellType());
		layout.setColumnImplementationImports(index, AnalysisTablesPlan.IMPORTS);
		layout.setColumnImplementationGetterCode(index, g.code());
	}

	/**
	 * Vignette de la table : son lien ouvre la table mise a jour, son texte libre est fixe.
	 * Pour Logical ICD, la vignette est reprise de l'ancienne table.
	 */
	private void tile(TableUpdate t, IRPTableView view) {
		IRPHyperLink link = OrganizeMonitoring.hyperLinkOf(view);
		if (link == null && "LogicalICD".equals(t.base())) {
			IRPModelElement oldView = find(OLD_LOGICAL_ICD_TILE_VIEW, Kind.VIEW);
			link = oldView == null ? null : OrganizeMonitoring.hyperLinkOf(oldView);
			if (link != null) {
				log("  vignette reprise de " + OLD_LOGICAL_ICD_TILE_VIEW + " (ancien profil)");
				if (!dryRun) link.setOwner(view);
			}
		}
		if (link == null) {
			// table ajoutee a la page : son hyperlien est cree, il ouvre la table
			log("  vignette creee : hyperlien '" + t.label() + "'");
			if (dryRun) return;
			link = (IRPHyperLink) view.addNewAggr("HyperLink", t.label());
			if (link == null) {
				log("  ATTENTION hyperlien non cree : la table restera sans vignette");
				return;
			}
			link.setTarget(view);
		}
		openUpdatedTable(link, view, t.newView());
		log("  vignette : texte '" + t.label() + "'");
		if (!dryRun) link.setDisplayOption(HYPNameType.RP_HYP_FREETEXT, t.label());
	}

	/**
	 * Redirige le lien de la vignette vers la table mise a jour s'il ouvre une autre vue
	 * (comparaison par GUID : deux objets Java peuvent designer le meme element).
	 */
	private void openUpdatedTable(IRPHyperLink link, IRPTableView view, String viewName) {
		IRPModelElement target = targetOf(link);
		if (target != null && view.getGUID().equals(target.getGUID())) return;
		log("  lien : ouvrait " + (target == null ? "(rien)" : "'" + target.getName() + "'") + ", ouvre '" + viewName + "'");
		if (!dryRun) link.setTarget(view);
	}

	/** Cible d'un hyperlien, ou null (adresse web, cible supprimee). */
	private static IRPModelElement targetOf(IRPHyperLink link) {
		try {
			return link.getTarget();
		} catch (RhapsodyRuntimeException e) {
			return null;
		}
	}

	/**
	 * Range la vue et son layout dans OK/Analysis Tables Page s'ils sont ailleurs (tables ajoutees
	 * a la page : OK, OK/Other Tables, TBD).
	 */
	private void storeInPageFolder(IRPModelElement view, IRPModelElement layout) {
		IRPModelElement folder = pageFolder();
		if (folder == null) {
			log("  ATTENTION dossier " + AnalysisTablesPlan.PAGE_FOLDER + " introuvable : table non rangee");
			return;
		}
		for (IRPModelElement e : List.of(view, layout)) {
			IRPModelElement owner = e.getOwner();
			if (owner != null && folder.getGUID().equals(owner.getGUID())) continue;
			log("  '" + e.getName() + "' rangee dans " + AnalysisTablesPlan.PAGE_FOLDER
					+ (owner == null ? "" : " (etait dans " + owner.getName() + ")"));
			if (!dryRun) e.setOwner(folder);
		}
	}

	/** Dossier OK/Analysis Tables Page, ou null. */
	private IRPModelElement pageFolder() {
		IRPModelElement current = monitoring;
		for (String part : AnalysisTablesPlan.PAGE_FOLDER.split("/")) {
			current = current.findNestedElement(part, "Package");
			if (current == null) return null;
		}
		return current;
	}

	/** Lignes definies par le motif de contexte et colonnes rattachees a un label du motif. */
	private void restructure(Restructure r, IRPTableLayout layout) {
		if (r == null) return;
		if (r.clearElementTypes()) {
			log("  types d'elements retires : le motif de contexte definit les lignes");
			if (!dryRun) {
				if (app == null) {
					log("  ATTENTION types d'elements laisses (pas d'application Rhapsody)");
				} else {
					// collection vide : plus aucun type d'element
					IRPCollection none = app.createNewCollection();
					layout.setElementTypes(none);
				}
			}
		}
		for (Map.Entry<Integer, String> c : r.columnContexts().entrySet()) {
			log("  colonne " + c.getKey() + " : contexte '" + c.getValue() + "'");
			if (!dryRun) layout.setColumnContext(c.getKey(), c.getValue());
		}
	}

	/**
	 * Vue en double de Functional Decomposition (meme layout) : rangee dans NOK, sans vignette.
	 * Elle n'est deplacee que si elle utilise bien le layout de Functional Decomposition.
	 */
	void storeDuplicateView() {
		IRPModelElement duplicate = find(AnalysisTablesPlan.DUPLICATE_VIEW, Kind.VIEW);
		if (duplicate == null) return;
		IRPModelElement nok = monitoring.findNestedElement(MonitoringPlan.NOK, "Package");
		IRPModelElement owner = duplicate.getOwner();
		if (nok == null || (owner != null && nok.getGUID().equals(owner.getGUID()))) return;
		TableUpdate fd = AnalysisTablesPlan.byBase("FunctionalDecomposition");
		IRPTableLayout layout = OrganizeMonitoring.layoutOf((IRPTableView) duplicate);
		String name = layout == null ? null : layout.getName();
		if (name == null || !(name.equals(fd.oldLayout()) || name.equals(fd.newLayout()))) {
			log("  ATTENTION vue '" + duplicate.getName() + "' laissee en place : layout inattendu (" + name + ")");
			return;
		}
		log("== Vue en double '" + duplicate.getName() + "' rangee dans NOK");
		if (!dryRun) duplicate.setOwner(nok);
	}

	// ------------------------------------------------------------------ page

	/** Page Analysis Tables en matrice (dessin commun avec la page Home : ImagePage). */
	static final ImagePage.Spec PAGE = new ImagePage.Spec(AnalysisTablesPlan.PAGE, AnalysisTablesPlan.MATRIX_X,
			AnalysisTablesPlan.MATRIX_Y, AnalysisTablesPlan.MATRIX_W, AnalysisTablesPlan.MATRIX_H,
			AnalysisTablesPlan.PAGE_BACKGROUND, AnalysisTablesPlan.PAGE_BACKGROUND_COMMENT, null,
			AnalysisTablesPlan.PAGE_IMAGE_DIR);

	/**
	 * Refait la page : anciennes bandes et anciennes vignettes retirees, fond, une vignette par
	 * table. Le lien Home de la page (hors de la matrice) est garde : son dessin est deplace et
	 * affiche par l'image du bouton Home.
	 */
	void layoutPage(String imageDir) {
		log("== Page " + AnalysisTablesPlan.PAGE);
		IRPModelElement found = find(AnalysisTablesPlan.PAGE, Kind.DIAGRAM);
		if (!(found instanceof IRPDiagram page)) {
			log("  ATTENTION page introuvable : " + AnalysisTablesPlan.PAGE);
			return;
		}
		if (app == null) {
			log("  ATTENTION page non refaite (pas d'application Rhapsody)");
			return;
		}
		List<ImagePage.Tile> tiles = new ArrayList<>();
		for (PageTile t : AnalysisTablesPlan.PAGE_TILES) {
			tiles.add(new ImagePage.Tile(t.label(), t.image(), t.x(), t.y(), t.w(), t.h()));
		}
		PageTile h = AnalysisTablesPlan.HOME_LINK;
		List<ImagePage.Tile> keptLinks = List.of(new ImagePage.Tile(h.label(), h.image(), h.x(), h.y(), h.w(), h.h()));
		new ImagePage(app, monitoring, dryRun, new ImagePage.Report() {
			@Override
			public void log(String line) {
				UpdateAnalysisTables.this.log(line);
			}

			@Override
			public void error() {
				errors++;
			}
		}).layout(page, PAGE, tiles, keptLinks, imageDir, tableLinkGuids(), this::tableLink);
	}

	/** Vue d'une table, sous son nouveau nom ou, avant mise a jour (DRY), sous l'ancien. */
	private IRPModelElement viewOf(TableUpdate t) {
		IRPModelElement view = find(t.newView(), Kind.VIEW);
		return view != null ? view : find(t.oldView(), Kind.VIEW);
	}

	/** Hyperlien de la table d'une vignette, d'apres son libelle ; null s'il n'existe pas encore. */
	private IRPHyperLink tableLink(String label) {
		TableUpdate t = AnalysisTablesPlan.byLabel(label);
		IRPModelElement view = t == null ? null : viewOf(t);
		return view == null ? null : OrganizeMonitoring.hyperLinkOf(view);
	}

	/**
	 * GUID des hyperliens des tables de la page : leurs dessins sont les anciennes vignettes. La
	 * vignette Logical ICD de l'ancien profil (sous LogicalICDView) en fait partie tant qu'elle
	 * n'a pas ete reprise (DRY).
	 */
	private Set<String> tableLinkGuids() {
		Set<String> guids = new HashSet<>();
		for (TableUpdate t : AnalysisTablesPlan.TABLES) {
			IRPModelElement view = viewOf(t);
			IRPHyperLink link = view == null ? null : OrganizeMonitoring.hyperLinkOf(view);
			if (link != null) guids.add(link.getGUID());
		}
		IRPModelElement old = find(OLD_LOGICAL_ICD_TILE_VIEW, Kind.VIEW);
		IRPHyperLink oldLink = old == null ? null : OrganizeMonitoring.hyperLinkOf(old);
		if (oldLink != null) guids.add(oldLink.getGUID());
		return guids;
	}

	/** Sous-requete des fonctions : renommee, motif SafranML v2. */
	void updateFunctionQuery() {
		log("== Sous-requete " + AnalysisTablesPlan.FUNCTION_QUERY_OLD);
		String newName = AnalysisTablesPlan.FUNCTION_QUERY_OLD + AnalysisTablesPlan.LAYOUT_SUFFIX;
		IRPModelElement query = find(newName, Kind.LAYOUT);
		if (query == null) query = find(AnalysisTablesPlan.FUNCTION_QUERY_OLD, Kind.LAYOUT);
		if (query == null) {
			log("  ATTENTION sous-requete introuvable");
			return;
		}
		rename(query, newName);
		log("  motif : " + AnalysisTablesPlan.FUNCTION_QUERY_PATTERN);
		if (!dryRun) query.setPropertyValue(AnalysisTablesPlan.QUERY_CONTEXT_PATTERN,
				AnalysisTablesPlan.FUNCTION_QUERY_PATTERN);
	}

	private void rename(IRPModelElement e, String name) {
		if (name.equals(e.getName())) return;
		log("  renomme '" + e.getName() + "' -> '" + name + "'");
		if (!dryRun) e.setName(name);
	}

	/** Element de Monitoring ou de ses dossiers, par nom et nature. */
	private IRPModelElement find(String name, Kind kind) {
		return name == null ? null : OrganizeMonitoring.findInPackage(monitoring, name, kind);
	}

	/** Ferme la transaction ; Rhapsody leve une exception si rien n'a ete modifie. */
	private static void closeUndoTransaction(IRPApplication app) {
		try {
			app.endUndoTransaction();
		} catch (RhapsodyRuntimeException e) {
			System.out.println("(transaction : " + e.getMessage() + ")");
		}
	}
}
