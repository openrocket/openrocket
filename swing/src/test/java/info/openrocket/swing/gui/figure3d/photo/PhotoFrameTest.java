package info.openrocket.swing.gui.figure3d.photo;

import info.openrocket.core.document.OpenRocketDocument;
import info.openrocket.core.document.OpenRocketDocumentFactory;
import info.openrocket.swing.util.BaseTestCase;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowEvent;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PhotoFrameTest extends BaseTestCase {

	@Test
	void disposeDetachesListenerFromOwnerWindow() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(),
				"Headless environment cannot construct Swing windows");

		SwingUtilities.invokeAndWait(() -> {
			OpenRocketDocument document = OpenRocketDocumentFactory.createNewRocket();
			JFrame owner = new JFrame();
			int originalListenerCount = owner.getWindowListeners().length;
			PhotoFrame frame = new PhotoFrame(document, owner);
			try {
				assertEquals(originalListenerCount + 1, owner.getWindowListeners().length);
				frame.dispose();
				assertEquals(originalListenerCount, owner.getWindowListeners().length);
			} finally {
				frame.dispose();
				owner.dispose();
			}
		});
	}

	@Test
	void photoStudioFollowsOwnerDisposalAndSurvivesAVeto() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		AtomicReference<PhotoFrame> photo = new AtomicReference<>();
		try {
			SwingUtilities.invokeAndWait(() -> {
				JFrame owner = new JFrame();
				owner.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
				owner.pack();
				try {
					PhotoFrame frame = new PhotoFrame(OpenRocketDocumentFactory.createNewRocket(), owner);
					photo.set(frame);
					frame.pack();
					owner.dispatchEvent(new WindowEvent(owner, WindowEvent.WINDOW_CLOSING));
					assertTrue(frame.isDisplayable());
				} finally {
					owner.dispose();
				}
			});
			// The owner posts WINDOW_CLOSED when it is disposed.
			SwingUtilities.invokeAndWait(() -> assertFalse(photo.get().isDisplayable()));
		} finally {
			if (photo.get() != null) {
				SwingUtilities.invokeAndWait(photo.get()::dispose);
			}
		}
	}
}
