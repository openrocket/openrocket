package info.openrocket.swing.gui.figure3d.input;

import java.awt.Point;
import java.awt.event.MouseEvent;
import java.util.ArrayDeque;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe handoff from AWT input listeners to the render thread.
 */
public class InputState {
	public enum DragMode { ORBIT, PAN, LIGHT }

	public static final class DragDelta {
		public final DragMode mode;
		public final boolean started;
		public float dx;
		public float dy;

		private DragDelta(DragMode mode, boolean started) {
			this.mode = mode;
			this.started = started;
		}
	}

	/** Discrete click queued from the EDT with its point, multi-select state and source event. */
	public record Click(Point point, boolean multiSelect, MouseEvent event) {
		public Click {
			point = new Point(point);
		}
	}

	private final ArrayDeque<DragDelta> drags = new ArrayDeque<>();
	private final ArrayDeque<Click> clicks = new ArrayDeque<>();
	private final ArrayDeque<Point> doubleClicks = new ArrayDeque<>();
	private final AtomicReference<MouseEvent> activeClickEvent = new AtomicReference<>();
	private float scrollDelta;

	// Mouse position at the time of the most recent scroll event (window coordinates).
	public volatile int scrollMouseX = -1;
	public volatile int scrollMouseY = -1;

	/** Coalesce movement only within one continuous gesture and mode. */
	public synchronized void addDrag(float dx, float dy, DragMode mode, boolean started) {
		DragDelta drag = drags.peekLast();
		if (drag == null || started || drag.mode != mode) {
			drag = new DragDelta(mode, started);
			drags.addLast(drag);
		}
		drag.dx += dx;
		drag.dy += dy;
	}

	public synchronized DragDelta pollDrag() {
		return drags.pollFirst();
	}

	public synchronized void addClick(Point point, boolean multiSelect, MouseEvent event) {
		clicks.addLast(new Click(point, multiSelect, event));
	}

	public synchronized Click pollClick() {
		return clicks.pollFirst();
	}

	public synchronized void addDoubleClick(Point point) {
		doubleClicks.addLast(new Point(point));
	}

	public synchronized Point pollDoubleClick() {
		return doubleClicks.pollFirst();
	}

	public void setActiveClickEvent(MouseEvent event) {
		activeClickEvent.set(event);
	}

	public MouseEvent consumeActiveClickEvent() {
		return activeClickEvent.getAndSet(null);
	}

	/**
	 * Accumulates scroll deltas in a thread-safe manner.
	 */
	public synchronized void addScroll(float delta) {
		scrollDelta += delta;
	}

	/**
	 * Accumulates scroll deltas and records the cursor position at the time of the event.
	 */
	public synchronized void addScroll(float delta, int mouseX, int mouseY) {
		scrollDelta += delta;
		scrollMouseX = mouseX;
		scrollMouseY = mouseY;
	}

	/**
	 * Consumes and resets the accumulated scroll delta.
	 */
	public synchronized float consumeScrollDelta() {
		float delta = scrollDelta;
		scrollDelta = 0f;
		return delta;
	}
}
