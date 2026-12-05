package test.manual;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import com.telelogic.rhapsody.core.IRPApplication;
import com.telelogic.rhapsody.core.IRPCollection;
import com.telelogic.rhapsody.core.IRPComment;
import com.telelogic.rhapsody.core.IRPDiagram;
import com.telelogic.rhapsody.core.IRPGraphElement;
import com.telelogic.rhapsody.core.IRPGraphNode;
import com.telelogic.rhapsody.core.IRPGraphicalProperty;
import com.telelogic.rhapsody.core.IRPHyperLink;
import com.telelogic.rhapsody.core.IRPModelElement;
import com.telelogic.rhapsody.core.IRPPackage;
import com.telelogic.rhapsody.core.RhapsodyRuntimeException;

/**
 * Mise en page d'une page de navigation du profil en matrice : page Home (OrganizeMonitoring)
 * et page Analysis Tables (UpdateAnalysisTables).
 * <ul>
 *   <li>le fond (en-tetes et cellules) est l'image d'un commentaire du package Monitoring,
 *       affiche par son image seule a la place de la matrice ;</li>
 *   <li>chaque vignette est l'hyperlien d'une table, affiche par son image seule (pictogramme
 *       et libelle sont dans l'image), stereotype masque ;</li>
 *   <li>les images sont en JPEG : Rhapsody 10.0.3 ne charge pas le PNG (essai du 04/12/2026) ;</li>
 *   <li>la page est fermee pendant la mise en page puis rouverte : sur une page ouverte,
 *       Rhapsody ne redessine pas l'affichage par image pose par l'API.</li>
 * </ul>
 * Pas d'image libre (IRPDiagram.addImage) : Rhapsody 10.0.3 l'a refusee, en PNG comme en JPEG,
 * et elle garderait le chemin absolu du fichier, faux chez les autres utilisateurs du profil.
 */
final class ImagePage {

	/**
	 * Page a mettre en matrice.
	 *
	 * @param pageName          nom de la page, pour le compte rendu
	 * @param x                 bord gauche de la matrice, en coordonnees de la page
	 * @param y                 bord haut
	 * @param w                 largeur (celle de l'image de fond)
	 * @param h                 hauteur
	 * @param background        image de fond (fichier JPEG du dossier d'images)
	 * @param backgroundComment nom du commentaire de Monitoring qui porte le fond
	 * @param keepFill          couleur de remplissage d'un decor a garder meme dans la matrice
	 *                          (fond gris de la colonne de droite de la Home), ou null
	 * @param imageFolder       dossier des images, relatif au profil (pour le compte rendu)
	 */
	record Spec(String pageName, int x, int y, int w, int h, String background, String backgroundComment,
			String keepFill, String imageFolder) {
	}

	/** Vignette : cle de la table (nom de vue ou libelle), image JPEG, rectangle dans la page. */
	record Tile(String key, String image, int x, int y, int w, int h) {
	}

	/** Compte rendu du programme appelant : chaque ligne est affichee, chaque erreur comptee. */
	interface Report {
		void log(String line);

		void error();
	}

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

	/** Tolerance (pixels) pour dire qu'un element est dans la zone de la matrice. */
	private static final int TOLERANCE = 2;

	private final IRPApplication app;
	private final IRPPackage monitoring;
	private final boolean dryRun;
	private final Report report;
	/** Vrai des que Rhapsody a refuse de masquer le stereotype d'une vignette (un seul avertissement). */
	private boolean stereotypeLeftVisible;

	ImagePage(IRPApplication app, IRPPackage monitoring, boolean dryRun, Report report) {
		this.app = app;
		this.monitoring = monitoring;
		this.dryRun = dryRun;
		this.report = report;
	}

	private void log(String line) {
		report.log(line);
	}

	/**
	 * Met la page en matrice. Ordre des operations : un element ajoute apres un autre est
	 * dessine au-dessus, donc on retire les anciennes vignettes, on pose le fond, puis les
	 * vignettes. Rien n'est modifie si une image manque.
	 *
	 * @param oldTileLinks GUID des hyperliens dont le dessin est une ancienne vignette a retirer
	 * @param linkOf       hyperlien d'une vignette, d'apres sa cle (null s'il n'existe pas encore)
	 * @return false si la page n'a pas ete modifiee (image manquante)
	 */
	boolean layout(IRPDiagram page, Spec spec, List<Tile> tiles, String imageDir, Set<String> oldTileLinks,
			Function<String, IRPHyperLink> linkOf) {
		List<String> missing = missingImages(spec, tiles, imageDir);
		if (!missing.isEmpty()) {
			log("  ERREUR images introuvables dans " + imageDir + " : " + missing);
			log("  page " + spec.pageName() + " non modifiee : recuperer le dossier SafranArchitectureProfile/"
					+ spec.imageFolder() + " du depot, ou donner son chemin en argument");
			report.error();
			return false;
		}
		if (!dryRun) closePage(page);
		List<IRPModelElement> oldBackgrounds = removeOldContent(page, spec, oldTileLinks);
		log("  fond de la matrice -> " + spec.x() + "," + spec.y() + " " + spec.w() + "x" + spec.h());
		addBackground(page, spec, imageDir, oldBackgrounds);
		for (Tile t : tiles) {
			try {
				placeTile(page, spec, t, imageDir, linkOf.apply(t.key()));
			} catch (RhapsodyRuntimeException e) {
				log("  ERREUR vignette '" + t.key() + "' : " + e.getMessage()
						+ " (a poser a la main : glisser son hyperlien sur la page " + spec.pageName() + ")");
				report.error();
			}
		}
		if (!dryRun) openPage(page, spec);
		return true;
	}

	/** Images attendues absentes du dossier (fond et vignettes). */
	static List<String> missingImages(Spec spec, List<Tile> tiles, String imageDir) {
		List<String> names = new ArrayList<>();
		names.add(spec.background());
		for (Tile t : tiles) names.add(t.image());
		List<String> missing = new ArrayList<>();
		for (String n : names) {
			if (!new File(imageDir, n).isFile()) missing.add(n);
		}
		return missing;
	}

	/** Ferme la page si elle est ouverte ; sans effet si elle ne l'est pas. */
	private static void closePage(IRPDiagram page) {
		try {
			page.closeDiagram();
		} catch (RhapsodyRuntimeException e) {
			// page deja fermee : rien a faire
		}
	}

	/** Rouvre la page : Rhapsody la dessine avec les images. */
	private void openPage(IRPDiagram page, Spec spec) {
		try {
			page.openDiagram();
			log("  page " + spec.pageName() + " rouverte");
		} catch (RhapsodyRuntimeException e) {
			log("  page " + spec.pageName() + " a rouvrir a la main pour voir les images (" + e.getMessage() + ")");
		}
	}

	// ------------------------------------------------------------ fond

	/**
	 * Pose le fond de la matrice : le commentaire du package Monitoring, affiche par son image
	 * seule a la place et a la taille de la matrice. Le commentaire des passages precedents est
	 * repris : celui du package Monitoring qui porte ce nom, sinon celui qui etait dessine dans
	 * la matrice. Les doublons de meme nom laisses par un passage precedent sont supprimes.
	 *
	 * @param onPage commentaires de fond trouves sur la page (leurs dessins viennent d'etre retires)
	 */
	private void addBackground(IRPDiagram page, Spec spec, String imageDir, List<IRPModelElement> onPage) {
		String image = new File(imageDir, spec.background()).getAbsolutePath();
		List<IRPModelElement> candidates = new ArrayList<>(namedBackgroundComments(spec));
		for (IRPModelElement c : onPage) {
			if (!containsGuid(candidates, c)) candidates.add(c);
		}
		IRPModelElement comment = candidates.isEmpty() ? null : candidates.get(0);
		for (IRPModelElement extra : candidates) {
			if (extra != comment && spec.backgroundComment().equals(extra.getName())) {
				deleteDuplicate(extra);
			}
		}
		if (dryRun) {
			log(comment == null ? "  fond : commentaire '" + spec.backgroundComment() + "' a creer"
					: "  fond : commentaire '" + comment.getName() + "' repris");
			return;
		}
		IRPGraphNode node = null;
		try {
			if (comment == null) {
				log("  cree le commentaire '" + spec.backgroundComment() + "' (porte l'image de fond)");
				comment = monitoring.addNewAggr("Comment", spec.backgroundComment());
			}
			node = page.addNewNodeForElement(comment, spec.x(), spec.y(), spec.w(), spec.h());
			showImageOnly(node, image, spec.x(), spec.y(), spec.w(), spec.h());
			log("  fond pose : image du commentaire '" + comment.getName() + "'");
		} catch (RhapsodyRuntimeException e) {
			// les vignettes sont posees quand meme : la page reste utilisable
			log("  ERREUR fond de la matrice : " + e.getMessage());
			report.error();
			removeHalfPlaced(page, node);
		}
	}

	/**
	 * Commentaires de fond a la racine du package Monitoring. Recherche par metaclasse : un
	 * commentaire cree au passage precedent n'a pas ete retrouve parmi getNestedElements()
	 * (04/12/2026).
	 */
	private List<IRPModelElement> namedBackgroundComments(Spec spec) {
		List<IRPModelElement> found = new ArrayList<>();
		IRPCollection comments = monitoring.getNestedElementsByMetaClass("Comment", 0);
		if (comments == null) return found;
		for (Object o : comments.toList()) {
			IRPModelElement c = (IRPModelElement) o;
			if (spec.backgroundComment().equals(c.getName())) found.add(c);
		}
		return found;
	}

	/** Supprime un commentaire de fond en double, laisse par un passage precedent. */
	private void deleteDuplicate(IRPModelElement extra) {
		log("  commentaire de fond en double supprime : '" + extra.getName() + "'");
		if (dryRun) return;
		try {
			extra.deleteFromProject();
		} catch (RhapsodyRuntimeException e) {
			log("  (suppression refusee : " + e.getMessage() + ")");
		}
	}

	private static boolean containsGuid(List<IRPModelElement> list, IRPModelElement e) {
		for (IRPModelElement x : list) {
			if (x.getGUID() != null && x.getGUID().equals(e.getGUID())) return true;
		}
		return false;
	}

	/**
	 * Retire le commentaire de fond pose sans son image : sinon une grande note vide resterait
	 * sous les vignettes. S'il ne peut pas etre retire, le passage suivant le retirera.
	 */
	private void removeHalfPlaced(IRPDiagram page, IRPGraphNode node) {
		if (node == null) return;
		try {
			IRPCollection c = app.createNewCollection();
			c.addGraphicalItem(node);
			page.removeGraphElements(c);
			log("  commentaire de fond retire de la page (image refusee)");
		} catch (RhapsodyRuntimeException e) {
			log("  commentaire de fond laisse sur la page (" + e.getMessage() + ")");
		}
	}

	/**
	 * Affiche un element graphique par son image seule, sans nom, a la taille et a la place
	 * donnees (vignettes et commentaire de fond).
	 */
	private static void showImageOnly(IRPGraphNode node, String imagePath, int x, int y, int w, int h) {
		for (String[] p : TILE_PROPERTIES) node.setPropertyValue(p[0], p[1]);
		node.setSelectedImage(imagePath);
		node.setImageLayout(IMAGE_ONLY_WITHOUT_NAME);
		// taille et position fixees en dernier : le choix de l'image peut retailler l'element
		node.setGraphicalProperty("Width", String.valueOf(w));
		node.setGraphicalProperty("Height", String.valueOf(h));
		node.setGraphicalProperty("Position", x + "," + y);
	}

	// ------------------------------------------------------------ ancien contenu

	/**
	 * Retire de la page les anciennes vignettes et le decor situe dans la zone de la matrice :
	 * anciennes bandes, titres, fond d'un passage precedent. Le reste est laisse en place.
	 *
	 * @return commentaires de fond dont le dessin a ete retire (repris par addBackground)
	 */
	private List<IRPModelElement> removeOldContent(IRPDiagram page, Spec spec, Set<String> oldTileLinks) {
		List<IRPGraphElement> removed = new ArrayList<>();
		List<IRPModelElement> backgrounds = new ArrayList<>();
		int tiles = 0;
		for (Object o : page.getGraphicalElements().toList()) {
			IRPGraphElement ge = (IRPGraphElement) o;
			IRPModelElement model = modelOf(ge);
			if (model != null) {
				if (oldTileLinks.contains(model.getGUID())) {
					removed.add(ge);
					tiles++;
				} else if (isBackgroundComment(spec, model, boundsOf(ge))) {
					// fond d'un passage precedent : repose sous les vignettes
					removed.add(ge);
					if (!containsGuid(backgrounds, model)) backgrounds.add(model);
					log("    ancien fond retire (commentaire '" + model.getName() + "')");
				}
				continue;
			}
			int[] b = boundsOf(ge);
			if (isMatrixDecor(spec, ge, b)) {
				removed.add(ge);
				log("    decor retire : " + b[0] + "," + b[1] + " " + b[2] + "x" + b[3]);
			} else {
				log("    decor laisse en place : " + (b == null ? "position inconnue" : b[0] + "," + b[1] + " " + b[2] + "x" + b[3]));
			}
		}
		log("  page " + spec.pageName() + " : " + tiles + " vignette(s) de table et " + (removed.size() - tiles)
				+ " element(s) de decor retires");
		if (dryRun || removed.isEmpty()) return backgrounds;
		IRPCollection c = app.createNewCollection();
		for (IRPGraphElement ge : removed) c.addGraphicalItem(ge);
		page.removeGraphElements(c);
		return backgrounds;
	}

	/**
	 * Commentaire qui porte le fond : un commentaire de ce nom, ou un commentaire dessine dans la
	 * zone de la matrice (le commentaire Check Model de la Home est dans la colonne de droite).
	 *
	 * @param b rectangle {x, y, largeur, hauteur} de son dessin, ou null s'il est inconnu
	 */
	static boolean isBackgroundComment(Spec spec, IRPModelElement model, int[] b) {
		boolean comment = model instanceof IRPComment || "Comment".equals(metaClassOf(model));
		if (!comment) return false;
		if (spec.backgroundComment().equals(model.getName())) return true;
		return b != null && b[0] >= spec.x() - TOLERANCE && b[1] >= spec.y() - TOLERANCE
				&& b[0] < spec.x() + spec.w() && b[1] < spec.y() + spec.h();
	}

	/**
	 * Element sans element de modele, entierement dans la zone de la matrice ; un decor de la
	 * couleur keepFill (fond gris de la colonne de droite de la Home) est toujours garde.
	 */
	static boolean isMatrixDecor(Spec spec, IRPGraphElement ge, int[] b) {
		if (b == null || b[2] <= 0 || b[3] <= 0) return false;
		boolean inside = b[0] >= spec.x() - TOLERANCE && b[1] >= spec.y() - TOLERANCE
				&& b[0] + b[2] <= spec.x() + spec.w() + TOLERANCE && b[1] + b[3] <= spec.y() + spec.h() + TOLERANCE;
		return inside && (spec.keepFill() == null
				|| !spec.keepFill().equals(propertyOf(ge, "Format.Rectangle.Fill.FillColor")));
	}

	private static String metaClassOf(IRPModelElement model) {
		try {
			return model.getMetaClass();
		} catch (RhapsodyRuntimeException e) {
			return null;
		}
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

	// ------------------------------------------------------------ vignettes

	/** Pose une vignette : hyperlien de la table, image seule, taille de l'image. */
	private void placeTile(IRPDiagram page, Spec spec, Tile t, String imageDir, IRPHyperLink link) {
		String where = t.x() + "," + t.y() + " " + t.w() + "x" + t.h();
		if (link == null) {
			// en DRY, une table ou un hyperlien a creer n'existe pas encore
			log("  vignette '" + t.key() + "' -> " + where + (dryRun ? " (apres creation)" : " IMPOSSIBLE : pas d'hyperlien"));
			if (!dryRun) report.error();
			return;
		}
		log("  vignette '" + t.key() + "' -> " + where);
		if (dryRun) return;
		IRPGraphNode node = page.addNewNodeForElement(link, t.x(), t.y(), t.w(), t.h());
		hideStereotype(node, link);
		// chemin complet attendu par Rhapsody, meme si le dossier a ete donne en relatif
		showImageOnly(node, new File(imageDir, t.image()).getAbsolutePath(), t.x(), t.y(), t.w(), t.h());
	}

	/**
	 * Le stereotype de l'hyperlien n'est pas affiche sur la vignette (demande du 04/12/2026) :
	 * des hyperliens portent un New Term (UseCaseDiagramTableViewHyperLink...) que Rhapsody
	 * affichait au-dessus de l'image, le nom etant masque.
	 * <p>Propriete graphique ShowStereotype : d'apres la Javadoc de setGraphicalProperty, son
	 * nom suffit, sans sujet ni metaclasse. Si Rhapsody la refuse, meme reglage par la propriete
	 * complete ObjectModelGe::metaclasse::ShowStereotype (forme utilisee dans le profil pour
	 * Class et Association), la metaclasse etant le New Term de l'hyperlien s'il en a un.</p>
	 */
	private void hideStereotype(IRPGraphNode node, IRPHyperLink link) {
		try {
			node.setGraphicalProperty("ShowStereotype", "None");
			return;
		} catch (RhapsodyRuntimeException e) {
			// propriete graphique absente pour cet element : essai par la propriete complete
		}
		try {
			node.setPropertyValue("ObjectModelGe." + metaClassForProperties(link) + ".ShowStereotype", "None");
		} catch (RhapsodyRuntimeException e) {
			// affichage seulement : la vignette reste posee et utilisable
			if (!stereotypeLeftVisible) {
				log("  ATTENTION stereotype des vignettes laisse visible (" + e.getMessage() + ")");
			}
			stereotypeLeftVisible = true;
		}
	}

	/** Metaclasse sous laquelle Rhapsody range les proprietes de l'element : son New Term s'il en a un. */
	private static String metaClassForProperties(IRPModelElement element) {
		try {
			String newTerm = element.getUserDefinedMetaClass();
			if (newTerm != null && !newTerm.isEmpty()) return newTerm;
			String metaClass = element.getMetaClass();
			if (metaClass != null && !metaClass.isEmpty()) return metaClass;
		} catch (RhapsodyRuntimeException e) {
			// metaclasse illisible : celle des hyperliens
		}
		return "HyperLink";
	}
}
