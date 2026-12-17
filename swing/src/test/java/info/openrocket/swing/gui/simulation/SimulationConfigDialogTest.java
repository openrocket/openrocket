package info.openrocket.swing.gui.simulation;

import info.openrocket.core.document.OpenRocketDocument;
import info.openrocket.core.document.OpenRocketDocumentFactory;
import info.openrocket.core.document.Simulation;
import info.openrocket.core.preferences.ApplicationPreferences;
import info.openrocket.core.rocketcomponent.ComponentChangeListener;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.startup.Application;
import info.openrocket.core.util.StateChangeListener;
import info.openrocket.core.util.TestRockets;
import info.openrocket.swing.util.BaseTestCase;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimulationConfigDialogTest extends BaseTestCase {
	public static final class ObservableRocket extends Rocket {
		private final Set<ComponentChangeListener> tracked = new HashSet<>();

		@Override
		public void addComponentChangeListener(ComponentChangeListener listener) {
			if (tracked != null) {
				tracked.add(listener);
			}
			super.addComponentChangeListener(listener);
		}

		@Override
		public void removeComponentChangeListener(ComponentChangeListener listener) {
			if (tracked != null) {
				tracked.remove(listener);
			}
			super.removeComponentChangeListener(listener);
		}

		int listenerCount() {
			return tracked.size();
		}
	}

	private static final class ObservableSimulation extends Simulation {
		private final Set<StateChangeListener> tracked = new HashSet<>();

		private ObservableSimulation(OpenRocketDocument document, Rocket rocket) {
			super(document, rocket);
		}

		@Override
		public void addChangeListener(StateChangeListener listener) {
			if (tracked != null) {
				tracked.add(listener);
			}
			super.addChangeListener(listener);
		}

		@Override
		public void removeChangeListener(StateChangeListener listener) {
			if (tracked != null) {
				tracked.remove(listener);
			}
			super.removeChangeListener(listener);
		}

		int listenerCount() {
			return tracked.size();
		}
	}

	@Test
	void onlyAnOpenDialogMarksItsTitleOnTheFirstEdit() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			Rocket rocket = TestRockets.makeEstesAlphaIII();
			OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(rocket);
			Simulation simulation = new Simulation(document, rocket);
			document.addSimulation(simulation);

			SimulationConfigDialog closed = new SimulationConfigDialog(null, document, false, simulation);
			String original = closed.getTitle();
			closed.dispose();

			SimulationConfigDialog open = new SimulationConfigDialog(null, document, false, simulation);
			try {
				simulation.setName("First edit");
				simulation.setName("Second edit");
				assertEquals(original, closed.getTitle());
				assertEquals("* " + original, open.getTitle());
			} finally {
				open.dispose();
			}
		});
	}

	@Test
	void closedDialogDetachesAllRocketSimulationAndOptionListeners() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		ApplicationPreferences prefs = Application.getPreferences();
		boolean prevConfirm = prefs.isShowDiscardSimulationConfirmation();
		prefs.setShowDiscardSimulationConfirmation(false);
		try {
			ObservableRocket rocket = new ObservableRocket();
			rocket.loadFrom(TestRockets.makeEstesAlphaIII());
			OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(rocket);
			ObservableSimulation simulation = new ObservableSimulation(document, rocket);
			document.addSimulation(simulation);

			int baseRocketListeners = rocket.listenerCount();
			int baseSimListeners = simulation.listenerCount();
			int baseOptionListeners = simulation.getOptions().getChangeListeners().size();

			// 1. Open and dispose without edits
			SwingUtilities.invokeAndWait(() -> {
				SimulationConfigDialog dialog = new SimulationConfigDialog(null, document, false, simulation);
				try {
					assertTrue(rocket.listenerCount() > baseRocketListeners);
					assertTrue(simulation.listenerCount() > baseSimListeners);
					assertTrue(simulation.getOptions().getChangeListeners().size() > baseOptionListeners);
				} finally {
					dialog.dispose();
				}
			});
			SwingUtilities.invokeAndWait(() -> { });

			assertEquals(baseRocketListeners, rocket.listenerCount(),
					"Disposed dialog left listeners on Rocket");
			assertEquals(baseSimListeners, simulation.listenerCount(),
					"Disposed dialog left listeners on Simulation");
			assertEquals(baseOptionListeners, simulation.getOptions().getChangeListeners().size(),
					"Disposed dialog left listeners on SimulationOptions: "
							+ simulation.getOptions().getChangeListeners());

			// 2. Open, edit options, and dispose
			SwingUtilities.invokeAndWait(() -> {
				SimulationConfigDialog dialog = new SimulationConfigDialog(null, document, false, simulation);
				try {
					simulation.getOptions().setTimeStep(0.02);
					simulation.getOptions().setLaunchTemperature(290.0);
					assertTrue(rocket.listenerCount() > baseRocketListeners);
					assertTrue(simulation.getOptions().getChangeListeners().size() > baseOptionListeners);
				} finally {
					dialog.dispose();
				}
			});
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> { });

			assertEquals(baseRocketListeners, rocket.listenerCount(),
					"Disposed modified dialog left listeners on Rocket");
			assertEquals(baseSimListeners, simulation.listenerCount(),
					"Disposed modified dialog left listeners on Simulation");
			assertEquals(baseOptionListeners, simulation.getOptions().getChangeListeners().size(),
					"Disposed modified dialog left listeners on SimulationOptions");
		} finally {
			prefs.setShowDiscardSimulationConfirmation(prevConfirm);
		}
	}
}
