package info.openrocket.swing.gui.figure3d.ui;

import info.openrocket.core.aerodynamics.AerodynamicCalculator;
import info.openrocket.core.aerodynamics.BarrowmanCalculator;
import info.openrocket.core.aerodynamics.FlightConditions;
import info.openrocket.core.document.OpenRocketDocument;
import info.openrocket.core.document.events.DocumentChangeListener;
import info.openrocket.core.logging.WarningSet;
import info.openrocket.core.l10n.Translator;
import info.openrocket.core.rocketcomponent.FlightConfiguration;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.startup.Application;
import info.openrocket.core.util.StateChangeListener;
import info.openrocket.swing.gui.figureelements.RocketInfoContextHelper;
import info.openrocket.swing.gui.figureelements.RocketInfoContextHelper.AnalysisConditions;
import info.openrocket.swing.gui.figure3d.scene.orchestration.Scene3DOrchestrator;
import info.openrocket.swing.gui.figureelements.RocketInfo;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.Objects;

/**
 * Paints rocket information over the 3D scene and rate-limits model-driven updates.
 */
public class HUDPanel extends JPanel {
	private static final Translator trans = Application.getTranslator();
	private static final AerodynamicCalculator aerodynamicCalculator = new BarrowmanCalculator();

	private final OpenRocketDocument document;
	private final Rocket rocket;
	private volatile Scene3DOrchestrator scene3DOrchestrator;
	private final RocketInfo rocketInfo;
	private volatile AnalysisConditions analysis = new AnalysisConditions(Double.NaN, Double.NaN, Double.NaN, Double.NaN);
	private volatile boolean panModeEnabled;

	private volatile boolean needsRepaint = true;
	private volatile boolean active = true;
	private volatile boolean rocketInfoStale = false;
	private StateChangeListener rocketChangeListener;
	private DocumentChangeListener documentChangeListener;

	// Rate limiting for change events
	private long lastRepaintTime = 0;
	private static final long MIN_REPAINT_INTERVAL = 50; // milliseconds

	// Reference to the GL panel for update notifications
	private HUDUpdateListener hudUpdateListener;

	/**
	 * Creates a HUD panel for displaying rocket information.
	 * @param rocket the rocket to display information for
	 * @param rocketInfo the OpenRocket info component for rendering
	 */
	public HUDPanel(Rocket rocket, RocketInfo rocketInfo) {
		this(null, rocket, rocketInfo);
	}

	public HUDPanel(OpenRocketDocument document, RocketInfo rocketInfo) {
		this(document, document.getRocket(), rocketInfo);
	}

	private HUDPanel(OpenRocketDocument document, Rocket rocket, RocketInfo rocketInfo) {
		this.document = document;
		this.rocket = rocket;
		this.rocketInfo = rocketInfo;
		setOpaque(false);

		setDoubleBuffered(true);
	}

	/**
	 * Sets up the scene orchestrator and configures change listeners.
	 * @param svc the scene orchestrator to coordinate with
	 */
	public void setSceneViewController(Scene3DOrchestrator svc) {
		detachListeners();
		this.scene3DOrchestrator = svc;
		if (svc == null) {
			needsRepaint = false;
			return;
		}

		// The document forwards every rocket change, so listening to both would refresh twice per change
		if (document != null) {
			documentChangeListener = event -> onRocketChanged(false);
			document.addDocumentChangeListener(documentChangeListener);
		} else {
			rocketChangeListener = e -> onRocketChanged(false);
			rocket.addChangeListener(rocketChangeListener);
		}

		onRocketChanged(true);
		needsRepaint = true;
	}

	/**
	 * Recomputes the rocket information on the EDT. Simulation workers fire document events and the GL thread
	 * attaches the scene from their own threads, while the aerodynamic calculator is shared and not thread-safe.
	 *
	 * @param forceRepaint whether to request a HUD repaint regardless of the rate limit
	 */
	private void onRocketChanged(boolean forceRepaint) {
		if (!SwingUtilities.isEventDispatchThread()) {
			SwingUtilities.invokeLater(() -> onRocketChanged(forceRepaint));
			return;
		}
		if (scene3DOrchestrator == null) {
			return;
		}
		if (!active) {
			rocketInfoStale = true;
			return;
		}

		rocketInfoStale = false;
		refreshRocketInfo();

		// Rate limit repaints to avoid excessive updates
		long currentTime = System.currentTimeMillis();
		if (forceRepaint || currentTime - lastRepaintTime >= MIN_REPAINT_INTERVAL) {
			needsRepaint = true;
			lastRepaintTime = currentTime;
			// Notify GL panel if set
			if (hudUpdateListener != null) {
				hudUpdateListener.markHudForUpdate();
			}
		}
	}

	private void detachListeners() {
		if (rocketChangeListener != null) {
			rocket.removeChangeListener(rocketChangeListener);
			rocketChangeListener = null;
		}
		if (document != null && documentChangeListener != null) {
			document.removeDocumentChangeListener(documentChangeListener);
			documentChangeListener = null;
		}
	}

	/**
	 * Resumes or pauses the rocket information updates. While the 3D view is hidden, rocket changes only mark the
	 * information as stale, so that editing in the 2D view does not also pay for the HUD's CP calculation.
	 *
	 * @param active whether the HUD is shown
	 */
	public void setActive(boolean active) {
		this.active = active;
		if (active && rocketInfoStale) {
			onRocketChanged(true);
		}
	}

	public void setAnalysisConditions(AnalysisConditions analysis) {
		AnalysisConditions next = Objects.requireNonNull(analysis, "analysis");
		if (next.equals(this.analysis)) {
			return;
		}
		this.analysis = next;
		next.applyLabels(rocketInfo);
		needsRepaint = true;
		if (hudUpdateListener != null) {
			hudUpdateListener.markHudForUpdate();
		}
	}

	private void refreshRocketInfo() {
		FlightConfiguration currentConfiguration = rocket.getSelectedConfiguration();
		rocketInfo.setCurrentConfig(currentConfiguration);
		rocketInfo.setCalculatingData(false);

		WarningSet warnings = new WarningSet();
		FlightConditions conditions = analysis.forConfiguration(currentConfiguration);
		analysis.applyLabels(rocketInfo);
		RocketInfoContextHelper.computePhysics(currentConfiguration, conditions, warnings,
				aerodynamicCalculator, Double.isNaN(analysis.theta()), rocketInfo);

		if (document != null) {
			RocketInfoContextHelper.applyCurrentConfigurationSimulation(document, currentConfiguration, rocketInfo);
		}
	}

	/**
	 * @param panel listener notified when the HUD needs to be redrawn
	 */
	public void setGLScenePanel(HUDUpdateListener panel) {
		this.hudUpdateListener = panel;
	}

	public boolean needsRepaint() {
		return needsRepaint;
	}

	public void setShowWarnings(boolean showWarnings) {
		rocketInfo.setShowWarnings(showWarnings);
		needsRepaint = true;
		if (hudUpdateListener != null) {
			hudUpdateListener.markHudForUpdate();
		}
	}

	public void setPanModeEnabled(boolean enabled) {
		if (panModeEnabled == enabled) {
			return;
		}
		panModeEnabled = enabled;
		needsRepaint = true;
		if (hudUpdateListener != null) {
			hudUpdateListener.markHudForUpdate();
		}
	}

	@Override
	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		if (scene3DOrchestrator == null) {
			return;
		}

		Graphics2D g2 = (Graphics2D) g;
		final double paintScale = 1.0;

		// Paint rocket info
		rocketInfo.paint(g2, paintScale, this.getBounds());
		paintPanModeHint(g2);

		needsRepaint = false;
	}

	private void paintPanModeHint(Graphics2D g2) {
		if (!panModeEnabled) {
			return;
		}

		String hintText = trans.get("RocketFigure3d.HUD.panModeHint");
		FontMetrics metrics = g2.getFontMetrics();
		int paddingX = 10;
		int paddingY = 6;
		int textWidth = metrics.stringWidth(hintText);
		int textHeight = metrics.getHeight();
		int boxWidth = textWidth + paddingX * 2;
		int boxHeight = textHeight + paddingY * 2;
		int boxX = (getWidth() - boxWidth) / 2;
		int boxY = 12;

		Color originalColor = g2.getColor();
		g2.setColor(new Color(0, 0, 0, 170));
		g2.fillRoundRect(boxX, boxY, boxWidth, boxHeight, 10, 10);
		g2.setColor(Color.WHITE);
		g2.drawString(hintText, boxX + paddingX, boxY + paddingY + metrics.getAscent());
		g2.setColor(originalColor);
	}
}
