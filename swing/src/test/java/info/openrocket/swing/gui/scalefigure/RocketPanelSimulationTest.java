package info.openrocket.swing.gui.scalefigure;

import info.openrocket.core.document.OpenRocketDocument;
import info.openrocket.core.document.OpenRocketDocumentFactory;
import info.openrocket.core.document.Simulation;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.startup.Application;
import info.openrocket.core.util.TestRockets;
import info.openrocket.swing.gui.util.SwingPreferences;
import info.openrocket.swing.util.BaseTestCase;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RocketPanelSimulationTest extends BaseTestCase {
	@Test
	void onlyTheDisplayedSimulationRefreshesThePanelOnce() throws Exception {
		Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
		SwingUtilities.invokeAndWait(() -> {
			Rocket rocket = TestRockets.makeEstesAlphaIII();
			OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(rocket);
			rocket.setSelectedConfiguration(TestRockets.TEST_FCID_0);
			Simulation first = new Simulation(document, rocket);
			document.addSimulation(first);
			rocket.setSelectedConfiguration(TestRockets.TEST_FCID_1);
			Simulation second = new Simulation(document, rocket);
			document.addSimulation(second);

			SwingPreferences preferences = (SwingPreferences) Application.getPreferences();
			boolean background = preferences.computeFlightInBackground();
			JFrame frame = new JFrame();
			try {
				preferences.setComputeFlightInBackground(true);
				AtomicInteger refreshes = new AtomicInteger();
				RocketPanel panel = new RocketPanel(document) {
					@Override
					public void updateFigures() {
						refreshes.incrementAndGet();
					}
				};
				frame.setContentPane(panel);
				frame.pack();
				for (int i = 0; i < 10; i++) {
					rocket.setSelectedConfiguration(TestRockets.TEST_FCID_0);
					rocket.setSelectedConfiguration(TestRockets.TEST_FCID_1);
				}
				refreshes.set(0);
				first.setName("Inactive");
				assertEquals(0, refreshes.get());
				second.setName("Active");
				assertEquals(1, refreshes.get());

				second.setFlightConfigurationId(TestRockets.TEST_FCID_0);
				refreshes.set(0);
				second.setName("No longer active");
				assertEquals(0, refreshes.get());
				second.setFlightConfigurationId(TestRockets.TEST_FCID_1);
				refreshes.set(0);
				second.setName("Active again");
				assertEquals(1, refreshes.get());

				document.removeSimulation(second);
				refreshes.set(0);
				second.setName("Removed");
				assertEquals(0, refreshes.get());

				document.addSimulation(second);
				refreshes.set(0);
				second.setName("Reinserted");
				assertEquals(1, refreshes.get());

				preferences.setComputeFlightInBackground(false);
				panel.updateExtras();
				refreshes.set(0);
				second.setName("Disabled");
				assertEquals(0, refreshes.get());

				preferences.setComputeFlightInBackground(true);
				panel.updateExtras();
				refreshes.set(0);
				second.setName("Re-enabled");
				assertEquals(1, refreshes.get());

				frame.dispose();
				refreshes.set(0);
				second.setName("After disposal");
				assertEquals(0, refreshes.get());
			} finally {
				frame.dispose();
				preferences.setComputeFlightInBackground(background);
			}
		});
	}
}
