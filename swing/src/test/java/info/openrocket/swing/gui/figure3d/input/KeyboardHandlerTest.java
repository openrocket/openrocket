package info.openrocket.swing.gui.figure3d.input;

import org.junit.jupiter.api.Test;

import java.awt.event.KeyEvent;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KeyboardHandlerTest {

	@Test
	void autoRepeatDoesNotRearmSinglePressAction() {
		KeyboardHandler handler = new KeyboardHandler();
		AtomicInteger invocations = new AtomicInteger();
		handler.addSinglePressAction(KeyEvent.VK_F, invocations::incrementAndGet);

		handler.handleKeyEvent(KeyEvent.VK_F, 1);
		handler.handleQueuedEvents();
		handler.handleKeyEvent(KeyEvent.VK_F, 1);
		handler.handleQueuedEvents();

		assertEquals(1, invocations.get());

		handler.handleKeyEvent(KeyEvent.VK_F, 0);
		handler.handleKeyEvent(KeyEvent.VK_F, 1);
		handler.handleQueuedEvents();

		assertEquals(2, invocations.get());
	}

	@Test
	void processEachCompletedTapOnceAndIgnoreRepeats() {
		KeyboardHandler handler = new KeyboardHandler();
		AtomicInteger taps = new AtomicInteger();
		AtomicInteger held = new AtomicInteger();
		handler.addSinglePressAction(KeyEvent.VK_F, taps::incrementAndGet);
		handler.addPressAndHoldAction(KeyEvent.VK_F, held::incrementAndGet);

		for (int i = 0; i < 2; i++) {
			handler.handleKeyEvent(KeyEvent.VK_F, 1);
			handler.handleKeyEvent(KeyEvent.VK_F, 1);
			handler.handleKeyEvent(KeyEvent.VK_F, 0);
		}
		assertEquals(0, taps.get());
		handler.handleQueuedEvents();
		handler.handleQueuedEvents();
		assertEquals(2, taps.get());
		assertEquals(0, held.get());
	}

	@Test
	void focusLossClearsQueuedAndHeldKeys() {
		KeyboardHandler handler = new KeyboardHandler();
		AtomicInteger actions = new AtomicInteger();
		handler.addSinglePressAction(KeyEvent.VK_F, actions::incrementAndGet);
		handler.addPressAndHoldAction(KeyEvent.VK_F, actions::incrementAndGet);
		handler.handleKeyEvent(KeyEvent.VK_F, 1);
		handler.clearAllKeyStates();
		handler.handleQueuedEvents();
		assertEquals(0, actions.get());
	}
}
