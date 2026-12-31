package info.openrocket.swing.gui.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.WindowListener;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import info.openrocket.core.document.OpenRocketDocument;
import info.openrocket.core.document.OpenRocketDocumentFactory;
import info.openrocket.core.startup.Application;
import info.openrocket.core.util.TestRockets;
import info.openrocket.swing.gui.util.GUIUtil;
import info.openrocket.swing.util.BaseTestCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class MRUDesignFileTest extends BaseTestCase {

	@AfterEach
	public void clearStoredList() {
		new MRUDesignFile().setMRUFileList(List.of());
	}

	@Test
	void disposedOwnersStopReceivingRecentFileUpdates() {
		MRUDesignFile mru = MRUDesignFile.getInstance();
		List<String> previous = List.copyOf(mru.getMRUFileList());
		Window owner = mock(Window.class);
		MRUDesignFileAction menu = new MRUDesignFileAction("Recent", owner);
		ArgumentCaptor<WindowListener> listener = ArgumentCaptor.forClass(WindowListener.class);
		verify(owner).addWindowListener(listener.capture());
		try {
			mru.setMRUFileList(List.of("/first.ork"));
			assertEquals("/first.ork", menu.getItem(0).getText());
			listener.getValue().windowClosed(null);
			mru.setMRUFileList(List.of("/second.ork"));
			assertEquals("/first.ork", menu.getItem(0).getText());
		} finally {
			mru.setMRUFileList(previous);
		}
	}

	@Test
	void disposedRocketActionsDetachFromGlobalClipboard() {
		OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(TestRockets.makeEstesAlphaIII());
		DocumentSelectionModel selectionModel = new DocumentSelectionModel(document);
		SimulationPanel simulationPanel = mock(SimulationPanel.class, Mockito.RETURNS_DEEP_STUBS);
		AtomicInteger clipboardUpdates = new AtomicInteger();
		Mockito.doAnswer(invocation -> {
			clipboardUpdates.incrementAndGet();
			return null;
		}).when(simulationPanel).updateActions();

		RocketActions actions;
		if (GraphicsEnvironment.isHeadless()) {
			try (MockedStatic<GUIUtil> guiUtil = Mockito.mockStatic(GUIUtil.class, Mockito.CALLS_REAL_METHODS)) {
				guiUtil.when(GUIUtil::getMenuShortcutKeyMask).thenReturn(InputEvent.CTRL_DOWN_MASK);
				actions = new RocketActions(document, selectionModel, null, simulationPanel);
			}
		} else {
			actions = new RocketActions(document, selectionModel, null, simulationPanel);
		}
		try {
			clipboardUpdates.set(0);
			OpenRocketClipboard.setClipboard(List.of());
			assertEquals(1, clipboardUpdates.get(), "Active RocketActions should observe clipboard changes");

			actions.dispose();
			clipboardUpdates.set(0);
			OpenRocketClipboard.setClipboard(List.of());
			assertEquals(0, clipboardUpdates.get(), "Disposed RocketActions must detach from OpenRocketClipboard");
		} finally {
			actions.dispose();
			OpenRocketClipboard.setClipboard(List.of());
		}
	}

	@Test
	public void storedListFollowsAddsAndRemoves() {
		MRUDesignFile mru = new MRUDesignFile();
		mru.setMRUFileList(List.of());
		mru.addFile("/a.ork");
		mru.addFile("/b.ork");
		mru.addFile("/c.ork");
		assertEquals(List.of("/c.ork", "/b.ork", "/a.ork"), new MRUDesignFile().getMRUFileList());

		// Reopening a file moves it to the top
		mru.addFile("/a.ork");
		assertEquals(List.of("/a.ork", "/c.ork", "/b.ork"), new MRUDesignFile().getMRUFileList());

		// Removing a file shifts the others up and clears the last stored entry
		mru.removeFile("/c.ork");
		assertEquals(List.of("/a.ork", "/b.ork"), new MRUDesignFile().getMRUFileList());
		assertNull(Application.getPreferences().getString(MRUDesignFile.MRU_FILE_LIST_PROPERTY + 2, null));
	}

	@Test
	public void storedListIsLimitedToMaxSize() {
		MRUDesignFile mru = new MRUDesignFile();
		List<String> expected = new ArrayList<>();
		for (int i = 0; i < MRUDesignFile.MAX_SIZE + 2; i++) {
			mru.addFile("/" + i + ".ork");
			expected.add(0, "/" + i + ".ork");
		}

		assertEquals(expected.subList(0, MRUDesignFile.MAX_SIZE), new MRUDesignFile().getMRUFileList());
	}
}
