package info.openrocket.core.rocketcomponent;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import info.openrocket.core.database.Databases;
import info.openrocket.core.masscalc.MassCalculator;
import info.openrocket.core.masscalc.RigidBody;
import info.openrocket.core.material.Material;
import info.openrocket.core.util.BaseTestCase;

/**
 * Tests the wall thickness of tube couplers and engine blocks (issue #2454).
 *
 * Expected masses use m = rho * pi * L * (2Rt - t^2) with cardboard (680 kg/m^3).
 */
public class ThicknessRingComponentTest extends BaseTestCase {
	private static final double EPSILON = 1e-7;

	private Material cardboard;
	private Rocket rocket;
	private BodyTube body;

	@BeforeEach
	public void createRocket() {
		cardboard = Databases.findMaterial(Material.Type.BULK, "Cardboard");

		rocket = new Rocket();
		AxialStage stage = new AxialStage();
		rocket.addChild(stage);
		rocket.getSelectedConfiguration().setAllStages();
		rocket.enableEvents();

		// OD 50 mm, wall 2 mm, length 200 mm
		body = new BodyTube(0.20, 0.025, 0.002);
		body.setMaterial(cardboard);
		stage.addChild(body);
	}

	@Test
	public void defaultTubeCouplerKeepsThicknessWhenAttached() {
		TubeCoupler coupler = new TubeCoupler();
		coupler.setMaterial(cardboard);
		body.addChild(coupler);

		assertEquals(0.023, coupler.getOuterRadius(), EPSILON);
		assertEquals(0.002, coupler.getThickness(), EPSILON);
		assertEquals(0.021, coupler.getInnerRadius(), EPSILON);
		// R 0.023, t 0.002, L 0.06
		assertEquals(0.0112796, coupler.getComponentMass(), EPSILON);
	}

	@Test
	public void defaultEngineBlockKeepsThicknessWhenAttached() {
		EngineBlock block = new EngineBlock();
		block.setMaterial(cardboard);
		body.addChild(block);

		assertEquals(0.023, block.getOuterRadius(), EPSILON);
		assertEquals(0.005, block.getThickness(), EPSILON);
		assertEquals(0.018, block.getInnerRadius(), EPSILON);
		// R 0.023, t 0.005, L 0.005
		assertEquals(0.0021897, block.getComponentMass(), EPSILON);
	}

	@Test
	public void explicitThicknessSetBeforeAttachIsKept() {
		TubeCoupler coupler = new TubeCoupler();
		coupler.setMaterial(cardboard);
		coupler.setThickness(0.0015);
		body.addChild(coupler);

		assertEquals(0.0015, coupler.getThickness(), EPSILON);
		assertEquals(0.0215, coupler.getInnerRadius(), EPSILON);
	}

	@Test
	public void explicitZeroThicknessBeforeAttachIsKept() {
		TubeCoupler coupler = new TubeCoupler();
		coupler.setMaterial(cardboard);
		coupler.setThickness(0);
		body.addChild(coupler);

		assertEquals(0, coupler.getThickness(), EPSILON);
		assertEquals(0.023, coupler.getInnerRadius(), EPSILON);
		assertEquals(0, coupler.getComponentMass(), EPSILON);
	}

	@Test
	public void thicknessStillCappedByOuterRadius() {
		EngineBlock block = new EngineBlock();
		block.setMaterial(cardboard);
		body.addChild(block);

		block.setThickness(1.0);
		assertEquals(0.023, block.getThickness(), EPSILON);
		assertEquals(0, block.getInnerRadius(), EPSILON);

		// The clamped value is stored, so a larger parent does not grow the wall
		body.setOuterRadius(0.030);
		assertEquals(0.028, block.getOuterRadius(), EPSILON);
		assertEquals(0.023, block.getThickness(), EPSILON);
	}

	@Test
	public void couplerAndBlockShiftStructureCG() {
		TubeCoupler coupler = new TubeCoupler();
		coupler.setMaterial(cardboard);
		body.addChild(coupler);

		EngineBlock block = new EngineBlock();
		block.setMaterial(cardboard);
		body.addChild(block);

		// Both default to the bottom of the body tube
		assertEquals(0.14, coupler.getComponentLocations()[0].getX(), EPSILON);
		assertEquals(0.195, block.getComponentLocations()[0].getX(), EPSILON);

		// Body 0.0410166 kg at 0.10 m, coupler 0.0112796 kg at 0.17 m, block 0.0021897 kg at 0.1975 m
		RigidBody structure = MassCalculator.calculateStructure(rocket.getSelectedConfiguration());
		assertEquals(0.0544859, structure.cm.getWeight(), EPSILON);
		assertEquals(0.1184096, structure.cm.getX(), EPSILON);
	}
}
