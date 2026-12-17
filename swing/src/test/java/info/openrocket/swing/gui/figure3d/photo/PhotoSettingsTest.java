package info.openrocket.swing.gui.figure3d.photo;

import info.openrocket.core.util.ORColor;
import info.openrocket.swing.gui.figure3d.rendering.backgrounds.SolidColorBackground;
import info.openrocket.swing.gui.figure3d.utils.ColorUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PhotoSettingsTest {
	@Test
	void defaultCameraUsesFiftyDegreeFieldOfViewAtMatchingDistance() {
		PhotoSettings settings = new PhotoSettings();

		assertEquals(Math.toRadians(50.0), settings.getFov(), 1.0e-12);
		assertEquals(0.80, settings.getViewDistance(), 1.0e-12);
	}

	@Test
	void solidBackgroundLinearizesSrgbChannelsAndKeepsLinearAlpha() {
		SolidColorBackground background = PhotoPanel.createSolidBackground(new ORColor(128, 128, 128), 0.5f);

		assertEquals(128, Math.round(ColorUtils.linearChannelToSrgb(background.getColor().x) * 255.0f));
		assertEquals(128, Math.round(ColorUtils.linearChannelToSrgb(background.getColor().y) * 255.0f));
		assertEquals(128, Math.round(ColorUtils.linearChannelToSrgb(background.getColor().z) * 255.0f));
		assertEquals(0.5f, background.getColor().w, 1.0e-6f);
	}
}
