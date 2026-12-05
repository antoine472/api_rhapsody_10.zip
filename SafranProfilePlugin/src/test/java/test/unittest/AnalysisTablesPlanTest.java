package test.unittest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.Test;

import com.telelogic.rhapsody.core.IRPClass;
import com.telelogic.rhapsody.core.IRPCollection;
import com.telelogic.rhapsody.core.IRPFlow;
import com.telelogic.rhapsody.core.IRPModelElement;
import com.telelogic.rhapsody.core.IRPPort;
import com.telelogic.rhapsody.core.IRPStereotype;
import com.telelogic.rhapsody.core.IRPSysMLPort;

import test.manual.AnalysisTablesPlan;
import test.manual.AnalysisTablesPlan.Getter;
import test.manual.AnalysisTablesPlan.PageTile;
import test.manual.AnalysisTablesPlan.Restructure;
import test.manual.AnalysisTablesPlan.TableUpdate;

/**
 * Verifie le plan de UpdateAnalysisTables contre le profil du depot, sans Rhapsody :
 * toutes les vignettes de la page Analysis Tables sont couvertes, les elements existent,
 * les motifs n'utilisent que des termes du profil v2, les colonnes visees existent,
 * tous les getters compilent et les getters des ICD rendent le bon resultat (Mockito).
 */
public class AnalysisTablesPlanTest {

	private static final Path PROFILE_DIR = Paths.get("../SafranArchitectureProfile/SafranArchitectureProfile_rpy");
	private static final Path PROFILE_UNIT = PROFILE_DIR.resolve("SafranArchitectureProfile.sbsx");

	/** Metaclasses standard acceptees dans un motif. */
	private static final Set<String> STD = Set.of("Package", "Class", "State", "Dependency", "Link", "Port", "Object");

	/** Element du .sbsx : classe XML, nom, corps. */
	private record Element(String xmlClass, String name, String body) {
	}

	private static String profile() throws IOException {
		return new String(Files.readAllBytes(PROFILE_UNIT), StandardCharsets.UTF_8);
	}

	/** Elements a GUID du fichier, indexes par GUID. */
	private static Map<String, Element> elements(String text) {
		Map<String, Element> map = new HashMap<>();
		Matcher m = Pattern.compile("<(I[A-Za-z]+) type=\"e\">\\s*<_id type=\"a\">([^<]+)</_id>(.*?)</\\1>",
				Pattern.DOTALL).matcher(text);
		while (m.find()) {
			Matcher n = Pattern.compile("<_name type=\"a\">([^<]*)</_name>").matcher(m.group(3));
			map.put(m.group(2), new Element(m.group(1), n.find() ? n.group(1) : "", m.group(3)));
		}
		return map;
	}

	private static Element byName(Map<String, Element> all, String xmlClass, String name) {
		return all.values().stream().filter(e -> e.xmlClass().equals(xmlClass) && e.name().equals(name)).findFirst()
				.orElse(null);
	}

	/** Layout d'une vue (LayoutHandle). */
	private static Element layoutOf(Map<String, Element> all, Element view) {
		Matcher m = Pattern.compile("<LayoutHandle type=\"r\">.*?<_hid type=\"a\">([^<]+)</_hid>", Pattern.DOTALL)
				.matcher(view.body());
		return m.find() ? all.get(m.group(1)) : null;
	}

	/** Colonnes d'un layout : nom et label de contexte, dans l'ordre. */
	private static List<String[]> columns(Element layout) {
		List<String[]> cols = new ArrayList<>();
		Matcher dc = Pattern.compile("<DataColumns type=\"c\">(.*?)</DataColumns>", Pattern.DOTALL)
				.matcher(layout.body());
		if (!dc.find()) return cols;
		Matcher d = Pattern.compile("<TableDataDefinition type=\"e\">(.*?)</TableDataDefinition>", Pattern.DOTALL)
				.matcher(dc.group(1));
		while (d.find()) {
			cols.add(new String[] { tag(d.group(1), "_columnName"), tag(d.group(1), "_contextPatternLabel"),
					tag(d.group(1), "TableDataDefinitionName") });
		}
		return cols;
	}

	private static String tag(String body, String tag) {
		Matcher m = Pattern.compile("<" + tag + " type=\"a\">([^<]*)</" + tag + ">").matcher(body);
		return m.find() ? m.group(1).replace("&amp;", "&") : "";
	}

	/** Noms de stereotypes de tous les fichiers du profil. */
	private static Set<String> stereotypes() throws IOException {
		Set<String> names = new HashSet<>();
		try (var files = Files.list(PROFILE_DIR)) {
			for (Path f : files.filter(p -> p.toString().endsWith(".sbsx")).toList()) {
				String text = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
				Matcher m = Pattern.compile(
						"<IStereotype type=\"e\">\\s*<_id type=\"a\">[^<]*</_id>.*?<_name type=\"a\">([^<]*)</_name>",
						Pattern.DOTALL).matcher(text);
				while (m.find()) names.add(m.group(1));
			}
		}
		return names;
	}

	/** Libelles des New Terms sans espaces ("Function", "FlowPort"...). */
	private static Set<String> labelsWithoutSpaces(String text) {
		Set<String> labels = new HashSet<>();
		Matcher m = Pattern.compile("<_Name type=\"a\">Name</_Name>\\s*<_Value type=\"a\">([^<]*)</_Value>")
				.matcher(text);
		while (m.find()) labels.add(m.group(1).replace(" ", ""));
		return labels;
	}

	// ------------------------------------------------------------------ couverture

	@Test
	void everyTileOfTheAnalysisTablesPageIsUpdated() throws IOException {
		String text = profile();
		Map<String, Element> all = elements(text);
		// proprietaire de chaque hyperlien
		Map<String, String> ownerOf = new HashMap<>();
		for (Element e : all.values()) {
			Matcher a = Pattern.compile("<AggregatesList type=\"e\">(.*?)</AggregatesList>", Pattern.DOTALL)
					.matcher(e.body());
			if (a.find()) {
				Matcher v = Pattern.compile("<value>([^<]+)</value>").matcher(a.group(1));
				while (v.find()) ownerOf.put(v.group(1), e.name());
			}
		}
		// vignettes du diagramme Analysis Tables : hyperliens poses dans son graphique
		Element page = byName(all, "IDiagram", "Analysis Tables");
		String guid = all.entrySet().stream().filter(x -> x.getValue() == page).findFirst().get().getKey();
		int start = text.indexOf("<CGIClassChart type=\"e\">", text.indexOf(guid + "</_id>"));
		int end = text.indexOf("</IDiagram>", start);
		Set<String> tiles = new HashSet<>();
		Matcher h = Pattern.compile("<_hm2Class type=\"a\">IMHyperLink</_hm2Class>\\s*<_hid type=\"a\">([^<]+)</_hid>")
				.matcher(text.substring(start, end));
		while (h.find()) tiles.add(ownerOf.get(h.group(1)));
		tiles.remove("Home");
		// vues du plan ; la vignette Logical ICD est aujourd'hui portee par LogicalICDView
		Set<String> planned = new HashSet<>();
		for (TableUpdate t : AnalysisTablesPlan.TABLES) {
			planned.add("LogicalICD".equals(t.base()) ? "LogicalICDView" : t.oldView());
		}
		// 12 vignettes aujourd'hui, toutes dans le plan ; 8 tables y sont ajoutees (demande du 04/12/2026)
		assertEquals(12, tiles.size(), "vignettes : " + tiles);
		assertTrue(planned.containsAll(tiles), "vignette hors plan : " + tiles);
		assertEquals(20, AnalysisTablesPlan.TABLES.size());
		// chaque table du plan a une vignette dans la matrice de la page, et une seule
		List<String> labels = AnalysisTablesPlan.TABLES.stream().map(TableUpdate::label).toList();
		List<String> pageLabels = AnalysisTablesPlan.PAGE_TILES.stream().map(PageTile::label).toList();
		assertEquals(Set.copyOf(labels), Set.copyOf(pageLabels));
		assertEquals(labels.size(), pageLabels.size(), "vignette en double");
	}

	@Test
	void viewsAndLayoutsOfThePlanExist() throws IOException {
		Map<String, Element> all = elements(profile());
		for (TableUpdate t : AnalysisTablesPlan.TABLES) {
			Element view = byName(all, "ITableInstance", t.oldView());
			assertNotNull(view, "vue absente : " + t.oldView());
			Element layout = layoutOf(all, view);
			assertNotNull(layout, "vue sans layout : " + t.oldView());
			// le layout de la vue est celui que le plan modifie ou remplace
			String expected = t.cloneOf() != null ? t.replacedLayout() : t.oldLayout();
			assertEquals(expected, layout.name(), t.label());
			if (t.cloneOf() != null) assertNotNull(AnalysisTablesPlan.byBase(t.cloneOf()), t.cloneOf());
		}
		assertNotNull(byName(all, "ITableLayout", AnalysisTablesPlan.FUNCTION_QUERY_OLD));
	}

	@Test
	void newNamesAreUniqueAndFree() throws IOException {
		Map<String, Element> all = elements(profile());
		Set<String> names = new HashSet<>();
		for (TableUpdate t : AnalysisTablesPlan.TABLES) {
			assertTrue(names.add(t.newView()) && names.add(t.newLayout()), t.base());
			assertTrue(t.newLayout().endsWith("_SafranMLv2_Layout") && t.newView().endsWith("_SafranMLv2_View"));
			assertNull(byName(all, "ITableLayout", t.newLayout()), t.newLayout());
			assertNull(byName(all, "ITableInstance", t.newView()), t.newView());
		}
	}

	// ------------------------------------------------------------------ motifs et colonnes

	@Test
	void patternsUseOnlyTermsOfTheProfile() throws IOException {
		String text = profile();
		Set<String> stereos = stereotypes();
		Set<String> labels = labelsWithoutSpaces(text);
		List<String> patterns = new ArrayList<>();
		for (TableUpdate t : AnalysisTablesPlan.TABLES) {
			if (t.contextPattern() != null) patterns.add(t.contextPattern());
		}
		patterns.add(AnalysisTablesPlan.OPERATIONAL_ICD_PATTERN);
		patterns.add(AnalysisTablesPlan.FUNCTION_QUERY_PATTERN);
		for (String p : patterns) {
			// stereotypes cites dans .stereotype(A|B)
			Matcher st = Pattern.compile("\\.stereotype\\(([^)]*)\\)").matcher(p);
			while (st.find()) {
				for (String s : st.group(1).split("\\|")) assertTrue(stereos.contains(s), s + " dans " + p);
			}
			// termes du chemin : stereotype, libelle de New Term sans espaces ou metaclasse standard
			for (String term : p.replaceAll("\\.stereotype\\([^)]*\\)|\\.metaclass\\([^)]*\\)", "").split("[,|]")) {
				String bare = term.replaceAll("\\{[^}]*\\}", "").replaceAll("[*+]$", "").trim();
				if (bare.isEmpty() || bare.endsWith(":")) continue;
				assertTrue(stereos.contains(bare) || labels.contains(bare) || STD.contains(bare),
						"terme inconnu " + bare + " dans " + p);
			}
		}
	}

	@Test
	void columnsUseLabelsOfTheirPatternAndTargetedColumnsExist() throws IOException {
		Map<String, Element> all = elements(profile());
		Element ref = byName(all, "ITableLayout", "OperationalICDNewProfile_Layout");
		for (TableUpdate t : AnalysisTablesPlan.TABLES) {
			Element layout = t.cloneOf() != null ? ref : byName(all, "ITableLayout", t.oldLayout());
			List<String[]> cols = columns(layout);
			String pattern = t.contextPattern() != null ? t.contextPattern()
					: "LogicalICD".equals(t.base()) || "TechnicalICD".equals(t.base()) ? null
							: currentPattern(layout);
			if (pattern != null) {
				List<String> labels = AnalysisTablesPlan.labels(pattern);
				for (String[] c : cols) {
					String label = t.contextLabels().getOrDefault(c[1], c[1]);
					assertTrue(label.isEmpty() || labels.contains(label), t.label() + " : label " + label);
				}
			}
			for (int i : t.columnNames().keySet()) assertTrue(i < cols.size(), t.label() + " colonne " + i);
			for (Map.Entry<Integer, Getter> g : t.getters().entrySet()) {
				String[] col = cols.get(g.getKey());
				// colonne renommee : le getter verifie le nouveau nom (le renommage est fait avant)
				String expected = t.columnNames().getOrDefault(g.getKey(), col[0]);
				assertEquals(expected.trim(), g.getValue().header().trim(), t.label() + " colonne " + g.getKey());
				// un getter ne s'ecrit que dans une colonne User Defined Method : sinon elle est convertie
				boolean userDefined = col[2].startsWith("UserDefinedMethod");
				assertTrue(userDefined != g.getValue().convert(), t.label() + " colonne " + g.getKey() + " : " + col[2]);
			}
		}
	}

	@Test
	void restructuredColumnsUseLabelsOfTheNewPattern() throws IOException {
		Map<String, Element> all = elements(profile());
		for (Restructure r : AnalysisTablesPlan.RESTRUCTURES) {
			TableUpdate t = AnalysisTablesPlan.byBase(r.base());
			assertNotNull(t.contextPattern(), r.base() + " : les lignes doivent venir d'un motif");
			List<String> labels = AnalysisTablesPlan.labels(t.contextPattern());
			int n = columns(byName(all, "ITableLayout", t.oldLayout())).size();
			for (Map.Entry<Integer, String> c : r.columnContexts().entrySet()) {
				assertTrue(c.getKey() < n, r.base() + " colonne " + c.getKey());
				assertTrue(labels.contains(c.getValue()), r.base() + " : label " + c.getValue());
			}
		}
	}

	private static String currentPattern(Element layout) {
		Matcher m = Pattern.compile("<_Name type=\"a\">ContextPattern</_Name>\\s*<_Value type=\"a\">([^<]*)")
				.matcher(layout.body());
		return m.find() ? m.group(1) : null;
	}

	// ------------------------------------------------------------------ getters

	/** Compile un getter dans une classe qui reproduit la methode generee par Rhapsody ; null sans compilateur. */
	private static Class<?> compile(String className, Getter g) throws Exception {
		JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
		if (javac == null) return null;
		String ret = switch (g.cellType()) {
		case AnalysisTablesPlan.STRING -> "String";
		case AnalysisTablesPlan.MODEL_ELEMENT -> "IRPModelElement";
		default -> "List<IRPModelElement>";
		};
		String src = "package gen;\nimport com.telelogic.rhapsody.core.*;\nimport java.util.*;\n"
				+ "public class " + className + " {\n public " + ret
				+ " get(IRPModelElement cellElement, Integer row, Integer column) {\n" + g.code() + "\n }\n}\n";
		Path dir = Files.createTempDirectory("getters");
		Path file = dir.resolve("gen/" + className + ".java");
		Files.createDirectories(file.getParent());
		Files.writeString(file, src, StandardCharsets.UTF_8);
		int rc = javac.run(null, null, null, "-nowarn", "-encoding", "UTF-8", "-cp",
				System.getProperty("java.class.path"), "-d", dir.toString(), file.toString());
		assertEquals(0, rc, "getter ne compile pas : " + className + "\n" + g.code());
		URLClassLoader loader = new URLClassLoader(new URL[] { dir.toUri().toURL() },
				AnalysisTablesPlanTest.class.getClassLoader());
		return loader.loadClass("gen." + className);
	}

	private static Object call(Class<?> c, IRPModelElement cell) throws Exception {
		Method m = c.getMethod("get", IRPModelElement.class, Integer.class, Integer.class);
		return m.invoke(c.getDeclaredConstructor().newInstance(), cell, 0, 0);
	}

	@Test
	void everyGetterCompiles() throws Exception {
		int n = 0;
		for (TableUpdate t : AnalysisTablesPlan.TABLES) {
			for (Map.Entry<Integer, Getter> g : t.getters().entrySet()) {
				compile(t.base() + "_C" + g.getKey(), g.getValue());
				n++;
			}
		}
		assertTrue(n >= 15, "nombre de getters : " + n);
	}

	@Test
	void icdGettersReadSysmlPortsLikeTheReference() throws Exception {
		Map<Integer, Getter> g = AnalysisTablesPlan.byBase("OperationalICD").getters();
		Class<?> dirA = compile("DirA", g.get(4));
		if (dirA == null) return; // pas de compilateur (JRE) : test sans objet
		Class<?> typeB = compile("TypeB", g.get(9));
		Class<?> stereoA = compile("StereoA", g.get(6));
		IRPFlow flow = mock(IRPFlow.class);
		IRPSysMLPort a = mock(IRPSysMLPort.class);
		IRPSysMLPort b = mock(IRPSysMLPort.class);
		IRPClass typeOfB = mock(IRPClass.class);
		when(flow.getEnd1SysMLPort()).thenReturn(a);
		when(flow.getEnd2SysMLPort()).thenReturn(b);
		when(a.getPortDirection()).thenReturn("Out");
		when(b.getType()).thenReturn(typeOfB);
		// stereotypes de A : un New Term (masque) et un stereotype ajoute (garde)
		IRPStereotype newTerm = mock(IRPStereotype.class);
		IRPStereotype added = mock(IRPStereotype.class);
		when(newTerm.getIsNewTerm()).thenReturn(1);
		when(added.getIsNewTerm()).thenReturn(0);
		IRPCollection stereos = mock(IRPCollection.class);
		when(stereos.toList()).thenReturn(List.of(newTerm, added));
		when(a.getStereotypes()).thenReturn(stereos);
		assertEquals("Out", call(dirA, flow));
		assertEquals(typeOfB, call(typeB, flow));
		assertEquals(List.of(added), call(stereoA, flow));
		// element qui n'est pas un flux : cellule vide
		assertNull(call(dirA, mock(IRPClass.class)));
		assertNull(call(typeB, mock(IRPClass.class)));
	}

	@Test
	void icdGettersReadStandardPortsOfTechnicalConnections() throws Exception {
		Map<Integer, Getter> g = AnalysisTablesPlan.byBase("OperationalICD").getters();
		Class<?> typeA = compile("TypeA", g.get(5));
		if (typeA == null) return;
		Class<?> dirB = compile("DirB", g.get(10));
		Class<?> stereoB = compile("StereoB", g.get(8));
		// Technical Connection : ports standards (Technical Port), pas de port SysML
		IRPFlow flow = mock(IRPFlow.class);
		IRPPort a = mock(IRPPort.class);
		IRPPort b = mock(IRPPort.class);
		IRPClass typeOfA = mock(IRPClass.class);
		when(flow.getEnd1Port()).thenReturn(a);
		when(flow.getEnd2Port()).thenReturn(b);
		when(a.getOtherClass()).thenReturn(typeOfA);
		IRPCollection none = mock(IRPCollection.class);
		when(none.toList()).thenReturn(List.of());
		when(b.getStereotypes()).thenReturn(none);
		assertEquals(typeOfA, call(typeA, flow));
		// un port standard n'a pas de direction
		assertNull(call(dirB, flow));
		assertEquals(List.of(), call(stereoB, flow));
		// flux sans port a l'extremite : cellule vide, pas d'exception
		IRPFlow bare = mock(IRPFlow.class);
		assertNull(call(typeA, bare));
		assertNull(call(stereoB, bare));
	}

	@Test
	void logicalSystemPortsIncludeSysmlPortsWithoutDuplicates() throws Exception {
		Getter g = AnalysisTablesPlan.byBase("LogicalSystem").getters().get(2);
		Class<?> ports = compile("Ports", g);
		if (ports == null) return;
		IRPClass system = mock(IRPClass.class);
		IRPPort standard = mock(IRPPort.class);
		IRPSysMLPort flowPort = mock(IRPSysMLPort.class);
		IRPCollection std = mock(IRPCollection.class);
		IRPCollection sysml = mock(IRPCollection.class);
		when(std.toList()).thenReturn(List.of(standard));
		when(sysml.toList()).thenReturn(List.of(flowPort));
		when(system.getPorts()).thenReturn(std);
		when(system.getNestedElementsByMetaClass("SysMLPort", 0)).thenReturn(sysml);
		assertEquals(List.of(standard, flowPort), call(ports, system));
		assertNull(call(ports, mock(IRPFlow.class)));
	}

	@Test
	void copiesRemapEveryFlowAndDiagramLabelOfTheReference() throws IOException {
		Element ref = byName(elements(profile()), "ITableLayout", "OperationalICDNewProfile_Layout");
		Set<String> refLabels = new HashSet<>();
		for (String[] c : columns(ref)) refLabels.add(c[1]);
		for (TableUpdate t : AnalysisTablesPlan.TABLES) {
			if (t.cloneOf() == null) continue;
			// chaque label de la reference est remplace (sinon la colonne serait vide)
			for (String l : refLabels) {
				if (!l.isEmpty()) assertTrue(t.contextLabels().containsKey(l), t.label() + " : " + l);
			}
			assertFalse(t.contextPattern().contains("OperationalFlow"), t.label());
		}
	}

	// ------------------------------------------------------------------ page en matrice

	/** Images de la page Analysis Tables, dans le profil du depot. */
	private static final Path PAGE_IMAGES = Paths.get("../SafranArchitectureProfile")
			.resolve(AnalysisTablesPlan.PAGE_IMAGE_DIR);

	/** Ecart toleree par canal (images JPEG) ; les couleurs de la matrice different d'au moins 25. */
	private static final int JPEG_TOLERANCE = 8;

	private static BufferedImage pageImage(String file) throws IOException {
		Path p = PAGE_IMAGES.resolve(file);
		assertTrue(Files.isRegularFile(p), "image absente : " + p);
		// JPEG : Rhapsody 10.0.3 ne charge pas le PNG
		byte[] head = Files.readAllBytes(p);
		assertTrue(head.length > 2 && head[0] == (byte) 0xFF && head[1] == (byte) 0xD8, "pas un JPEG : " + file);
		return ImageIO.read(p.toFile());
	}

	private static boolean sameColor(int a, int b) {
		for (int shift : new int[] { 16, 8, 0 }) {
			if (Math.abs(((a >> shift) & 0xff) - ((b >> shift) & 0xff)) > JPEG_TOLERANCE) return false;
		}
		return true;
	}

	@Test
	void pageImagesAreJpegAtTheSizeOfTheMatrixAndOfTheirTile() throws IOException {
		BufferedImage bg = pageImage(AnalysisTablesPlan.PAGE_BACKGROUND);
		assertEquals(AnalysisTablesPlan.MATRIX_W, bg.getWidth());
		assertEquals(AnalysisTablesPlan.MATRIX_H, bg.getHeight());
		for (PageTile t : AnalysisTablesPlan.PAGE_TILES) {
			BufferedImage img = pageImage(t.image());
			assertEquals(t.w(), img.getWidth(), t.image());
			assertEquals(t.h(), img.getHeight(), t.image());
		}
		BufferedImage home = pageImage(AnalysisTablesPlan.HOME_LINK.image());
		assertEquals(AnalysisTablesPlan.HOME_LINK.w(), home.getWidth());
		assertEquals(AnalysisTablesPlan.HOME_LINK.h(), home.getHeight());
	}

	@Test
	void homeButtonStaysRightOfTheMatrixAlignedOnItsTop() {
		PageTile h = AnalysisTablesPlan.HOME_LINK;
		assertTrue(h.x() >= AnalysisTablesPlan.MATRIX_X + AnalysisTablesPlan.MATRIX_W, "bouton Home sur la matrice : " + h.x());
		assertEquals(AnalysisTablesPlan.MATRIX_Y, h.y());
		// meme taille que les vignettes d'une ligne (Stakeholders, Use Case, Function)
		PageTile stakeholders = AnalysisTablesPlan.PAGE_TILES.stream().filter(t -> t.label().equals("Stakeholders"))
				.findFirst().get();
		assertEquals(stakeholders.w(), h.w());
		assertEquals(stakeholders.h(), h.h());
	}

	@Test
	void pageTilesDoNotOverlapAndEachLiesInsideOneCell() throws IOException {
		List<PageTile> tiles = AnalysisTablesPlan.PAGE_TILES;
		for (int i = 0; i < tiles.size(); i++) {
			for (int j = i + 1; j < tiles.size(); j++) {
				PageTile a = tiles.get(i);
				PageTile b = tiles.get(j);
				boolean apart = a.x() + a.w() <= b.x() || b.x() + b.w() <= a.x()
						|| a.y() + a.h() <= b.y() || b.y() + b.h() <= a.y();
				assertTrue(apart, a.label() + " chevauche " + b.label());
			}
		}
		BufferedImage bg = pageImage(AnalysisTablesPlan.PAGE_BACKGROUND);
		for (PageTile t : tiles) {
			int x0 = t.x() - AnalysisTablesPlan.MATRIX_X;
			int y0 = t.y() - AnalysisTablesPlan.MATRIX_Y;
			assertTrue(x0 >= 0 && y0 >= 0 && x0 + t.w() <= bg.getWidth() && y0 + t.h() <= bg.getHeight(),
					"hors de la matrice : " + t.label());
			// sous la vignette, une seule couleur : la cellule
			int cell = bg.getRGB(x0, y0);
			for (int y = y0; y < y0 + t.h(); y++) {
				for (int x = x0; x < x0 + t.w(); x++) {
					assertTrue(sameColor(cell, bg.getRGB(x, y)), "vignette a cheval sur deux zones : " + t.label());
				}
			}
			// le fond de la vignette est celui de la cellule
			assertTrue(sameColor(cell, pageImage(t.image()).getRGB(0, 0)), "fond different de la cellule : " + t.label());
		}
	}

	/** Bornes {x0, y0, x1, y1} d'un element graphique du .sbsx (matrice de transformation et points). */
	private static double[] bounds(String body) {
		Matcher tr = Pattern.compile("<m_transform type=\"a\">([^<]*)</m_transform>").matcher(body);
		Matcher pts = Pattern.compile("<m_(?:points|polygon) type=\"a\">([^<]*)</m_(?:points|polygon)>").matcher(body);
		if (!tr.find() || !pts.find()) return null;
		String[] m = tr.group(1).trim().split("\\s+");
		String[] p = pts.group(1).trim().split("\\s+");
		double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
		// p[0] : nombre de points, puis x et y de chaque point (x' = a.x + c.y + e, y' = b.x + d.y + f)
		for (int i = 1; i + 1 < p.length; i += 2) {
			double px = Double.parseDouble(p[i]);
			double py = Double.parseDouble(p[i + 1]);
			double x = Double.parseDouble(m[0]) * px + Double.parseDouble(m[2]) * py + Double.parseDouble(m[4]);
			double y = Double.parseDouble(m[1]) * px + Double.parseDouble(m[3]) * py + Double.parseDouble(m[5]);
			x0 = Math.min(x0, x);
			y0 = Math.min(y0, y);
			x1 = Math.max(x1, x);
			y1 = Math.max(y1, y);
		}
		return new double[] { x0, y0, x1, y1 };
	}

	@Test
	void pageMatrixCoversTheOldBandsAndLeavesTheHomeLinkOnTheRight() throws IOException {
		String text = profile();
		Map<String, Element> all = elements(text);
		Element page = byName(all, "IDiagram", AnalysisTablesPlan.PAGE);
		String guid = all.entrySet().stream().filter(x -> x.getValue() == page).findFirst().get().getKey();
		int start = text.indexOf("<CGIClassChart type=\"e\">", text.indexOf(guid + "</_id>"));
		String block = text.substring(start, text.indexOf("</IDiagram>", start));
		int right = AnalysisTablesPlan.MATRIX_X + AnalysisTablesPlan.MATRIX_W;
		int bottom = AnalysisTablesPlan.MATRIX_Y + AnalysisTablesPlan.MATRIX_H;
		// bandes et titres : sous le fond, donc retires par le programme
		Matcher shape = Pattern.compile("<(CGIFreeShape|CGIFreeText) type=\"e\">(.*?)</\\1>", Pattern.DOTALL).matcher(block);
		int n = 0;
		while (shape.find()) {
			double[] b = bounds(shape.group(2));
			if (b == null) continue;
			n++;
			assertTrue(b[0] >= AnalysisTablesPlan.MATRIX_X - 2 && b[1] >= AnalysisTablesPlan.MATRIX_Y - 2
					&& b[2] <= right + 2 && b[3] <= bottom + 2, "decor hors de la matrice : " + List.of(b[0], b[1], b[2], b[3]));
		}
		assertTrue(n >= 6, "bandes et titres de la page : " + n);
		// lien Home : a droite de la matrice, laisse en place
		Matcher home = Pattern.compile("<CGIGenericElement type=\"e\">((?:(?!</CGIGenericElement>).)*?<m_str type=\"a\">Home</m_str>.*?)</CGIGenericElement>",
				Pattern.DOTALL).matcher(block);
		assertTrue(home.find(), "lien Home absent de la page");
		double[] b = bounds(home.group(1));
		assertTrue(b[0] >= right, "lien Home sous la matrice : " + b[0]);
	}
}
