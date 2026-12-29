package info.openrocket.core.aerodynamics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import info.openrocket.core.aerodynamics.barrowman.LaunchLugCalc;
import info.openrocket.core.logging.WarningSet;
import info.openrocket.core.rocketcomponent.BodyTube;
import info.openrocket.core.rocketcomponent.FlightConfiguration;
import info.openrocket.core.rocketcomponent.LaunchLug;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.util.BaseTestCase;
import info.openrocket.core.util.MathUtil;
import info.openrocket.core.util.TestRockets;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link info.openrocket.core.aerodynamics.barrowman.TubeCalc} via {@link LaunchLugCalc}.
 */
public class TubeCalcTest extends BaseTestCase {
	private static final double EPSILON = 1.0e-9;

	private LaunchLug getLaunchLug(Rocket rocket) {
		BodyTube body = (BodyTube) rocket.getChild(0).getChild(1);
		return (LaunchLug) body.getChild(1);
	}

	@Test
	public void testZeroVelocityReturnsZero() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		LaunchLug lug = getLaunchLug(rocket);
		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		conditions.setMach(0.0);

		LaunchLugCalc calc = new LaunchLugCalc(lug);
		double cd = calc.calculatePressureCD(conditions, 1.0, 0.1, new WarningSet());
		assertEquals(0.0, cd, EPSILON, "Pressure CD at zero velocity should be zero");
	}

	/**
	 * The unclamped Swamee-Jain formula hits log10(1) = 0 when
	 * epsilon / (3.7 * D) + 5.74 / Re^0.9 == 1 (Re near 7). Verify that
	 * velocities at and around this pole produce finite, bounded drag.
	 */
	@Test
	public void testSwameeJainPoleRegionIsFinite() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		LaunchLug lug = getLaunchLug(rocket);
		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);

		double diameter = 2.0 * lug.getInnerRadius();
		double epsilon = lug.getFinish().getRoughnessSize();
		double nu = conditions.getAtmosphericConditions().getKinematicViscosity();
		double machSpeed = conditions.getAtmosphericConditions().getMachSpeed();

		// Solve epsilon / (3.7 * D) + 5.74 / Re^0.9 = 1 for Re
		double poleRe = Math.pow(5.74 / (1.0 - epsilon / (3.7 * diameter)), 1.0 / 0.9);
		double poleVelocity = poleRe * nu / diameter;

		LaunchLugCalc calc = new LaunchLugCalc(lug);
		double[] multipliers = { 0.01, 0.5, 0.99, 1.0, 1.01, 2.0 };
		for (double mult : multipliers) {
			conditions.setMach((poleVelocity * mult) / machSpeed);
			double cd = calc.calculatePressureCD(conditions, 1.0, 0.1, new WarningSet());
			assertTrue(Double.isFinite(cd) && cd >= 0.0,
					"Tube pressure CD should be finite and non-negative near Swamee-Jain pole (mult=" + mult + ")");
		}
	}

	@Test
	public void testNormalTurbulentFlowMatchesSwameeJain() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		LaunchLug lug = getLaunchLug(rocket);
		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		conditions.setMach(0.5);

		double v = conditions.getVelocity();
		double diameter = 2.0 * lug.getInnerRadius();
		double length = lug.getLength();
		double innerArea = Math.PI * MathUtil.pow2(lug.getInnerRadius());
		double frontalArea = Math.PI * MathUtil.pow2(lug.getOuterRadius()) - innerArea;
		double epsilon = lug.getFinish().getRoughnessSize();
		double Re = v * diameter / conditions.getAtmosphericConditions().getKinematicViscosity();
		double f = 0.25 / MathUtil.pow2(Math.log10(epsilon / (3.7 * diameter) + 5.74 / Math.pow(Re, 0.9)));

		double stagnationCD = 1.05;
		double baseCD = 0.12;
		double expected = (f * length / diameter * innerArea + 0.7 * (stagnationCD + baseCD) * frontalArea)
				/ conditions.getRefArea();

		LaunchLugCalc calc = new LaunchLugCalc(lug);
		double actual = calc.calculatePressureCD(conditions, stagnationCD, baseCD, new WarningSet());
		assertEquals(expected, actual, EPSILON, "Normal turbulent flow should match Swamee-Jain equation");
	}

	@Test
	public void testZeroDensityAtmosphereIsFinite() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		LaunchLug lug = getLaunchLug(rocket);
		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		conditions.getAtmosphericConditions().setPressure(Double.MIN_VALUE);
		assertEquals(0.0, conditions.getAtmosphericConditions().getDensity(),
				"Extreme low pressure should underflow density to zero");
		conditions.setMach(0.5);

		LaunchLugCalc calc = new LaunchLugCalc(lug);
		double cd = calc.calculatePressureCD(conditions, 1.0, 0.1, new WarningSet());
		assertTrue(Double.isFinite(cd) && cd >= 0.0,
				"Tube pressure CD should remain finite at zero atmospheric density");
	}
}
