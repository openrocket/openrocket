package info.openrocket.swing.gui.figure3d.input;

import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Handles keyboard input with support for single-press and press-and-hold actions.
 * Distinguishes between one-time key press events and continuous key holding behavior.
 */
public class KeyboardHandler {
	private static final int PRESS = 1;
	private static final int RELEASE = 0;

	private final Set<Integer> pressedKeys = ConcurrentHashMap.newKeySet();
	private final Map<Integer, Runnable> singlePressActions = new ConcurrentHashMap<>();
	private final Map<Integer, Runnable> pressAndHoldActions = new ConcurrentHashMap<>();
	private final Queue<Runnable> pendingPresses = new ConcurrentLinkedQueue<>();

	/**
	 * Processes key events and updates internal key state.
	 * @param key the AWT {@code KeyEvent.VK_*}-style key code
	 * @param action {@code 1} for press or {@code 0} for release
	 */
	public void handleKeyEvent(int key, int action) {
		if (action == PRESS) {
			// AWT emits repeated keyPressed events while a key is held. Only a transition
			// from released to pressed may re-arm a single-press action.
			if (pressedKeys.add(key)) {
				Runnable onPress = singlePressActions.get(key);
				if (onPress != null) {
					pendingPresses.add(onPress);
				}
			}
		} else if (action == RELEASE) {
			pressedKeys.remove(key);
		}
	}

	/**
	 * Registers an action to execute once per key press.
	 * @param key the AWT {@code KeyEvent.VK_*}-style key code
	 * @param action the action to execute
	 */
	public void addSinglePressAction(int key, Runnable action) {
		singlePressActions.put(key, action);
	}

	/**
	 * Registers an action to execute continuously while key is held.
	 * @param key the AWT {@code KeyEvent.VK_*}-style key code
	 * @param action the action to execute repeatedly
	 */
	public void addPressAndHoldAction(int key, Runnable action) {
		pressAndHoldActions.put(key, action);
	}

	/**
	 * This method should be called once per frame in the main loop
	 * to process all registered key actions.
	 */
	public void handleQueuedEvents() {
		// Handle press-and-hold actions
		for (Map.Entry<Integer, Runnable> entry : pressAndHoldActions.entrySet()) {
			if (isKeyPressed(entry.getKey())) {
				entry.getValue().run();
			}
		}

		// Handle queued single-press actions even if the key was already released
		Runnable action;
		while ((action = pendingPresses.poll()) != null) {
			action.run();
		}
	}

	public boolean isKeyPressed(int key) {
		return pressedKeys.contains(key);
	}

	/**
	 * Clears all pressed key states. Should be called when the window loses focus
	 * to prevent stale key states from external applications.
	 */
	public void clearAllKeyStates() {
		pressedKeys.clear();
		pendingPresses.clear();
	}
}
