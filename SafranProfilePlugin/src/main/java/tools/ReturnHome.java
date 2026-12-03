package tools;

import com.telelogic.rhapsody.core.IRPApplication;
import com.telelogic.rhapsody.core.IRPDiagram;
import com.telelogic.rhapsody.core.IRPModelElement;

/**
 * Bouton "Return home" (barre d'outils et menu contextuel) : ouvre la page Home du profil.
 *
 * <p>La page est retrouvee par son GUID a chaque clic, et non une seule fois au chargement
 * du plugin. L'objet garde en memoire depuis le chargement devenait invalide des que Rhapsody
 * rechargeait le profil (projet ferme puis rouvert, unite rechargee, mise a jour depuis RMM) :
 * le clic levait alors "Rhapsody object deleted".</p>
 */
public class ReturnHome extends RhapsodyTool {

    public static final String COMMAND = "Return home";

    /** GUID du diagramme Monitoring::Home du profil. */
    public static final String HOME_PAGE_GUID = "GUID 21770c96-9bc3-4fe9-b489-f18e40cfd25e";

    public ReturnHome(IRPApplication rpyApp) {
        super(rpyApp);
    }

    @Override
    public String commandName() {
        return COMMAND;
    }

    @Override
    public void execute() {
        // Recherche au moment du clic : objet toujours a jour, meme apres un rechargement
        IRPModelElement page = findByGuid(HOME_PAGE_GUID);
        if (!(page instanceof IRPDiagram)) {
            // Profil absent du projet ou page supprimee : message, sans exception
            rhpLog.error("Rhapsody Home Page is not present in the project.");
            return;
        }
        rhpLog.debug("Open Rhapsody Home Page Requested.");
        ((IRPDiagram) page).openDiagram();
    }

    @Override
    public boolean isUndoable() {
        // simple navigation : rien a annuler
        return false;
    }
}
