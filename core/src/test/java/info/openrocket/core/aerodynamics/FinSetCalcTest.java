package info.openrocket.core.aerodynamics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import info.openrocket.core.logging.Warning;
import info.openrocket.core.logging.WarningSet;
import info.openrocket.core.rocketcomponent.FinSet;
import info.openrocket.core.rocketcomponent.FreeformFinSet;
import info.openrocket.core.rocketcomponent.RocketComponent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.Module;

import info.openrocket.core.ServicesForTesting;
import info.openrocket.core.aerodynamics.barrowman.FinSetCalc;
import info.openrocket.core.plugin.PluginModule;
import info.openrocket.core.rocketcomponent.BodyTube;
import info.openrocket.core.rocketcomponent.FlightConfiguration;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.core.rocketcomponent.TrapezoidFinSet;
import info.openrocket.core.startup.Application;
import info.openrocket.core.util.PolyInterpolator;
import info.openrocket.core.util.TestRockets;
import info.openrocket.core.util.Transformation;

import java.util.Map;

public class FinSetCalcTest {
	protected final double EPSILON = 0.0001;

	private static Injector injector;

	/** Exposes the single-fin CNa calculation for interpolation tests. */
	private static class TestableFinSetCalc extends FinSetCalc {
		TestableFinSetCalc(FinSet fins) {
			super(fins);
		}

		double calculateFinCNa(FlightConditions conditions) {
			return calculateFinCNa1(conditions);
		}

		/** Return the isolated-fin CP before fin-body interference is applied. */
		double calculateIsolatedCP(FlightConditions conditions) {
			return macLead + calculateCPPos(conditions) * macLength;
		}

		double calculateUncorrectedRollForcing(FlightConditions conditions, FinSet fins) {
			return (macSpan + fins.getBodyRadius()) * calculateFinCNa1(conditions)
					* fins.getCantAngle() / conditions.getRefLength();
		}
	}

	@BeforeAll
	public static void setup() {
		Module applicationModule = new ServicesForTesting();
		Module pluginModule = new PluginModule();

		injector = Guice.createInjector(applicationModule, pluginModule);
		Application.setInjector(injector);

		// {
		// GuiModule guiModule = new GuiModule();
		// Module pluginModule = new PluginModule();
		// Injector injector = Guice.createInjector(guiModule, pluginModule);
		// Application.setInjector(injector);
		// }
	}

	private AerodynamicForces sumFins(FinSet fins, Rocket rocket) {
		return sumFins(fins, rocket, Double.NaN);
	}

	private AerodynamicForces sumFins(FinSet fins, Rocket rocket, double mach) {
		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		if (!Double.isNaN(mach)) {
			conditions.setMach(mach);
		}
		return sumFins(fins, conditions);
	}

	private AerodynamicForces sumFins(FinSet fins, FlightConditions conditions) {
		WarningSet warnings = new WarningSet();
		AerodynamicForces assemblyForces = new AerodynamicForces().zero();
		AerodynamicForces componentForces = new AerodynamicForces();

		FinSetCalc calcObj = new FinSetCalc(fins);

		// Need to sum forces for fins
		for (Integer i = 0; i < fins.getFinCount(); i++) {
			calcObj.calculateNonaxialForces(conditions,
					Transformation.rotate_x(Math.PI * i / fins.getFinCount()),
					componentForces, warnings);
			assemblyForces.merge(componentForces);
		}

		return assemblyForces;
	}

	/** Calculate the isolated-fin CP for tests of the underlying fin formula. */
	private double isolatedFinCP(FinSet fins, Rocket rocket, double mach) {
		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		conditions.setMach(mach);
		return new TestableFinSetCalc(fins).calculateIsolatedCP(conditions);
	}

	/**
	 * Cant is a wing-incidence case and must use equation 19's lowercase
	 * interference factor rather than equation 14's angle-of-attack factor.
	 */
	@Test
	public void testCantDrivenRollUsesWingIncidenceFactor() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		fins.setCantAngle(0.05);
		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		conditions.setMach(2.0);
		conditions.setAOA(0.0);

		AerodynamicForces forces = sumFins(fins, conditions);
		TestableFinSetCalc calculator = new TestableFinSetCalc(fins);
		double uncorrectedRollForcing = fins.getFinCount()
				* calculator.calculateUncorrectedRollForcing(conditions, fins);

		assertEquals(0.94, forces.getCrollForce() / uncorrectedRollForcing, 0.01);
	}

	/**
	 * A constant-chord fin above the report's beta*A=2 selection boundary must
	 * use chart 3 in the actual force calculation, not only in the chart helper.
	 */
	@Test
	public void testRectangularSupersonicCantDrivenRollUsesChartThree() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		fins.setTipChord(fins.getRootChord());
		fins.setSweep(0.0);
		fins.setHeight(4.0 * fins.getBodyRadius());
		fins.setCantAngle(0.05);
		double aspectRatio = 2.0 * Math.pow(fins.getSpan(), 2) / fins.getPlanformArea();
		double beta = 2.25 / aspectRatio;
		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		conditions.setMach(Math.sqrt(1.0 + beta * beta));
		conditions.setAOA(0.0);

		AerodynamicForces forces = sumFins(fins, conditions);
		TestableFinSetCalc calculator = new TestableFinSetCalc(fins);
		double uncorrectedRollForcing = fins.getFinCount()
				* calculator.calculateUncorrectedRollForcing(conditions, fins);

		assertEquals(0.884, forces.getCrollForce() / uncorrectedRollForcing, 0.006);
	}

	/**
	 * Equation 19 depends only on radius/semispan, so unsupported planforms must
	 * not jump back to the historical {@code 1 + tau} roll multiplier.
	 */
	@Test
	public void testFreeformCantDrivenRollUsesWingIncidenceFactor() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet trapezoidFins =
				(TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		FreeformFinSet fins = FreeformFinSet.convertFinSet(trapezoidFins);
		fins.setCantAngle(0.05);
		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		conditions.setMach(2.0);
		conditions.setAOA(0.0);

		AerodynamicForces forces = sumFins(fins, conditions);
		TestableFinSetCalc calculator = new TestableFinSetCalc(fins);
		double uncorrectedRollForcing = fins.getFinCount()
				* calculator.calculateUncorrectedRollForcing(conditions, fins);

		assertEquals(0.94, forces.getCrollForce() / uncorrectedRollForcing, 0.01);
	}

	/**
	 * The small-angle body-load model is faired out with angle of attack, but
	 * fin incidence is still governed by equation 19 until the existing
	 * post-stall roll reduction begins.
	 */
	@Test
	public void testCantDrivenRollDoesNotIncreaseBeforeStall() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		fins.setCantAngle(0.05);
		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		conditions.setMach(2.0);
		conditions.setAOA(Math.toRadians(15.0));

		AerodynamicForces forces = sumFins(fins, conditions);
		TestableFinSetCalc calculator = new TestableFinSetCalc(fins);
		double uncorrectedRollForcing = fins.getFinCount()
				* calculator.calculateUncorrectedRollForcing(conditions, fins);

		assertEquals(0.94, forces.getCrollForce() / uncorrectedRollForcing, 0.01);
	}

	/**
	 * Verify that the transonic interpolation uses the derivative of the
	 * subsonic model at Mach 0.9, independent of the Mach being queried.
	 */
	@Test
	public void testTransonicCNaUsesSubsonicEndpointDerivative() {
		final double subsonicMach = 0.9;
		final double supersonicMach = 1.5;
		final double queryMach = 1.2;
		final double derivativeStep = 0.000001;

		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		conditions.setAOA(0);
		TestableFinSetCalc calculator = new TestableFinSetCalc(fins);

		conditions.setMach(subsonicMach);
		double subsonicValue = calculator.calculateFinCNa(conditions);
		conditions.setMach(subsonicMach - derivativeStep);
		double belowSubsonicValue = calculator.calculateFinCNa(conditions);
		double subsonicDerivative = (subsonicValue - belowSubsonicValue) / derivativeStep;

		conditions.setMach(supersonicMach);
		double supersonicValue = calculator.calculateFinCNa(conditions);
		conditions.setMach(supersonicMach + derivativeStep);
		double aboveSupersonicValue = calculator.calculateFinCNa(conditions);
		double supersonicDerivative = (aboveSupersonicValue - supersonicValue) / derivativeStep;

		PolyInterpolator interpolator = new PolyInterpolator(
				new double[] { subsonicMach, supersonicMach },
				new double[] { subsonicMach, supersonicMach },
				new double[] { subsonicMach });
		double expected = interpolator.interpolate(queryMach, subsonicValue, supersonicValue,
				subsonicDerivative, supersonicDerivative, 0);

		conditions.setMach(queryMach);
		double actual = calculator.calculateFinCNa(conditions);
		assertEquals(expected, actual, EPSILON,
				"Transonic CNa should use the exact endpoint derivatives at Mach 0.9 and Mach 1.5");
	}

	/**
	 * Verify that supersonic single-fin CNa uses two-sided Busemann pressure
	 * difference (4/beta linear slope + 2*K3*alpha^2) with 3D fin-tip Mach-cone
	 * relief, and continues to decay physically above Mach 5 without clamping.
	 */
	@Test
	public void testSupersonicFinCNaTwoSidedWithTipRelief() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		// Rectangular fin: linear theory gives 1 - 1/(2 beta A) for beta*A >= 1 (Evvard, NACA Report 951)
		fins.setTipChord(fins.getRootChord());
		fins.setSweep(0.0);
		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		TestableFinSetCalc calculator = new TestableFinSetCalc(fins);

		double span = fins.getSpan();
		double finArea = fins.getPlanformArea();
		double ar = 2.0 * span * span / finArea;
		double ref = conditions.getRefArea();

		// Zero AoA at Mach 2.0, 4.0, and 6.0 (verifying no Mach 4.9 lookup-table clamping)
		conditions.setAOA(0.0);
		for (double mach : new double[] { 2.0, 4.0, 6.0 }) {
			conditions.setMach(mach);
			double beta = Math.sqrt(mach * mach - 1.0);
			double expected = (finArea / ref) * (4.0 / beta) * (1.0 - 0.5 / (beta * ar));
			assertEquals(expected, calculator.calculateFinCNa(conditions), 1.0e-9,
					"Unexpected supersonic zero-AoA CNa at Mach " + mach);
		}

		// Verify supersonic CNa continues decreasing past Mach 5 (old table clamped at Mach 4.9)
		conditions.setMach(4.9);
		double cna49 = calculator.calculateFinCNa(conditions);
		conditions.setMach(6.0);
		double cna60 = calculator.calculateFinCNa(conditions);
		assertTrue(cna60 < cna49, "Supersonic CNa must continue decreasing above Mach 4.9");

		// Verify nonzero AoA adds the symmetric two-sided cubic term (no K2*alpha term)
		double alpha = Math.toRadians(5.0);
		conditions.setMach(2.0);
		conditions.setAOA(0.0);
		double cnaZero = calculator.calculateFinCNa(conditions);
		conditions.setAOA(alpha);
		double cnaAlpha = calculator.calculateFinCNa(conditions);
		double m = 2.0;
		double beta = Math.sqrt(m * m - 1.0);
		double gamma = 1.4;
		double k3 = ((gamma + 1.0) * Math.pow(m, 8)
				+ (2.0 * gamma * gamma - 7.0 * gamma - 5.0) * Math.pow(m, 6)
				+ 10.0 * (gamma + 1.0) * Math.pow(m, 4) + 8.0) / (6.0 * Math.pow(beta, 7));
		double tipRelief = 1.0 - 0.5 / (beta * ar);
		double expectedDelta = (finArea / ref) * (2.0 * k3 * alpha * alpha) * tipRelief;
		assertEquals(cnaZero + expectedDelta, cnaAlpha, 1.0e-9,
				"Supersonic CNa AoA dependence should use two-sided 2*K3*alpha^2 with tip relief");
	}

	/**
	 * Verify C^1 smoothness of supersonic CNa across beta*A = 1 and across the
	 * transonic boundaries (Mach 0.9 and 1.5), as well as the slender-wing limit
	 * for very low aspect ratio fins.
	 */
	@Test
	public void testSupersonicFinCNaContinuityAndSlenderLimit() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);

		// Low aspect ratio (ar = 0.5) so beta*ar = 1 occurs at Mach = sqrt(5) ~ 2.236
		fins.setHeight(0.01);
		fins.setRootChord(0.04);
		fins.setTipChord(0.04);
		fins.setSweep(0.0);

		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		conditions.setAOA(0.0);
		TestableFinSetCalc calculator = new TestableFinSetCalc(fins);

		double ar = 2.0 * fins.getSpan() * fins.getSpan() / fins.getPlanformArea();
		double machTransition = Math.sqrt(1.0 + 1.0 / (ar * ar));
		double dm = 1.0e-5;

		conditions.setMach(machTransition - dm);
		double belowVal = calculator.calculateFinCNa(conditions);
		conditions.setMach(machTransition);
		double atVal = calculator.calculateFinCNa(conditions);
		conditions.setMach(machTransition + dm);
		double aboveVal = calculator.calculateFinCNa(conditions);

		assertEquals(atVal, belowVal, 1.0e-7, "CNa must be continuous below beta*A = 1");
		assertEquals(atVal, aboveVal, 1.0e-7, "CNa must be continuous above beta*A = 1");

		// Both one-sided derivatives vanish at beta*A = 1
		double leftSlope = (atVal - belowVal) / dm;
		double rightSlope = (aboveVal - atVal) / dm;
		assertEquals(0.0, leftSlope, 1.0e-3, "Left derivative should vanish at beta*A = 1");
		assertEquals(0.0, rightSlope, 1.0e-3, "Right derivative should vanish at beta*A = 1");

		// Verify C^1 continuity at Mach 1.5 even when beta*A < 1
		double m15 = 1.5;
		conditions.setMach(m15 - dm);
		double below15 = calculator.calculateFinCNa(conditions);
		conditions.setMach(m15);
		double at15 = calculator.calculateFinCNa(conditions);
		conditions.setMach(m15 + dm);
		double above15 = calculator.calculateFinCNa(conditions);
		assertEquals((at15 - below15) / dm, (above15 - at15) / dm, 1.0e-3,
				"CNa must be C^1-continuous across Mach 1.5 for low-aspect-ratio fins");

		// Verify slender-wing limit: as ar -> 0, supersonic CNa1 -> pi * s^2 / A_ref
		fins.setHeight(0.005);
		fins.setRootChord(1.0);
		fins.setTipChord(1.0);
		TestableFinSetCalc slenderCalc = new TestableFinSetCalc(fins);
		conditions.setMach(2.0);
		double expectedSlender = Math.PI * fins.getSpan() * fins.getSpan() / conditions.getRefArea();
		assertEquals(expectedSlender, slenderCalc.calculateFinCNa(conditions), expectedSlender * 0.02,
				"Very low aspect ratio supersonic fin CNa should approach the slender-wing limit");
	}

	@Test
	public void testTipReliefStaysBoundedForSweptFins() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		conditions.setAOA(0.0);

		for (double sweep : new double[] { 0.15, 0.20 }) {
			for (double tip : new double[] { 0.02, 0.01, 0.0 }) {
				fins.setFinShape(0.02, tip, sweep, 0.05, fins.getThickness());
				TestableFinSetCalc calculator = new TestableFinSetCalc(fins);
				double previous = 0.0;
				for (int i = 15; i <= 50; i++) {
					double mach = i / 10.0;
					conditions.setMach(mach);
					double flatPlate = 4.0 / Math.sqrt(mach * mach - 1.0)
							* fins.getPlanformArea() / conditions.getRefArea();
					double relief = calculator.calculateFinCNa(conditions) / flatPlate;
					assertTrue(relief >= previous - 1e-12 && relief <= 1.0 + 1e-12,
							"Unexpected relief " + relief + " at Mach " + mach + ", sweep " + sweep + ", tip " + tip);
					previous = relief;
				}
			}
		}
	}

	@Test
	public void testTransonicCNaSlopeAtNonzeroAngleOfAttack() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		double dm = 1e-6;
		// Exercise both sides of the tip-relief model at the transonic endpoint.
		for (double sweep : new double[] { 0.0, 0.20 }) {
			fins.setFinShape(0.05, 0.05, sweep, 0.05, fins.getThickness());
			TestableFinSetCalc calculator = new TestableFinSetCalc(fins);
			for (double angle : new double[] { 2.0, 5.0, 10.0 }) {
				conditions.setAOA(Math.toRadians(angle));
				conditions.setMach(1.5 - dm);
				double below = calculator.calculateFinCNa(conditions);
				conditions.setMach(1.5);
				double at = calculator.calculateFinCNa(conditions);
				conditions.setMach(1.5 + dm);
				double above = calculator.calculateFinCNa(conditions);
				assertEquals((at - below) / dm, (above - at) / dm, 1e-3,
						"CNa slope at Mach 1.5, AoA " + angle + ", sweep " + sweep);
			}
		}
	}

	/**
	 * Compare supersonic delta-fin CNa with exact linear theory, which is independent of the
	 * tip-relief model: a delta wing with a supersonic leading edge carries the full
	 * two-dimensional {@code 4 / beta} loading, and one with a subsonic leading edge has
	 * {@code CNa = (4 / beta) * (pi m / 2) / E(sqrt(1 - m^2))}, {@code m = beta / tan(Lambda_LE)}
	 * (Stewart; Puckett and Stewart, Q. Appl. Math. 1947).
	 */
	@Test
	public void testSupersonicDeltaFinCNaMatchesLinearTheory() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		conditions.setAOA(0.0);
		double ref = conditions.getRefArea();

		// tan(Lambda_LE) = 1, A = 4: supersonic leading edge for all M > sqrt(2)
		fins.setFinShape(0.1, 0.0, 0.1, 0.1, fins.getThickness());
		TestableFinSetCalc calculator = new TestableFinSetCalc(fins);
		for (double mach : new double[] { 1.6, 2.0, 3.0 }) {
			conditions.setMach(mach);
			double beta = Math.sqrt(mach * mach - 1.0);
			double expected = fins.getPlanformArea() / ref * 4.0 / beta;
			assertEquals(expected, calculator.calculateFinCNa(conditions), expected * 1.0e-6,
					"Delta fin with supersonic leading edge at Mach " + mach);
		}

		// tan(Lambda_LE) = 2, A = 2: subsonic leading edge below M = sqrt(5)
		fins.setFinShape(0.1, 0.0, 0.1, 0.05, fins.getThickness());
		calculator = new TestableFinSetCalc(fins);
		for (double mach : new double[] { 1.6, 1.8, 2.0 }) {
			conditions.setMach(mach);
			double beta = Math.sqrt(mach * mach - 1.0);
			double m = beta / 2.0;
			double expected = fins.getPlanformArea() / ref * 4.0 / beta
					* (Math.PI * m / 2.0) / completeEllipticE(Math.sqrt(1.0 - m * m));
			assertEquals(expected, calculator.calculateFinCNa(conditions), expected * 0.03,
					"Delta fin with subsonic leading edge at Mach " + mach);
		}
	}

	/**
	 * The tip Mach-cone loss scales with the square of the tip chord, so a tapered fin loses
	 * {@code (c_t * s / A_fin)^2} of what a rectangular fin of the same aspect ratio loses.
	 */
	@Test
	public void testSupersonicTipLossRatioFromTipChord() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		conditions.setAOA(0.0);
		conditions.setMach(2.0);
		double beta = Math.sqrt(3.0);
		double lostArea = Math.pow(fins.getTipChord(), 2) / (4 * beta);
		double expected = 4 / beta * (fins.getPlanformArea() - lostArea) / conditions.getRefArea();
		assertEquals(expected, new TestableFinSetCalc(fins).calculateFinCNa(conditions), 1.0e-9);
	}

	/** Complete elliptic integral of the second kind, by Simpson's rule. */
	private static double completeEllipticE(double k) {
		int n = 2000;
		double h = Math.PI / 2.0 / n;
		double sum = 0;
		for (int i = 0; i <= n; i++) {
			double s = Math.sin(i * h);
			double f = Math.sqrt(1.0 - k * k * s * s);
			sum += (i == 0 || i == n) ? f : (i % 2 == 1 ? 4 * f : 2 * f);
		}
		return sum * h / 3.0;
	}

	/**
	 * Verify that supersonic roll damping uses two-sided Busemann theory with tip
	 * relief and is strictly antisymmetric in roll rate.
	 */
	@Test
	public void testSupersonicRollDampingSymmetryAndConsistency() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		FlightConditions conditions = new FlightConditions(rocket.getSelectedConfiguration());
		conditions.setMach(2.0);
		conditions.setAOA(0.0);

		conditions.setRollRate(20.0);
		AerodynamicForces posRoll = sumFins(fins, conditions);
		conditions.setRollRate(-20.0);
		AerodynamicForces negRoll = sumFins(fins, conditions);

		assertTrue(posRoll.getCrollDamp() > 0.0, "Positive roll rate must produce positive roll damping");
		assertEquals(-posRoll.getCrollDamp(), negRoll.getCrollDamp(), 1.0e-12,
				"Supersonic roll damping must be an odd function of roll rate");

		// Equilibrium roll rate check for small cant angle at Mach 2.0:
		// For the trapezoidal Alpha III fins, two-sided forcing and damping must balance
		// at a physically consistent roll rate where fin tip local angle is near cantAngle.
		fins.setCantAngle(Math.toRadians(2.0));
		conditions.setRollRate(0.0);
		AerodynamicForces forcingOnly = sumFins(fins, conditions);
		double forcing = forcingOnly.getCrollForce();
		double rMid = fins.getBodyRadius() + fins.getSpan() / 2.0;
		double approxEqRollRate = fins.getCantAngle() * conditions.getVelocity() / rMid;
		conditions.setRollRate(approxEqRollRate);
		AerodynamicForces atApproxEq = sumFins(fins, conditions);
		double ratio = atApproxEq.getCrollDamp() / forcing;
		assertTrue(ratio > 0.7 && ratio < 1.5,
				"Supersonic roll damping and roll forcing should be consistently scaled (ratio=" + ratio + ")");
	}

	@Test
	public void test3Fin() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);

		// to make the fin properties explicit
		assertEquals(3, fins.getFinCount(), EPSILON, " Estes Alpha III fins have wrong count:");
		assertEquals(0.05, fins.getRootChord(), EPSILON, " Estes Alpha III fins have wrong root chord:");
		assertEquals(0.03, fins.getTipChord(), EPSILON, " Estes Alpha III fins have wrong tip chord:");
		assertEquals(0.02, fins.getSweep(), EPSILON, " Estes Alpha III fins have wrong sweep: ");
		assertEquals(0.05, fins.getHeight(), EPSILON, " Estes Alpha III fins have wrong height: ");

		// get the forces for the three fins
		AerodynamicForces forces = sumFins(fins, rocket);

		double exp_cna_fins = 28.82053382;
		double exp_cpx_fins = 0.018588118711734096;

		assertEquals(exp_cna_fins, forces.getCP().getWeight(), EPSILON, " FinSetCalc produces bad CNa: ");
		assertEquals(exp_cpx_fins, forces.getCP().getX(), EPSILON, " FinSetCalc produces bad C_p.x: ");
		assertEquals(0.0, forces.getCN(), EPSILON, " FinSetCalc produces bad CN: ");
		assertEquals(0.0, forces.getCm(), EPSILON, " FinSetCalc produces bad C_m: ");
	}

	@Test
	public void test4Fin() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		fins.setFinCount(4);

		// to make the fin properties explicit
		assertEquals(4, fins.getFinCount(), EPSILON, " Estes Alpha III fins have wrong count:");
		assertEquals(0.05, fins.getRootChord(), EPSILON, " Estes Alpha III fins have wrong root chord:");
		assertEquals(0.03, fins.getTipChord(), EPSILON, " Estes Alpha III fins have wrong tip chord:");
		assertEquals(0.02, fins.getSweep(), EPSILON, " Estes Alpha III fins have wrong sweep: ");
		assertEquals(0.05, fins.getHeight(), EPSILON, " Estes Alpha III fins have wrong height: ");

		// get the forces for the four fins
		AerodynamicForces forces = sumFins(fins, rocket);

		double exp_cna_fins = 38.42737843;
		double exp_cpx_fins = 0.0185881187117341;

		assertEquals(exp_cna_fins, forces.getCP().getWeight(), EPSILON, " FinSetCalc produces bad CNa: ");
		assertEquals(exp_cpx_fins, forces.getCP().getX(), EPSILON, " FinSetCalc produces bad C_p.x: ");
		assertEquals(0.0, forces.getCN(), EPSILON, " FinSetCalc produces bad CN: ");
		assertEquals(0.0, forces.getCm(), EPSILON, " FinSetCalc produces bad C_m: ");
	}

	@Test
	public void testLowAspectRatioFinSupersonicCP() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);

		// Aspect ratio 4*h/(cr+ct) = 0.2, which puts the pole of the empirical
		// supersonic CP formula (ar*beta == 0.5) at about mach 2.69
		fins.setHeight(0.005);
		fins.setRootChord(0.06);
		fins.setTipChord(0.04);
		fins.setSweep(0.0);

		double previous = Double.NaN;
		for (double mach = 0.5; mach <= 5.5; mach += 0.01) {
			double cpx = isolatedFinCP(fins, rocket, mach);

			assertTrue(Double.isFinite(cpx), "CP x should stay finite at mach " + mach);

			// A 0.01 step in mach may not move the CP by anything like a percent of the
			// root chord.  Clamping only the result of the empirical formula would leave
			// a quarter-MAC step across its pole, which this catches.
			if (!Double.isNaN(previous)) {
				assertTrue(Math.abs(cpx - previous) < 0.01 * fins.getRootChord(),
						"CP x jumped from " + previous + " to " + cpx + " at mach " + mach);
				assertTrue(cpx >= previous - 1.0e-12,
						"CP should not move forward at mach " + mach);
			}
			previous = cpx;
		}

		double quarterChordCP = isolatedFinCP(fins, rocket, 0.5);
		assertEquals(quarterChordCP, isolatedFinCP(fins, rocket, 4.0), EPSILON,
				"The low-aspect-ratio fallback should avoid the invalid source branch");
		assertTrue(isolatedFinCP(fins, rocket, 5.2) > quarterChordCP,
				"The CP should join the source curve after ar*beta exceeds one");
	}

	@Test
	public void testOrdinaryFinSupersonicCPUsesSourceEquation() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);

		// Use an unswept rectangular fin with AR = 2*h/chord = 2.5. Its CP x is
		// therefore the relative source-equation position multiplied by the chord.
		fins.setHeight(0.0625);
		fins.setRootChord(0.05);
		fins.setTipChord(0.05);
		fins.setSweep(0.0);

		double previous = Double.NEGATIVE_INFINITY;
		for (double mach = 2.0; mach <= 4.0; mach += 0.1) {
			double cpx = isolatedFinCP(fins, rocket, mach);
			double arBeta = 2.5 * Math.sqrt(mach * mach - 1);
			double expectedRelativeCP = (arBeta - 0.67) / (2 * arBeta - 1);

			assertEquals(expectedRelativeCP * fins.getRootChord(), cpx, 1.0e-10,
					"Ordinary fins should retain the source equation at mach " + mach);
			assertTrue(cpx > previous, "CP should keep moving aft at mach " + mach);
			previous = cpx;
		}
	}

	/**
	 * Verify that the low-aspect-ratio transonic continuation moves smoothly
	 * between its endpoint positions instead of requiring an output clamp.
	 */
	@Test
	public void testIntermediateAspectRatioTransonicCPIsShapePreserving() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);

		// AR = 4*h/(cr+ct) = 0.6. The original fifth-order interpolation develops
		// a forward excursion for this geometry.
		fins.setHeight(0.015);
		fins.setRootChord(0.05);
		fins.setTipChord(0.05);
		fins.setSweep(0.0);

		double subsonicCP = isolatedFinCP(fins, rocket, 0.5);
		double transonicCP = isolatedFinCP(fins, rocket, 1.5);
		double supersonicCP = isolatedFinCP(fins, rocket, 2.0);

		assertTrue(transonicCP > subsonicCP,
				"The transonic CP should leave the quarter chord without a flat output clamp");
		assertTrue(transonicCP < supersonicCP,
				"The transonic CP should remain between its endpoint positions");

		double previous = subsonicCP;
		for (double mach = 0.51; mach < 2.0; mach += 0.01) {
			double cpx = isolatedFinCP(fins, rocket, mach);
			assertTrue(cpx >= previous - 1.0e-12,
					"The transonic CP moved forward at mach " + mach);
			previous = cpx;
		}

		// The shape-preserving curve matches both the value and first derivative of
		// the supersonic curve at Mach 2.
		double step = 1.0e-4;
		double leftSlope = (supersonicCP - isolatedFinCP(fins, rocket, 2.0 - step)) / step;
		double rightSlope = (isolatedFinCP(fins, rocket, 2.0 + step) - supersonicCP) / step;
		assertEquals(leftSlope, rightSlope, 1.0e-5,
				"The CP slope should be continuous at Mach 2");
	}

	/** Verify continuity through the fallback, bridge, and interpolation boundaries. */
	@Test
	public void testTransonicCPIsContinuousAcrossAspectRatios() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		fins.setRootChord(0.05);
		fins.setTipChord(0.05);
		fins.setSweep(0.0);

		double previous = Double.NaN;
		for (double aspectRatio = 0.1; aspectRatio <= 1.0; aspectRatio += 0.002) {
			// For an unswept rectangular fin, AR = 2*height/chord.
			fins.setHeight(aspectRatio * fins.getRootChord() / 2);
			double cpx = isolatedFinCP(fins, rocket, 1.5);

			assertTrue(Double.isFinite(cpx), "CP should be finite at AR " + aspectRatio);
			if (!Double.isNaN(previous)) {
				assertTrue(cpx >= previous - 1.0e-12,
						"CP should vary monotonically with AR " + aspectRatio);
				assertTrue(cpx - previous < 0.01 * fins.getRootChord(),
						"CP should not jump at AR " + aspectRatio);
			}
			previous = cpx;
		}
	}

	@Test
	public void testZeroAreaFin() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);

		// Set fin dimensions to zero
		fins.setHeight(0.0);

		assertEquals(0.0, fins.getPlanformArea(), EPSILON, "Zero-area fin should have zero planform area");

		// The user should be told about it
		WarningSet warnings = new WarningSet();
		new FinSetCalc(fins).calculateNonaxialForces(
				new FlightConditions(rocket.getSelectedConfiguration()),
				Transformation.IDENTITY, new AerodynamicForces(), warnings);
		assertTrue(warnings.stream().anyMatch(w -> w.getMessageDescription()
						.equals(Warning.ZERO_AREA_FIN.getMessageDescription())),
				"Zero-area fin should raise a warning");

		// Calculate forces
		AerodynamicForces forces = sumFins(fins, rocket);

		// Verify all force components are zero and not NaN
		assertEquals(0.0, forces.getCP().getWeight(), EPSILON, "CNa should be zero for zero-area fin");
		assertEquals(0.0, forces.getCN(), EPSILON, "CN should be zero for zero-area fin");
		assertEquals(0.0, forces.getCm(), EPSILON, "Cm should be zero for zero-area fin");
		assertEquals(0.0, forces.getCroll(), EPSILON, "Croll should be zero for zero-area fin");
		assertEquals(0.0, forces.getCrollDamp(), EPSILON, "CrollDamp should be zero for zero-area fin");
		assertEquals(0.0, forces.getCrollForce(), EPSILON, "CrollForce should be zero for zero-area fin");
		assertEquals(0.0, forces.getCside(), EPSILON, "Cside should be zero for zero-area fin");
		assertEquals(0.0, forces.getCyaw(), EPSILON, "Cyaw should be zero for zero-area fin");

		// Check the same for a canted fin
		fins.setCantAngle(0.1);

		// Calculate forces
		forces = sumFins(fins, rocket);

		// Verify all force components are zero and not NaN
		assertEquals(0.0, forces.getCP().getWeight(), EPSILON, "CNa should be zero for canted zero-area fin");
		assertEquals(0.0, forces.getCN(), EPSILON, "CN should be zero for canted zero-area fin");
		assertEquals(0.0, forces.getCm(), EPSILON, "Cm should be zero for canted zero-area fin");
		assertEquals(0.0, forces.getCroll(), EPSILON, "Croll should be zero for canted zero-area fin");
		assertEquals(0.0, forces.getCrollDamp(), EPSILON, "CrollDamp should be zero for canted zero-area fin");
		assertEquals(0.0, forces.getCrollForce(), EPSILON, "CrollForce should be zero for canted zero-area fin");
		assertEquals(0.0, forces.getCside(), EPSILON, "Cside should be zero for canted zero-area fin");
		assertEquals(0.0, forces.getCyaw(), EPSILON, "Cyaw should be zero for canted zero-area fin");
	}

	@Test
	public void testVerySmallArea() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);

		// Set fin dimensions to very small values (less than 0.0025m)
		double tinyDimension = 0.0001; // 0.1 mm
		fins.setHeight(tinyDimension);

		// Calculate forces
		AerodynamicForces forces = sumFins(fins, rocket);

		// Verify results are not NaN
		assertFalse(Double.isNaN(forces.getCP().getWeight()), "CNa should not be NaN for very small fin");
		assertFalse(Double.isNaN(forces.getCN()), "CN should not be NaN for very small fin");
		assertFalse(Double.isNaN(forces.getCm()), "Cm should not be NaN for very small fin");
		assertFalse(Double.isNaN(forces.getCroll()), "Croll should not be NaN for very small fin");
		assertFalse(Double.isNaN(forces.getCrollDamp()), "CrollDamp should not be NaN for very small fin");
		assertFalse(Double.isNaN(forces.getCrollForce()), "CrollForce should not be NaN for very small fin");
		assertFalse(Double.isNaN(forces.getCside()), "Cside should not be NaN for very small fin");
		assertFalse(Double.isNaN(forces.getCyaw()), "Cyaw should not be NaN for very small fin");

		// Verify CP location is valid
		assertFalse(Double.isNaN(forces.getCP().getX()), "CP x-coordinate should not be NaN for very small fin");
		assertFalse(Double.isNaN(forces.getCP().getY()), "CP y-coordinate should not be NaN for very small fin");
		assertFalse(Double.isNaN(forces.getCP().getZ()), "CP z-coordinate should not be NaN for very small fin");
	}

	/**
	 * Test that pressure and base drag are calculated separately for square cross-section fins.
	 * Square fins should have both pressure drag (stagnation) and base drag.
	 * The sum of the two should equal what the old combined method would have returned.
	 */
	@Test
	public void testSquareFinPressureAndBaseDragSeparation() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		assertEquals(FinSet.CrossSection.SQUARE, fins.getCrossSection(), "Default cross-section should be SQUARE");

		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		conditions.setMach(0.3);
		WarningSet warnings = new WarningSet();

		FinSetCalc calc = new FinSetCalc(fins);

		double stagnationCD = 1.0;
		double baseCD = 0.5;

		double pressureCD = calc.calculatePressureCD(conditions, stagnationCD, baseCD, warnings);
		double componentBaseCD = calc.calculateComponentBaseCD(conditions, baseCD, warnings);

		// Square fins: both pressure and base drag should be positive
		assertTrue(pressureCD > 0, "Square fin pressure CD should be positive");
		assertTrue(componentBaseCD > 0, "Square fin base CD should be positive");

		// Base drag should scale with baseCD (doubling baseCD should double component base drag)
		double componentBaseCD2 = calc.calculateComponentBaseCD(conditions, baseCD * 2, warnings);
		assertEquals(componentBaseCD * 2, componentBaseCD2, EPSILON,
				"Square fin base CD should scale linearly with baseCD");

		// Pressure CD should not change when baseCD changes (it depends on stagnationCD)
		double pressureCD2 = calc.calculatePressureCD(conditions, stagnationCD, baseCD * 2, warnings);
		assertEquals(pressureCD, pressureCD2, EPSILON,
				"Square fin pressure CD should not depend on baseCD");
	}

	/**
	 * Test that rounded cross-section fins get half the base drag.
	 */
	@Test
	public void testRoundedFinPressureAndBaseDragSeparation() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		fins.setCrossSection(FinSet.CrossSection.ROUNDED);

		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		conditions.setMach(0.3);
		WarningSet warnings = new WarningSet();

		FinSetCalc calc = new FinSetCalc(fins);

		double stagnationCD = 1.0;
		double baseCD = 0.5;

		double pressureCD = calc.calculatePressureCD(conditions, stagnationCD, baseCD, warnings);
		double componentBaseCD = calc.calculateComponentBaseCD(conditions, baseCD, warnings);

		assertTrue(pressureCD > 0, "Rounded fin pressure CD should be positive");
		assertTrue(componentBaseCD > 0, "Rounded fin base CD should be positive");

		// Rounded fins get half the base drag
		double refArea = conditions.getRefArea();
		double span = fins.getSpan();
		double thickness = fins.getThickness();
		double scaleFactor = span * thickness / refArea;
		double expectedBase = (baseCD / 2) * scaleFactor;

		assertEquals(expectedBase, componentBaseCD, EPSILON, "Rounded fin base CD should be half of baseCD * scaleFactor");
	}

	/**
	 * Test that airfoil cross-section fins have zero base drag.
	 */
	@Test
	public void testAirfoilFinZeroBaseDrag() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		fins.setCrossSection(FinSet.CrossSection.AIRFOIL);

		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		conditions.setMach(0.3);
		WarningSet warnings = new WarningSet();

		FinSetCalc calc = new FinSetCalc(fins);

		double componentBaseCD = calc.calculateComponentBaseCD(conditions, 0.5, warnings);
		assertEquals(0.0, componentBaseCD, EPSILON, "Airfoil fin should have zero base drag");
	}

	/**
	 * Test that zero-area fins return zero for both pressure and base drag.
	 */
	@Test
	public void testZeroAreaFinDragSeparation() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		fins.setHeight(0.0);

		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		WarningSet warnings = new WarningSet();

		FinSetCalc calc = new FinSetCalc(fins);

		assertEquals(0.0, calc.calculatePressureCD(conditions, 1.0, 0.5, warnings), EPSILON,
				"Zero-area fin pressure CD should be zero");
		assertEquals(0.0, calc.calculateComponentBaseCD(conditions, 0.5, warnings), EPSILON,
				"Zero-area fin base CD should be zero");
	}

	/**
	 * Integration test: verify that getForceAnalysis reports separate pressure and base drag for fins.
	 * The sum of pressureCD + baseCD for the fin should equal the total fin drag minus friction.
	 */
	@Test
	public void testForceAnalysisFinDragSeparation() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		conditions.setMach(0.3);
		WarningSet warnings = new WarningSet();

		BarrowmanCalculator calculator = new BarrowmanCalculator();
		Map<RocketComponent, AerodynamicForces> forceMap = calculator.getForceAnalysis(config, conditions, warnings);

		// Find the fin set in the results
		AerodynamicForces finForces = null;
		for (Map.Entry<RocketComponent, AerodynamicForces> entry : forceMap.entrySet()) {
			if (entry.getKey() instanceof FinSet) {
				finForces = entry.getValue();
				break;
			}
		}

		assertNotNull(finForces, "Fin set should be present in force analysis");

		// Verify that both pressure and base CD are reported (not NaN)
		assertFalse(Double.isNaN(finForces.getPressureCD()), "Fin pressure CD should not be NaN");
		assertFalse(Double.isNaN(finForces.getBaseCD()), "Fin base CD should not be NaN");
		assertFalse(Double.isNaN(finForces.getFrictionCD()), "Fin friction CD should not be NaN");

		// For square fins, base drag should be positive
		assertTrue(finForces.getBaseCD() > 0, "Square fin base CD should be positive in force analysis");
		assertTrue(finForces.getPressureCD() > 0, "Square fin pressure CD should be positive in force analysis");

		// Total CD should equal sum of components
		double expectedCD = finForces.getPressureCD() + finForces.getBaseCD() + finForces.getFrictionCD();
		assertEquals(expectedCD, finForces.getCD(), EPSILON,
				"Total CD should equal pressureCD + baseCD + frictionCD");
	}

	/**
	 * Integration test: verify that airfoil fins report zero base drag in force analysis.
	 */
	@Test
	public void testForceAnalysisAirfoilFinZeroBaseDrag() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		TrapezoidFinSet fins = (TrapezoidFinSet) rocket.getChild(0).getChild(1).getChild(0);
		fins.setCrossSection(FinSet.CrossSection.AIRFOIL);

		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		conditions.setMach(0.3);
		WarningSet warnings = new WarningSet();

		BarrowmanCalculator calculator = new BarrowmanCalculator();
		Map<RocketComponent, AerodynamicForces> forceMap = calculator.getForceAnalysis(config, conditions, warnings);

		AerodynamicForces finForces = null;
		for (Map.Entry<RocketComponent, AerodynamicForces> entry : forceMap.entrySet()) {
			if (entry.getKey() instanceof FinSet) {
				finForces = entry.getValue();
				break;
			}
		}

		assertNotNull(finForces, "Fin set should be present in force analysis");
		assertEquals(0.0, finForces.getBaseCD(), EPSILON, "Airfoil fin base CD should be zero in force analysis");
		assertTrue(finForces.getPressureCD() > 0, "Airfoil fin pressure CD should be positive");
	}

	/**
	 * Verify that rolling fins mounted on a zero-radius body at zero velocity return
	 * zero roll damping instead of producing 0/0 NaN.
	 */
	@Test
	public void testZeroVelocityRollDampingOnZeroRadiusBody() {
		Rocket rocket = TestRockets.makeEstesAlphaIII();
		BodyTube zeroRadiusBody = new BodyTube();
		zeroRadiusBody.setOuterRadius(0.0);
		zeroRadiusBody.setLength(0.1);
		rocket.getChild(0).addChild(zeroRadiusBody);

		TrapezoidFinSet fins = new TrapezoidFinSet();
		fins.setFinCount(3);
		fins.setRootChord(0.05);
		fins.setTipChord(0.02);
		fins.setHeight(0.04);
		zeroRadiusBody.addChild(fins);

		FlightConfiguration config = rocket.getSelectedConfiguration();
		FlightConditions conditions = new FlightConditions(config);
		conditions.setMach(0.0);
		conditions.setRollRate(5.0);

		AerodynamicForces forces = new AerodynamicForces();
		FinSetCalc calc = new FinSetCalc(fins);
		calc.calculateNonaxialForces(conditions, Transformation.IDENTITY, forces, new WarningSet());

		assertEquals(0.0, forces.getCrollDamp(), EPSILON,
				"Roll damping should be zero at zero velocity");
		assertTrue(Double.isFinite(forces.getCroll()),
				"Total roll coefficient should be finite at zero velocity");

		// Also verify degenerate zero-span fins on a zero-radius body
		fins.setHeight(0.0);
		AerodynamicForces zeroSpanForces = new AerodynamicForces();
		FinSetCalc zeroSpanCalc = new FinSetCalc(fins);
		zeroSpanCalc.calculateNonaxialForces(conditions, Transformation.IDENTITY, zeroSpanForces, new WarningSet());

		assertEquals(0.0, zeroSpanForces.getCrollDamp(), EPSILON,
				"Roll damping should be zero for zero-span fins at zero velocity");
		assertTrue(Double.isFinite(zeroSpanForces.getCroll()),
				"Total roll coefficient should be finite for zero-span fins at zero velocity");
	}
}
