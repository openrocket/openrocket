package info.openrocket.swing.gui.print;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.util.List;

import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.junit.jupiter.api.Test;

import com.itextpdf.text.pdf.PdfReader;

import info.openrocket.core.document.OpenRocketDocumentFactory;
import info.openrocket.core.rocketcomponent.ComponentChangeListener;
import info.openrocket.core.rocketcomponent.FlightConfigurationId;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.util.TestRockets;
import info.openrocket.swing.util.BaseTestCase;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

class DesignReportTest extends BaseTestCase {
	public static final class ObservableRocket extends Rocket {
		private static final AtomicReference<ObservableRocket> LIVE_TARGET = new AtomicReference<>();
		private static final Set<ComponentChangeListener> TRACKED_LISTENERS = new HashSet<>();

		@Override
		public void addComponentChangeListener(ComponentChangeListener listener) {
			if (this == LIVE_TARGET.get()) {
				TRACKED_LISTENERS.add(listener);
			}
			super.addComponentChangeListener(listener);
		}

		@Override
		public void removeComponentChangeListener(ComponentChangeListener listener) {
			if (this == LIVE_TARGET.get()) {
				TRACKED_LISTENERS.remove(listener);
			}
			super.removeComponentChangeListener(listener);
		}

		int listenerCount() {
			return TRACKED_LISTENERS.size();
		}
	}

	@Test
	void generatingReportPreservesDistinctStageSelectionsAndLeavesLiveRocketListenersUnchanged() throws Exception {
		LookAndFeel previousLookAndFeel = UIManager.getLookAndFeel();
		ObservableRocket.TRACKED_LISTENERS.clear();
		ObservableRocket rocket = new ObservableRocket();
		ObservableRocket.LIVE_TARGET.set(rocket);
		try {
			rocket.loadFrom(TestRockets.makeBeta());

		var document = OpenRocketDocumentFactory.createDocumentFromRocket(rocket);
		List<FlightConfigurationId> ids = rocket.getIds();
		assertTrue(ids.size() >= 2);
		rocket.getFlightConfiguration(ids.get(0)).setOnlyStage(0);
		rocket.getFlightConfiguration(ids.get(1)).setOnlyStage(1);
		for (int i = 2; i < ids.size(); i++) {
			rocket.getFlightConfiguration(ids.get(i)).clearStage(1);
		}
		var selected = rocket.getSelectedConfiguration();
		document.setSaved(true);
		int baselineListeners = rocket.listenerCount();

		for (int run = 0; run < 2; run++) {
			var context = new PrintableContext();
			context.add(null, OpenRocketPrintable.DESIGN_REPORT);
			var output = new ByteArrayOutputStream();
			SwingUtilities.invokeAndWait(() -> {
				try {
					new PrintController().print(
							document, context.iterator(), output, new PrintSettings(), 0, false);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});

			PdfReader reader = new PdfReader(output.toByteArray());
			assertTrue(reader.getNumberOfPages() > 0);
			reader.close();
		}

		assertSame(selected, rocket.getSelectedConfiguration());
		assertTrue(document.isSaved());
		assertEquals(baselineListeners, rocket.listenerCount(),
				"Generating design reports must not leave temporary panel listeners on the live rocket");
		assertTrue(rocket.getFlightConfiguration(ids.get(0)).isStageActive(0));
		assertFalse(rocket.getFlightConfiguration(ids.get(0)).isStageActive(1));
		assertFalse(rocket.getFlightConfiguration(ids.get(1)).isStageActive(0));
		assertTrue(rocket.getFlightConfiguration(ids.get(1)).isStageActive(1));
		for (int i = 2; i < ids.size(); i++) {
			assertFalse(rocket.getFlightConfiguration(ids.get(i)).isStageActive(1));
		}
		} finally {
			ObservableRocket.LIVE_TARGET.set(null);
			ObservableRocket.TRACKED_LISTENERS.clear();
			SwingUtilities.invokeAndWait(() -> {
				try {
					UIManager.setLookAndFeel(previousLookAndFeel);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});
		}
	}
}
