package info.openrocket.core.file.openrocket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.junit.jupiter.api.Test;

import info.openrocket.core.document.OpenRocketDocument;
import info.openrocket.core.document.OpenRocketDocumentFactory;
import info.openrocket.core.file.GeneralRocketLoader;
import info.openrocket.core.logging.ErrorSet;
import info.openrocket.core.logging.WarningSet;
import info.openrocket.core.rocketcomponent.AxialStage;
import info.openrocket.core.rocketcomponent.BodyTube;
import info.openrocket.core.rocketcomponent.MassComponent;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.util.BaseTestCase;

/**
 * Save/load round trips of mass overrides.
 */
public class MassOverrideRoundTripTest extends BaseTestCase {

	private static final double TUBE_LENGTH = 0.3;
	private static final double TUBE_RADIUS = 0.02;
	private static final double TUBE_THICKNESS = 0.001;
	private static final double COMPONENT_LENGTH = 0.05;
	private static final double COMPONENT_RADIUS = 0.01;
	private static final double COMPONENT_MASS = 0.100;
	private static final double OVERRIDE_MASS = 0.500;
	private static final double DELTA = 1e-9;

	/**
	 * Regression test for #3398: saving a mass component whose mass is overridden must not replace the
	 * component's own mass with the override mass.
	 */
	@Test
	public void testMassComponentOverrideKeepsComponentMass() throws Exception {
		Rocket rocket = createRocket();
		MassComponent mass = new MassComponent(COMPONENT_LENGTH, COMPONENT_RADIUS, COMPONENT_MASS);
		mass.setOverrideMass(OVERRIDE_MASS);
		mass.setMassOverridden(true);
		bodyTube(rocket).addChild(mass);

		MassComponent loaded = assertInstanceOf(MassComponent.class, bodyTube(roundTrip(rocket)).getChild(0));

		assertTrue(loaded.isMassOverridden());
		assertEquals(OVERRIDE_MASS, loaded.getOverrideMass(), DELTA);
		assertEquals(COMPONENT_MASS, loaded.getComponentMass(), DELTA);

		loaded.setMassOverridden(false);
		assertEquals(COMPONENT_MASS, loaded.getMass(), DELTA);
	}

	private static Rocket createRocket() {
		Rocket rocket = new Rocket();
		AxialStage stage = new AxialStage();
		rocket.addChild(stage);
		stage.addChild(new BodyTube(TUBE_LENGTH, TUBE_RADIUS, TUBE_THICKNESS));
		return rocket;
	}

	private static BodyTube bodyTube(Rocket rocket) {
		return assertInstanceOf(BodyTube.class, rocket.getStage(0).getChild(0));
	}

	private static Rocket roundTrip(Rocket rocket) throws Exception {
		OpenRocketDocument document = OpenRocketDocumentFactory.createDocumentFromRocket(rocket);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		new OpenRocketSaver().save(out, document, document.getDefaultStorageOptions(), new WarningSet(),
				new ErrorSet());

		GeneralRocketLoader loader = new GeneralRocketLoader((java.io.File) null);
		OpenRocketDocument loaded = loader.load(new ByteArrayInputStream(out.toByteArray()), "round-trip.ork");
		assertNotNull(loaded);
		return loaded.getRocket();
	}
}
