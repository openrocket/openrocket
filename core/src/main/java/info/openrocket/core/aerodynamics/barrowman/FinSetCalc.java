package info.openrocket.core.aerodynamics.barrowman;

import static java.lang.Math.pow;
import static info.openrocket.core.util.MathUtil.pow2;

import java.util.Arrays;

import info.openrocket.core.aerodynamics.AerodynamicForces;
import info.openrocket.core.aerodynamics.FlightConditions;
import info.openrocket.core.logging.Warning;
import info.openrocket.core.logging.WarningSet;
import info.openrocket.core.rocketcomponent.BodyTube;
import info.openrocket.core.rocketcomponent.FinSet;
import info.openrocket.core.rocketcomponent.RocketComponent;
import info.openrocket.core.rocketcomponent.SymmetricComponent;
import info.openrocket.core.rocketcomponent.TrapezoidFinSet;
import info.openrocket.core.rocketcomponent.position.AxialMethod;
import info.openrocket.core.util.BugException;
import info.openrocket.core.util.Coordinate;
import info.openrocket.core.util.CoordinateIF;
import info.openrocket.core.util.MathUtil;
import info.openrocket.core.util.PolyInterpolator;
import info.openrocket.core.util.Transformation;

public class FinSetCalc extends RocketComponentCalc {
	
	/** considers the stall angle as 20 degrees*/
	private static final double STALL_ANGLE = (20 * Math.PI / 180);
	/** Upper end of the small-angle range where NACA 1307 is used without blending. */
	private static final double NACA_LINEAR_ANGLE = (10 * Math.PI / 180);
	
	/** Number of divisions in the fin chords. */
	protected static final int DIVISIONS = 48;
	
	protected double macLength = Double.NaN; // MAC length
	protected double macLead = Double.NaN; // MAC leading edge position
	protected double macSpan = Double.NaN; // MAC spanwise position
	protected double finArea = Double.NaN; // Fin area
	protected double ar = Double.NaN; // Fin aspect ratio
	protected double span = Double.NaN; // Fin span
	protected double cosGamma = Double.NaN; // Cosine of midchord sweep angle
	protected double cosGammaLead = Double.NaN; // Cosine of leading edge sweep angle
	protected double rollSum = Double.NaN; // Roll damping sum term
	private double tipLossRatio; // Supersonic tip-relief (c_tip * s / A_fin)^2
	private double tipReliefBridgeEnd; // beta*A below which the tip-relief bridge is used
	
	protected int interferenceFinCount = -1; // No. of fins in interference
	
	protected double[] chordLead = new double[DIVISIONS];
	protected double[] chordTrail = new double[DIVISIONS];
	protected double[] chordLength = new double[DIVISIONS];
	
	protected final WarningSet geometryWarnings = new WarningSet();
	
	private final double thickness;
	private final double bodyRadius;
	private final int finCount;
	private final double cantAngle;
	private final FinSet.CrossSection crossSection;
	private final boolean rectangularPlanform;
	private final NACA1307FinBodyInterference bodyFinInterference;
	
	/**
	 * builds a calculator of aerodynamic forces a specified fin
	 * @param component		The fin in consideration
	 */
	///why is this accepting RocketComponent when it rejects?
	///why not put FinSet in the parameter instead?
	public FinSetCalc(FinSet component) {
		super(component);

		this.thickness = component.getThickness();
		this.bodyRadius = component.getBodyRadius();
		this.finCount = component.getFinCount();

		this.cantAngle = component.getCantAngle();
		this.span = component.getSpan();
		this.finArea = component.getPlanformArea();
		this.crossSection = component.getCrossSection();
		this.rectangularPlanform = component instanceof TrapezoidFinSet trapezoidFinSet
				&& MathUtil.equals(trapezoidFinSet.getRootChord(), trapezoidFinSet.getTipChord());
		
		calculateFinGeometry(component);
		calculateInterferenceFinCount(component);
		this.bodyFinInterference = createBodyFinInterferenceModel(component);
	}
	
	/*
	 * Calculates the non-axial forces produced by each set of fins.
	 * (normal and side forces, pitch, yaw and roll moments, CP position, CNa).
	 */
	@Override
	public void calculateNonaxialForces(FlightConditions conditions, Transformation transform,
			AerodynamicForces forces, WarningSet warnings) {
		
		warnings.addAll(geometryWarnings);
		
		if (finArea < MathUtil.EPSILON || macSpan < MathUtil.EPSILON) {
			forces.setCm(0);
			forces.setCN(0);
			forces.setCP(Coordinate.ZERO);
			forces.setCroll(0);
			forces.setCrollDamp(0);
			forces.setCrollForce(0);
			forces.setCside(0);
			forces.setCyaw(0);
			return;
		}
		
		//////// Calculate CNa.  /////////
		
		// One fin without interference (both sub- and supersonic):
		double cna1 = calculateFinCNa1(conditions);
			
		// Multiple fins with fin-fin interference
		double cna;
		double theta = conditions.getTheta();
		double angle = transform.getXrotation();

		// Compute basic CNa without interference effects
		cna = cna1 * MathUtil.pow2(Math.sin(theta - angle));
//		final double cna_x = cna1 * MathUtil.pow2(Math.sin(theta - angle));
//		final double cna_y = cna1 * MathUtil.pow2(Math.sin(theta - angle));
		
		//		logger.debug("Component cna = {}", cna);
		
		// Take into account fin-fin interference effects
		switch (interferenceFinCount) {
		case 1:
		case 2:
		case 3:
		case 4:
			// No interference effect
			break;
		
		case 5:
			cna *= 0.948;
			break;
		
		case 6:
			cna *= 0.913;
			break;
		
		case 7:
			cna *= 0.854;
			break;
		
		case 8:
			cna *= 0.81;
			break;
		
		default:
			// Assume 75% efficiency
			cna *= 0.75;
			warnings.add(Warning.PARALLEL_FINS);
			break;
		}
				
		// Calculate the isolated-fin center of pressure before separating the
		// fin-in-body and body-in-fin loads.
		double finCp = macLead + calculateCPPos(conditions) * macLength;
		double x = finCp;

		// Body-fin interference uses the NACA model where its geometric assumptions
		// hold, and retains the previous scalar correction as an explicit fallback.
		double r = bodyRadius;
		double tau = r / (span + r);
		if (Double.isNaN(tau) || Double.isInfinite(tau)) {
			tau = 0;
		}
		/*
		 * Cant is a wing-incidence case even when the complete planform/CP model is
		 * unavailable.  The report selects chart 3 for rectangular supersonic fins
		 * above beta*A=2 and equation 19 for the remaining shapes and regimes.
		 * Its validity does not improve as body angle of attack approaches stall;
		 * the existing post-stall roll reduction below handles that regime instead.
		 */
		double rollInterferenceFactor =
				NACA1307FinBodyInterference.calculateWingIncidenceFactor(
						tau, conditions.getMach(), ar, rectangularPlanform);
		double isolatedCna = cna;
		double fallbackCna = isolatedCna
				* calculateBodyFinInterferenceFactor(tau, conditions.getMach());
		double nacaWeight = bodyFinInterference == null
				? 0.0 : calculateNacaApplicabilityWeight(conditions.getAOA());
		if (nacaWeight > 0.0) {
			double wingLiftCurveSlope = cna1 * conditions.getRefArea() / finArea;
			NACA1307FinBodyInterference.Result interference =
					bodyFinInterference.calculate(conditions.getMach(), wingLiftCurveSlope);
			double finCna = isolatedCna * interference.finFactor();
			/*
			 * In the planar supersonic regime bodyFactor is normalized by the
			 * caller's wing lift-curve slope.  Multiplication by isolatedCna restores
			 * the report's absolute carryover load, so the cna1 dependence cancels.
			 */
			double bodyCna = isolatedCna * interference.bodyFactor();
			double nacaCna = finCna + bodyCna;
			double fallbackMoment = fallbackCna * finCp;
			double nacaMoment = finCna * finCp + bodyCna * interference.bodyCp();
			cna = fallbackCna + nacaWeight * (nacaCna - fallbackCna);
			if (cna > MathUtil.EPSILON) {
				x = (fallbackMoment + nacaWeight * (nacaMoment - fallbackMoment)) / cna;
			}
		} else {
			cna = fallbackCna;
		}
		//		logger.debug("Component cna = {}", cna);
		
		// TODO: LOW: fin-fin mach cone effect, MIL-HDBK page 5-25
		
		
		// Calculate roll forces, reduce forcing above stall angle
		
		// Without body-fin interference effect:
		//		forces.CrollForce = fins * (macSpan+r) * cna1 * component.getCantAngle() / 
		//			conditions.getRefLength();
		// The body-in-fin lift does not act through the canted fin surface.  Cant
		// therefore uses the selected lowercase NACA wing-incidence factor.
		forces.setCrollForce((macSpan + r) * cna1 * rollInterferenceFactor * cantAngle
				/ conditions.getRefLength());
		
		if (conditions.getAOA() > STALL_ANGLE) {
			forces.setCrollForce(forces.getCrollForce() * MathUtil.clamp(
					1 - (conditions.getAOA() - STALL_ANGLE) / (STALL_ANGLE / 2), 0, 1));
		}
		forces.setCrollDamp(calculateDampingMoment(conditions));
		forces.setCroll(forces.getCrollForce() - forces.getCrollDamp());
		
		forces.setCN(cna * MathUtil.min(conditions.getAOA(), STALL_ANGLE));
		forces.setCP(new Coordinate(x, 0, 0, cna));
		forces.setCm(forces.getCN() * x / conditions.getRefLength());
		
		/*
		 * TODO: HIGH:  Compute actual side force and yaw moment.
		 * This is not currently performed because it produces strange results for
		 * stable rockets that have two fins in the front part of the fuselage,
		 * where the rocket flies at an ever-increasing angle of attack.  This may
		 * be due to incorrect computation of pitch/yaw damping moments.
		 */
		//		if (fins == 1 || fins == 2) {
		//			forces.Cside = fins * cna1 * Math.cos(theta-angle) * Math.sin(theta-angle);
		//			forces.Cyaw = fins * forces.Cside * x / conditions.getRefLength();
		//		} else {
		//			forces.Cside = 0;
		//			forces.Cyaw = 0;
		//		}
		forces.setCside(0);
		forces.setCyaw(0);
		
	}
	
	/**
	 * Returns the MAC length of the fin.  This is required in the friction drag
	 * computation.
	 * 
	 * @return  the MAC length of the fin.
	 */
	public double getMACLength() {
		return macLength;
	}
	
	public double getMidchordPos() {
		return macLead + 0.5 * macLength;
	}
	
	/**
	 * Pre-calculates the fin geometry values.
	 */
	protected void calculateFinGeometry(FinSet component) {

		geometryWarnings.clear();

		span = component.getSpan();
		finArea = component.getPlanformArea();
		if (finArea < MathUtil.EPSILON) {
			geometryWarnings.add(Warning.ZERO_AREA_FIN, component);
			ar = 0;
		} else {
			ar = 2 * pow2(span) / finArea;
		}

		// Check geometry; don't consider points along fin root for this
		// (doing so will cause spurious jagged fin warnings)
		CoordinateIF[] points = component.getFinPoints();
		boolean down = false;
		for (int i = 1; i < points.length; i++) {
			if ((points[i].getY() > points[i - 1].getY() + 0.001) && down) {
				geometryWarnings.add(Warning.JAGGED_EDGED_FIN, component);
				break;
			}
			if (points[i].getY() < points[i - 1].getY() - 0.001) {
				down = true;
			}
		}

		if ((bodyRadius > 0) && (thickness > bodyRadius / 2)){
			// Add warnings  (radius/2 == diameter/4)
			geometryWarnings.add(Warning.THICK_FIN, component);
		}
		
		// Calculate the chord lead and trail positions and length.  We do need the points
		// along the root for this
		points = component.getFinPointsWithRoot();
		Arrays.fill(chordLead, Double.POSITIVE_INFINITY);
		Arrays.fill(chordTrail, Double.NEGATIVE_INFINITY);
		Arrays.fill(chordLength, 0);
		
		for (int point = 1; point < points.length; point++) {
			double x1 = points[point - 1].getX();
			double y1 = points[point - 1].getY();
			double x2 = points[point].getX();
			double y2 = points[point].getY();
			
			// Don't use the default EPSILON since it is too small
			// and causes too much numerical instability in the computation of x below
			if (MathUtil.equals(y1, y2, 0.001))
				continue;
			
			int i1 = (int) (y1 * 1.0001 / span * (DIVISIONS - 1));
			int i2 = (int) (y2 * 1.0001 / span * (DIVISIONS - 1));
			i1 = MathUtil.clamp(i1, 0, DIVISIONS - 1);
			i2 = MathUtil.clamp(i2, 0, DIVISIONS - 1);
			if (i1 > i2) {
				int tmp = i2;
				i2 = i1;
				i1 = tmp;
			}
			
			for (int i = i1; i <= i2; i++) {
				// Intersection point (x,y)
				// Note that y can be outside the bounds of the line
				// defined by (x1, y1) (x2 y2) so x can similarly be outside
				// the bounds.  If the line is nearly horizontal, it can be
				// 'way outside.  We want to get the whole "strip", so we
				// don't clamp y; however, we do clamp x to avoid numerical
				// instabilities
				double y = i * span / (DIVISIONS - 1);
				double x = MathUtil.clamp((y - y2) / (y1 - y2) * x1 + (y1 - y) / (y1 - y2) * x2,
										  Math.min(x1, x2), Math.max(x1, x2));
				if (x < chordLead[i])
					chordLead[i] = x;
				if (x > chordTrail[i])
					chordTrail[i] = x;
				
				// TODO: LOW:  If fin point exactly on chord line, might be counted twice:
				if (y1 < y2) {
					chordLength[i] -= x;
				} else {
					chordLength[i] += x;
				}
			}
		}
		
		// Check and correct any inconsistencies
		for (int i = 0; i < DIVISIONS; i++) {
			if (Double.isInfinite(chordLead[i]) || Double.isInfinite(chordTrail[i]) ||
					Double.isNaN(chordLead[i]) || Double.isNaN(chordTrail[i])) {
				chordLead[i] = 0;
				chordTrail[i] = 0;
			}
			if (chordLength[i] < 0 || Double.isNaN(chordLength[i])) {
				chordLength[i] = 0;
			}
			if (chordLength[i] > chordTrail[i] - chordLead[i]) {
				chordLength[i] = chordTrail[i] - chordLead[i];
			}
		}
		
		/* Calculate fin properties:
		 * 
		 * macLength // MAC length
		 * macLead   // MAC leading edge position
		 * macSpan   // MAC spanwise position
		 * ar        // Fin aspect ratio (already set)
		 * span      // Fin span (already set)
		 */
		macLength = 0;
		macLead = 0;
		macSpan = 0;
		cosGamma = 0;
		cosGammaLead = 0;
		rollSum = 0;
		double area = 0;
		double radius = component.getFinFront().getY();
		
		final double dy = span / (DIVISIONS - 1);
		for (int i = 0; i < DIVISIONS; i++) {
			double length = chordTrail[i] - chordLead[i];
			double y = i * dy;
			
			macLength += length * length;
			macSpan += y * length;
			macLead += chordLead[i] * length;
			area += length;
			rollSum += chordLength[i] * pow2(radius + y);
			
			if (i > 0) {
				double dx = (chordTrail[i] + chordLead[i]) / 2 - (chordTrail[i - 1] + chordLead[i - 1]) / 2;
				double hypot = MathUtil.hypot(dx, dy);
				if (hypot != 0) {
					cosGamma += dy / hypot;
				}

				dx = chordLead[i] - chordLead[i - 1];
				hypot = MathUtil.hypot(dx, dy);
				if (hypot != 0) {
					cosGammaLead += dy / hypot;
				}
			}
		}
		
		macLength *= dy;
		//logger.debug("macLength = {}", macLength);
		macSpan *= dy;
		macLead *= dy;
		area *= dy;
		rollSum *= dy;
		if (area > MathUtil.EPSILON) {
			macLength /= area;
			macSpan /= area;
			macLead /= area;
		} else {
			macLength = 0;
			macSpan = 0;
			macLead = 0;
		}
		cosGamma /= (DIVISIONS - 1);
		cosGammaLead /= (DIVISIONS - 1);

		double tipChord = chordTrail[DIVISIONS - 1] - chordLead[DIVISIONS - 1];
		if (finArea > MathUtil.EPSILON) {
			tipLossRatio = MathUtil.clamp(pow2(tipChord * span / finArea), 0, 1);
		} else {
			tipLossRatio = 1;
		}
		tipReliefBridgeEnd = 1;
		if (cosGammaLead > MathUtil.EPSILON) {
			double tanLead = MathUtil.safeSqrt(1 - pow2(cosGammaLead)) / cosGammaLead;
			tipReliefBridgeEnd = Math.max(1, ar * tanLead);
		}
	}
	
	///////////////  CNa1 calculation  ////////////////
	
	private static final double CNA_SUBSONIC = 0.9;
	private static final double CNA_SUPERSONIC = 1.5;
	private static final double GAMMA = 1.4;
	private static final double BUSEMANN_K3_M8 = GAMMA + 1.0;
	private static final double BUSEMANN_K3_M6 = 2.0 * pow2(GAMMA) - 7.0 * GAMMA - 5.0;
	private static final double BUSEMANN_K3_M4 = 10.0 * (GAMMA + 1.0);
	private static final PolyInterpolator cnaInterpolator = new PolyInterpolator(
			new double[] { CNA_SUBSONIC, CNA_SUPERSONIC },
			new double[] { CNA_SUBSONIC, CNA_SUPERSONIC },
			new double[] { CNA_SUBSONIC });

	/**
	 * Third-order Busemann single-surface pressure coefficient {@code K3}.
	 * The second-order term {@code K2 * alpha^2} is symmetric between the windward
	 * ({@code +alpha}) and leeward ({@code -alpha}) surfaces and cancels identically
	 * in the net normal-force pressure difference {@code Delta Cp = 2*K1*alpha + 2*K3*alpha^3}.
	 */
	private static double calculateBusemannK3(double mach, double beta) {
		double m2 = mach * mach;
		double m4 = m2 * m2;
		double m6 = m4 * m2;
		double m8 = m4 * m4;
		double beta2 = m2 - 1.0;
		double beta7 = beta2 * beta2 * beta2 * beta;
		return (BUSEMANN_K3_M8 * m8 + BUSEMANN_K3_M6 * m6 + BUSEMANN_K3_M4 * m4 + 8.0) / (6.0 * beta7);
	}

	/** Mach derivative of K3 = P(M) / (6 beta^7). */
	private static double calculateBusemannK3Derivative(double mach, double beta, double k3) {
		double m2 = mach * mach;
		double dp = mach * m2 * (8 * BUSEMANN_K3_M8 * m2 * m2 + 6 * BUSEMANN_K3_M6 * m2 + 4 * BUSEMANN_K3_M4);
		return dp / (6 * pow(beta, 7)) - 7 * mach * k3 / pow2(beta);
	}

	/** Finite-span loading factor and its derivative with respect to x = beta * aspect ratio. */
	private record TipRelief(double factor, double derivative) {
	}

	/**
	 * For a supersonic leading edge and noninteracting tip cones, the tip loses
	 * an effective area of c_tip^2 / (4 beta) (Evvard, NACA Report 951).
	 * Below that regime interpolate from the slender-wing limit F(x) ~ pi x / 8.
	 */
	private TipRelief calculateTipRelief(double x) {
		double x0 = tipReliefBridgeEnd;
		if (x >= x0) {
			double loss = 0.5 * tipLossRatio / x;
			return new TipRelief(1 - loss, loss / x);
		}

		// Endpoint slopes with respect to t = x / x0. The extra leading-edge
		// term vanishes for x0 = 1 and approximates the sonic delta-wing slope.
		double t = x / x0;
		double u = 1 - t;
		double loss = 0.5 * tipLossRatio / x0;
		double f = 1 - loss;
		double startSlope = Math.PI * x0 / 8;
		double endSlope = loss + (1 - 1 / x0) * f / 2;

		// Rational cubic Bezier with weights (1, w/3, w/3, 1). Increase w only
		// when needed to keep the control values 0, startSlope/w, f-endSlope/w, f
		// ordered. This prevents overshoot without changing either endpoint slope.
		double w = Math.max(3, (startSlope + endSlope) / f);
		double middle = w * f - endSlope;
		double denominator = 1 + (w - 3) * t * u;
		double factor = t * (startSlope * u * u + middle * t * u + f * t * t) / denominator;
		double dNumerator = startSlope * u * (u - 2 * t) + middle * t * (2 * u - t) + 3 * f * t * t;
		double dDenominator = (w - 3) * (u - t);
		return new TipRelief(factor, (dNumerator - factor * dDenominator) / (denominator * x0));
	}

	/**
	 * Build the complete NACA model only for the constant-radius trapezoidal
	 * geometries covered by Report 1307.  Other fin and parent shapes continue
	 * through the documented scalar fallback.
	 */
	private NACA1307FinBodyInterference createBodyFinInterferenceModel(FinSet finSet) {
		if (!(finSet instanceof TrapezoidFinSet trapezoidFinSet)
				|| !(finSet.getParent() instanceof BodyTube bodyTube)) {
			return null;
		}

		double finFront = finSet.getAxialFront();
		if (finFront < -MathUtil.EPSILON) {
			return null;
		}

		double bodyEnd = calculateCylindricalAfterbodyEnd(finSet, bodyTube);
		NACA1307FinBodyInterference model = new NACA1307FinBodyInterference(
				bodyRadius, span, trapezoidFinSet.getRootChord(), trapezoidFinSet.getTipChord(),
				trapezoidFinSet.getSweep(), ar, bodyEnd);
		return model.isApplicable() ? model : null;
	}

	/**
	 * Determine the constant-radius afterbody available to the NACA pressure
	 * integration.  Consecutive, flush body tubes in the same component assembly
	 * are physically one cylinder and therefore remain part of the afterbody.
	 *
	 * <p>The walk deliberately stops at stage/assembly boundaries and at every
	 * transition, gap, or radius change.  This avoids counting components whose
	 * active state may differ after staging and avoids extending the cylindrical
	 * theory over a boattail.</p>
	 */
	static double calculateCylindricalAfterbodyEnd(FinSet finSet, BodyTube bodyTube) {
		double finFront = finSet.getAxialOffset(AxialMethod.ABSOLUTE);
		double cylinderRadius = bodyTube.getAftRadius();
		double bodyEnd = bodyTube.getAxialOffset(AxialMethod.ABSOLUTE) + bodyTube.getLength();
		BodyTube currentTube = bodyTube;

		while (true) {
			SymmetricComponent candidate = currentTube.getNextSymmetricComponent();
			if (!(candidate instanceof BodyTube nextTube)
					|| nextTube.getParent() != bodyTube.getParent()) {
				break;
			}

			double nextStart = nextTube.getAxialOffset(AxialMethod.ABSOLUTE);
			if (!MathUtil.equals(bodyEnd, nextStart)
					|| !MathUtil.equals(nextTube.getForeRadius(), cylinderRadius)
					|| !MathUtil.equals(nextTube.getAftRadius(), cylinderRadius)) {
				break;
			}

			bodyEnd = nextStart + nextTube.getLength();
			currentTube = nextTube;
		}

		return bodyEnd - finFront;
	}

	/**
	 * Calculate the fallback combined fin-in-body and body-in-fin normal-force multiplier.
	 *
	 * <p>For slender configurations, equations 14 and 21 of NACA Report 1307
	 * combine to {@code (1 + tau)^2}.  This approximation is retained for fin
	 * planforms and parent-body geometries outside the complete NACA model's
	 * assumptions.  Its body contribution is blended out over the existing
	 * transonic CNa interval, while the classical fin term remains.</p>
	 *
	 * @param tau body radius divided by the fin semispan measured from the rocket axis
	 * @param mach flight Mach number
	 * @return total body-fin interference multiplier
	 * @see <a href="https://ntrs.nasa.gov/citations/19930091008">NACA Report 1307</a>
	 */
	static double calculateBodyFinInterferenceFactor(double tau, double mach) {
		double finInBodyFactor = 1 + tau;
		if (mach <= CNA_SUBSONIC) {
			return pow2(finInBodyFactor);
		}
		if (mach >= CNA_SUPERSONIC) {
			return finInBodyFactor;
		}

		double bodyInFinFactor = tau * finInBodyFactor;
		double bodyContributionWeight = (CNA_SUPERSONIC - mach) / (CNA_SUPERSONIC - CNA_SUBSONIC);
		return finInBodyFactor + bodyContributionWeight * bodyInFinFactor;
	}

	/**
	 * Fade linear NACA interference into the established post-stall fallback.
	 *
	 * <p>{@link FlightConditions#getAOA()} represents an unsigned angle in
	 * {@code [0, pi]} radians; the lateral airflow direction is stored separately
	 * in {@link FlightConditions#getTheta()}. The negative-angle check below is
	 * therefore a defensive input guard, not a restriction on signed incidence.
	 * Reverse flow corresponds to angles above {@code pi / 2} and is already
	 * excluded by the stall cutoff. Its leading and trailing edges and afterbody
	 * relationship are not represented by the forward model.</p>
	 *
	 * @param angleOfAttack unsigned angle of attack in radians
	 * @return NACA blend weight from zero (fallback only) to one (full NACA model),
	 *         or zero for invalid input
	 */
	static double calculateNacaApplicabilityWeight(double angleOfAttack) {
		if (!Double.isFinite(angleOfAttack) || angleOfAttack < 0.0
				|| angleOfAttack >= STALL_ANGLE) {
			return 0.0;
		}
		if (angleOfAttack <= NACA_LINEAR_ANGLE) {
			return 1.0;
		}

		double fraction = (angleOfAttack - NACA_LINEAR_ANGLE)
				/ (STALL_ANGLE - NACA_LINEAR_ANGLE);
		double smoothFraction = fraction * fraction * (3.0 - 2.0 * fraction);
		return 1.0 - smoothFraction;
	}
	
	protected double calculateFinCNa1(FlightConditions conditions) {
		double mach = conditions.getMach();
		double ref = conditions.getRefArea();
		double alpha = MathUtil.min(conditions.getAOA(),
				Math.PI - conditions.getAOA(), STALL_ANGLE);

		if (finArea < MathUtil.EPSILON || span < MathUtil.EPSILON || cosGamma < MathUtil.EPSILON) {
			return 0;
		}

		// Subsonic case
		if (mach <= CNA_SUBSONIC) {
			return 2 * Math.PI * pow2(span) / (1 + MathUtil.safeSqrt(1 + (1 - pow2(mach)) *
					pow2(pow2(span) / (finArea * cosGamma)))) / ref;
		}
		
		// The transonic interpolator needs the supersonic value and Mach derivative at 1.5.
		double m = Math.max(mach, CNA_SUPERSONIC);
		double beta = MathUtil.safeSqrt(m * m - 1);
		double k1 = 2.0 / beta;
		double k3 = calculateBusemannK3(m, beta);
		TipRelief relief = calculateTipRelief(beta * ar);
		double pressureSlope = 2 * (k1 + k3 * pow2(alpha));
		double superV = finArea / ref * pressureSlope * relief.factor();
		if (mach >= CNA_SUPERSONIC) {
			return superV;
		}

		double sq = MathUtil.safeSqrt(1 + (1 - pow2(CNA_SUBSONIC)) * pow2(span * span / (finArea * cosGamma)));
		double subV = 2 * Math.PI * pow2(span) / ref / (1 + sq);
		double subD = 2 * CNA_SUBSONIC * Math.PI * pow(span, 6) / (pow2(finArea * cosGamma) * ref *
				sq * pow2(1 + sq));

		double dk1 = -k1 * m / pow2(beta);
		double dk3 = calculateBusemannK3Derivative(m, beta, k3);
		double pressureDerivative = 2 * (dk1 + dk3 * pow2(alpha));
		double superD = finArea / ref * (pressureDerivative * relief.factor()
				+ pressureSlope * relief.derivative() * ar * m / beta);
		return cnaInterpolator.interpolate(mach, subV, superV, subD, superD, 0);
	}
	
	private double calculateDampingMoment(FlightConditions conditions) {
		double rollRate = conditions.getRollRate();
		double vel = conditions.getVelocity();

		if (Math.abs(rollRate) < 0.1 || vel < MathUtil.EPSILON)
			return 0;

		double mach = conditions.getMach();
		double absRate = Math.abs(rollRate);

		/*
		 * At low speeds and relatively large roll rates (i.e. near apogee) the
		 * fin tips rotate well above stall angle.  In this case sum the chords
		 * separately.
		 */
		if (absRate * (bodyRadius + span) / vel > 15 * Math.PI / 180) {
			double sum = 0;
			for (int i = 0; i < DIVISIONS; i++) {
				double dist = bodyRadius + span * i / DIVISIONS;
				double aoa = Math.min(absRate * dist / vel, 15 * Math.PI / 180);
				sum += chordLength[i] * dist * aoa;
			}
			sum = sum * (span / DIVISIONS) * 2 * Math.PI / conditions.getBeta() /
					(conditions.getRefArea() * conditions.getRefLength());

			return MathUtil.sign(rollRate) * sum;
		}

		if (mach <= CNA_SUBSONIC) {
			return 2 * Math.PI * rollRate * rollSum /
					(conditions.getRefArea() * conditions.getRefLength() *
							vel * conditions.getBeta());
		}
		if (mach >= CNA_SUPERSONIC) {
			double beta = MathUtil.safeSqrt(mach * mach - 1.0);
			double k1 = 2.0 / beta;
			double k3 = calculateBusemannK3(mach, beta);
			double tipRelief = calculateTipRelief(beta * ar).factor();
			
			double sum = 0;
			
			for (int i = 0; i < DIVISIONS; i++) {
				double y = i * span / (DIVISIONS - 1);
				double angle = rollRate * (bodyRadius + y) / vel;
				
				sum += (2.0 * k1 * angle + 2.0 * k3 * angle * angle * angle)
						* chordLength[i] * (bodyRadius + y);
			}
			
			return sum * tipRelief * span / (DIVISIONS - 1) /
					(conditions.getRefArea() * conditions.getRefLength());
		}
		
		// Transonic, do linear interpolation
		FlightConditions cond = conditions.clone();
		cond.setMach(CNA_SUBSONIC - 0.01);
		double subsonic = calculateDampingMoment(cond);
		cond.setMach(CNA_SUPERSONIC + 0.01);
		double supersonic = calculateDampingMoment(cond);
		
		return subsonic * (CNA_SUPERSONIC - mach) / (CNA_SUPERSONIC - CNA_SUBSONIC) +
				supersonic * (mach - CNA_SUBSONIC) / (CNA_SUPERSONIC - CNA_SUBSONIC);
	}
	
	/**
	 * Return the relative position of the CP along the mean aerodynamic chord.
	 * Below mach 0.5 it is at the quarter chord, above mach 2 calculated using an
	 * empirical formula, between these two using an interpolation polynomial.
	 *
	 * @param cond   Mach speed used
	 * @return		 CP position along the MAC
	 */
	protected double calculateCPPos(FlightConditions cond) {
		double m = cond.getMach();

		if (m <= 0.5) {
			// At subsonic speeds CP at quarter chord
			return SUBSONIC_CP_POS;
		}
		if (m >= 2) {
			// At supersonic speeds use empirical formula
			return supersonicCPPos(ar * cond.getBeta());
		}

		// Use the shared shape-preserving interpolation between the two regimes.
		return transonicCPPos(m, ar);
	}
	
	
	//	@SuppressWarnings("null")
	//	public static void main(String arg[]) {
	//		Rocket rocket = TestRocket.makeRocket();
	//		FinSet finset = null;
	//		
	//		Iterator<RocketComponent> iter = rocket.deepIterator();
	//		while (iter.hasNext()) {
	//			RocketComponent c = iter.next();
	//			if (c instanceof FinSet) {
	//				finset = (FinSet)c;
	//				break;
	//			}
	//		}
	//		
	//		((TrapezoidFinSet)finset).setHeight(0.10);
	//		((TrapezoidFinSet)finset).setRootChord(0.10);
	//		((TrapezoidFinSet)finset).setTipChord(0.10);
	//		((TrapezoidFinSet)finset).setSweep(0.0);
	//
	//		
	//		FinSetCalc calc = new FinSetCalc(finset);
	//		
	//		calc.calculateFinGeometry();
	//		FlightConditions cond = new FlightConditions(new Configuration(rocket));
	//		for (double m=0; m < 3; m+=0.05) {
	//			cond.setMach(m);
	//			cond.setAOA(0.0*Math.PI/180);
	//			double cna = calc.calculateFinCNa1(cond);
	//			System.out.printf("%5.2f "+cna+"\n", m);
	//		}
	//		
	//	}

	@Override
	public double calculateFrictionCD(FlightConditions conditions, double componentCf, WarningSet warnings) {
		// a fin with 0 area contributes no drag
		if (finArea < MathUtil.EPSILON || macLength < MathUtil.EPSILON) {
			return 0.0;
		}
		
		double cd = componentCf * (1 + 2 * thickness / macLength) * 2 * finArea / conditions.getRefArea();
		return cd;
	}
	
	@Override
	public double calculatePressureCD(FlightConditions conditions,
									  double stagnationCD, double baseCD, WarningSet warnings) {

		// a fin with 0 area contributes no drag
		if (finArea < MathUtil.EPSILON) {
			return 0.0;
		}

		double mach = conditions.getMach();
		double cd = 0;

		// Pressure fore-drag
		if (crossSection == FinSet.CrossSection.AIRFOIL ||
				crossSection == FinSet.CrossSection.ROUNDED) {

			// Round leading edge
			if (mach < 0.9) {
				cd = Math.pow(1 - pow2(mach), -0.417) - 1;
			} else if (mach < 1) {
				cd = 1 - 1.785 * (mach - 0.9);
			} else {
				cd = 1.214 - 0.502 / pow2(mach) + 0.1095 / pow2(pow2(mach));
			}

		} else if (crossSection == FinSet.CrossSection.SQUARE) {
			cd = stagnationCD;
		} else {
			throw new UnsupportedOperationException("Unsupported fin profile: " + crossSection);
		}

		// Slanted leading edge
		cd *= pow2(cosGammaLead);

		// Scale to correct reference area
		cd *= span * thickness / conditions.getRefArea();

		return cd;
	}

	@Override
	public double calculateComponentBaseCD(FlightConditions conditions,
										   double baseCD, WarningSet warnings) {
		// a fin with 0 area contributes no drag
		if (finArea < MathUtil.EPSILON) {
			return 0.0;
		}

		double cd = 0;

		// Trailing edge drag
		if (crossSection == FinSet.CrossSection.SQUARE) {
			cd = baseCD;
		} else if (crossSection == FinSet.CrossSection.ROUNDED) {
			cd = baseCD / 2;
		}
		// Airfoil assumed to have zero base drag

		// Scale to correct reference area
		cd *= span * thickness / conditions.getRefArea();

		return cd;
	}
	
	private void calculateInterferenceFinCount(FinSet component) {
		RocketComponent parent = component.getParent();
		if (parent == null) {
			throw new IllegalStateException("fin set without parent component");
		}
		
		double lead = component.toRelative(Coordinate.NUL, parent)[0].getX();
		double trail = component.toRelative(new Coordinate(component.getLength()),
				parent)[0].getX();
		
		/*
		 * The counting fails if the fin root chord is very small, in that case assume
		 * no other fin interference than this fin set.
		 */
		if (trail - lead < 0.007) {
			interferenceFinCount = finCount;
		} else {
			interferenceFinCount = 0;
			for (RocketComponent c : parent.getChildren()) {
				if (c instanceof FinSet) {
					double finLead = c.toRelative(Coordinate.NUL, parent)[0].getX();
					double finTrail = c.toRelative(new Coordinate(c.getLength()), parent)[0].getX();
					
					// Compute overlap of the fins
					
					if ((finLead < trail - 0.005) && (finTrail > lead + 0.005)) {
						interferenceFinCount += ((FinSet) c).getFinCount();
					}
				}
			}
		}
		if (interferenceFinCount < component.getFinCount()) {
			throw new BugException("Counted " + interferenceFinCount + " parallel fins, " +
					"when component itself has " + component.getFinCount() +
					", fin points=" + Arrays.toString(component.getFinPoints()));
		}
	}
	
}
