package info.openrocket.core.rocketcomponent;

import info.openrocket.core.util.BaseTestCase;
import info.openrocket.core.util.MathUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assertions;

public class MassObjectTest extends BaseTestCase {
        private static final double TUBE_LENGTH = 0.4;
        private static final double TUBE_OUTER_RADIUS = 0.05;
        private static final double TUBE_THICKNESS = 0.002;
        private static final double TUBE_INNER_RADIUS = TUBE_OUTER_RADIUS - TUBE_THICKNESS;
        private static final double MANUAL_RADIUS = 0.025;
        private static final double MANUAL_LENGTH = 0.06;

        @Test
        public void testAutoRadius() {
                MassObject sc = new ShockCord();
                MassObject mc = new MassComponent();
                MassObject pc = new Parachute();
                MassObject st = new Streamer();
                MassObject[] massObjects = { sc, mc, pc, st };

                for (MassObject mo : massObjects) {
                        // Test no auto
                        mo.setRadiusAutomatic(false);
                        mo.setRadius(0.1);
                        mo.setLength(0.1);
                        Assertions.assertEquals(0.1, mo.getRadius(), MathUtil.EPSILON,
                                String.format(" No auto %s incorrect radius", mo.getClass().getName()));
                        Assertions.assertEquals(0.1, mo.getLength(), MathUtil.EPSILON,
                                String.format(" No auto %s incorrect length", mo.getClass().getName()));
                        Assertions.assertEquals(0.05, mo.getComponentCG().getX(), MathUtil.EPSILON,
                                String.format(" No auto %s incorrect CG", mo.getClass().getName()));

                        mo.setLength(0.1);
                        Assertions.assertEquals(0.1, mo.getLength(), MathUtil.EPSILON,
                                String.format(" No auto 2 %s incorrect length", mo.getClass().getName()));
                        Assertions.assertEquals(0.05, mo.getComponentCG().getX(), MathUtil.EPSILON,
                                String.format(" No auto %s incorrect CG", mo.getClass().getName()));

                        // Test auto
                        BodyTube parent = new BodyTube();
                        parent.setOuterRadius(0.05);
                        parent.setInnerRadius(0.05);
                        parent.addChild(mo);
                        mo.setRadiusAutomatic(true);
                        Assertions.assertEquals(0.05, mo.getRadius(), MathUtil.EPSILON,
                                String.format(" Auto 1 %s incorrect radius", mo.getClass().getName()));
                        Assertions.assertEquals(0.4, mo.getLength(), MathUtil.EPSILON,
                                String.format(" Auto 1 %s incorrect length", mo.getClass().getName()));
                        Assertions.assertEquals(0.2, mo.getComponentCG().getX(), MathUtil.EPSILON,
                                String.format(" Auto 1 %s incorrect CG", mo.getClass().getName()));

                        parent.setOuterRadius(0.1);
                        parent.setInnerRadius(0.1);
                        Assertions.assertEquals(0.1, mo.getRadius(), MathUtil.EPSILON,
                                String.format(" Auto 2 %s incorrect radius", mo.getClass().getName()));
                        Assertions.assertEquals(0.1, mo.getLength(), MathUtil.EPSILON,
                                String.format(" Auto 2 %s incorrect length", mo.getClass().getName()));
                        Assertions.assertEquals(0.05, mo.getComponentCG().getX(), MathUtil.EPSILON,
                                String.format(" Auto 2 %s incorrect CG", mo.getClass().getName()));

                        parent.setOuterRadius(0.075);
                        parent.setInnerRadius(0.075);
                        mo.setLength(0.075);
                        Assertions.assertEquals(0.075, mo.getRadius(), MathUtil.EPSILON,
                                String.format(" Auto 3 %s incorrect radius", mo.getClass().getName()));
                        Assertions.assertEquals(0.075, mo.getLength(), MathUtil.EPSILON,
                                String.format(" Auto 3 %s incorrect length", mo.getClass().getName()));
                        Assertions.assertEquals(0.0375, mo.getComponentCG().getX(), MathUtil.EPSILON,
                                String.format(" Auto 3 %s incorrect CG", mo.getClass().getName()));

                        mo.setLength(0.05);
                        Assertions.assertEquals(0.075, mo.getRadius(), MathUtil.EPSILON,
                                String.format(" Auto 4 %s incorrect radius", mo.getClass().getName()));
                        Assertions.assertEquals(0.05, mo.getLength(), 0.001,
                                String.format(" Auto 4 %s incorrect length", mo.getClass().getName()));
                        Assertions.assertEquals(0.025, mo.getComponentCG().getX(), MathUtil.EPSILON,
                                String.format(" Auto 4 %s incorrect CG", mo.getClass().getName()));
                }
        }

        /**
         * Regression test for #3399: with an automatic radius, the length must not depend on whether the
         * radius was read first.
         */
        @Test
        public void testAutoRadiusLengthIndependentOfGetterOrder() {
                MassObject[] massObjects = { new ShockCord(), new MassComponent(), new Parachute(), new Streamer() };

                for (MassObject mo : massObjects) {
                        BodyTube parent = new BodyTube(TUBE_LENGTH, TUBE_OUTER_RADIUS, TUBE_THICKNESS);
                        parent.addChild(mo);
                        mo.setRadiusAutomatic(false);
                        mo.setRadius(MANUAL_RADIUS);
                        mo.setLength(MANUAL_LENGTH);
                        mo.setRadiusAutomatic(true);

                        // Same volume at the automatic radius, the body tube's inner radius
                        double expectedLength = MANUAL_LENGTH * Math.pow(MANUAL_RADIUS / TUBE_INNER_RADIUS, 2);

                        double lengthFirst = mo.getLength();
                        double radius = mo.getRadius();
                        double lengthAfter = mo.getLength();

                        String name = mo.getClass().getSimpleName();
                        Assertions.assertEquals(TUBE_INNER_RADIUS, radius, MathUtil.EPSILON, name + " radius");
                        Assertions.assertEquals(expectedLength, lengthFirst, MathUtil.EPSILON,
                                name + " length read before the radius");
                        Assertions.assertEquals(expectedLength, lengthAfter, MathUtil.EPSILON,
                                name + " length read after the radius");
                }
        }
}
