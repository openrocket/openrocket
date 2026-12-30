package info.openrocket.core.document;

import info.openrocket.core.appearance.AppearanceBuilder;
import info.openrocket.core.appearance.DecalImage;
import info.openrocket.core.document.attachments.FileSystemAttachment;
import info.openrocket.core.rocketcomponent.BodyTube;
import info.openrocket.core.rocketcomponent.ComponentChangeEvent;
import info.openrocket.core.rocketcomponent.InsideColorComponentHandler;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.rocketcomponent.RocketComponent;
import info.openrocket.core.util.BaseTestCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DecalChangeTest extends BaseTestCase {
	private final List<RocketComponent> sources = new ArrayList<>();
	private final AppearanceBuilder appearance = new AppearanceBuilder();
	private OpenRocketDocument document;
	private Rocket rocket;
	private DecalImage image;
	private BodyTube tube;

	@BeforeEach
	void setUpDecal() {
		document = OpenRocketDocumentFactory.createNewRocket();
		rocket = document.getRocket();
		tube = new BodyTube();
		rocket.getChild(0).addChild(tube);
		image = document.getDecalImage(new FileSystemAttachment("paint.png", new File("paint.png")));
		appearance.setImage(image);
		rocket.addComponentChangeListener(event -> {
			if (event.getType() == ComponentChangeEvent.TEXTURE_CHANGE) {
				sources.add(event.getSource());
			}
		});
	}

	@Test
	void oneEventPerComponentEvenWhenBothSurfacesShareAnImage() {
		InsideColorComponentHandler inside = tube.getInsideColorComponentHandler();
		for (int i = 0; i < 20; i++) {
			appearance.setShine(i / 20.0);
			tube.setAppearance(appearance.getAppearance());
			inside.setInsideAppearance(appearance.getAppearance());
		}
		assertOnlySource(tube);
		tube.setAppearance(null);
		assertOnlySource(tube);
		inside.setInsideAppearance(null);
		image.fireChangeEvent(image);
		assertTrue(sources.isEmpty());
	}

	@Test
	void changingOneSurfaceLeavesTheOtherImageActive() {
		tube.setAppearance(appearance.getAppearance());
		DecalImage other = document.getDecalImage(new FileSystemAttachment("stripe.png", new File("stripe.png")));
		appearance.setImage(other);
		tube.getInsideColorComponentHandler().setInsideAppearance(appearance.getAppearance());
		assertOnlySource(tube);
		tube.setAppearance(null);
		image.fireChangeEvent(image);
		assertTrue(sources.isEmpty());
		other.fireChangeEvent(other);
		assertEquals(List.of(tube), sources);
	}

	@Test
	void duplicateAndRemoveUpdateTheSetOfAffectedComponents() {
		tube.setAppearance(appearance.getAppearance());
		RocketComponent copy = tube.copy();
		RocketComponent stage = rocket.getChild(0);
		stage.addChild(copy);
		image.fireChangeEvent(image);
		assertEquals(2, sources.size());
		assertTrue(sources.containsAll(List.of(tube, copy)));
		sources.clear();
		stage.removeChild(tube);
		assertOnlySource(copy);
		stage.addChild(tube);
		stage.removeChild(copy);
		assertOnlySource(tube);
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void undoAndRedoNotifyOnlyTheRestoredTube(boolean redo) {
		tube.getInsideColorComponentHandler().setInsideAppearance(appearance.getAppearance());
		document.clearUndo();
		document.addUndoPosition("Rename rocket");
		rocket.setName("New name");
		document.undo();
		assertTrue(document.isRedoAvailable());
		if (redo) {
			document.redo();
			assertEquals("New name", rocket.getName());
		}
		assertOnlySource(rocket.getChild(0).getChild(0));
	}

	private void assertOnlySource(RocketComponent component) {
		image.fireChangeEvent(image);
		assertEquals(1, sources.size());
		assertSame(component, sources.get(0));
		sources.clear();
	}
}
