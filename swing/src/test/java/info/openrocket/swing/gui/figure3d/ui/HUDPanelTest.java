package info.openrocket.swing.gui.figure3d.ui;

import info.openrocket.core.aerodynamics.BarrowmanCalculator;
import info.openrocket.core.aerodynamics.FlightConditions;
import info.openrocket.core.document.OpenRocketDocument;
import info.openrocket.core.document.OpenRocketDocumentFactory;
import info.openrocket.core.document.events.DocumentChangeEvent;
import info.openrocket.core.logging.WarningSet;
import info.openrocket.core.rocketcomponent.BodyTube;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.rocketcomponent.RocketComponent;
import info.openrocket.core.util.TestRockets;
import info.openrocket.swing.gui.figure3d.scene.orchestration.Scene3DOrchestrator;
import info.openrocket.swing.gui.figureelements.RocketInfo;
import info.openrocket.swing.gui.figureelements.RocketInfoContextHelper.AnalysisConditions;
import info.openrocket.swing.util.BaseTestCase;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import javax.swing.SwingUtilities;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.withSettings;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class HUDPanelTest extends BaseTestCase {

	@Test
	void changingWarningVisibilityInvalidatesHud() {
		RocketInfo rocketInfo = mock(RocketInfo.class);
		HUDUpdateListener updateListener = mock(HUDUpdateListener.class);
		HUDPanel panel = new HUDPanel(mock(Rocket.class), rocketInfo);
		panel.setSceneViewController(null);
		panel.setGLScenePanel(updateListener);

		assertFalse(panel.needsRepaint());
		panel.setShowWarnings(false);

		verify(rocketInfo).setShowWarnings(false);
		verify(updateListener).markHudForUpdate();
		assertTrue(panel.needsRepaint());
	}

	@Test
	void refreshesFromWorkerThreadsRunOnEdt() throws Exception {
		OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(
				TestRockets.makeEstesAlphaIII());
		RocketInfo rocketInfo = mock(RocketInfo.class);
		List<Boolean> refreshedOnEdt = Collections.synchronizedList(new ArrayList<>());
		doAnswer(invocation -> refreshedOnEdt.add(SwingUtilities.isEventDispatchThread()))
				.when(rocketInfo).setCurrentConfig(any());
		HUDPanel panel = new HUDPanel(document, rocketInfo);

		// The GL thread attaches the scene, and simulation workers fire document events when they finish
		Thread glThread = new Thread(() -> panel.setSceneViewController(mock(Scene3DOrchestrator.class)));
		glThread.start();
		glThread.join();
		Thread worker = new Thread(() -> document.fireDocumentChangeEvent(new DocumentChangeEvent(document)));
		worker.start();
		worker.join();
		SwingUtilities.invokeAndWait(() -> { });

		assertEquals(List.of(true, true), refreshedOnEdt);
	}

	@Test
	void rocketChangeRefreshesOncePerDocumentChange() throws Exception {
		OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(
				TestRockets.makeEstesAlphaIII());
		RocketInfo rocketInfo = mock(RocketInfo.class);
		AtomicInteger refreshes = countRefreshes(rocketInfo);
		HUDPanel panel = new HUDPanel(document, rocketInfo);
		SwingUtilities.invokeAndWait(() -> panel.setSceneViewController(mock(Scene3DOrchestrator.class)));
		refreshes.set(0);
		AtomicInteger documentChanges = new AtomicInteger();
		document.addDocumentChangeListener(event -> documentChanges.incrementAndGet());

		BodyTube bodyTube = findBodyTube(document.getRocket());
		SwingUtilities.invokeAndWait(() -> bodyTube.setLength(bodyTube.getLength() * 1.1));

		assertTrue(documentChanges.get() > 0);
		assertEquals(documentChanges.get(), refreshes.get());
	}

	@Test
	void redisplayedHudKeepsTheSelectedAnalysisConditionsAfterRename() throws Exception {
		OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(TestRockets.makeEstesAlphaIII());
		RocketInfo info = mock(RocketInfo.class);
		HUDPanel panel = new HUDPanel(document, info);
		AnalysisConditions custom = new AnalysisConditions(0.65, 0.09, 1.5, 0.25);
		FlightConditions expectedConditions = custom.forConfiguration(document.getSelectedConfiguration());
		double expectedCp = new BarrowmanCalculator()
				.getCP(document.getSelectedConfiguration(), expectedConditions, new WarningSet())
				.getX();
		SwingUtilities.invokeAndWait(() -> {
			panel.setSceneViewController(mock(Scene3DOrchestrator.class));
			panel.setActive(false);
			panel.setAnalysisConditions(custom);
			assertTrue(panel.needsRepaint());
			clearInvocations(info);
			document.getRocket().setName("Renamed");
			panel.setActive(true);
		});
		verify(info).setMach(0.65);
		verify(info).setAOA(0.09);
		verify(info).setTheta(0.25);
		ArgumentCaptor<Double> cpCaptor = ArgumentCaptor.forClass(Double.class);
		verify(info).setCP(cpCaptor.capture());
		assertEquals(expectedCp, cpCaptor.getValue(), 1.0e-9);
	}

	@Test
	void hiddenHudRefreshesOnlyWhenShownAgain() throws Exception {
		OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(
				TestRockets.makeEstesAlphaIII());
		RocketInfo rocketInfo = mock(RocketInfo.class);
		AtomicInteger refreshes = countRefreshes(rocketInfo);
		HUDPanel panel = new HUDPanel(document, rocketInfo);
		SwingUtilities.invokeAndWait(() -> panel.setSceneViewController(mock(Scene3DOrchestrator.class)));
		refreshes.set(0);

		BodyTube bodyTube = findBodyTube(document.getRocket());
		SwingUtilities.invokeAndWait(() -> {
			panel.setActive(false);
			bodyTube.setLength(bodyTube.getLength() * 1.1);
			bodyTube.setLength(bodyTube.getLength() * 1.1);
		});
		assertEquals(0, refreshes.get());

		SwingUtilities.invokeAndWait(() -> panel.setActive(true));
		assertEquals(1, refreshes.get());
		assertTrue(panel.needsRepaint());

		// Showing the HUD again without intermediate changes needs no refresh
		SwingUtilities.invokeAndWait(() -> {
			panel.setActive(false);
			panel.setActive(true);
		});
		assertEquals(1, refreshes.get());
	}

	@Test
	void discardedHudDoesNotRetainClosedDocumentInStaticCalculatorCache() throws Exception {
		WeakReference<OpenRocketDocument> docRef = createAndDetachRefreshedHud();
		for (int i = 0; i < 10 && docRef.get() != null; i++) {
			System.gc();
			Thread.sleep(30);
		}
		assertNull(docRef.get(), "HUDPanel must not retain a closed document through a static aerodynamic calculator");
	}

	private static WeakReference<OpenRocketDocument> createAndDetachRefreshedHud() throws Exception {
		OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(
				TestRockets.makeEstesAlphaIII());
		RocketInfo rocketInfo = mock(RocketInfo.class, withSettings().stubOnly());
		Scene3DOrchestrator orchestrator = mock(Scene3DOrchestrator.class, withSettings().stubOnly());
		HUDPanel panel = new HUDPanel(document, rocketInfo);
		SwingUtilities.invokeAndWait(() -> {
			panel.setSceneViewController(orchestrator);
			panel.setSceneViewController(null);
		});
		SwingUtilities.invokeAndWait(() -> { });
		return new WeakReference<>(document);
	}

	private static AtomicInteger countRefreshes(RocketInfo rocketInfo) {
		AtomicInteger refreshes = new AtomicInteger();
		doAnswer(invocation -> refreshes.incrementAndGet()).when(rocketInfo).setCurrentConfig(any());
		return refreshes;
	}

	private static BodyTube findBodyTube(Rocket rocket) {
		for (RocketComponent component : rocket) {
			if (component instanceof BodyTube bodyTube) {
				return bodyTube;
			}
		}
		assertNotNull(null, "Test rocket has no body tube");
		return null;
	}
}
