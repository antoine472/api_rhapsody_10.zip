package test.unittest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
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
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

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
import com.telelogic.rhapsody.core.RhapsodyRuntimeException;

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
 *       avant les vignettes, colonne de droite intacte, rien de modifie si une image manque ;</li>
 *   <li>nouvelle adresse de la vignette Tool Documentation ;</li>
 *   <li>liens de la page Analysis Tables : chacun ouvre la table mise a jour.</li>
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
		final IRPGraphNode node = mock(IRPGraphNode.class);
		final Map<String, IRPHyperLink> links = new HashMap<>();
		final IRPGraphElement domainTile;
		final IRPGraphElement flowchartTile;
		final IRPGraphElement band;
		final IRPGraphElement bandTitle;
		final IRPGraphElement rightPanel;
		final IRPGraphElement rightPanelMisread;
		final IRPGraphElement documentationTile;
		final IRPGraphElement unknownShape;

		HomeFixture() {
			when(home.getName()).thenReturn("Home");
			when(app.createNewCollection()).thenReturn(removed);
			when(home.addNewNodeForElement(any(), anyInt(), anyInt(), anyInt(), anyInt())).thenReturn(node);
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
			unknownShape = graphic(null);
			IRPCollection all = coll(domainTile, flowchartTile, band, bandTitle, rightPanel, rightPanelMisread,
					documentationTile, unknownShape);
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
		verify(f.removed, never()).addGraphicalItem(f.unknownShape);
		// ordre : retrait, fond, puis vignettes (dessinees au-dessus du fond)
		InOrder order = inOrder(f.home);
		order.verify(f.home).removeGraphElements(f.removed);
		order.verify(f.home).addImage(new File(dir.toFile(), MonitoringPlan.HOME_BACKGROUND).getPath(),
				MonitoringPlan.MATRIX_X, MonitoringPlan.MATRIX_Y, MonitoringPlan.MATRIX_W, MonitoringPlan.MATRIX_H);
		order.verify(f.home, times(MonitoringPlan.HOME_TILES.size()))
				.addNewNodeForElement(any(), anyInt(), anyInt(), anyInt(), anyInt());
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
		assertEquals(0, job.errors());
	}

	@Test
	void homeIsLeftUntouchedWhenAnImageIsMissing() throws IOException {
		HomeFixture f = new HomeFixture();

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, false);
		job.layoutHome(imageDir(false).toString());

		verify(f.home, never()).removeGraphElements(any());
		verify(f.home, never()).addImage(anyString(), anyInt(), anyInt(), anyInt(), anyInt());
		verify(f.home, never()).addNewNodeForElement(any(), anyInt(), anyInt(), anyInt(), anyInt());
		assertEquals(1, job.errors());
		assertTrue(job.report().stream().anyMatch(l -> l.contains("images introuvables")));
	}

	@Test
	void dryRunReportsTheHomeChangesWithoutMakingThem() throws IOException {
		HomeFixture f = new HomeFixture();

		OrganizeMonitoring job = new OrganizeMonitoring(f.app, monitoring, true);
		job.layoutHome(imageDir(true).toString());

		verify(f.home, never()).removeGraphElements(any());
		verify(f.home, never()).addImage(anyString(), anyInt(), anyInt(), anyInt(), anyInt());
		verify(f.home, never()).addNewNodeForElement(any(), anyInt(), anyInt(), anyInt(), anyInt());
		assertTrue(job.report().contains(
				"  page Home : 2 vignette(s) de table d'index et 2 element(s) de decor retires"), job.report().toString());
		HomeTile domain = MonitoringPlan.homeTileOf("Domain Diagram");
		assertTrue(job.report().contains("  vignette 'Domain Diagram' -> " + domain.x() + "," + domain.y() + " "
				+ domain.w() + "x" + domain.h()), job.report().toString());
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
}
