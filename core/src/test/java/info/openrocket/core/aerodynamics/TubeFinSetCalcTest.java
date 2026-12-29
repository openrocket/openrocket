package info.openrocket.core.aerodynamics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import info.openrocket.core.aerodynamics.barrowman.TubeFinSetCalc;
import info.openrocket.core.document.Simulation;
import info.openrocket.core.logging.WarningSet;
import info.openrocket.core.rocketcomponent.BodyTube;
import info.openrocket.core.rocketcomponent.FinSet;
import info.openrocket.core.rocketcomponent.FlightConfiguration;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.rocketcomponent.TubeFinSet;
import info.openrocket.core.simulation.FlightDataBranch;
import info.openrocket.core.simulation.FlightDataType;
import info.openrocket.core.simulation.exception.SimulationException;
import info.openrocket.core.util.BaseTestCase;
import info.openrocket.core.util.TestRockets;
import info.openrocket.core.util.Transformation;

import org.junit.jupiter.api.Test;

/**
 * Tests for the tube-fin aerodynamic calculations.
 */
public class TubeFinSetCalcTest extends BaseTestCase {
	private static final double EPSILON = 0.000001;

	/** Calculate the tube-fin CP as a fraction of its chord. */
	private double relativeCP(TubeFinSet tubeFins, Rocket rocket, double mach) {
		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		conditions.setMach(mach);
		AerodynamicForces forces = new AerodynamicForces();
		TubeFinSetCalc calc = new TubeFinSetCalc(tubeFins);
		calc.calculateNonaxialForces(conditions, Transformation.IDENTITY, forces, new WarningSet());
		return forces.getCP().getX() / tubeFins.getLength();
	}

	/**
	 * Verify that tube fins use their transonic interpolation polynomial instead
	 * of leaving its coefficients at their zero-initialized values.
	 */
	@Test
	public void testTransonicCPUsesInterpolationPolynomial() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		BodyTube body = (BodyTube) rocket.getChild(0).getChild(1);
		TubeFinSet tubeFins = new TubeFinSet();
		tubeFins.setOuterRadius(0.027);
		tubeFins.setThickness(0.002);
		tubeFins.setLength(0.05);
		body.addChild(tubeFins);

		// AR = 2*innerRadius/chord = 1, for which p(1) is about 0.32124.
		double relativeCP = relativeCP(tubeFins, rocket, 1.0);
		assertEquals(0.3212384847, relativeCP, EPSILON,
				"Tube-fin CP should follow the transonic interpolation polynomial");
		assertTrue(relativeCP > 0.25, "The initialized polynomial must move this tube-fin CP aft");
	}

	/** Verify that tube fins share the finite low-aspect-ratio CP fallback. */
	@Test
	public void testLowAspectRatioTubeFinCPIsFiniteAndMonotone() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		BodyTube body = (BodyTube) rocket.getChild(0).getChild(1);
		TubeFinSet tubeFins = new TubeFinSet();
		tubeFins.setOuterRadius(0.007);
		tubeFins.setThickness(0.002);
		tubeFins.setLength(0.05);
		body.addChild(tubeFins);

		// AR = 2*innerRadius/chord = 0.2, whose unbounded source equation has
		// a pole near Mach 2.69.
		double previous = Double.NEGATIVE_INFINITY;
		for (double mach = 0.5; mach <= 5.5; mach += 0.01) {
			double relativeCP = relativeCP(tubeFins, rocket, mach);
			assertTrue(Double.isFinite(relativeCP), "Tube-fin CP should be finite at mach " + mach);
			assertTrue(relativeCP >= previous - 1.0e-12,
					"Tube-fin CP should not move forward at mach " + mach);
			previous = relativeCP;
		}

		assertEquals(0.25, relativeCP(tubeFins, rocket, 2.0), EPSILON,
				"The invalid low-aspect-ratio source branch should not be evaluated");
		assertTrue(relativeCP(tubeFins, rocket, 5.2) > 0.25,
				"The tube-fin CP should join the source curve above its validity boundary");
	}

	/** Verify that roll damping at zero velocity returns 0 instead of NaN or Infinity. */
	@Test
	public void testZeroVelocityRollDampingIsFinite() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		BodyTube body = (BodyTube) rocket.getChild(0).getChild(1);
		TubeFinSet tubeFins = new TubeFinSet();
		tubeFins.setOuterRadius(0.012);
		tubeFins.setThickness(0.001);
		tubeFins.setLength(0.05);
		body.addChild(tubeFins);

		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		conditions.setMach(0.0);

		TubeFinSetCalc calc = new TubeFinSetCalc(tubeFins);
		for (double rollRate : new double[] { 0.0, 10.0, -10.0 }) {
			conditions.setRollRate(rollRate);
			AerodynamicForces forces = new AerodynamicForces();
			calc.calculateNonaxialForces(conditions, Transformation.IDENTITY, forces, new WarningSet());

			assertEquals(0.0, forces.getCrollDamp(), EPSILON,
					"Roll damping should be zero at zero velocity (rollRate=" + rollRate + ")");
			assertTrue(Double.isFinite(forces.getCroll()),
					"Total roll coefficient should be finite at zero velocity (rollRate=" + rollRate + ")");
		}
	}

	/**
	 * Verify that simulating a tube-fin rocket in still air (where velocity starts at zero)
	 * completes without NaN roll acceleration or BugException.
	 */
	@Test
	public void testZeroWindSimulationWithTubeFinsDoesNotProduceNaN() throws SimulationException {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		BodyTube body = (BodyTube) rocket.getChild(0).getChild(1);
		FinSet originalFins = (FinSet) body.getChild(0);
		body.removeChild(originalFins);

		TubeFinSet tubeFins = new TubeFinSet();
		tubeFins.setOuterRadius(0.012);
		tubeFins.setThickness(0.001);
		tubeFins.setLength(0.05);
		body.addChild(tubeFins);

		Simulation sim = new Simulation(rocket);
		sim.setFlightConfigurationId(TestRockets.TEST_FCID_0);
		sim.getOptions().setISAAtmosphere(true);
		sim.getOptions().setTimeStep(0.05);
		sim.getOptions().getAverageWindModel().setAverage(0.0);
		sim.getOptions().getAverageWindModel().setStandardDeviation(0.0);
		sim.getOptions().setLaunchRodLength(0.0);
		sim.simulate();

		assertTrue(sim.getSimulatedData().getMaxAltitude() > 10.0,
				"Tube-fin rocket simulation should fly to altitude");
		FlightDataBranch branch = sim.getSimulatedData().getBranch(0);
		assertTrue(branch.getLength() > 1, "Simulation should record flight data");

		var cn = branch.get(FlightDataType.TYPE_NORMAL_FORCE_COEFF);
		var crollDamp = branch.get(FlightDataType.TYPE_ROLL_DAMPING_COEFF);
		var croll = branch.get(FlightDataType.TYPE_ROLL_MOMENT_COEFF);
		var rollRate = branch.get(FlightDataType.TYPE_ROLL_RATE);
		assertTrue(cn != null && crollDamp != null && croll != null && rollRate != null,
				"Aerodynamic roll data should be recorded");
		assertTrue(Double.isFinite(rollRate.get(0)),
				"Initial zero-velocity roll rate should be finite");

		int aeroSamples = 0;
		for (int i = 0; i < cn.size(); i++) {
			// Outside aerodynamic flight (pre-launchrod or post-recovery), FlightDataBranch stores NaN sentinels
			if (Double.isFinite(cn.get(i))) {
				aeroSamples++;
				assertTrue(Double.isFinite(crollDamp.get(i)),
						"Roll damping coefficient should be finite at sample " + i);
				assertTrue(Double.isFinite(croll.get(i)),
						"Roll moment coefficient should be finite at sample " + i);
				assertTrue(Double.isFinite(rollRate.get(i)),
						"Roll rate should be finite at sample " + i);
			}
		}
		assertTrue(aeroSamples > 10, "Simulation should record aerodynamic flight samples");
	}
}
