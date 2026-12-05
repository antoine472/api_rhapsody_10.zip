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
import com.telelogic.rhapsody.core.IRPStereotype;
import com.telelogic.rhapsody.core.RhapsodyRuntimeException;

/**
 * Mise en page d'une page de navigation du profil en matrice : page Home (OrganizeMonitoring)
 * et page Analysis Tables (UpdateAnalysisTables).
 * <ul>
 *   <li>le fond (en-tetes et cellules) est l'image d'un commentaire du package Monitoring,
 *       affiche par son image seule a la place de la matrice ;</li>
 *   <li>chaque vignette est l'hyperlien d'une table, affiche par son image seule (pictogramme
 *       et libelle sont dans l'image), stereotype masque (Display Options &gt; Stereotype : None) ;</li>
 *   <li>un lien hors de la matrice (lien Home de la page Analysis Tables) peut etre garde : son
 *       dessin est deplace, retaille et affiche par l'image d'un bouton ;</li>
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

	/**
	 * Reglage d'affichage du stereotype d'un dessin (Display Options &gt; Stereotype) : nom de la
	 * propriete graphique et de la propriete ObjectModelGe::metaclasse::ShowStereotype.
	 */
	static final String SHOW_STEREOTYPE = "ShowStereotype";

	/** Valeur du reglage qui masque le stereotype. */
	static final String NONE = "None";

	/**
	 * Propriete graphique qui affiche le libelle du stereotype au-dessus d'un dessin, dans
	 * Rhapsody 10.0.3 (TRUE par defaut ; nom releve le 05/12/2026 dans la ligne de diagnostic).
	 */
	static final String SHOW_STEREOTYPE_LABEL = "ShowStereotypeLabel";

	/**
	 * Un lien garde (dessin pose a la main) peut ajuster sa boite a son nom : sans nom affiche,
	 * elle ne doit plus bouger.
	 */
	static final String FIT_BOX_TO_TEXT = "General.Graphics.FitBoxToItsTextuals";

	/** Longueur maximale de la ligne de diagnostic des proprietes graphiques. */
	private static final int SAMPLE_MAX = 1500;

	/** Tolerance (pixels) pour dire qu'un element est dans la zone de la matrice. */
	private static final int TOLERANCE = 2;

	private final IRPApplication app;
	private final IRPPackage monitoring;
	private final boolean dryRun;
	private final Report report;
	/** Dessins dont le stereotype a ete masque, ou laisse visible, pendant la mise en page en cours. */
	private int stereotypesHidden;
	private int stereotypesVisible;
	/**
	 * Proprietes graphiques d'un dessin, lues avant tout reglage, pour le compte rendu (une ligne
	 * par page) : celles d'une vignette (hyperlien) de preference.
	 */
	private String graphicalSample;
	private boolean sampleIsLink;
	/** Premiere erreur imprevue pendant le reglage du stereotype (null si aucune). */
	private String stereotypeError;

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
		return layout(page, spec, tiles, List.of(), imageDir, oldTileLinks, linkOf);
	}

	/**
	 * Met la page en matrice et habille les liens gardes hors de la matrice.
	 *
	 * @param keptLinks liens gardes a leur place (cle = texte affiche du lien), avec l'image et le
	 *                  rectangle de leur nouveau dessin
	 * @see #layout(IRPDiagram, Spec, List, String, Set, Function)
	 */
	boolean layout(IRPDiagram page, Spec spec, List<Tile> tiles, List<Tile> keptLinks, String imageDir,
			Set<String> oldTileLinks, Function<String, IRPHyperLink> linkOf) {
		List<String> missing = missingImages(spec, tiles, keptLinks, imageDir);
		if (!missing.isEmpty()) {
			log("  ERREUR images introuvables dans " + imageDir + " : " + missing);
			log("  page " + spec.pageName() + " non modifiee : recuperer le dossier SafranArchitectureProfile/"
					+ spec.imageFolder() + " du depot, ou donner son chemin en argument");
			report.error();
			return false;
		}
		if (!dryRun) closePage(page);
		stereotypesHidden = 0;
		stereotypesVisible = 0;
		graphicalSample = null;
		sampleIsLink = false;
		stereotypeError = null;
		try {
			List<IRPModelElement> oldBackgrounds = removeOldContent(page, spec, oldTileLinks);
			log("  fond de la matrice -> " + spec.x() + "," + spec.y() + " " + spec.w() + "x" + spec.h());
			addBackground(page, spec, imageDir, oldBackgrounds);
			// une erreur, meme imprevue, ne touche que sa vignette : les autres sont posees
			// (05/12/2026 : un arret apres le fond avait laisse la page Home sans vignettes)
			for (Tile t : tiles) {
				try {
					placeTile(page, spec, t, imageDir, linkOf.apply(t.key()));
				} catch (RuntimeException e) {
					log("  ERREUR vignette '" + t.key() + "' : " + messageOf(e)
							+ " (a poser a la main : glisser son hyperlien sur la page " + spec.pageName() + ")");
					report.error();
				}
			}
			for (Tile t : keptLinks) {
				try {
					restyleLink(page, t, imageDir);
				} catch (RuntimeException e) {
					log("  ERREUR lien '" + t.key() + "' : " + messageOf(e) + " (laisse tel quel)");
					report.error();
				}
			}
			if (!dryRun) reportStereotypes();
		} finally {
			// la page est rouverte meme apres un arret imprevu
			if (!dryRun) openPage(page, spec);
		}
		return true;
	}

	/** Images attendues absentes du dossier (fond, vignettes, liens gardes). */
	static List<String> missingImages(Spec spec, List<Tile> tiles, List<Tile> keptLinks, String imageDir) {
		List<String> names = new ArrayList<>();
		names.add(spec.background());
		for (Tile t : tiles) names.add(t.image());
		for (Tile t : keptLinks) names.add(t.image());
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
			// sans ce reglage, Rhapsody ecrit "Comment" au-dessus du fond
			hideStereotype(node, comment);
			log("  fond pose : image du commentaire '" + comment.getName() + "'");
		} catch (RuntimeException e) {
			// les vignettes sont posees quand meme : la page reste utilisable
			log("  ERREUR fond de la matrice : " + messageOf(e));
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
	 * donnees (vignettes, commentaire de fond, liens gardes).
	 */
	private static void showImageOnly(IRPGraphElement ge, String imagePath, int x, int y, int w, int h) {
		for (String[] p : TILE_PROPERTIES) ge.setPropertyValue(p[0], p[1]);
		ge.setSelectedImage(imagePath);
		ge.setImageLayout(IMAGE_ONLY_WITHOUT_NAME);
		// taille et position fixees en dernier : le choix de l'image peut retailler l'element
		ge.setGraphicalProperty("Width", String.valueOf(w));
		ge.setGraphicalProperty("Height", String.valueOf(h));
		ge.setGraphicalProperty("Position", x + "," + y);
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
		// chemin complet attendu par Rhapsody, meme si le dossier a ete donne en relatif
		showImageOnly(node, new File(imageDir, t.image()).getAbsolutePath(), t.x(), t.y(), t.w(), t.h());
		// apres l'image : choisir la disposition de l'image peut remettre l'affichage par defaut
		hideStereotype(node, link);
	}

	// ------------------------------------------------------------ liens gardes

	/**
	 * Habille un lien garde hors de la matrice (lien Home de la page Analysis Tables) : son dessin
	 * actuel est repris, deplace, retaille et affiche par l'image donnee. Il n'est pas recree :
	 * un dessin pose a la main garde ses reglages d'affichage.
	 */
	private void restyleLink(IRPDiagram page, Tile t, String imageDir) {
		IRPGraphElement ge = linkDrawing(page, t.key());
		if (ge == null) {
			log("  ATTENTION lien '" + t.key() + "' introuvable sur la page : laisse tel quel");
			return;
		}
		log("  lien '" + t.key() + "' -> " + t.x() + "," + t.y() + " " + t.w() + "x" + t.h() + " (image " + t.image() + ")");
		if (dryRun) return;
		// le nom n'est plus affiche (il est dans l'image) : la boite ne doit plus s'ajuster au texte
		ge.setPropertyValue(FIT_BOX_TO_TEXT, "False");
		showImageOnly(ge, new File(imageDir, t.image()).getAbsolutePath(), t.x(), t.y(), t.w(), t.h());
		hideStereotype(ge, modelOf(ge));
	}

	/** Dessin, sur la page, de l'hyperlien dont le texte affiche est donne ; null s'il n'y est pas. */
	private static IRPGraphElement linkDrawing(IRPDiagram page, String text) {
		for (Object o : page.getGraphicalElements().toList()) {
			IRPGraphElement ge = (IRPGraphElement) o;
			if (modelOf(ge) instanceof IRPHyperLink link && text.equalsIgnoreCase(textOf(link))) return ge;
		}
		return null;
	}

	/** Texte affiche d'un hyperlien, a defaut son nom ; chaine vide s'il est illisible. */
	static String textOf(IRPHyperLink link) {
		try {
			String text = link.getTextToDisplay();
			if (text != null && !text.isBlank()) return text.trim();
			String name = link.getName();
			return name == null ? "" : name.trim();
		} catch (RhapsodyRuntimeException e) {
			return "";
		}
	}

	// ------------------------------------------------------------ stereotype

	/**
	 * Masque le stereotype affiche au-dessus d'un dessin (Display Options &gt; Stereotype : None ;
	 * demande du 04/12/2026, a nouveau le 05/12/2026). Rhapsody y ecrit le New Term de l'element, ou
	 * a defaut le mot-cle de sa metaclasse (Hyperlink, Comment) : un dessin pose par l'API l'affiche,
	 * un dessin pose a la main non. Trois reglages sont essayes, chacun ignore s'il n'existe pas pour
	 * ce dessin :
	 * <ol>
	 *   <li>la propriete ObjectModelGe::metaclasse::ShowStereotype posee sur le dessin, comme
	 *       ObjectModelGe::Port::ShowName pour un port (forum IBM, 2023) ; elle existe pour Comment
	 *       (valeur par defaut Label : d'ou le mot "Comment" au-dessus du fond), pas pour HyperLink ;</li>
	 *   <li>la propriete graphique ShowStereotype, comme la propriete graphique ShowName qui masque le
	 *       nom d'un lien, puis ShowStereotypeLabel = FALSE : c'est elle qui porte le libelle dans
	 *       Rhapsody 10.0.3 (TRUE par defaut, lu le 05/12/2026 dans la ligne de diagnostic) ;</li>
	 *   <li>toute autre propriete graphique du dessin dont le nom contient "Stereotype" et dont la
	 *       valeur est un choix d'affichage : Label, Bitmap ou Icon devient None, True devient False.</li>
	 * </ol>
	 * Chaque ecriture est relue. Le compte rendu de la page dit sur combien de dessins le reglage a
	 * pris et donne les proprietes graphiques d'un dessin, pour le cas ou le libelle resterait visible.
	 *
	 * @return vrai si un reglage a pris la valeur voulue
	 */
	boolean hideStereotype(IRPGraphElement ge, IRPModelElement element) {
		try {
			return tryHideStereotype(ge, element);
		} catch (RuntimeException e) {
			// reglage d'affichage seulement : une erreur ne doit jamais empecher de poser le dessin
			if (stereotypeError == null) stereotypeError = messageOf(e);
			stereotypesVisible++;
			return false;
		}
	}

	/** Corps de {@link #hideStereotype} ; peut lever une exception imprevue. */
	private boolean tryHideStereotype(IRPGraphElement ge, IRPModelElement element) {
		boolean link = element instanceof IRPHyperLink;
		if (graphicalSample == null || (link && !sampleIsLink)) {
			graphicalSample = describe(ge);
			sampleIsLink = link;
		}
		boolean hidden = false;
		for (String metaClass : metaClassesForProperties(element)) {
			if (setIfDefined(ge, "ObjectModelGe." + metaClass + "." + SHOW_STEREOTYPE)) {
				hidden = true;
				break;
			}
		}
		hidden |= setGraphical(ge, SHOW_STEREOTYPE, NONE);
		hidden |= setGraphical(ge, SHOW_STEREOTYPE_LABEL, "FALSE");
		for (IRPGraphicalProperty p : graphicalProperties(ge)) {
			String key = keyOf(p);
			if (key == null || SHOW_STEREOTYPE.equals(key) || SHOW_STEREOTYPE_LABEL.equals(key)
					|| !key.toLowerCase().contains("stereotype")) continue;
			String value = valueOf(p);
			if (isHiddenValue(value)) {
				hidden = true;
			} else if (hiddenValueFor(value) != null) {
				hidden |= setGraphical(ge, key, hiddenValueFor(value));
			}
		}
		if (hidden) stereotypesHidden++;
		else stereotypesVisible++;
		return hidden;
	}

	/** Bilan du masquage du stereotype sur la page (affichage seulement : jamais une erreur). */
	private void reportStereotypes() {
		int total = stereotypesHidden + stereotypesVisible;
		if (total == 0) return;
		if (stereotypesVisible == 0) {
			log("  stereotype masque sur " + total + " dessin(s) (Display Options > Stereotype : None)");
		} else {
			log("  ATTENTION stereotype laisse visible sur " + stereotypesVisible + " dessin(s) sur " + total
					+ " : Rhapsody n'a garde aucun reglage ShowStereotype");
		}
		if (stereotypeError != null) log("  ATTENTION reglage du stereotype interrompu : " + stereotypeError);
		log("  proprietes graphiques d'un dessin (diagnostic) : " + graphicalSample);
	}

	/** Message d'une exception : celui de Rhapsody, ou la classe et le message d'une erreur imprevue. */
	static String messageOf(RuntimeException e) {
		return e instanceof RhapsodyRuntimeException ? e.getMessage() : e.toString();
	}

	/**
	 * Metaclasses sous lesquelles chercher les proprietes d'affichage d'un element : nom de son
	 * New Term (Function_, UseCaseDiagramTableViewHyperLink...), puis sa metaclasse. Les noms
	 * affiches avec des espaces (Flow Port) ne sont pas des noms de proprietes.
	 */
	static List<String> metaClassesForProperties(IRPModelElement element) {
		List<String> names = new ArrayList<>();
		if (element == null) return names;
		try {
			IRPStereotype newTerm = element.getNewTermStereotype();
			if (newTerm != null) addName(names, newTerm.getName());
		} catch (RhapsodyRuntimeException e) {
			// pas de New Term lisible : metaclasse seule
		}
		try {
			addName(names, element.getUserDefinedMetaClass());
			addName(names, element.getMetaClass());
		} catch (RhapsodyRuntimeException e) {
			// metaclasse illisible : celle du type d'element
		}
		if (names.isEmpty()) names.add(element instanceof IRPComment ? "Comment" : "HyperLink");
		return names;
	}

	private static void addName(List<String> names, String name) {
		if (name != null && !name.isBlank() && !name.contains(" ") && !names.contains(name)) names.add(name);
	}

	/**
	 * Pose None sur une propriete d'affichage du dessin si Rhapsody la definit pour cette
	 * metaclasse (lecture sans exception et non vide), puis la relit.
	 */
	private static boolean setIfDefined(IRPGraphElement ge, String key) {
		try {
			String current = ge.getPropertyValue(key);
			if (current == null || current.isEmpty()) return false;
			ge.setPropertyValue(key, NONE);
			return NONE.equals(ge.getPropertyValue(key));
		} catch (RhapsodyRuntimeException e) {
			return false;
		}
	}

	/** Ecrit une propriete graphique puis la relit : vrai si Rhapsody a garde la valeur. */
	private static boolean setGraphical(IRPGraphElement ge, String name, String value) {
		try {
			ge.setGraphicalProperty(name, value);
			IRPGraphicalProperty p = ge.getGraphicalProperty(name);
			return p != null && value.equalsIgnoreCase(valueOf(p));
		} catch (RhapsodyRuntimeException e) {
			return false;
		}
	}

	/** Valeur d'un choix d'affichage qui masque deja : None, False, 0. */
	static boolean isHiddenValue(String value) {
		return value != null && (NONE.equalsIgnoreCase(value) || "False".equalsIgnoreCase(value) || "0".equals(value));
	}

	/** Valeur qui masque, pour un choix d'affichage qui montre ; null si la valeur n'en est pas un. */
	static String hiddenValueFor(String value) {
		if (value == null) return null;
		return switch (value.trim().toLowerCase()) {
			case "label", "bitmap", "icon" -> NONE;
			case "true" -> "False";
			case "1" -> "0";
			default -> null;
		};
	}

	/** Proprietes graphiques du dessin ; liste vide si Rhapsody ne les donne pas. */
	private static List<IRPGraphicalProperty> graphicalProperties(IRPGraphElement ge) {
		List<IRPGraphicalProperty> list = new ArrayList<>();
		try {
			IRPCollection all = ge.getAllGraphicalProperties();
			if (all == null) return list;
			for (Object o : all.toList()) {
				if (o instanceof IRPGraphicalProperty p) list.add(p);
			}
		} catch (RhapsodyRuntimeException e) {
			// proprietes graphiques illisibles : reglages 1 et 2 seulement
		}
		return list;
	}

	/** Proprietes graphiques du dessin, "nom=valeur" separees par des virgules (diagnostic). */
	private static String describe(IRPGraphElement ge) {
		StringBuilder sb = new StringBuilder();
		for (IRPGraphicalProperty p : graphicalProperties(ge)) {
			if (sb.length() > 0) sb.append(", ");
			sb.append(keyOf(p)).append('=').append(valueOf(p));
			if (sb.length() > SAMPLE_MAX) return sb.substring(0, SAMPLE_MAX) + "...";
		}
		return sb.length() == 0 ? "(aucune)" : sb.toString();
	}

	private static String keyOf(IRPGraphicalProperty p) {
		try {
			return p.getKey();
		} catch (RhapsodyRuntimeException e) {
			return null;
		}
	}

	private static String valueOf(IRPGraphicalProperty p) {
		try {
			return p.getValue();
		} catch (RhapsodyRuntimeException e) {
			return null;
		}
	}
}
