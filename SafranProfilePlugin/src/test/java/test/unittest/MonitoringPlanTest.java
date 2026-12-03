package test.unittest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.util.HashSet;
import java.util.List;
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

	/** Debut de la colonne de droite de la page Home (Tool Documentation, Check Model...). */
	private static final int RIGHT_COLUMN_X = 966;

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
	void existingIndexTablesAndTemplateArePresent() throws IOException {
		Set<String> views = names(profile(), "ITableInstance");
		assertTrue(views.contains(MonitoringPlan.TEMPLATE_VIEW));
		for (DiagramIndex d : MonitoringPlan.DIAGRAM_INDEX_TABLES) {
			// une table a creer n'existe pas encore ; une table existante doit exister
			assertEquals(!d.created(), views.contains(d.view()), d.view());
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

	@Test
	void backgroundFitsTheMatrixLeftOfTheRightColumn() throws IOException {
		BufferedImage bg = image(MonitoringPlan.HOME_BACKGROUND);
		assertEquals(MonitoringPlan.MATRIX_W, bg.getWidth());
		assertEquals(MonitoringPlan.MATRIX_H, bg.getHeight());
		assertTrue(MonitoringPlan.MATRIX_X + MonitoringPlan.MATRIX_W <= RIGHT_COLUMN_X);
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
					assertEquals(cell, bg.getRGB(x, y), "vignette a cheval sur deux zones : " + t.view());
				}
			}
			// le fond de la vignette est celui de la cellule : la vignette ne se voit pas comme un cadre
			assertEquals(cell, image(t.image()).getRGB(0, 0), "fond different de la cellule : " + t.view());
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
	void newLayoutNamesAreFree() throws IOException {
		Set<String> layouts = names(profile(), "ITableLayout");
		for (DiagramIndex d : MonitoringPlan.DIAGRAM_INDEX_TABLES) {
			if (d.created()) assertFalse(layouts.contains(d.layoutName()), d.layoutName());
		}
	}
}
