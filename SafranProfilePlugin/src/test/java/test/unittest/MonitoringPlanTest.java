package test.unittest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import test.manual.MonitoringPlan;
import test.manual.MonitoringPlan.DiagramIndex;
import test.manual.MonitoringPlan.HomeTile;
import test.manual.MonitoringPlan.Kind;
import test.manual.MonitoringPlan.Move;

/**
 * Verifie le plan de OrganizeMonitoring contre le profil du depot, sans Rhapsody :
 * types de diagrammes couverts, elements a deplacer presents, images de la page Home
 * presentes et a la taille des vignettes, vignettes chacune dans une cellule de la
 * matrice et sans chevauchement, adresse de la documentation utilisable.
 */
public class MonitoringPlanTest {

	/** Profil du depot (le programme le modifie), chemin relatif au projet SafranProfilePlugin. */
	private static final Path PROFILE_DIR = Paths.get("../SafranArchitectureProfile");
	private static final Path PROFILE_UNIT = PROFILE_DIR
			.resolve("SafranArchitectureProfile_rpy/SafranArchitectureProfile.sbsx");
	private static final Path IMAGES = PROFILE_DIR.resolve(MonitoringPlan.HOME_IMAGE_DIR);

	/** Page Home du profil. */
	private static final String HOME_GUID = "GUID 21770c96-9bc3-4fe9-b489-f18e40cfd25e";

	/** Couleur du fond gris de la colonne de droite de la page Home. */
	private static final String RIGHT_PANEL_FILL = "230,230,230";

	/** Forme libre (rectangle) de la page Home : bornes en coordonnees du diagramme et couleur de fond. */
	private record Shape(double x0, double y0, double x1, double y1, String fill) {
	}

	/** Metaclasses de base des New Terms de diagramme (les matrices ne sont pas des diagrammes). */
	private static final Set<String> DIAGRAM_BASES = Set.of("ObjectModelDiagram", "StructureDiagram",
			"SequenceDiagram", "UseCaseDiagram", "ActivityDiagram", "Statechart");

	private static String profile() throws IOException {
		// le fichier est en UTF-8 ; les caracteres inconnus sont remplaces, sans effet sur les noms cherches
		return new String(Files.readAllBytes(PROFILE_UNIT), StandardCharsets.UTF_8);
	}

	/** Libelle ("Name") de chaque New Term dont la metaclasse de base est un diagramme. */
	private static Set<String> diagramNewTermLabels(String text) {
		Set<String> labels = new HashSet<>();
		Matcher st = Pattern.compile("<IStereotype type=\"e\">(.*?)</IStereotype>", Pattern.DOTALL).matcher(text);
		while (st.find()) {
			String body = st.group(1);
			if (!body.contains("<_newTerm type=\"a\">1</_newTerm>")) continue;
			Matcher base = Pattern.compile("<_m2Classes type=\"c\">.*?<value>([^<]*)</value>", Pattern.DOTALL)
					.matcher(body);
			Matcher label = Pattern.compile("<_Name type=\"a\">Name</_Name>\\s*<_Value type=\"a\">([^<]*)</_Value>")
					.matcher(body);
			if (base.find() && DIAGRAM_BASES.contains(base.group(1)) && label.find()) labels.add(label.group(1));
		}
		return labels;
	}

	/** Noms des elements d'une classe XML (ITableInstance, ITableLayout, IDiagram). */
	private static Set<String> names(String text, String xmlClass) {
		Set<String> names = new HashSet<>();
		Matcher m = Pattern.compile("<" + xmlClass + " type=\"e\">\\s*<_id type=\"a\">[^<]*</_id>(.*?)</" + xmlClass + ">",
				Pattern.DOTALL).matcher(text);
		while (m.find()) {
			Matcher n = Pattern.compile("<_name type=\"a\">([^<]*)</_name>").matcher(m.group(1));
			if (n.find()) names.add(n.group(1));
		}
		return names;
	}

	@Test
	void everyDiagramTypeOfTheProfileHasAnIndexTable() throws IOException {
		Set<String> labels = diagramNewTermLabels(profile());
		Set<String> planned = MonitoringPlan.DIAGRAM_INDEX_TABLES.stream().map(DiagramIndex::elementType)
				.collect(Collectors.toSet());
		// tous les types de diagramme du profil, et rien d'autre
		assertEquals(22, labels.size(), "nombre de New Terms de diagramme : " + labels);
		assertEquals(labels, planned);
	}

	@Test
	void everyIndexTableAndTheTemplateArePresent() throws IOException {
		Set<String> views = names(profile(), "ITableInstance");
		assertTrue(views.contains(MonitoringPlan.TEMPLATE_VIEW));
		// profil du depot (baseline du 01/12/2026) : OrganizeMonitoring y a deja cree les 9 tables
		// manquantes ; relance, le programme ne recree rien
		for (DiagramIndex d : MonitoringPlan.DIAGRAM_INDEX_TABLES) {
			assertTrue(views.contains(d.view()), "table d'index absente : " + d.view());
		}
	}

	@Test
	void everyElementToMoveExists() throws IOException {
		String text = profile();
		Set<String> views = names(text, "ITableInstance");
		Set<String> layouts = names(text, "ITableLayout");
		Set<String> diagrams = names(text, "IDiagram");
		for (Move m : MonitoringPlan.moves()) {
			Set<String> pool = m.kind() == Kind.VIEW ? views : m.kind() == Kind.LAYOUT ? layouts : diagrams;
			assertTrue(pool.contains(m.name()), m.kind() + " absent du profil : " + m.name());
		}
	}

	@Test
	void eachElementIsMovedOnceAndIntoAKnownFolder() {
		List<Move> moves = MonitoringPlan.moves();
		Set<String> keys = new HashSet<>();
		for (Move m : moves) {
			assertTrue(keys.add(m.kind() + ":" + m.name()), "deplace deux fois : " + m.name());
			String root = m.folder().split("/")[0];
			assertTrue(Set.of(MonitoringPlan.OK, MonitoringPlan.NOK, MonitoringPlan.TBD).contains(root), m.folder());
		}
	}

	private static BufferedImage image(String file) throws IOException {
		Path p = IMAGES.resolve(file);
		assertTrue(Files.isRegularFile(p), "image absente : " + p);
		return ImageIO.read(p.toFile());
	}

	/**
	 * Ecart toleree par canal entre deux couleurs qui doivent etre egales : les images sont en
	 * JPEG (compression avec pertes). Les couleurs de la matrice different d'au moins 25.
	 */
	private static final int JPEG_TOLERANCE = 8;

	private static void assertSameColor(int expected, int actual, String message) {
		for (int shift : new int[] { 16, 8, 0 }) {
			int e = (expected >> shift) & 0xff;
			int a = (actual >> shift) & 0xff;
			assertTrue(Math.abs(e - a) <= JPEG_TOLERANCE, message + String.format(" (#%06x / #%06x)",
					expected & 0xffffff, actual & 0xffffff));
		}
	}

	@Test
	void homeImagesAreJpegBecauseRhapsodyDoesNotLoadPng() throws IOException {
		// essai a la main du 04/12/2026 dans Rhapsody 10.0.3 : PNG refuse, JPEG affiche
		List<String> files = new ArrayList<>();
		files.add(MonitoringPlan.HOME_BACKGROUND);
		for (HomeTile t : MonitoringPlan.HOME_TILES) files.add(t.image());
		for (String file : files) {
			assertTrue(file.endsWith(".jpg"), file);
			byte[] head = Arrays.copyOf(Files.readAllBytes(IMAGES.resolve(file)), 2);
			// marqueur de debut d'image JPEG : FF D8
			assertTrue(head[0] == (byte) 0xFF && head[1] == (byte) 0xD8, "pas un JPEG : " + file);
		}
	}

	@Test
	void backgroundHasTheSizeOfTheMatrix() throws IOException {
		BufferedImage bg = image(MonitoringPlan.HOME_BACKGROUND);
		assertEquals(MonitoringPlan.MATRIX_W, bg.getWidth());
		assertEquals(MonitoringPlan.MATRIX_H, bg.getHeight());
	}

	@Test
	void eachTileImageHasTheSizeOfItsTile() throws IOException {
		for (HomeTile t : MonitoringPlan.HOME_TILES) {
			BufferedImage img = image(t.image());
			// affichage pixel pour pixel : pas de flou de mise a l'echelle dans Rhapsody
			assertEquals(t.w(), img.getWidth(), t.image());
			assertEquals(t.h(), img.getHeight(), t.image());
		}
	}

	@Test
	void everyIndexTableHasOneTileExceptOperationalFlowchart() {
		List<String> expected = new ArrayList<>();
		for (DiagramIndex d : MonitoringPlan.DIAGRAM_INDEX_TABLES) expected.add(d.view());
		// demande du 03/12/2026 : pas de vignette Operational Flowchart pour le moment
		expected.remove("Operational Flowchart diagrams");
		List<String> tiles = MonitoringPlan.HOME_TILES.stream().map(HomeTile::view).collect(Collectors.toList());
		assertEquals(Set.copyOf(expected), Set.copyOf(tiles));
		assertEquals(expected.size(), tiles.size(), "vignette en double");
		assertEquals(tiles.size(), MonitoringPlan.HOME_TILES.stream().map(HomeTile::image).distinct().count(),
				"image partagee par deux vignettes");
	}

	@Test
	void tilesDoNotOverlap() {
		List<HomeTile> tiles = MonitoringPlan.HOME_TILES;
		for (int i = 0; i < tiles.size(); i++) {
			for (int j = i + 1; j < tiles.size(); j++) {
				HomeTile a = tiles.get(i);
				HomeTile b = tiles.get(j);
				boolean apart = a.x() + a.w() <= b.x() || b.x() + b.w() <= a.x()
						|| a.y() + a.h() <= b.y() || b.y() + b.h() <= a.y();
				assertTrue(apart, a.view() + " chevauche " + b.view());
			}
		}
	}

	@Test
	void eachTileLiesInsideOneCellAndBlendsWithIt() throws IOException {
		BufferedImage bg = image(MonitoringPlan.HOME_BACKGROUND);
		for (HomeTile t : MonitoringPlan.HOME_TILES) {
			int x0 = t.x() - MonitoringPlan.MATRIX_X;
			int y0 = t.y() - MonitoringPlan.MATRIX_Y;
			assertTrue(x0 >= 0 && y0 >= 0 && x0 + t.w() <= bg.getWidth() && y0 + t.h() <= bg.getHeight(),
					"hors de la matrice : " + t.view());
			// sous la vignette, une seule couleur : la cellule (ni en-tete, ni filet, ni cellule voisine)
			int cell = bg.getRGB(x0, y0);
			for (int y = y0; y < y0 + t.h(); y++) {
				for (int x = x0; x < x0 + t.w(); x++) {
					assertSameColor(cell, bg.getRGB(x, y), "vignette a cheval sur deux zones : " + t.view());
				}
			}
			// le fond de la vignette est celui de la cellule : la vignette ne se voit pas comme un cadre
			assertSameColor(cell, image(t.image()).getRGB(0, 0), "fond different de la cellule : " + t.view());
		}
	}

	@Test
	void documentationUrlCanBeOpenedByTheToolbarButton() throws URISyntaxException {
		// le bouton Open Tool Documentation construit un java.net.URI avec cette adresse
		URI uri = new URI(MonitoringPlan.TOOL_DOCUMENTATION_URL);
		assertEquals("https", uri.getScheme());
		assertEquals("safrangroup.sharepoint.com", uri.getHost());
		assertTrue(uri.getPath().endsWith("Support Rhapsody Profile V2.aspx"), uri.getPath());
	}

	@Test
	void createdTablesHaveTheirPlannedLayout() throws IOException {
		Set<String> layouts = names(profile(), "ITableLayout");
		for (DiagramIndex d : MonitoringPlan.DIAGRAM_INDEX_TABLES) {
			if (d.created()) assertTrue(layouts.contains(d.layoutName()), "layout absent : " + d.layoutName());
		}
	}

	/**
	 * Formes libres de la page Home, lues dans le profil : bornes calculees avec la matrice
	 * de transformation de chaque forme (x' = a.x + c.y + e, y' = b.x + d.y + f).
	 */
	private static List<Shape> homeShapes(String text) {
		// diagramme Home : bloc CGIClassChart qui porte son GUID au debut
		List<Integer> starts = new ArrayList<>();
		Matcher chart = Pattern.compile("<CGIClassChart type=\"e\">").matcher(text);
		while (chart.find()) starts.add(chart.start());
		String block = null;
		for (int i = 0; i < starts.size() && block == null; i++) {
			int from = starts.get(i);
			int to = i + 1 < starts.size() ? starts.get(i + 1) : text.length();
			if (text.substring(from, Math.min(to, from + 3000)).contains(HOME_GUID)) block = text.substring(from, to);
		}
		assertTrue(block != null, "page Home absente du profil");
		List<Shape> shapes = new ArrayList<>();
		Matcher shape = Pattern.compile("<CGIFreeShape type=\"e\">(.*?)</CGIFreeShape>", Pattern.DOTALL).matcher(block);
		while (shape.find()) {
			String body = shape.group(1);
			Matcher tr = Pattern.compile("<m_transform type=\"a\">([^<]*)</m_transform>").matcher(body);
			Matcher pts = Pattern.compile("<m_points type=\"a\">([^<]*)</m_points>").matcher(body);
			Matcher fill = Pattern.compile("<_Name type=\"a\">Fill.FillColor</_Name>\\s*<_Value type=\"a\">([^<]*)</_Value>")
					.matcher(body);
			if (!tr.find() || !pts.find()) continue;
			double[] m = numbers(tr.group(1));
			double[] p = numbers(pts.group(1));
			double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
			// p[0] : nombre de points, puis x et y de chaque point
			for (int i = 1; i + 1 < p.length; i += 2) {
				double x = m[0] * p[i] + m[2] * p[i + 1] + m[4];
				double y = m[1] * p[i] + m[3] * p[i + 1] + m[5];
				x0 = Math.min(x0, x);
				y0 = Math.min(y0, y);
				x1 = Math.max(x1, x);
				y1 = Math.max(y1, y);
			}
			shapes.add(new Shape(x0, y0, x1, y1, fill.find() ? fill.group(1).trim() : null));
		}
		return shapes;
	}

	private static double[] numbers(String text) {
		String[] parts = text.trim().split("\\s+");
		double[] values = new double[parts.length];
		for (int i = 0; i < parts.length; i++) values[i] = Double.parseDouble(parts[i]);
		return values;
	}

	@Test
	void matrixCoversTheOldBandsAndStopsAtTheRightColumn() throws IOException {
		List<Shape> shapes = homeShapes(profile());
		List<Shape> panels = shapes.stream().filter(sh -> RIGHT_PANEL_FILL.equals(sh.fill())).collect(Collectors.toList());
		assertEquals(1, panels.size(), "fond gris de la colonne de droite : " + panels);
		int right = MonitoringPlan.MATRIX_X + MonitoringPlan.MATRIX_W;
		// le fond de la matrice s'arrete ou commence la colonne de droite
		assertTrue(Math.abs(right - panels.get(0).x0()) <= 1, "matrice " + right + " / colonne de droite " + panels.get(0).x0());
		// les bandes et leurs titres sont sous le fond : le programme les retire, sinon le fond les cache
		for (Shape sh : shapes) {
			if (sh == panels.get(0)) continue;
			assertTrue(sh.x0() >= MonitoringPlan.MATRIX_X - 2 && sh.y0() >= MonitoringPlan.MATRIX_Y - 2
					&& sh.x1() <= right + 2 && sh.y1() <= MonitoringPlan.MATRIX_Y + MonitoringPlan.MATRIX_H + 2,
					"forme hors de la matrice : " + sh);
		}
	}

	// ------------------------------------------------------------------ hyperliens des tables d'index

	private static final Pattern GUID = Pattern.compile("GUID ([0-9a-f-]+)");
	private static final Pattern NAME_TAG = Pattern.compile("<_name type=\"a\">([^<]*)</_name>");

	/** Bloc XML de l'element dont l'identifiant est donne, balise englobante comprise. */
	private static String elementBlock(String xml, String guid, String tag) {
		int id = xml.indexOf("<_id type=\"a\">GUID " + guid + "</_id>");
		if (id < 0) return null;
		int start = xml.lastIndexOf("<" + tag + " type=\"e\">", id);
		int end = xml.indexOf("</" + tag + ">", id);
		return start < 0 || end < 0 ? null : xml.substring(start, end);
	}

	/** Bloc de la vue de table de ce nom (ITableInstance). */
	private static String viewBlock(String xml, String name) {
		Matcher m = Pattern.compile("<ITableInstance type=\"e\">(.*?)</ITableInstance>", Pattern.DOTALL).matcher(xml);
		while (m.find()) {
			Matcher n = NAME_TAG.matcher(m.group(1));
			if (n.find() && n.group(1).equals(name)) return m.group(1);
		}
		return null;
	}

	@Test
	void indexLinkNewTermsAreThoseOfTheProfile() throws IOException {
		String xml = profile();
		// nom des stereotypes du profil, par GUID
		Map<String, String> stereotypes = new HashMap<>();
		Matcher st = Pattern.compile("<IStereotype type=\"e\">\\s*<_id type=\"a\">GUID ([^<]+)</_id>(.*?)</IStereotype>",
				Pattern.DOTALL).matcher(xml);
		while (st.find()) {
			Matcher n = NAME_TAG.matcher(st.group(2));
			if (n.find()) stereotypes.put(st.group(1), n.group(1));
		}
		for (DiagramIndex d : MonitoringPlan.DIAGRAM_INDEX_TABLES) {
			String view = viewBlock(xml, d.view());
			assertTrue(view != null, "table d'index absente du profil : " + d.view());
			// hyperlien agrege par la vue (liste AggregatesList) et ses stereotypes
			Matcher agg = Pattern.compile("<AggregatesList type=\"e\">(.*?)</AggregatesList>", Pattern.DOTALL).matcher(view);
			assertTrue(agg.find(), "pas d'hyperlien agrege : " + d.view());
			Matcher g = GUID.matcher(agg.group(1));
			assertTrue(g.find(), d.view());
			String link = elementBlock(xml, g.group(1), "IMHyperLink");
			assertTrue(link != null, "hyperlien introuvable : " + d.view());
			Set<String> terms = new HashSet<>();
			Matcher s = Pattern.compile("<Stereotypes type=\"c\">(.*?)</Stereotypes>", Pattern.DOTALL).matcher(link);
			if (s.find()) {
				Matcher sg = GUID.matcher(s.group(1));
				while (sg.find()) terms.add(stereotypes.getOrDefault(sg.group(1), sg.group(1)));
			}
			String expected = MonitoringPlan.INDEX_LINK_NEW_TERMS.get(d.view());
			assertEquals(expected == null ? Set.of() : Set.of(expected), terms, d.view());
		}
	}
}
