package info.openrocket.core.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import info.openrocket.core.preferences.DocumentPreferences;
import info.openrocket.core.rocketcomponent.DesignType;
import info.openrocket.core.rocketcomponent.NoseCone;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.simulation.exception.SimulationException;
import info.openrocket.core.util.BaseTestCase;
import info.openrocket.core.util.TestRockets;
import org.junit.jupiter.api.Test;

public class OpenRocketDocumentUndoRedoTest extends BaseTestCase {

	/**
	 * The design info stored on the Rocket itself (designer, revision, design type, kit name) has to survive an
	 * undo/redo round trip just like the component fields do.
	 */
	@Test
	public void undoRedoDesignInfo_restoresTheRocketsOwnFields() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(rocket);

		rocket.setName("My Rocket");
		rocket.setDesigner("Original designer");
		rocket.setRevision("Revision 1");
		rocket.setDesignType(DesignType.CLONE_KIT);
		rocket.setKitName("Original kit");
		document.clearUndo();

		document.addUndoPosition("Modify Rocket");
		rocket.setName("Renamed");
		rocket.setDesigner("Someone else");
		rocket.setRevision("Revision 2");
		rocket.setDesignType(DesignType.COMMERCIAL_KIT);
		rocket.setKitName("Other kit");

		document.undo();

		assertEquals("My Rocket", rocket.getName());
		assertEquals("Original designer", rocket.getDesigner());
		assertEquals("Revision 1", rocket.getRevision());
		assertEquals(DesignType.CLONE_KIT, rocket.getDesignType());
		assertEquals("Original kit", rocket.getKitName());

		document.redo();

		assertEquals("Renamed", rocket.getName());
		assertEquals("Someone else", rocket.getDesigner());
		assertEquals("Revision 2", rocket.getRevision());
		assertEquals(DesignType.COMMERCIAL_KIT, rocket.getDesignType());
		assertEquals("Other kit", rocket.getKitName());
	}

	@Test
	public void undoAndRedoRestoreSavedStateAndNotifyListenersWithUpdatedSavedFlag() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(rocket);
		document.setSaved(true);
		assertTrue(document.isSaved());

		List<Boolean> listenerSavedStates = new ArrayList<>();
		document.addDocumentChangeListener(event -> listenerSavedStates.add(document.isSaved()));

		document.addUndoPosition("Rename rocket");
		rocket.setName("Modified Alpha");
		assertFalse(document.isSaved());
		assertEquals(Boolean.FALSE, listenerSavedStates.get(listenerSavedStates.size() - 1));

		listenerSavedStates.clear();
		document.undo();
		assertTrue(document.isSaved(), "Undoing back to the saved snapshot must restore isSaved()");
		assertFalse(listenerSavedStates.isEmpty());
		assertTrue(listenerSavedStates.stream().allMatch(Boolean.TRUE::equals),
				"DocumentChangeListeners notified during undo must observe the restored saved state");

		listenerSavedStates.clear();
		document.redo();
		assertFalse(document.isSaved(), "Redoing away from the saved snapshot must mark the document unsaved");
		assertTrue(listenerSavedStates.stream().allMatch(Boolean.FALSE::equals));

		document.undo();
		assertTrue(document.isSaved());
	}

	@Test
	public void partialUndoOnDirtyDocumentPreservesUnsavedStateUntilSavepointIsReached() {
		OpenRocketDocument document = OpenRocketDocumentFactory.createNewRocket();
		assertTrue(document.isSaved());

		document.addUndoPosition("First edit");
		document.getRocket().setName("First unsaved edit");
		assertFalse(document.isSaved());

		document.addUndoPosition("Second edit");
		document.getRocket().getChild(0).addChild(new NoseCone());
		assertFalse(document.isSaved());

		// Discarding only the second edit leaves the first edit unsaved
		document.undo();
		assertEquals("First unsaved edit", document.getRocket().getName());
		assertFalse(document.isSaved(), "Undoing only the latest edit must not mark an earlier unsaved edit as saved");

		// Undoing the first edit reaches the initial savepoint
		document.undo();
		assertTrue(document.isSaved());
	}

	@Test
	public void savingMidHistoryTracksSavepointAcrossUndoPastSaveAndRedoBack() {
		OpenRocketDocument document = OpenRocketDocumentFactory.createNewRocket();

		document.addUndoPosition("Edit 1");
		document.getRocket().setName("Saved mid-history");
		document.setSaved(true);
		assertTrue(document.isSaved());

		document.addUndoPosition("Edit 2");
		document.getRocket().setName("After save");
		assertFalse(document.isSaved());

		// Undo back to the saved revision
		document.undo();
		assertEquals("Saved mid-history", document.getRocket().getName());
		assertTrue(document.isSaved());

		// Undo past the saved revision to the initial state
		document.undo();
		assertFalse(document.isSaved(), "Undoing earlier than the saved revision must mark the document unsaved");

		// Redo back to the saved revision
		document.redo();
		assertEquals("Saved mid-history", document.getRocket().getName());
		assertTrue(document.isSaved(), "Redoing back to the saved revision must restore isSaved()");

		// Redo forward past the saved revision
		document.redo();
		assertEquals("After save", document.getRocket().getName());
		assertFalse(document.isSaved());

		// Explicit setSaved(false) invalidates any savepoint even at that history entry
		document.undo();
		assertTrue(document.isSaved());
		document.setSaved(false);
		assertFalse(document.isSaved());
	}

	@Test
	public void nonUndoablePreferenceAndSimulatedDataChangesStayUnsavedAcrossComponentUndo() throws SimulationException {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		OpenRocketDocument document = new OpenRocketDocument(rocket);
		Simulation simulation = new Simulation(document, rocket);
		simulation.setFlightConfigurationId(TestRockets.TEST_FCID_0);
		simulation.setName("Sim 1");
		simulation.getOptions().setISAAtmosphere(true);
		simulation.getOptions().setTimeStep(0.05);
		document.addSimulation(simulation);
		document.clearUndo();
		document.setSaved(true);
		assertTrue(document.isSaved());

		// Non-undoable DocumentPreferences edit followed by undoable rocket edit + undo
		document.getDocumentPreferences().putColor(DocumentPreferences.PREF_3D_BACKGROUND_COLOR, Color.CYAN);
		assertFalse(document.isSaved());

		document.addUndoPosition("Rename rocket");
		rocket.setName("Temporary rename");
		document.undo();
		assertFalse(document.isSaved(), "Component undo must not clear dirty state from non-undoable preferences");

		// Saving records both undoable and non-undoable states
		document.setSaved(true);
		assertTrue(document.isSaved());

		// Running a simulation updates persisted flight data (not reverted by undo), so document stays unsaved
		document.addUndoPosition("Second rename");
		rocket.setName("Before sim run");
		document.undo();
		assertTrue(document.isSaved());

		simulation.simulate();
		assertFalse(document.isSaved());
		document.redo();
		document.undo();
		assertFalse(document.isSaved(), "Persisted simulation results must stay marked unsaved across undo/redo");

		// Saving directly after a non-undoable change (without an intervening undo) must keep undoModIDHistory
		// aligned so discarding a subsequent component edit restores isSaved().
		document.setSaved(true);
		assertTrue(document.isSaved());
		document.addUndoPosition("Edit after saving simulation results");
		rocket.setName("Discarded rename");
		assertFalse(document.isSaved());
		document.undo();
		assertTrue(document.isSaved(),
				"Undoing a component edit after saving non-undoable changes must restore isSaved()");

		document.getDocumentPreferences().putColor(DocumentPreferences.PREF_3D_BACKGROUND_COLOR, Color.ORANGE);
		document.setSaved(true);
		document.addUndoPosition("Edit after saving document preferences");
		rocket.setName("Second discarded rename");
		assertFalse(document.isSaved());
		document.undo();
		assertTrue(document.isSaved(),
				"Undoing a component edit after saving document preferences must restore isSaved()");
	}
}
