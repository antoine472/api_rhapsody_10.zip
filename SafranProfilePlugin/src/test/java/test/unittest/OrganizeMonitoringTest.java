package test.unittest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.telelogic.rhapsody.core.HYPNameType;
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
import com.telelogic.rhapsody.core.IRPProject;
import com.telelogic.rhapsody.core.IRPTableLayout;
import com.telelogic.rhapsody.core.IRPTableView;
import com.telelogic.rhapsody.core.RhapsodyRuntimeException;

import test.manual.AnalysisTablesPlan;
import test.manual.AnalysisTablesPlan.PageTile;
import test.manual.AnalysisTablesPlan.TableUpdate;
import test.manual.MonitoringPlan;
import test.manual.MonitoringPlan.DiagramIndex;
import test.manual.MonitoringPlan.HomeTile;
import test.manual.OrganizeMonitoring;
import test.manual.UpdateAnalysisTables;
import tools.OpenToolDocumentation;

/**
 * Programmes OrganizeMonitoring et UpdateAnalysisTables (Rhapsody simule par Mockito) :
 * <ul>
 *   <li>erreurs de Rhapsody : getItsTableLayout() d'une vue sans layout (Circuit diagrams)
 *       leve "Erreur non specifiee" et arretait tout le programme ;</li>
 *   <li>page Home en matrice : anciennes vignettes et anciennes bandes retirees, fond pose
 *       avant les vignettes (commentaire affiche par son image, repris d'un passage a
 *       l'autre, sans doublon), colonne de droite intacte, rien de modifie si une image
 *       manque, page fermee pendant la mise en page puis rouverte ;</li>
 *   <li>nouvelle adresse de la vignette Tool Documentation ;</li>
 *   <li>liens de la page Analysis Tables : chacun ouvre la table mise a jour ;</li>
 *   <li>tables ajoutees a la page Analysis Tables : rangement, vignette creee, FICD restructuree,
 *       colonne Invokes Function remplacee, vue en double dans NOK, page en matrice.</li>
 * </ul>
 */
public class OrganizeMonitoringTest {

	private IRPPackage monitoring;
	private IRPPackage ok;
	private IRPPackage indexes;
	private IRPPackage operational;
	private IRPPackage nok;

	/** Collection Rhapsody simulee. */
	private static IRPCollection coll(Object... items) {
		IRPCollection c = mock(IRPCollection.class);
		when(c.toList()).thenReturn(new ArrayList<>(List.of(items)));
		return c;
	}

	/**
	 * Contenu simule d'un element. La collection est creee AVANT le when() : Mockito refuse
	 * de preparer un second objet simule au milieu d'un when() deja commence.
	 */
	private static void nested(IRPModelElement e, Object... items) {
		IRPCollection c = coll(items);
		when(e.getNestedElements()).thenReturn(c);
	}

	private static IRPPackage pkg(String name, String guid) {
		IRPPackage p = mock(IRPPackage.class);
		when(p.getName()).thenReturn(name);
		when(p.getGUID()).thenReturn(guid);
		nested(p);
		return p;
	}

	private static IRPTableView view(String name, IRPModelElement owner) {
		IRPTableView v = mock(IRPTableView.class);
		when(v.getName()).thenReturn(name);
		when(v.getOwner()).thenReturn(owner);
		nested(v);
		return v;
	}

	private IRPTableLayout layout(String name, IRPModelElement owner) {
		IRPTableLayout l = mock(IRPTableLayout.class);
		when(l.getName()).thenReturn(name);
		when(l.getOwner()).thenReturn(owner);
		return l;
	}

	/** Contenu de la racine de Monitoring (les dossiers OK et NOK y sont toujours). */
	private void root(Object... items) {
		List<Object> all = new ArrayList<>(List.of(items));
		all.add(ok);
		all.add(nok);
		nested(monitoring, all.toArray());
	}

	@BeforeEach
	void setUp() {
		monitoring = pkg("Monitoring", "GUID-MON");
		ok = pkg("OK", "GUID-OK");
		indexes = pkg("Diagram Indexes", "GUID-DI");
		operational = pkg("A - Operational", "GUID-A");
		nok = pkg("NOK", "GUID-NOK");
		when(monitoring.findNestedElement("OK", "Package")).thenReturn(ok);
		when(monitoring.findNestedElement("NOK", "Package")).thenReturn(nok);
		when(ok.findNestedElement("Diagram Indexes", "Package")).thenReturn(indexes);
		when(indexes.findNestedElement("A - Operational", "Package")).thenReturn(operational);
		nested(ok, indexes);
		nested(indexes, operational);
	}

	@Test
	void viewWithoutLayoutIsMovedWithoutStoppingTheProgram() {
		// Circuit diagrams : getItsTableLayout() leve l'erreur vue chez l'utilisateur
		IRPTableView circuit = view("Circuit diagrams", monitoring);
		when(circuit.getItsTableLayout()).thenThrow(new RhapsodyRuntimeException("Erreur non specifiee"));
		IRPTableView lifecycle = view("Lifecycle diagrams", monitoring);
		IRPTableLayout lifecycleLayout = layout("LifecycleDiagramLayout", monitoring);
		when(lifecycle.getItsTableLayout()).thenReturn(lifecycleLayout);
		root(circuit, lifecycle, lifecycleLayout);

		OrganizeMonitoring job = new OrganizeMonitoring(null, monitoring, false);
		job.organize();

		verify(circuit).setOwner(nok);
		verify(lifecycle).setOwner(operational);
		verify(lifecycleLayout).setOwner(operational);
		assertEquals(0, job.errors());
	}

	@Test
	void anErrorOnOneElementDoesNotStopTheFollowingOnes() {
		IRPTableView lifecycle = view("Lifecycle diagrams", monitoring);
		when(lifecycle.getItsTableLayout()).thenReturn(null);
		doThrow(new RhapsodyRuntimeException("Erreur non specifiee")).when(lifecycle).setOwner(any());
		IRPTableView circuit = view("Circuit diagrams", monitoring);
		root(lifecycle, circuit);

		OrganizeMonitoring job = new OrganizeMonitoring(null, monitoring, false);
		job.organize();

		// Lifecycle diagrams est traite avant Circuit diagrams dans le plan
		assertEquals(1, job.errors());
		assertTrue(job.report().stream().anyMatch(l -> l.contains("ERREUR sur 'Lifecycle diagrams'")));
		verify(circuit).setOwner(nok);
	}

	@Test
	void relaunchPutsALayoutLeftAtTheRootNextToItsView() {
		// vue deja rangee par un premier passage, layout reste a la racine
		IRPTableView domain = view("Domain Diagram", operational);
		IRPTableLayout domainLayout = layout("DomainDiagramLayout", monitoring);
		when(domain.getItsTableLayout()).thenReturn(domainLayout);
		nested(operational, domain);
		root(domainLayout);

		OrganizeMonitoring job = new OrganizeMonitoring(null, monitoring, false);
		job.organize();

		verify(domain, never()).setOwner(any());
		verify(domainLayout).setOwner(operational);
	}

	@Test
	void dryRunMovesNothing() {
		IRPTableView circuit = view("Circuit diagrams", monitoring);
		when(circuit.getItsTableLayout()).thenThrow(new RhapsodyRuntimeException("Erreur non specifiee"));
		root(circuit);

		OrganizeMonitoring job = new OrganizeMonitoring(null, monitoring, true);
		job.organize();

		verify(circuit, never()).setOwner(any());
		assertTrue(job.report().stream().anyMatch(l -> l.contains("deplace VIEW 'Circuit diagrams' -> NOK")));
	}

	@Test
	void layoutOfReturnsNullInsteadOfFailing() {
		IRPTableView broken = view("Circuit diagrams", monitoring);
		when(broken.getItsTableLayout()).thenThrow(new RhapsodyRuntimeException("Erreur non specifiee"));
		assertEquals(null, OrganizeMonitoring.layoutOf(broken));
	}

	@Test
	void updateAnalysisTablesSkipsAViewWithoutLayoutAndContinues() {
		// Use Case : vue sans layout (erreur Rhapsody) ; Stakeholders : renommage en erreur
		IRPTableView useCase = view("UseCaseView", monitoring);
		when(useCase.getItsTableLayout()).thenThrow(new RhapsodyRuntimeException("Erreur non specifiee"));
		IRPTableView stakeholder = view("StakeholderView", monitoring);
		IRPTableLayout stakeholderLayout = layout("StakeholderLayout", monitoring);
		when(stakeholder.getItsTableLayout()).thenReturn(stakeholderLayout);
		doThrow(new RhapsodyRuntimeException("Erreur non specifiee")).when(stakeholderLayout).setName(any());
		IRPTableView component = view("TechnicalComponentView", monitoring);
		IRPTableLayout componentLayout = layout("TechnicalComponentLayout", monitoring);
		when(component.getItsTableLayout()).thenReturn(componentLayout);
		root(useCase, stakeholder, component);

		UpdateAnalysisTables job = new UpdateAnalysisTables(monitoring, false);
		job.run();

		assertTrue(job.report().stream().anyMatch(l -> l.contains("layout inattendu (null)")));
		assertEquals(1, job.errors());
		// la table suivante est bien traitee
		verify(componentLayout).setName("TechnicalComponent_SafranMLv2_Layout");
		verify(component).setName("TechnicalComponent_SafranMLv2_View");
	}

	// ------------------------------------------------------------------ page Home

	/** Propriete graphique simulee. */
	private static IRPGraphicalProperty prop(String value) {
		IRPGraphicalProperty p = mock(IRPGraphicalProperty.class);
		when(p.getValue()).thenReturn(value);
		return p;
	}

	/** Propriete graphique simulee, avec son nom (liste getAllGraphicalProperties). */
	private static IRPGraphicalProperty prop(String key, String value) {
		IRPGraphicalProperty p = prop(value);
		when(p.getKey()).thenReturn(key);
		return p;
	}

	/**
	 * Element graphique simule : element de modele represente (null pour une forme libre)
	 * et rectangle {x, y, largeur, hauteur} (null : Rhapsody ne donne pas de position).
	 */
	private static IRPGraphElement graphic(IRPModelElement model, int... bounds) {
		IRPGraphElement ge = mock(IRPGraphElement.class);
		when(ge.getModelObject()).thenReturn(model);
		if (bounds.length == 0) {
			when(ge.getGraphicalProperty(anyString())).thenThrow(new RhapsodyRuntimeException("Erreur non specifiee"));
			return ge;
		}
		IRPGraphicalProperty position = prop(bounds[0] + "," + bounds[1]);
		IRPGraphicalProperty width = prop(String.valueOf(bounds[2]));
		IRPGraphicalProperty height = prop(String.valueOf(bounds[3]));
		when(ge.getGraphicalProperty("Position")).thenReturn(position);
		when(ge.getGraphicalProperty("Width")).thenReturn(width);
		when(ge.getGraphicalProperty("Height")).thenReturn(height);
		return ge;
	}

	private static IRPComment comment(String name, String guid) {
		IRPComment c = mock(IRPComment.class);
		when(c.getName()).thenReturn(name);
		when(c.getGUID()).thenReturn(guid);
		when(c.getMetaClass()).thenReturn("Comment");
		return c;
	}

	private static IRPHyperLink hyperLink(String guid) {
		IRPHyperLink l = mock(IRPHyperLink.class);
		when(l.getGUID()).thenReturn(guid);
		return l;
	}

	/** Dossier temporaire contenant les images attendues (fichiers vides : seule la presence compte). */
	private static Path imageDir(boolean complete) throws IOException {
		Path dir = Files.createTempDirectory("home-grid");
		if (!complete) return dir;
		Files.createFile(dir.resolve(MonitoringPlan.HOME_BACKGROUND));
		for (HomeTile t : MonitoringPlan.HOME_TILES) Files.createFile(dir.resolve(t.image()));
		return dir;
	}

	/** Contexte d'un test de la page Home : diagramme, vignettes des tables d'index, elements graphiques. */
	private final class HomeFixture {
		final IRPApplication app = mock(IRPApplication.class);
		final IRPDiagram home = mock(IRPDiagram.class);
		final IRPCollection removed = mock(IRPCollection.class);
		/** Dessin d'une vignette. */
		final IRPGraphNode node = mock(IRPGraphNode.class);
		/** Commentaire de fond cree par le programme, et son dessin. */
		final IRPComment background = comment(MonitoringPlan.HOME_BACKGROUND_COMMENT, "GUID-BG");
		final IRPGraphNode backgroundNode = mock(IRPGraphNode.class);
		final Map<String, IRPHyperLink> links = new HashMap<>();
		final IRPGraphElement domainTile;
		final IRPGraphElement flowchartTile;
		final IRPGraphElement band;
		final IRPGraphElement bandTitle;
		final IRPGraphElement rightPanel;
		final IRPGraphElement rightPanelMisread;
		final IRPGraphElement documentationTile;
		final IRPGraphElement checkModelTile;
		final IRPGraphElement unknownShape;

		HomeFixture() {
			when(home.getName()).thenReturn("Home");
			when(app.createNewCollection()).thenReturn(removed);
			when(home.addNewNodeForElement(any(), anyInt(), anyInt(), anyInt(), anyInt())).thenReturn(node);
			when(home.addNewNodeForElement(eq(background), anyInt(), anyInt(), anyInt(), anyInt()))
					.thenReturn(backgroundNode);
			when(monitoring.addNewAggr("Comment", MonitoringPlan.HOME_BACKGROUND_COMMENT)).thenReturn(background);
			// toutes les tables d'index, rangees dans A - Operational, chacune avec sa vignette
			List<Object> views = new ArrayList<>();
			for (DiagramIndex d : MonitoringPlan.DIAGRAM_INDEX_TABLES) {
				IRPHyperLink link = hyperLink("LINK-" + d.view());
				links.put(d.view(), link);
				views.add(view(d.view(), operational, link));
			}
			nested(operational, views.toArray());
			// contenu actuel de la page
			// geometrie de la page Home du profil (baseline du 01/12/2026) : bandes de x = 6 a 1055,
			// colonne de droite de 1055 a 1325
			domainTile = graphic(links.get("Domain Diagram"), 153, 81, 122, 100);
			flowchartTile = graphic(links.get("Operational Flowchart diagrams"), 833, 81, 122, 100);
			band = graphic(null, 6, 5, 1049, 213);
			bandTitle = graphic(null, 327, 5, 265, 35);
			rightPanel = graphic(null, 1055, 5, 270, 852);
			// fond gris de la colonne de droite dont la position serait mal lue (dans la matrice) : garde grace a sa couleur
			rightPanelMisread = graphic(null, 6, 5, 179, 852);
			when(rightPanelMisread.getPropertyValue("Format.Rectangle.Fill.FillColor")).thenReturn("230,230,230");
			documentationTile = graphic(hyperLink(OpenToolDocumentation.DOCUMENTATION_LINK_GUID), 1120, 30, 158, 165);
			// Check Model : commentaire affiche par son image, dans la colonne de droite
			checkModelTile = graphic(comment("Check Model", "GUID-CHECK"), 1130, 314, 163, 165);
			unknownShape = graphic(null);
			IRPCollection all = coll(domainTile, flowchartTile, band, bandTitle, rightPanel, rightPanelMisread,
					documentationTile, checkModelTile, unknownShape);
			when(home.getGraphicalElements()).thenReturn(all);
			root(home);
		}
	}

	/** Vue avec sa vignette (hyperlien agrege). */
	private static IRPTableView view(String name, IRPModelElement owner, IRPHyperLink link) {
		IRPTableView v = mock(IRPTableView.class);
		when(v.getName()).thenReturn(name);
		when(v.getOwner()).thenReturn(owner);
		nested(v, link);
		return v;
	}

	// ------------------------------------------------------------------ hyperliens des tables d'index

	/** Tables d'index du plan, rangees dans A - Operational ; avec ou sans leur hyperlien. */
	private Map<String, IRPTableView> indexViews(boolean withLinks) {
		Map<String, IRPTableView> views = new LinkedHashMap<>();
		for (DiagramIndex d : MonitoringPlan.DIAGRAM_INDEX_TABLES) {
			views.put(d.view(), withLinks ? view(d.view(), operational, hyperLink("LINK-" + d.view()))
					: view(d.view(), operational));
		}
		nested(operational, views.values().toArray());
		root();
		return views;
	}

	@Test
	void lostIndexLinksAreRecreatedWithTheirNewTerm() {
		Map<String, IRPTableView> views = indexViews(false);
		Map<String, IRPHyperLink> created = new HashMap<>();
		for (DiagramIndex d : MonitoringPlan.DIAGRAM_INDEX_TABLES) {
			IRPHyperLink link = hyperLink("NEW-" + d.view());
			created.put(d.view(), link);
			String type = MonitoringPlan.INDEX_LINK_NEW_TERMS.getOrDefault(d.view(), "HyperLink");
			when(views.get(d.view()).addNewAggr(type, d.view())).thenReturn(link);
		}

		OrganizeMonitoring job = new OrganizeMonitoring(mock(IRPApplication.class), monitoring, false);
		job.createMissingIndexes();

		// hyperlien avec New Term pour Use Case diagrams, hyperlien simple pour Domain Diagram
		IRPTableView useCase = views.get("Use Case diagrams");
		verify(useCase).addNewAggr("UseCaseDiagramTableViewHyperLink", "Use Case diagrams");
		verify(useCase, never()).addNewAggr("HyperLink", "Use Case diagrams");
		verify(views.get("Domain Diagram")).addNewAggr("HyperLink", "Domain Diagram");
		// chaque hyperlien vise sa table et affiche son nom
		for (DiagramIndex d : MonitoringPlan.DIAGRAM_INDEX_TABLES) {
			verify(created.get(d.view())).setTarget(views.get(d.view()));
			verify(created.get(d.view())).setDisplayOption(HYPNameType.RP_HYP_NAMETEXT, "");
		}
		assertTrue(job.report().contains("  hyperlien recree pour la table 'Use Case diagrams'"
				+ " (New Term UseCaseDiagramTableViewHyperLink)"), job.report().toString());
		assertTrue(job.report().contains("  hyperlien recree pour la table 'Domain Diagram'"), job.report().toString());
		assertEquals(0, job.errors());
	}

	@Test
	void dryRunAnnouncesTheLostIndexLinksWithoutCreatingThem() {
		Map<String, IRPTableView> views = indexViews(false);

		OrganizeMonitoring job = new OrganizeMonitoring(mock(IRPApplication.class), monitoring, true);
		job.createMissingIndexes();

		assertTrue(job.report().contains("  hyperlien a recreer pour la table 'Context Diagram'"
				+ " (New Term ContextDiagramTableViewHyperLink)"), job.report().toString());
		for (IRPTableView v : views.values()) verify(v, never()).addNewAggr(anyString(), anyString());
	}

	@Test
	void refusedNewTermFallsBackToAPlainHyperlink() {
		Map<String, IRPTableView> views = indexViews(false);
		IRPTableView useCase = views.get("Use Case diagrams");
		when(useCase.addNewAggr("UseCaseDiagramTableViewHyperLink", "Use Case diagrams"))
				.thenThrow(new RhapsodyRuntimeException("Cannot Create Object"));
		IRPHyperLink plain = hyperLink("PLAIN");
		when(useCase.addNewAggr("HyperLink", "Use Case diagrams")).thenReturn(plain);

		OrganizeMonitoring job = new OrganizeMonitoring(mock(IRPApplication.class), monitoring, false);
		job.createMissingIndexes();

		verify(plain).setTarget(useCase);
		assertTrue(job.report().contains("  ATTENTION New Term UseCaseDiagramTableViewHyperLink refuse"
				+ " (Cannot Create Object) : hyperlien simple"), job.report().toString());
	}

	@Test
	void indexTableWithItsHyperlinkIsLeftAlone() {
		Map<String, IRPTableView> views = indexViews(true);

		OrganizeMonitoring job = new OrganizeMonitoring(mock(IRPApplication.class), monitoring, false);
		job.createMissingIndexes();

		for (IRPTableView v : views.values()) verify(v, never()).addNewAggr(anyString(), anyString());
		assertTrue(job.report().stream().noneMatch(l -> l.contains("hyperlien")), job.report().toString());
	}

	@Test
	void homeBecomesTheMatrixAndKeepsTheRightColumn() throws IOException {
		HomeFixture f = new HomeFixture();
		Path dir = imageDir(true);

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(dir.toString());

		// retires : vignettes des tables d'index (Operational Flowchart compris) et anciennes bandes
		verify(f.removed).addGraphicalItem(f.domainTile);
		verify(f.removed).addGraphicalItem(f.flowchartTile);
		verify(f.removed).addGraphicalItem(f.band);
		verify(f.removed).addGraphicalItem(f.bandTitle);
		// gardes : colonne de droite, vignette Tool Documentation, forme sans position connue
		verify(f.removed, never()).addGraphicalItem(f.rightPanel);
		verify(f.removed, never()).addGraphicalItem(f.rightPanelMisread);
		verify(f.removed, never()).addGraphicalItem(f.documentationTile);
		verify(f.removed, never()).addGraphicalItem(f.checkModelTile);
		verify(f.removed, never()).addGraphicalItem(f.unknownShape);
		// ordre : page fermee, retrait, fond, vignettes (dessinees au-dessus du fond), page rouverte
		InOrder order = inOrder(f.home);
		order.verify(f.home).closeDiagram();
		order.verify(f.home).removeGraphElements(f.removed);
		order.verify(f.home).addNewNodeForElement(f.background, MonitoringPlan.MATRIX_X, MonitoringPlan.MATRIX_Y,
				MonitoringPlan.MATRIX_W, MonitoringPlan.MATRIX_H);
		order.verify(f.home, times(MonitoringPlan.HOME_TILES.size()))
				.addNewNodeForElement(any(IRPHyperLink.class), anyInt(), anyInt(), anyInt(), anyInt());
		order.verify(f.home).openDiagram();
		// fond : commentaire cree dans Monitoring, affiche par son image JPEG seule ; jamais d'image libre
		verify(monitoring).addNewAggr("Comment", MonitoringPlan.HOME_BACKGROUND_COMMENT);
		verify(f.backgroundNode).setSelectedImage(new File(dir.toFile(), MonitoringPlan.HOME_BACKGROUND).getPath());
		verify(f.backgroundNode).setImageLayout("Image Only Without Name");
		verify(f.backgroundNode).setGraphicalProperty("Width", String.valueOf(MonitoringPlan.MATRIX_W));
		verify(f.home, never()).addImage(anyString(), anyInt(), anyInt(), anyInt(), anyInt());
		// chaque vignette a sa place, Operational Flowchart n'est pas reposee
		for (HomeTile t : MonitoringPlan.HOME_TILES) {
			verify(f.home).addNewNodeForElement(f.links.get(t.view()), t.x(), t.y(), t.w(), t.h());
			verify(f.node).setSelectedImage(new File(dir.toFile(), t.image()).getPath());
			verify(f.node).setGraphicalProperty("Position", t.x() + "," + t.y());
		}
		verify(f.home, never()).addNewNodeForElement(eq(f.links.get("Operational Flowchart diagrams")), anyInt(),
				anyInt(), anyInt(), anyInt());
		// image seule, sans le nom (le libelle est dans l'image)
		int n = MonitoringPlan.HOME_TILES.size();
		verify(f.node, times(n)).setImageLayout("Image Only Without Name");
		verify(f.node, times(n)).setPropertyValue("General.Graphics.ImageOnlyShowName", "False");
		verify(f.node, times(n)).setPropertyValue("General.Graphics.EnableImageView", "True");
		// stereotype de l'hyperlien masque (New Terms ...TableViewHyperLink affiches au-dessus de l'image)
		verify(f.node, times(n)).setGraphicalProperty("ShowStereotype", "None");
		verify(f.node, never()).setPropertyValue(eq("ObjectModelGe.HyperLink.ShowStereotype"), anyString());
		assertEquals(0, job.errors());
	}

	@Test
	void homeIsLeftUntouchedWhenAnImageIsMissing() throws IOException {
		HomeFixture f = new HomeFixture();

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(imageDir(false).toString());

		verify(f.home, never()).closeDiagram();
		verify(f.home, never()).removeGraphElements(any());
		verify(f.home, never()).addNewNodeForElement(any(), anyInt(), anyInt(), anyInt(), anyInt());
		verify(monitoring, never()).addNewAggr(anyString(), anyString());
		assertEquals(1, job.errors());
		assertTrue(job.report().stream().anyMatch(l -> l.contains("images introuvables")));
	}

	@Test
	void dryRunReportsTheHomeChangesWithoutMakingThem() throws IOException {
		HomeFixture f = new HomeFixture();

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, true);
		job.layoutHome(imageDir(true).toString());

		verify(f.home, never()).closeDiagram();
		verify(f.home, never()).openDiagram();
		verify(f.home, never()).removeGraphElements(any());
		verify(f.home, never()).addNewNodeForElement(any(), anyInt(), anyInt(), anyInt(), anyInt());
		verify(monitoring, never()).addNewAggr(anyString(), anyString());
		assertTrue(job.report().contains("  fond : commentaire 'Home Background' a creer"), job.report().toString());
		assertTrue(job.report().contains(
				"  page Home : 2 vignette(s) de table et 2 element(s) de decor retires"), job.report().toString());
		HomeTile domain = MonitoringPlan.homeTileOf("Domain Diagram");
		assertTrue(job.report().contains("  vignette 'Domain Diagram' -> " + domain.x() + "," + domain.y() + " "
				+ domain.w() + "x" + domain.h()), job.report().toString());
	}

	@Test
	void stereotypeIsHiddenThroughThePropertyWhenRhapsodyDefinesIt() throws IOException {
		HomeFixture f = new HomeFixture();
		Path dir = imageDir(true);
		doThrow(new RhapsodyRuntimeException("Erreur non specifiee")).when(f.node)
				.setGraphicalProperty("ShowStereotype", "None");
		// hyperlien avec New Term : ses proprietes sont rangees sous le nom du New Term ; Rhapsody
		// definit ici la propriete (Label), puis relit la valeur posee
		when(f.links.get("Use Case diagrams").getUserDefinedMetaClass()).thenReturn("UseCaseDiagramTableViewHyperLink");
		when(f.node.getPropertyValue("ObjectModelGe.UseCaseDiagramTableViewHyperLink.ShowStereotype"))
				.thenReturn("Label", "None");

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(dir.toString());

		verify(f.node).setPropertyValue("ObjectModelGe.UseCaseDiagramTableViewHyperLink.ShowStereotype", "None");
		// propriete inconnue de Rhapsody (pas de ObjectModelGe::HyperLink::ShowStereotype) : jamais ecrite
		verify(f.node, never()).setPropertyValue(eq("ObjectModelGe.HyperLink.ShowStereotype"), anyString());
		assertEquals(0, job.errors());
	}

	@Test
	void stereotypeIsHiddenAfterTheImageIsPlaced() throws IOException {
		HomeFixture f = new HomeFixture();

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(imageDir(true).toString());

		// le choix de la disposition de l'image peut remettre l'affichage du stereotype : reglage en dernier
		InOrder order = inOrder(f.node);
		order.verify(f.node).setImageLayout("Image Only Without Name");
		order.verify(f.node).setGraphicalProperty("ShowStereotype", "None");
		// libelle du stereotype dans Rhapsody 10.0.3
		verify(f.node, times(MonitoringPlan.HOME_TILES.size())).setGraphicalProperty("ShowStereotypeLabel", "FALSE");
	}

	@Test
	void unexpectedErrorWhileHidingTheStereotypeKeepsEveryTile() throws IOException {
		HomeFixture f = new HomeFixture();
		// erreur imprevue (hors RhapsodyRuntimeException) pendant le reglage du stereotype
		when(f.node.getAllGraphicalProperties()).thenThrow(new IllegalStateException("collection illisible"));

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(imageDir(true).toString());

		// toutes les vignettes sont posees, avec leur image, et la page est rouverte
		int n = MonitoringPlan.HOME_TILES.size();
		verify(f.node, times(n)).setImageLayout("Image Only Without Name");
		verify(f.home).openDiagram();
		assertTrue(job.report().contains("  ATTENTION reglage du stereotype interrompu : "
				+ "java.lang.IllegalStateException: collection illisible"), job.report().toString());
		assertEquals(0, job.errors());
	}

	@Test
	void unexpectedErrorOnOneTileLeavesTheOthersAndReopensThePage() throws IOException {
		HomeFixture f = new HomeFixture();
		HomeTile first = MonitoringPlan.HOME_TILES.get(0);
		when(f.home.addNewNodeForElement(eq(f.links.get(first.view())), anyInt(), anyInt(), anyInt(), anyInt()))
				.thenThrow(new IllegalArgumentException("dessin refuse"));

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(imageDir(true).toString());

		int n = MonitoringPlan.HOME_TILES.size();
		verify(f.node, times(n - 1)).setImageLayout("Image Only Without Name");
		verify(f.home).openDiagram();
		assertTrue(job.report().stream().anyMatch(l -> l.startsWith("  ERREUR vignette '" + first.view() + "' : "
				+ "java.lang.IllegalArgumentException: dessin refuse")), job.report().toString());
		assertEquals(1, job.errors());
	}

	@Test
	void backgroundCommentNoLongerShowsTheWordComment() throws IOException {
		HomeFixture f = new HomeFixture();
		// ObjectModelGe::Comment::ShowStereotype existe, valeur par defaut Label
		when(f.backgroundNode.getPropertyValue("ObjectModelGe.Comment.ShowStereotype")).thenReturn("Label", "None");

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(imageDir(true).toString());

		InOrder order = inOrder(f.backgroundNode);
		order.verify(f.backgroundNode).setImageLayout("Image Only Without Name");
		order.verify(f.backgroundNode).setPropertyValue("ObjectModelGe.Comment.ShowStereotype", "None");
		assertEquals(0, job.errors());
	}

	@Test
	void stereotypeSettingsListedByRhapsodyAreTurnedOff() throws IOException {
		HomeFixture f = new HomeFixture();
		// reglage d'affichage du stereotype sous un autre nom, donne par getAllGraphicalProperties
		IRPGraphicalProperty display = prop("StereotypeDisplay", "Label");
		IRPGraphicalProperty width = prop("Width", "97");
		IRPGraphicalProperty name = prop("ShowName", "Name");
		IRPCollection all = coll(display, width, name);
		when(f.node.getAllGraphicalProperties()).thenReturn(all);
		IRPGraphicalProperty displayAfter = prop("StereotypeDisplay", "None");
		when(f.node.getGraphicalProperty("StereotypeDisplay")).thenReturn(displayAfter);
		IRPGraphicalProperty backgroundAfter = prop("ShowStereotype", "None");
		when(f.backgroundNode.getGraphicalProperty("ShowStereotype")).thenReturn(backgroundAfter);

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(imageDir(true).toString());

		int n = MonitoringPlan.HOME_TILES.size();
		verify(f.node, times(n)).setGraphicalProperty("StereotypeDisplay", "None");
		verify(f.node, never()).setGraphicalProperty("Width", "None");
		verify(f.node, never()).setGraphicalProperty("ShowName", "None");
		// bilan de la page : fond et vignettes ; proprietes d'une vignette lues avant reglage
		assertTrue(job.report().contains("  stereotype masque sur " + (n + 1)
				+ " dessin(s) (Display Options > Stereotype : None)"), job.report().toString());
		assertTrue(job.report().contains("  proprietes graphiques d'un dessin (diagnostic) : "
				+ "StereotypeDisplay=Label, Width=97, ShowName=Name"), job.report().toString());
	}

	@Test
	void tilesArePlacedEvenIfTheStereotypeCannotBeHidden() throws IOException {
		HomeFixture f = new HomeFixture();
		Path dir = imageDir(true);
		doThrow(new RhapsodyRuntimeException("Erreur non specifiee")).when(f.node)
				.setGraphicalProperty("ShowStereotype", "None");
		doThrow(new RhapsodyRuntimeException("Erreur non specifiee")).when(f.node)
				.setPropertyValue("ObjectModelGe.HyperLink.ShowStereotype", "None");

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(dir.toString());

		// affichage seulement : chaque vignette garde son image, un seul avertissement
		int n = MonitoringPlan.HOME_TILES.size();
		verify(f.node, times(n)).setImageLayout("Image Only Without Name");
		assertEquals(1, job.report().stream().filter(l -> l.contains("ATTENTION stereotype laisse visible sur")).count(),
				job.report().toString());
		assertEquals(0, job.errors());
	}

	@Test
	void backgroundCommentIsTakenOffThePageWhenItsImageIsRefused() throws IOException {
		HomeFixture f = new HomeFixture();
		Path dir = imageDir(true);
		// le dessin du commentaire refuse l'image : il ne doit pas rester comme une grande note vide
		doThrow(new RhapsodyRuntimeException("Cannot Create Object")).when(f.backgroundNode).setSelectedImage(anyString());

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(dir.toString());

		verify(f.removed).addGraphicalItem(f.backgroundNode);
		// une fois pour l'ancien contenu, une fois pour le commentaire pose a moitie
		verify(f.home, times(2)).removeGraphElements(f.removed);
		// les vignettes sont posees quand meme
		verify(f.home, times(MonitoringPlan.HOME_TILES.size()))
				.addNewNodeForElement(any(IRPHyperLink.class), anyInt(), anyInt(), anyInt(), anyInt());
		assertEquals(1, job.errors());
		assertTrue(job.report().contains("  ERREUR fond de la matrice : Cannot Create Object"), job.report().toString());
		assertTrue(job.report().contains("  commentaire de fond retire de la page (image refusee)"),
				job.report().toString());
	}

	@Test
	void backgroundCommentOfAPreviousRunIsReusedAndPutBackUnderTheTiles() throws IOException {
		HomeFixture f = new HomeFixture();
		Path dir = imageDir(true);
		IRPComment previous = comment(MonitoringPlan.HOME_BACKGROUND_COMMENT, "GUID-OLD");
		IRPGraphElement previousDrawing = graphic(previous, 6, 5, 1049, 852);
		IRPCollection all = coll(f.domainTile, f.band, f.rightPanel, previousDrawing);
		when(f.home.getGraphicalElements()).thenReturn(all);
		IRPCollection comments = coll(previous);
		when(monitoring.getNestedElementsByMetaClass("Comment", 0)).thenReturn(comments);

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(dir.toString());

		// l'ancien dessin est retire, le meme commentaire est repose sous les vignettes
		verify(f.removed).addGraphicalItem(previousDrawing);
		verify(monitoring, never()).addNewAggr(anyString(), anyString());
		verify(previous, never()).deleteFromProject();
		verify(f.home).addNewNodeForElement(previous, MonitoringPlan.MATRIX_X, MonitoringPlan.MATRIX_Y,
				MonitoringPlan.MATRIX_W, MonitoringPlan.MATRIX_H);
		assertTrue(job.report().contains("    ancien fond retire (commentaire 'Home Background')"),
				job.report().toString());
		assertEquals(0, job.errors());
	}

	@Test
	void backgroundCommentDrawnInTheMatrixIsReusedEvenIfRhapsodyDoesNotListIt() throws IOException {
		// cas du 04/12/2026 : le commentaire du 1er passage n'a pas ete retrouve dans Monitoring,
		// le 2e passage en a cree un second. Son dessin dans la matrice suffit a le reconnaitre.
		HomeFixture f = new HomeFixture();
		Path dir = imageDir(true);
		IRPComment previous = comment("comment_0", "GUID-OLD");
		IRPGraphElement previousDrawing = graphic(previous, 6, 5, 1049, 852);
		IRPCollection all = coll(f.domainTile, f.rightPanel, f.checkModelTile, previousDrawing);
		when(f.home.getGraphicalElements()).thenReturn(all);
		IRPCollection none = coll();
		when(monitoring.getNestedElementsByMetaClass("Comment", 0)).thenReturn(none);

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(dir.toString());

		verify(f.removed).addGraphicalItem(previousDrawing);
		verify(f.removed, never()).addGraphicalItem(f.checkModelTile);
		verify(monitoring, never()).addNewAggr(anyString(), anyString());
		verify(f.home).addNewNodeForElement(previous, MonitoringPlan.MATRIX_X, MonitoringPlan.MATRIX_Y,
				MonitoringPlan.MATRIX_W, MonitoringPlan.MATRIX_H);
		assertTrue(job.report().contains("  fond pose : image du commentaire 'comment_0'"), job.report().toString());
		assertEquals(0, job.errors());
	}

	@Test
	void duplicateBackgroundCommentsLeftByPreviousRunsAreDeleted() throws IOException {
		HomeFixture f = new HomeFixture();
		Path dir = imageDir(true);
		IRPComment first = comment(MonitoringPlan.HOME_BACKGROUND_COMMENT, "GUID-1");
		IRPComment second = comment(MonitoringPlan.HOME_BACKGROUND_COMMENT, "GUID-2");
		IRPGraphElement firstDrawing = graphic(first, 6, 5, 1049, 852);
		IRPGraphElement secondDrawing = graphic(second, 6, 5, 1049, 852);
		IRPCollection all = coll(f.domainTile, f.rightPanel, firstDrawing, secondDrawing);
		when(f.home.getGraphicalElements()).thenReturn(all);
		IRPCollection comments = coll(first, second);
		when(monitoring.getNestedElementsByMetaClass("Comment", 0)).thenReturn(comments);

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(dir.toString());

		// les deux dessins sont retires, le premier commentaire est repris, le second supprime
		verify(f.removed).addGraphicalItem(firstDrawing);
		verify(f.removed).addGraphicalItem(secondDrawing);
		verify(first, never()).deleteFromProject();
		verify(second).deleteFromProject();
		verify(monitoring, never()).addNewAggr(anyString(), anyString());
		verify(f.home).addNewNodeForElement(first, MonitoringPlan.MATRIX_X, MonitoringPlan.MATRIX_Y,
				MonitoringPlan.MATRIX_W, MonitoringPlan.MATRIX_H);
		assertTrue(job.report().contains("  commentaire de fond en double supprime : 'Home Background'"),
				job.report().toString());
		assertEquals(0, job.errors());
	}

	// ------------------------------------------------------------------ Tool Documentation

	private IRPHyperLink documentationLink(IRPApplication app, String url) {
		IRPProject project = mock(IRPProject.class);
		IRPHyperLink link = hyperLink(OpenToolDocumentation.DOCUMENTATION_LINK_GUID);
		when(link.getURL()).thenReturn(url);
		when(app.activeProject()).thenReturn(project);
		when(project.findElementByGUID(OpenToolDocumentation.DOCUMENTATION_LINK_GUID)).thenReturn(link);
		return link;
	}

	@Test
	void documentationLinkGetsTheNewAddress() {
		IRPApplication app = mock(IRPApplication.class);
		IRPHyperLink link = documentationLink(app,
				"https://inshare.grp.collab.group.safran/com/Safran48/SitePages/Support%20Rhapsody.aspx");

		new OrganizeMonitoring(app, monitoring, false).updateDocumentationLink();

		verify(link).setURL(MonitoringPlan.TOOL_DOCUMENTATION_URL);
	}

	@Test
	void documentationLinkAlreadyUpToDateIsNotRewritten() {
		IRPApplication app = mock(IRPApplication.class);
		IRPHyperLink link = documentationLink(app, " " + MonitoringPlan.TOOL_DOCUMENTATION_URL + " ");

		OrganizeMonitoring job = new OrganizeMonitoring(app, monitoring, false);
		job.updateDocumentationLink();

		verify(link, never()).setURL(anyString());
		assertTrue(job.report().contains("  Tool Documentation : adresse deja a jour"));
	}

	@Test
	void dryRunDoesNotChangeTheDocumentationLink() {
		IRPApplication app = mock(IRPApplication.class);
		IRPHyperLink link = documentationLink(app, "https://old.example/doc");

		OrganizeMonitoring job = new OrganizeMonitoring(app, monitoring, true);
		job.updateDocumentationLink();

		verify(link, never()).setURL(anyString());
		assertTrue(job.report().contains("  Tool Documentation : https://old.example/doc -> "
				+ MonitoringPlan.TOOL_DOCUMENTATION_URL));
	}

	// ------------------------------------------------------------------ liens de la page Analysis Tables

	/** Table Operational ICD de reference, avec sa vignette ouvrant la vue donnee. */
	private IRPHyperLink operationalIcd(IRPModelElement openedView, IRPTableView[] holder) {
		IRPHyperLink link = hyperLink("LINK-OPICD");
		IRPTableView view = view("OperationalICDNewProfile_View", monitoring, link);
		when(view.getGUID()).thenReturn("GUID-OPICD");
		IRPTableLayout layout = layout("OperationalICDNewProfile_Layout", monitoring);
		when(view.getItsTableLayout()).thenReturn(layout);
		IRPModelElement target = openedView == null ? view : openedView;
		when(link.getTarget()).thenReturn(target);
		root(view, layout);
		holder[0] = view;
		return link;
	}

	@Test
	void operationalIcdLinkOpensTheUpdatedTableInsteadOfTheOldOne() {
		// cas du profil : la vignette Operational ICD ouvrait "Operational ICD View" (dossier TBD)
		IRPModelElement oldView = mock(IRPTableView.class);
		when(oldView.getGUID()).thenReturn("GUID-OLD-OPICD");
		when(oldView.getName()).thenReturn("Operational ICD View");
		IRPTableView[] view = new IRPTableView[1];
		IRPHyperLink link = operationalIcd(oldView, view);

		UpdateAnalysisTables job = new UpdateAnalysisTables(monitoring, false);
		job.run();

		verify(link).setTarget(view[0]);
		verify(link).setDisplayOption(HYPNameType.RP_HYP_FREETEXT, "Operational ICD");
		assertTrue(job.report().contains(
				"  lien : ouvrait 'Operational ICD View', ouvre 'OperationalICD_SafranMLv2_View'"), job.report().toString());
		assertEquals(0, job.errors());
	}

	@Test
	void linkAlreadyOpeningItsTableIsNotRedirected() {
		IRPTableView[] view = new IRPTableView[1];
		IRPHyperLink link = operationalIcd(null, view);

		new UpdateAnalysisTables(monitoring, false).run();

		verify(link, never()).setTarget(any());
	}

	@Test
	void dryRunReportsTheRedirectionWithoutMakingIt() {
		IRPModelElement oldView = mock(IRPTableView.class);
		when(oldView.getGUID()).thenReturn("GUID-OLD-OPICD");
		when(oldView.getName()).thenReturn("Operational ICD View");
		IRPHyperLink link = operationalIcd(oldView, new IRPTableView[1]);

		UpdateAnalysisTables job = new UpdateAnalysisTables(monitoring, true);
		job.run();

		verify(link, never()).setTarget(any());
		assertTrue(job.report().stream().anyMatch(l -> l.startsWith("  lien : ouvrait 'Operational ICD View'")));
	}

	// ------------------------------------------------------------------ tables ajoutees a la page Analysis Tables

	@Test
	void addedTableGetsItsTileLinkAndMovesToThePageFolder() {
		IRPPackage pageFolder = pkg("Analysis Tables Page", "GUID-ATP");
		when(ok.findNestedElement("Analysis Tables Page", "Package")).thenReturn(pageFolder);
		IRPPackage other = pkg("Other Tables", "GUID-OTHER");
		IRPTableView acronym = view("Acronym Table View", other);
		when(acronym.getGUID()).thenReturn("GUID-ACRONYM");
		IRPTableLayout acronymLayout = layout("AcronymTableLayout", other);
		when(acronym.getItsTableLayout()).thenReturn(acronymLayout);
		IRPHyperLink created = mock(IRPHyperLink.class);
		when(acronym.addNewAggr("HyperLink", "Acronym")).thenReturn(created);
		// une fois cree, l'hyperlien ouvre deja la table : pas de redirection
		when(created.getTarget()).thenReturn(acronym);
		root(acronym);

		UpdateAnalysisTables job = new UpdateAnalysisTables(monitoring, false);
		job.run();

		verify(acronymLayout).setName("Acronym_SafranMLv2_Layout");
		verify(acronym).setName("Acronym_SafranMLv2_View");
		// vue et layout ranges avec les autres tables de la page
		verify(acronym).setOwner(pageFolder);
		verify(acronymLayout).setOwner(pageFolder);
		// vignette creee : hyperlien vers la table, texte libre = libelle de la table
		verify(created).setTarget(acronym);
		verify(created).setDisplayOption(HYPNameType.RP_HYP_FREETEXT, "Acronym");
		assertTrue(job.report().contains("  vignette creee : hyperlien 'Acronym'"), job.report().toString());
	}

	@Test
	void ficdRowsBecomeTheFlowPortsOfFunctions() {
		IRPApplication app = mock(IRPApplication.class);
		IRPCollection none = coll();
		when(app.createNewCollection()).thenReturn(none);
		IRPTableView ficd = view("FICD", monitoring);
		IRPTableLayout ficdLayout = layout("FICDLayout", monitoring);
		when(ficd.getItsTableLayout()).thenReturn(ficdLayout);
		// noms des colonnes tels que Rhapsody les rend (apres renommage)
		when(ficdLayout.getColumnName(2)).thenReturn("Type");
		when(ficdLayout.getColumnName(3)).thenReturn("Direction");
		when(ficdLayout.getColumnName(4)).thenReturn("Stereotype");
		root(ficd);

		UpdateAnalysisTables job = new UpdateAnalysisTables(app, monitoring, false);
		job.run();

		TableUpdate t = AnalysisTablesPlan.byBase("FICD");
		// lignes : le motif de contexte remplace le type d'element Argument
		verify(ficdLayout).setElementTypes(none);
		verify(ficdLayout).setPropertyValue(AnalysisTablesPlan.CONTEXT_PATTERN, t.contextPattern());
		for (int i = 0; i < 5; i++) verify(ficdLayout).setColumnContext(i, "port");
		verify(ficdLayout).setColumnName(0, "Function");
		verify(ficdLayout).setColumnName(1, "Flow Port");
		// Type : colonne Classifier convertie en User Defined Method ; Direction et Stereotype l'etaient deja
		verify(ficdLayout).setColumnType(2, AnalysisTablesPlan.USER_DEFINED_METHOD);
		verify(ficdLayout).setColumnProperty(2, AnalysisTablesPlan.IMPLEMENTATION);
		verify(ficdLayout, never()).setColumnType(eq(3), anyString());
		verify(ficdLayout, never()).setColumnType(eq(4), anyString());
		verify(ficdLayout).setColumnImplementationCellType(4, AnalysisTablesPlan.LIST);
		verify(ficdLayout).setColumnImplementationGetterCode(eq(3), contains("getPortDirection"));
		assertEquals(0, job.errors());
	}

	@Test
	void invokesFunctionColumnBecomesReferencedFunctions() {
		IRPTableView function = view("Function", monitoring);
		IRPTableLayout functionLayout = layout("FunctionLayout", monitoring);
		when(function.getItsTableLayout()).thenReturn(functionLayout);
		when(functionLayout.getColumnName(2)).thenReturn("Referenced Functions");
		root(function);

		new UpdateAnalysisTables(monitoring, false).run();

		// renommage, conversion en User Defined Method, puis getter des Function References
		InOrder order = inOrder(functionLayout);
		order.verify(functionLayout).setColumnName(2, "Referenced Functions");
		order.verify(functionLayout).setColumnType(2, AnalysisTablesPlan.USER_DEFINED_METHOD);
		order.verify(functionLayout).setColumnProperty(2, AnalysisTablesPlan.IMPLEMENTATION);
		order.verify(functionLayout).setColumnImplementationGetterCode(eq(2), contains("ReferencesFunction"));
	}

	@Test
	void dryRunAcceptsTheGetterOfAColumnThatWillBeRenamed() {
		IRPTableView systemFlow = view("System Flow", monitoring);
		IRPTableLayout systemFlowLayout = layout("SystemFlowLayout", monitoring);
		when(systemFlow.getItsTableLayout()).thenReturn(systemFlowLayout);
		// en DRY, la colonne porte encore son ancien nom
		when(systemFlowLayout.getColumnName(2)).thenReturn("Conceptual System");
		root(systemFlow);

		UpdateAnalysisTables job = new UpdateAnalysisTables(monitoring, true);
		job.run();

		assertTrue(job.report().contains("  getter colonne 2 'System' (List of model elements)"), job.report().toString());
		assertTrue(job.report().stream().noneMatch(l -> l.contains("ATTENTION colonne 2")), job.report().toString());
		verify(systemFlowLayout, never()).setColumnImplementationGetterCode(anyInt(), anyString());
	}

	@Test
	void duplicateDecompositionViewGoesToNok() {
		IRPTableView duplicate = view(AnalysisTablesPlan.DUPLICATE_VIEW, monitoring);
		IRPTableLayout shared = layout("Functional Decomposition Layout", monitoring);
		when(duplicate.getItsTableLayout()).thenReturn(shared);
		root(duplicate);

		UpdateAnalysisTables job = new UpdateAnalysisTables(monitoring, false);
		job.run();

		verify(duplicate).setOwner(nok);
		assertTrue(job.report().stream().anyMatch(l -> l.startsWith("== Vue en double")), job.report().toString());
	}

	@Test
	void viewWithTheDuplicateNameButAnotherLayoutStaysInPlace() {
		IRPTableView other = view(AnalysisTablesPlan.DUPLICATE_VIEW, monitoring);
		IRPTableLayout otherLayout = layout("Another Layout", monitoring);
		when(other.getItsTableLayout()).thenReturn(otherLayout);
		root(other);

		UpdateAnalysisTables job = new UpdateAnalysisTables(monitoring, false);
		job.run();

		verify(other, never()).setOwner(any());
		assertTrue(job.report().stream().anyMatch(l -> l.contains("layout inattendu (Another Layout)")),
				job.report().toString());
	}

	/** Dossier temporaire avec le fond, les images des vignettes et du bouton Home (fichiers vides). */
	private static Path pageImageDir() throws IOException {
		Path dir = Files.createTempDirectory("analysis-grid");
		Files.createFile(dir.resolve(AnalysisTablesPlan.PAGE_BACKGROUND));
		for (PageTile t : AnalysisTablesPlan.PAGE_TILES) Files.createFile(dir.resolve(t.image()));
		Files.createFile(dir.resolve(AnalysisTablesPlan.HOME_LINK.image()));
		return dir;
	}

	@Test
	void analysisTablesPageBecomesTheMatrixAndItsHomeLinkBecomesAButton() throws IOException {
		IRPApplication app = mock(IRPApplication.class);
		IRPCollection removed = mock(IRPCollection.class);
		when(app.createNewCollection()).thenReturn(removed);
		IRPDiagram page = mock(IRPDiagram.class);
		when(page.getName()).thenReturn(AnalysisTablesPlan.PAGE);
		IRPGraphNode node = mock(IRPGraphNode.class);
		when(page.addNewNodeForElement(any(), anyInt(), anyInt(), anyInt(), anyInt())).thenReturn(node);
		IRPComment background = comment(AnalysisTablesPlan.PAGE_BACKGROUND_COMMENT, "GUID-ATB");
		when(monitoring.addNewAggr("Comment", AnalysisTablesPlan.PAGE_BACKGROUND_COMMENT)).thenReturn(background);
		// Use Case : table de la page, avec sa vignette (hyperlien de la vue)
		IRPHyperLink useCaseLink = hyperLink("LINK-UC");
		IRPTableView useCase = view("UseCaseView", monitoring, useCaseLink);
		when(useCase.getGUID()).thenReturn("GUID-UCV");
		when(useCaseLink.getTarget()).thenReturn(useCase);
		IRPTableLayout useCaseLayout = layout("UseCaseLayout", monitoring);
		when(useCase.getItsTableLayout()).thenReturn(useCaseLayout);
		// page actuelle : ancienne bande (depuis le coin de la page), ancienne vignette, lien Home a droite
		IRPGraphElement band = graphic(null, 0, 0, 1080, 213);
		IRPGraphElement oldTile = graphic(useCaseLink, 15, 90, 195, 33);
		IRPHyperLink home = hyperLink("LINK-HOME");
		when(home.getTextToDisplay()).thenReturn("Home");
		IRPGraphElement homeLink = graphic(home, 1116, 20, 89, 72);
		IRPCollection all = coll(band, oldTile, homeLink);
		when(page.getGraphicalElements()).thenReturn(all);
		root(useCase, page);
		Path dir = pageImageDir();

		UpdateAnalysisTables job = new UpdateAnalysisTables(app, monitoring, false);
		job.run(dir.toString());

		verify(removed).addGraphicalItem(band);
		verify(removed).addGraphicalItem(oldTile);
		verify(removed, never()).addGraphicalItem(homeLink);
		// page fermee, ancien contenu retire, fond, vignette Use Case a sa place, page rouverte
		PageTile uc = AnalysisTablesPlan.PAGE_TILES.stream().filter(x -> x.label().equals("Use Case")).findFirst().get();
		InOrder order = inOrder(page);
		order.verify(page).closeDiagram();
		order.verify(page).removeGraphElements(removed);
		order.verify(page).addNewNodeForElement(background, AnalysisTablesPlan.MATRIX_X, AnalysisTablesPlan.MATRIX_Y,
				AnalysisTablesPlan.MATRIX_W, AnalysisTablesPlan.MATRIX_H);
		order.verify(page).addNewNodeForElement(useCaseLink, uc.x(), uc.y(), uc.w(), uc.h());
		order.verify(page).openDiagram();
		verify(node).setSelectedImage(new File(dir.toFile(), uc.image()).getPath());
		verify(page, never()).addImage(anyString(), anyInt(), anyInt(), anyInt(), anyInt());
		// lien Home : son dessin est garde, deplace a droite de la matrice et affiche par l'image du bouton
		PageTile h = AnalysisTablesPlan.HOME_LINK;
		verify(page, never()).addNewNodeForElement(eq(home), anyInt(), anyInt(), anyInt(), anyInt());
		verify(homeLink).setPropertyValue("General.Graphics.FitBoxToItsTextuals", "False");
		verify(homeLink).setSelectedImage(new File(dir.toFile(), h.image()).getPath());
		verify(homeLink).setImageLayout("Image Only Without Name");
		verify(homeLink).setGraphicalProperty("Width", String.valueOf(h.w()));
		verify(homeLink).setGraphicalProperty("Height", String.valueOf(h.h()));
		verify(homeLink).setGraphicalProperty("Position", h.x() + "," + h.y());
		verify(homeLink).setGraphicalProperty("ShowStereotype", "None");
		assertTrue(job.report().contains("  lien 'Home' -> " + h.x() + "," + h.y() + " " + h.w() + "x" + h.h()
				+ " (image " + h.image() + ")"), job.report().toString());
		// les autres tables n'existent pas dans ce modele simule : leurs vignettes sont signalees
		assertEquals(AnalysisTablesPlan.PAGE_TILES.size() - 1, job.errors());
		assertTrue(job.report().contains("  page Analysis Tables rouverte"), job.report().toString());
	}

	@Test
	void analysisTablesPageIsLeftUntouchedWithoutTheHomeButtonImage() throws IOException {
		IRPApplication app = mock(IRPApplication.class);
		IRPDiagram page = mock(IRPDiagram.class);
		when(page.getName()).thenReturn(AnalysisTablesPlan.PAGE);
		root(page);
		Path dir = pageImageDir();
		Files.delete(dir.resolve(AnalysisTablesPlan.HOME_LINK.image()));

		UpdateAnalysisTables job = new UpdateAnalysisTables(app, monitoring, false);
		job.run(dir.toString());

		verify(page, never()).closeDiagram();
		verify(page, never()).addNewNodeForElement(any(), anyInt(), anyInt(), anyInt(), anyInt());
		assertTrue(job.report().stream().anyMatch(l -> l.contains("images introuvables") && l.contains("Home.jpg")),
				job.report().toString());
	}

	@Test
	void dryRunAnnouncesTheHomeButtonWithoutTouchingTheLink() throws IOException {
		IRPApplication app = mock(IRPApplication.class);
		IRPDiagram page = mock(IRPDiagram.class);
		when(page.getName()).thenReturn(AnalysisTablesPlan.PAGE);
		IRPHyperLink home = hyperLink("LINK-HOME");
		when(home.getTextToDisplay()).thenReturn("Home");
		IRPGraphElement homeLink = graphic(home, 1116, 20, 89, 72);
		IRPCollection all = coll(homeLink);
		when(page.getGraphicalElements()).thenReturn(all);
		root(page);

		UpdateAnalysisTables job = new UpdateAnalysisTables(app, monitoring, true);
		job.run(pageImageDir().toString());

		PageTile h = AnalysisTablesPlan.HOME_LINK;
		assertTrue(job.report().contains("  lien 'Home' -> " + h.x() + "," + h.y() + " " + h.w() + "x" + h.h()
				+ " (image " + h.image() + ")"), job.report().toString());
		verify(homeLink, never()).setSelectedImage(anyString());
		verify(homeLink, never()).setGraphicalProperty(anyString(), anyString());
	}
}
