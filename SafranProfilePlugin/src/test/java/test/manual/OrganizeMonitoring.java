package test.manual;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.telelogic.rhapsody.core.HYPNameType;
import com.telelogic.rhapsody.core.IRPApplication;
import com.telelogic.rhapsody.core.IRPCollection;
import com.telelogic.rhapsody.core.IRPDiagram;
import com.telelogic.rhapsody.core.IRPGraphElement;
import com.telelogic.rhapsody.core.IRPGraphNode;
import com.telelogic.rhapsody.core.IRPGraphicalProperty;
import com.telelogic.rhapsody.core.IRPHyperLink;
import com.telelogic.rhapsody.core.IRPModelElement;
import com.telelogic.rhapsody.core.IRPPackage;
import com.telelogic.rhapsody.core.IRPProject;
import com.telelogic.rhapsody.core.IRPTableLayout;
import com.telelogic.rhapsody.core.IRPTableView;
import com.telelogic.rhapsody.core.RhapsodyAppServer;
import com.telelogic.rhapsody.core.RhapsodyRuntimeException;

import test.manual.MonitoringPlan.DiagramIndex;
import test.manual.MonitoringPlan.HomeTile;
import test.manual.MonitoringPlan.Kind;
import test.manual.MonitoringPlan.Move;
import tools.OpenToolDocumentation;

/**
 * Programme de test : range le package Monitoring du profil, refait la page Home en
 * matrice Viewpoints x Views et met a jour l'adresse de la vignette Tool Documentation.
 *
 * <p><b>Pourquoi un programme et pas une modification du .sbsx</b> : chaque
 * element du profil porte un identifiant attribue par le serveur RMM
 * (_rmmServerID). Un element cree en editant le fichier n'en aurait pas ;
 * cree par l'API dans Rhapsody connecte, il en recoit un.</p>
 *
 * <p><b>Etapes</b> (le plan est dans MonitoringPlan) :</p>
 * <ol>
 *   <li>cree les dossiers OK/Diagram Indexes/A..D, OK/Analysis Tables Page,
 *       OK/Other Tables (NOK et TBD existent deja) ;</li>
 *   <li>deplace les vues de la racine de Monitoring dans leur dossier ; le
 *       layout d'une vue la suit s'il est aussi a la racine. Ce qui est deja
 *       dans OK, NOK ou TBD n'est pas touche ;</li>
 *   <li>cree les tables d'index manquantes (copie de la vue et du layout
 *       "Logical Sequence diagrams", type d'element = New Term du diagramme),
 *       avec leur hyperlien ;</li>
 *   <li>page Home : retire les vignettes des tables d'index et le decor des anciennes
 *       bandes, pose le fond de la matrice (une image), puis une vignette par table
 *       (image seule : pictogramme et libelle compris). Operational Flowchart n'a plus
 *       de vignette pour le moment. La colonne de droite n'est pas touchee ;</li>
 *   <li>vignette Tool Documentation : nouvelle adresse de la page de documentation
 *       (le bouton de la barre d'outils lit cette adresse, il suit sans changement).</li>
 * </ol>
 *
 * <p><b>Idempotent</b> : un element deja range ou deja cree est saute, on peut
 * relancer le programme.</p>
 *
 * <p><b>Arguments</b> : DRY affiche ce qui serait fait sans rien modifier. Un autre
 * argument donne le dossier des images de la page Home (par defaut Icons/Home/Grid a
 * cote du fichier .rpyx du profil) : utile si le profil est ouvert depuis un dossier
 * qui ne contient pas ces images. Rhapsody copie les images dans le diagramme : le
 * dossier n'est plus necessaire ensuite.</p>
 *
 * <p><b>Utilisation</b> : ouvrir le profil SafranArchitectureProfile dans
 * Rhapsody (connecte au serveur), puis Run As, Java Application (d'abord avec
 * DRY). Toutes les modifications sont dans UNE transaction : un seul Ctrl+Z
 * les annule. Enregistrer ensuite le profil dans Rhapsody.</p>
 */
public class OrganizeMonitoring {

	/**
	 * Proprietes d'affichage d'une vignette, posees sur son element graphique (comme sur les
	 * vignettes d'origine) : image seule, sans le nom, le libelle etant dans l'image.
	 */
	static final String[][] TILE_PROPERTIES = {
			{ "General.Graphics.EnableImageView", "True" },
			{ "General.Graphics.ImageViewLayout", "ImageOnly" },
			{ "General.Graphics.ImageOnlyShowName", "False" } };

	/** Disposition de l'image d'une vignette (valeur de IRPGraphElement.ImageLayout). */
	static final String IMAGE_ONLY_WITHOUT_NAME = "Image Only Without Name";

	/** Couleur du fond gris de la colonne de droite : ce decor-la n'est jamais retire. */
	static final String RIGHT_PANEL_FILL = "230,230,230";

	/** Tolerance (pixels) pour dire qu'un element est dans la zone de la matrice. */
	private static final int TOLERANCE = 2;

	private final IRPApplication app;
	private final boolean dryRun;
	private final IRPPackage monitoring;
	/** Compte rendu : chaque ligne est affichee tout de suite (progression visible meme en cas d'arret). */
	private final List<String> report = new ArrayList<>();
	/** Nombre d'elements laisses en place a cause d'une erreur Rhapsody. */
	private int errors;

	public OrganizeMonitoring(IRPApplication app, IRPPackage monitoring, boolean dryRun) {
		this.app = app;
		this.monitoring = monitoring;
		this.dryRun = dryRun;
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
		IRPProject project = app.activeProject();
		IRPModelElement found = project.findNestedElementRecursive("Monitoring", "Package");
		if (!(found instanceof IRPPackage)) {
			System.out.println("Package Monitoring introuvable : ouvrir le profil SafranArchitectureProfile.");
			return;
		}
		if (imageDir == null) imageDir = defaultImageDir(project);
		OrganizeMonitoring job = new OrganizeMonitoring(app, (IRPPackage) found, dry);
		System.out.println(dry ? "== DRY : aucune modification" : "== Modification du profil");
		System.out.println("Images de la page Home : " + imageDir);
		if (!dry) app.startUndoTransaction();
		try {
			job.organize();
			job.createMissingIndexes();
			job.layoutHome(imageDir);
			job.updateDocumentationLink();
		} catch (RuntimeException e) {
			// erreur imprevue : le compte rendu deja affiche montre ou le programme s'est arrete
			job.log("ARRET : " + e);
			job.errors++;
		} finally {
			if (!dry) closeUndoTransaction(app);
		}
		System.out.println("== Termine : " + job.errors + " erreur(s). Relancer le programme reprend la ou il s'est arrete.");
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

	// ------------------------------------------------------------ 1 et 2 : rangement

	/**
	 * Cree les dossiers puis deplace les elements de la racine de Monitoring.
	 * Une erreur Rhapsody sur un element est signalee et l'element laisse en place :
	 * les suivants sont traites.
	 */
	public void organize() {
		for (Move m : MonitoringPlan.moves()) {
			try {
				move(m);
			} catch (RhapsodyRuntimeException e) {
				log("  ERREUR sur '" + m.name() + "' : " + e.getMessage() + " (laisse en place)");
				errors++;
			}
		}
	}

	/** Deplace un element du plan, avec le layout de la vue s'il est a la racine. */
	private void move(Move m) {
		IRPModelElement el = findChild(monitoring, m.name(), m.kind());
		if (el == null) {
			// absent de la racine : deja range (relance) ou supprime entre temps
			log("  deja range ou absent : " + m.name());
			if (m.kind() == Kind.VIEW) recoverLayout(m.name());
			return;
		}
		IRPPackage target = folder(m.folder());
		log("  deplace " + m.kind() + " '" + m.name() + "' -> " + m.folder());
		if (dryRun) return;
		// le layout d'une vue la suit s'il est a la racine (lu avant le deplacement) ;
		// une vue sans layout (ex. Circuit diagrams) est deplacee seule
		IRPTableLayout layout = el instanceof IRPTableView v ? layoutOf(v) : null;
		el.setOwner(target);
		if (layout != null && isChildOfMonitoring(layout)) {
			layout.setOwner(target);
			log("      avec son layout '" + layout.getName() + "'");
		}
	}

	/**
	 * Relance apres un arret : une vue deja rangee dont le layout est reste a la racine
	 * retrouve son layout a cote d'elle.
	 */
	private void recoverLayout(String viewName) {
		IRPModelElement view = findInPackage(monitoring, viewName, Kind.VIEW);
		if (!(view instanceof IRPTableView v)) return;
		IRPTableLayout layout = layoutOf(v);
		if (layout == null || !isChildOfMonitoring(layout) || isChildOfMonitoring(view)) return;
		log("      layout '" + layout.getName() + "' reste a la racine : range a cote de sa vue");
		if (!dryRun) layout.setOwner(view.getOwner());
	}

	/**
	 * Layout d'une vue, ou null. Rhapsody leve "Erreur non specifiee" au lieu de rendre
	 * null quand la vue n'a pas de layout (cas de la vue Circuit diagrams du profil).
	 */
	public static IRPTableLayout layoutOf(IRPTableView view) {
		try {
			return view.getItsTableLayout();
		} catch (RhapsodyRuntimeException e) {
			return null;
		}
	}

	/**
	 * Dossier designe par un chemin relatif a Monitoring ("OK/Diagram Indexes/A - Operational"),
	 * cree s'il manque (en DRY, rien n'est cree : la methode renvoie null).
	 */
	IRPPackage folder(String path) {
		IRPPackage current = monitoring;
		for (String part : path.split("/")) {
			IRPModelElement next = current.findNestedElement(part, "Package");
			if (next instanceof IRPPackage p) {
				current = p;
			} else {
				log("  cree le dossier " + path);
				if (dryRun) return null;
				current = current.addNestedPackage(part);
			}
		}
		return current;
	}

	// ------------------------------------------------------------ 3 et 4 : tables d'index

	/** Cree les tables d'index manquantes. */
	public void createMissingIndexes() {
		IRPTableView template = (IRPTableView) findRecursive(MonitoringPlan.TEMPLATE_VIEW, Kind.VIEW);
		if (template == null) log("  ATTENTION vue modele introuvable : " + MonitoringPlan.TEMPLATE_VIEW);
		for (DiagramIndex d : MonitoringPlan.DIAGRAM_INDEX_TABLES) {
			try {
				indexTable(template, d);
			} catch (RhapsodyRuntimeException e) {
				log("  ERREUR sur la table '" + d.view() + "' : " + e.getMessage());
				errors++;
			}
		}
	}

	/** Cree une table d'index si elle manque (une table existante n'est pas touchee). */
	private void indexTable(IRPTableView template, DiagramIndex d) {
		if (findRecursive(d.view(), Kind.VIEW) != null) return;
		if (!d.created()) {
			log("  ATTENTION table introuvable : " + d.view());
			return;
		}
		log("  cree la table '" + d.view() + "' (type " + d.elementType() + ") dans "
				+ MonitoringPlan.levelFolder(d.level()));
		if (dryRun || template == null) return;
		createIndex(template, d);
	}

	/** Copie la vue modele et son layout, regle le type d'element et l'hyperlien. */
	private IRPTableView createIndex(IRPTableView template, DiagramIndex d) {
		IRPPackage target = folder(MonitoringPlan.levelFolder(d.level()));
		IRPTableLayout templateLayout = layoutOf(template);
		if (templateLayout == null) {
			log("  ATTENTION la vue modele n'a pas de layout : '" + d.view() + "' non creee");
			return null;
		}
		// layout : copie du modele, liste le New Term du diagramme
		IRPTableLayout layout = (IRPTableLayout) templateLayout.clone(d.layoutName(), target);
		IRPCollection types = app.createNewCollection();
		types.setSize(1);
		types.setString(1, d.elementType()); // collections Rhapsody : indices a partir de 1
		layout.setElementTypes(types);
		// vue : copie du modele, pointee sur le nouveau layout
		IRPTableView view = (IRPTableView) template.clone(d.view(), target);
		view.setItsTableLayout(layout);
		// la copie emporte l'hyperlien du modele : il est redirige vers la nouvelle vue
		IRPHyperLink link = hyperLinkOf(view);
		if (link == null) link = (IRPHyperLink) view.addNewAggr("HyperLink", d.view());
		link.setTarget(view);
		link.setDisplayOption(HYPNameType.RP_HYP_NAMETEXT, "");
		return view;
	}

	// ------------------------------------------------------------ 5 : page Home

	/** Dossier des images par defaut : Icons/Home/Grid a cote du fichier .rpyx du profil. */
	static String defaultImageDir(IRPProject project) {
		return new File(project.getCurrentDirectory(), MonitoringPlan.HOME_IMAGE_DIR).getPath();
	}

	/**
	 * Page Home en matrice. Ordre des operations : un element ajoute apres un autre est
	 * dessine au-dessus, donc on retire les anciennes vignettes, on pose le fond, puis
	 * les vignettes. Rien n'est modifie si une image manque.
	 *
	 * @param imageDir dossier contenant Background.png et l'image de chaque vignette
	 */
	public void layoutHome(String imageDir) {
		IRPDiagram home = (IRPDiagram) findChild(monitoring, "Home", Kind.DIAGRAM);
		if (home == null) {
			log("  ATTENTION diagramme Home introuvable");
			return;
		}
		List<String> missing = missingImages(imageDir);
		if (!missing.isEmpty()) {
			log("  ERREUR images introuvables dans " + imageDir + " : " + missing);
			log("  page Home non modifiee : recuperer le dossier SafranArchitectureProfile/"
					+ MonitoringPlan.HOME_IMAGE_DIR + " du depot, ou donner son chemin en argument");
			errors++;
			return;
		}
		removeOldContent(home);
		String background = new File(imageDir, MonitoringPlan.HOME_BACKGROUND).getAbsolutePath();
		log("  fond de la matrice -> " + MonitoringPlan.MATRIX_X + "," + MonitoringPlan.MATRIX_Y + " "
				+ MonitoringPlan.MATRIX_W + "x" + MonitoringPlan.MATRIX_H);
		if (!dryRun) {
			try {
				home.addImage(background, MonitoringPlan.MATRIX_X, MonitoringPlan.MATRIX_Y,
						MonitoringPlan.MATRIX_W, MonitoringPlan.MATRIX_H);
			} catch (RhapsodyRuntimeException e) {
				// les vignettes sont posees quand meme : la page reste utilisable
				log("  ERREUR fond de la matrice : " + e.getMessage());
				errors++;
			}
		}
		for (HomeTile t : MonitoringPlan.HOME_TILES) {
			try {
				placeTile(home, t, imageDir);
			} catch (RhapsodyRuntimeException e) {
				log("  ERREUR vignette '" + t.view() + "' : " + e.getMessage()
						+ " (a poser a la main : glisser son hyperlien sur la page Home)");
				errors++;
			}
		}
	}

	/** Images attendues absentes du dossier (fond et vignettes). */
	static List<String> missingImages(String imageDir) {
		List<String> names = new ArrayList<>();
		names.add(MonitoringPlan.HOME_BACKGROUND);
		for (HomeTile t : MonitoringPlan.HOME_TILES) names.add(t.image());
		List<String> missing = new ArrayList<>();
		for (String n : names) {
			if (!new File(imageDir, n).isFile()) missing.add(n);
		}
		return missing;
	}

	/**
	 * Retire de la page Home les vignettes des tables d'index (Operational Flowchart compris)
	 * et le decor situe dans la zone de la matrice : anciennes bandes, titres, fond d'un
	 * passage precedent. Le reste (colonne de droite) est laisse en place.
	 */
	private void removeOldContent(IRPDiagram home) {
		Set<String> indexLinks = indexLinkGuids();
		List<IRPGraphElement> removed = new ArrayList<>();
		int tiles = 0;
		for (Object o : home.getGraphicalElements().toList()) {
			IRPGraphElement ge = (IRPGraphElement) o;
			IRPModelElement model = modelOf(ge);
			if (model != null) {
				if (indexLinks.contains(model.getGUID())) {
					removed.add(ge);
					tiles++;
				}
				continue;
			}
			int[] b = boundsOf(ge);
			if (isMatrixDecor(ge, b)) {
				removed.add(ge);
				log("    decor retire : " + b[0] + "," + b[1] + " " + b[2] + "x" + b[3]);
			} else {
				log("    decor laisse en place : " + (b == null ? "position inconnue" : b[0] + "," + b[1] + " " + b[2] + "x" + b[3]));
			}
		}
		log("  page Home : " + tiles + " vignette(s) de table d'index et " + (removed.size() - tiles)
				+ " element(s) de decor retires");
		if (dryRun || removed.isEmpty()) return;
		IRPCollection c = app.createNewCollection();
		for (IRPGraphElement ge : removed) c.addGraphicalItem(ge);
		home.removeGraphElements(c);
	}

	/** GUID des hyperliens des tables d'index presentes dans le profil. */
	private Set<String> indexLinkGuids() {
		Set<String> guids = new HashSet<>();
		for (DiagramIndex d : MonitoringPlan.DIAGRAM_INDEX_TABLES) {
			IRPModelElement view = findRecursive(d.view(), Kind.VIEW);
			IRPHyperLink link = view == null ? null : hyperLinkOf(view);
			if (link != null) guids.add(link.getGUID());
		}
		return guids;
	}

	/**
	 * Element sans element de modele, entierement dans la zone de la matrice ; le fond gris
	 * de la colonne de droite est toujours garde, meme si sa position etait mal lue.
	 */
	static boolean isMatrixDecor(IRPGraphElement ge, int[] b) {
		if (b == null || b[2] <= 0 || b[3] <= 0) return false;
		boolean inside = b[0] >= MonitoringPlan.MATRIX_X - TOLERANCE && b[1] >= MonitoringPlan.MATRIX_Y - TOLERANCE
				&& b[0] + b[2] <= MonitoringPlan.MATRIX_X + MonitoringPlan.MATRIX_W + TOLERANCE
				&& b[1] + b[3] <= MonitoringPlan.MATRIX_Y + MonitoringPlan.MATRIX_H + TOLERANCE;
		return inside && !RIGHT_PANEL_FILL.equals(propertyOf(ge, "Format.Rectangle.Fill.FillColor"));
	}

	/** Element de modele represente, ou null (forme libre, texte, image). */
	static IRPModelElement modelOf(IRPGraphElement ge) {
		try {
			return ge.getModelObject();
		} catch (RhapsodyRuntimeException e) {
			return null;
		}
	}

	/**
	 * Rectangle {x, y, largeur, hauteur} d'un element graphique, d'apres ses proprietes
	 * graphiques Position ("x,y"), Width et Height ; null si Rhapsody ne les donne pas.
	 */
	static int[] boundsOf(IRPGraphElement ge) {
		try {
			String position = graphical(ge, "Position");
			String width = graphical(ge, "Width");
			String height = graphical(ge, "Height");
			if (position == null || width == null || height == null) return null;
			String[] xy = position.split(",");
			if (xy.length < 2) return null;
			return new int[] { toInt(xy[0]), toInt(xy[1]), toInt(width), toInt(height) };
		} catch (RhapsodyRuntimeException | NumberFormatException e) {
			return null;
		}
	}

	private static String graphical(IRPGraphElement ge, String name) {
		IRPGraphicalProperty p = ge.getGraphicalProperty(name);
		return p == null ? null : p.getValue();
	}

	private static int toInt(String value) {
		return (int) Math.round(Double.parseDouble(value.trim()));
	}

	private static String propertyOf(IRPGraphElement ge, String key) {
		try {
			return ge.getPropertyValue(key);
		} catch (RhapsodyRuntimeException e) {
			return null;
		}
	}

	/** Pose la vignette d'une table : hyperlien de la table, image seule, taille de l'image. */
	private void placeTile(IRPDiagram home, HomeTile t, String imageDir) {
		String where = t.x() + "," + t.y() + " " + t.w() + "x" + t.h();
		IRPModelElement view = findRecursive(t.view(), Kind.VIEW);
		IRPHyperLink link = view == null ? null : hyperLinkOf(view);
		if (link == null) {
			// en DRY, une table a creer n'existe pas encore
			log("  vignette '" + t.view() + "' -> " + where + (dryRun ? " (apres creation)" : " IMPOSSIBLE : pas d'hyperlien"));
			if (!dryRun) errors++;
			return;
		}
		log("  vignette '" + t.view() + "' -> " + where);
		if (dryRun) return;
		IRPGraphNode node = home.addNewNodeForElement(link, t.x(), t.y(), t.w(), t.h());
		for (String[] p : TILE_PROPERTIES) node.setPropertyValue(p[0], p[1]);
		// chemin complet attendu par Rhapsody, meme si le dossier a ete donne en relatif
		node.setSelectedImage(new File(imageDir, t.image()).getAbsolutePath());
		node.setImageLayout(IMAGE_ONLY_WITHOUT_NAME);
		// taille et position fixees en dernier : le choix de l'image peut retailler l'element
		node.setGraphicalProperty("Width", String.valueOf(t.w()));
		node.setGraphicalProperty("Height", String.valueOf(t.h()));
		node.setGraphicalProperty("Position", t.x() + "," + t.y());
	}

	// ------------------------------------------------------------ 6 : documentation

	/**
	 * Adresse de la vignette Tool Documentation (hyperlien du profil, retrouve par son GUID).
	 * Le bouton Open Tool Documentation lit cette adresse au moment du clic.
	 */
	public void updateDocumentationLink() {
		try {
			IRPModelElement found = app.activeProject().findElementByGUID(OpenToolDocumentation.DOCUMENTATION_LINK_GUID);
			if (!(found instanceof IRPHyperLink link)) {
				log("  ATTENTION hyperlien Tool Documentation introuvable");
				return;
			}
			String current = link.getURL();
			if (MonitoringPlan.TOOL_DOCUMENTATION_URL.equals(current == null ? null : current.trim())) {
				log("  Tool Documentation : adresse deja a jour");
				return;
			}
			log("  Tool Documentation : " + current + " -> " + MonitoringPlan.TOOL_DOCUMENTATION_URL);
			if (!dryRun) link.setURL(MonitoringPlan.TOOL_DOCUMENTATION_URL);
		} catch (RhapsodyRuntimeException e) {
			log("  ERREUR Tool Documentation : " + e.getMessage());
			errors++;
		}
	}

	// ------------------------------------------------------------ recherches

	/** Enfant direct d'un package, par nom et nature (une vue et un layout peuvent porter le meme nom). */
	static IRPModelElement findChild(IRPModelElement owner, String name, Kind kind) {
		for (Object o : owner.getNestedElements().toList()) {
			IRPModelElement e = (IRPModelElement) o;
			if (name.equals(e.getName()) && isKind(e, kind)) return e;
		}
		return null;
	}

	/** Element de Monitoring ou de ses dossiers, par nom et nature. */
	IRPModelElement findRecursive(String name, Kind kind) {
		IRPModelElement e = findChild(monitoring, name, kind);
		if (e != null) return e;
		for (Object o : monitoring.getNestedElements().toList()) {
			if (o instanceof IRPPackage p) {
				e = findInPackage(p, name, kind);
				if (e != null) return e;
			}
		}
		return null;
	}

	/** Element d'un package ou de ses sous-packages, par nom et nature (premier trouve). */
	static IRPModelElement findInPackage(IRPPackage p, String name, Kind kind) {
		IRPModelElement e = findChild(p, name, kind);
		if (e != null) return e;
		for (Object o : p.getNestedElements().toList()) {
			if (o instanceof IRPPackage sub) {
				e = findInPackage(sub, name, kind);
				if (e != null) return e;
			}
		}
		return null;
	}

	private static boolean isKind(IRPModelElement e, Kind kind) {
		return switch (kind) {
		case VIEW -> e instanceof IRPTableView;
		case LAYOUT -> e instanceof IRPTableLayout;
		case DIAGRAM -> e instanceof IRPDiagram;
		};
	}

	/** Premier hyperlien agrege par une vue de table (sa vignette), ou null. */
	static IRPHyperLink hyperLinkOf(IRPModelElement view) {
		for (Object o : view.getNestedElements().toList()) {
			if (o instanceof IRPHyperLink h) return h;
		}
		return null;
	}

	private boolean isChildOfMonitoring(IRPModelElement e) {
		// comparaison par GUID : deux objets Java peuvent designer le meme element Rhapsody
		IRPModelElement owner = e.getOwner();
		return owner != null && owner.getGUID().equals(monitoring.getGUID());
	}

	/**
	 * Ferme la transaction ; Rhapsody leve "Transaction was not created" si
	 * rien n'a ete modifie (meme cas que RepositionTreeLinks).
	 */
	private static void closeUndoTransaction(IRPApplication app) {
		try {
			app.endUndoTransaction();
		} catch (RhapsodyRuntimeException e) {
			System.out.println("(transaction : " + e.getMessage() + ")");
		}
	}
}
