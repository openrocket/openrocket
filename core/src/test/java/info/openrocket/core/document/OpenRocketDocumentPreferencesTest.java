package info.openrocket.core.document;

import info.openrocket.core.preferences.DocumentPreferences;
import info.openrocket.core.util.BaseTestCase;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenRocketDocumentPreferencesTest extends BaseTestCase {

	@Test
	void onlyChangedPhotoSettingsMarkTheDocumentUnsaved() {
		OpenRocketDocument document = OpenRocketDocumentFactory.createNewRocket();
		AtomicInteger changes = new AtomicInteger();
		document.addDocumentChangeListener(event -> {
			assertFalse(document.isSaved());
			changes.incrementAndGet();
		});
		document.setPhotoSettings(Map.of("pitch", "1.47"));
		assertFalse(document.isSaved());
		assertEquals(1, changes.get());

		document.setSaved(true);
		document.setPhotoSettings(Map.of("pitch", "1.47"));
		assertTrue(document.isSaved());
		assertEquals(1, changes.get());

		document.setPhotoSettings(Map.of());
		assertFalse(document.isSaved());
		assertEquals(2, changes.get());

		document.setSaved(true);
		document.setPhotoSettings(null);
		assertTrue(document.isSaved());
		assertEquals(2, changes.get());
	}

	@Test
	void photoSettingsChangesStayIndependentOfComponentUndoSavepoints() {
		OpenRocketDocument document = OpenRocketDocumentFactory.createNewRocket();
		document.setSaved(true);

		document.setPhotoSettings(Map.of("pitch", "1.47"));
		assertFalse(document.isSaved());

		document.addUndoPosition("Rename rocket");
		document.getRocket().setName("Edited");
		document.undo();
		assertFalse(document.isSaved(), "Undoing a component edit must not clear an unsaved Photo Studio edit");

		document.setSaved(true);
		assertTrue(document.isSaved());

		document.setPhotoSettings(Map.of("pitch", "2.00"));
		assertFalse(document.isSaved());
		document.setSaved(true);

		document.addUndoPosition("Rename rocket again");
		document.getRocket().setName("Edited again");
		assertFalse(document.isSaved());
		document.undo();
		assertTrue(document.isSaved(), "Saving after a Photo Studio edit must keep undo savepoints aligned");
	}

	@Test
	void changingSavedViewPreferenceMarksDocumentChanged() {
		OpenRocketDocument document = OpenRocketDocumentFactory.createNewRocket();
		DocumentPreferences preferences = document.getDocumentPreferences();
		AtomicInteger changeEvents = new AtomicInteger();
		document.addDocumentChangeListener(event -> {
			assertSame(preferences, event.getSource());
			changeEvents.incrementAndGet();
		});

		assertTrue(document.isSaved());
		preferences.putColor(DocumentPreferences.PREF_3D_BACKGROUND_COLOR, Color.BLUE);

		assertFalse(document.isSaved());
		assertEquals(1, changeEvents.get());
	}

	@Test
	void unchangedOrMissingPreferenceDoesNotMarkDocumentChanged() {
		OpenRocketDocument document = OpenRocketDocumentFactory.createNewRocket();
		DocumentPreferences preferences = document.getDocumentPreferences();
		preferences.putBoolean(DocumentPreferences.PREF_3D_SHADOWS_ENABLED, true);
		document.setSaved(true);
		AtomicInteger changeEvents = new AtomicInteger();
		document.addDocumentChangeListener(event -> changeEvents.incrementAndGet());

		preferences.putBoolean(DocumentPreferences.PREF_3D_SHADOWS_ENABLED, true);
		preferences.removePreference("missing.preference");

		assertTrue(document.isSaved());
		assertEquals(0, changeEvents.get());
	}

	@Test
	void removingSavedViewPreferenceMarksDocumentChanged() {
		OpenRocketDocument document = OpenRocketDocumentFactory.createNewRocket();
		DocumentPreferences preferences = document.getDocumentPreferences();
		preferences.putBoolean(DocumentPreferences.PREF_3D_SHADOWS_ENABLED, true);
		document.setSaved(true);

		preferences.removePreference(DocumentPreferences.PREF_3D_SHADOWS_ENABLED);

		assertFalse(document.isSaved());
	}
}
