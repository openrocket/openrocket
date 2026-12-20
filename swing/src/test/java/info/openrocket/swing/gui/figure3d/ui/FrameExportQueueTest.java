package info.openrocket.swing.gui.figure3d.ui;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrameExportQueueTest {

	@Test
	void requestsKeepTheirTransparencyAndCompletionTogether() {
		FrameExportQueue queue = new FrameExportQueue();
		List<BufferedImage> opaqueCompleted = new ArrayList<>();
		List<BufferedImage> transparentCompleted = new ArrayList<>();
		BufferedImage firstImage = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
		BufferedImage secondImage = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);

		assertTrue(queue.requestImageCapture(false, opaqueCompleted::add));
		assertTrue(queue.requestImageCapture(true, transparentCompleted::add));

		FrameExportQueue.Request opaque = queue.poll();
		assertFalse(opaque.isTransparent());
		opaque.complete(firstImage);

		FrameExportQueue.Request transparent = queue.poll();
		assertTrue(transparent.isTransparent());
		transparent.complete(secondImage);

		assertEquals(List.of(firstImage), opaqueCompleted);
		assertEquals(List.of(secondImage), transparentCompleted);
	}

	@Test
	void failingPendingRequestsCompletesEveryCapture() {
		FrameExportQueue queue = new FrameExportQueue();
		List<BufferedImage> completed = new ArrayList<>();
		assertTrue(queue.requestImageCapture(false, completed::add));
		assertTrue(queue.requestImageCapture(true, completed::add));

		queue.closeAndFailPendingCaptures();

		assertTrue(queue.isEmpty());
		assertEquals(2, completed.size());
		assertNull(completed.get(0));
		assertNull(completed.get(1));
	}

	@Test
	void closingRejectsLaterRequestsAndLetsTheCallerFailTheirCompletion() {
		FrameExportQueue queue = new FrameExportQueue();
		List<BufferedImage> completed = new ArrayList<>();

		queue.closeAndFailPendingCaptures();

		assertFalse(queue.requestImageCapture(false, completed::add));
		assertFalse(queue.requestImageCapture(true, completed::add));
		assertTrue(queue.isEmpty());
		assertTrue(completed.isEmpty());
	}
}
