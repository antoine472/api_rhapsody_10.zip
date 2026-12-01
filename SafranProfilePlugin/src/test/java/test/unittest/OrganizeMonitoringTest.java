package test.unittest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.telelogic.rhapsody.core.IRPCollection;
import com.telelogic.rhapsody.core.IRPModelElement;
import com.telelogic.rhapsody.core.IRPPackage;
import com.telelogic.rhapsody.core.IRPTableLayout;
import com.telelogic.rhapsody.core.IRPTableView;
import com.telelogic.rhapsody.core.RhapsodyRuntimeException;

import test.manual.OrganizeMonitoring;
import test.manual.UpdateAnalysisTables;

/**
 * Programmes OrganizeMonitoring et UpdateAnalysisTables face aux erreurs de Rhapsody
 * (Rhapsody simule par Mockito). Cas d'origine : getItsTableLayout() d'une vue sans
 * layout (Circuit diagrams) leve "Erreur non specifiee" et arretait tout le programme.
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
}
