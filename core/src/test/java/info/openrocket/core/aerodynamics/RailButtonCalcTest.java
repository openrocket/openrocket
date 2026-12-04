package info.openrocket.core.aerodynamics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import info.openrocket.core.logging.WarningSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.Module;

import info.openrocket.core.ServicesForTesting;
import info.openrocket.core.aerodynamics.barrowman.RailButtonCalc;
import info.openrocket.core.plugin.PluginModule;
import info.openrocket.core.rocketcomponent.FlightConfiguration;
import info.openrocket.core.rocketcomponent.BodyTube;
import info.openrocket.core.rocketcomponent.RailButton;
import info.openrocket.core.rocketcomponent.LaunchLug;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.rocketcomponent.position.AxialMethod;
import info.openrocket.core.startup.Application;
import info.openrocket.core.util.MathUtil;
import info.openrocket.core.util.TestRockets;

public class RailButtonCalcTest {
	protected final double EPSILON = 0.0001;

	private static Injector injector;

	@BeforeAll
	public static void setup() {
		Module applicationModule = new ServicesForTesting();
		Module pluginModule = new PluginModule();

		injector = Guice.createInjector(applicationModule, pluginModule);
		Application.setInjector(injector);
	}

	@Test
	public void testRailButtons() {

		Rocket rocket = TestRockets.makeEstesAlphaIII();
		FlightConfiguration config = rocket.getSelectedConfiguration();

		// Get the body tube...
		BodyTube tube = (BodyTube) rocket.getChild(0).getChild(1);

		// Replace the launch lug with a (single) railbutton
		LaunchLug lug = (LaunchLug) tube.getChild(1);
		rocket.removeChild(lug);

		RailButton button = new RailButton();
		tube.addChild(button);

		// Button parameters from Binder Design standard 1010
		button.setOuterDiameter(0.011);
		button.setInnerDiameter(0.006);

		button.setBaseHeight(0.002);
		button.setFlangeHeight(0.002);
		button.setTotalHeight(0.008);

		button.setAxialMethod(AxialMethod.ABSOLUTE);
		button.setAxialOffset(1.0);

		// Set up flight conditions
		FlightConditions conditions = new FlightConditions(config);
		conditions.setMach(1.0);

		BarrowmanCalculator barrowmanObj = new BarrowmanCalculator();
		RailButtonCalc calcObj = new RailButtonCalc(button);

		// Calculate effective CD for rail button
		// Boundary layer height
		double rex = calcObj.calculateReynoldsNumber(1.0, conditions); // Reynolds number of button location
		double del = 0.37 * 1.0 / Math.pow(rex, 0.2); // Boundary layer height

		// Interpolate velocity at midpoint of railbutton
		double mach = MathUtil.map(0.008 / 2.0, 0, del, 0, 1.0);

		// Interpolate to get CD
		double cd = MathUtil.map(mach, 0.2, 0.3, 1.22, 1.25);

		// Reference area of rail button
		final double outerArea = button.getTotalHeight() * button.getOuterDiameter();
		final double notchArea = (button.getOuterDiameter() - button.getInnerDiameter()) * button.getInnerHeight();
		final double refArea = outerArea - notchArea;

		// Get "effective" CD
		double calccd = cd * MathUtil.pow2(mach) * barrowmanObj.calculateStagnationCD(conditions.getMach()) * refArea
				/ conditions.getRefArea();

		// Now compare with value from RailButtonCalc
		WarningSet warnings = new WarningSet();
		AerodynamicForces assemblyForces = new AerodynamicForces().zero();
		AerodynamicForces componentForces = new AerodynamicForces();

		double testcd = calcObj.calculatePressureCD(conditions,
				barrowmanObj.calculateStagnationCD(conditions.getMach()), 0, warnings);

		assertEquals(calccd, testcd, EPSILON, "Calculated rail button CD incorrect");
	}

	@Test
	public void testRailButtonAtOrForwardOfNoseTipIsFinite() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		FlightConfiguration config = rocket.getSelectedConfiguration();
		BodyTube tube = (BodyTube) rocket.getChild(0).getChild(1);

		RailButton button = new RailButton();
		tube.addChild(button);
		button.setOuterDiameter(0.011);
		button.setInnerDiameter(0.006);
		button.setBaseHeight(0.002);
		button.setFlangeHeight(0.002);
		button.setTotalHeight(0.008);
		button.setAxialMethod(AxialMethod.ABSOLUTE);

		FlightConditions conditions = new FlightConditions(config);
		conditions.setMach(0.5);
		BarrowmanCalculator barrowmanObj = new BarrowmanCalculator();
		double stagCD = barrowmanObj.calculateStagnationCD(conditions.getMach());

		for (double x : new double[] { 0.0, -0.05 }) {
			button.setAxialOffset(x);
			RailButtonCalc calc = new RailButtonCalc(button);
			double cd = calc.calculatePressureCD(conditions, stagCD, 0, new WarningSet());
			assertTrue(Double.isFinite(cd) && cd > 0.0,
					"Rail button CD should be finite and positive at x=" + x);
		}
	}

	@Test
	public void testRailButtonZeroMachZeroHeightAndZeroDensityAreFinite() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		FlightConfiguration config = rocket.getSelectedConfiguration();
		BodyTube tube = (BodyTube) rocket.getChild(0).getChild(1);

		RailButton button = new RailButton();
		tube.addChild(button);
		button.setOuterDiameter(0.011);
		button.setInnerDiameter(0.006);
		button.setBaseHeight(0.002);
		button.setFlangeHeight(0.002);
		button.setTotalHeight(0.008);
		button.setAxialMethod(AxialMethod.ABSOLUTE);
		button.setAxialOffset(0.2);

		BarrowmanCalculator barrowmanObj = new BarrowmanCalculator();
		RailButtonCalc calc = new RailButtonCalc(button);

		// Zero Mach
		FlightConditions zeroMach = new FlightConditions(config);
		zeroMach.setMach(0.0);
		double zeroMachCD = calc.calculatePressureCD(zeroMach,
				barrowmanObj.calculateStagnationCD(0.0), 0, new WarningSet());
		assertTrue(Double.isFinite(zeroMachCD) && zeroMachCD >= 0.0,
				"Rail button CD at Mach 0 should be finite");

		// Zero density atmosphere (density underflows to 0 at extreme low pressure)
		FlightConditions zeroDensity = new FlightConditions(config);
		zeroDensity.getAtmosphericConditions().setPressure(Double.MIN_VALUE);
		assertEquals(0.0, zeroDensity.getAtmosphericConditions().getDensity(),
				"Extreme low pressure should underflow density to zero");
		zeroDensity.setMach(0.5);
		double zeroDensityCD = calc.calculatePressureCD(zeroDensity,
				barrowmanObj.calculateStagnationCD(0.5), 0, new WarningSet());
		assertTrue(Double.isFinite(zeroDensityCD) && zeroDensityCD >= 0.0,
				"Rail button CD at zero density should be finite");

		// Zero height button
		button.setBaseHeight(0.0);
		button.setFlangeHeight(0.0);
		button.setTotalHeight(0.0);
		FlightConditions subsonic = new FlightConditions(config);
		subsonic.setMach(0.5);
		double zeroHeightCD = new RailButtonCalc(button).calculatePressureCD(subsonic,
				barrowmanObj.calculateStagnationCD(0.5), 0, new WarningSet());
		assertEquals(0.0, zeroHeightCD, EPSILON, "Zero-height rail button should have zero CD");
	}
}
