package info.openrocket.core.rocketcomponent;

import info.openrocket.core.document.OpenRocketDocumentFactory;
import info.openrocket.core.util.BaseTestCase;
import info.openrocket.core.util.MathUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class NoseConeTest extends BaseTestCase {
    private final double EPSILON = MathUtil.EPSILON * 1000;

    @Test
    public void testNormalNoseCone() {
        NoseCone noseCone = new NoseCone();

        // First set the parameters using the normal transition setters (i.e. using
        // AftRadius and AftShoulder instead of Base and Shoulder)
        noseCone.setShapeType(Transition.Shape.OGIVE);
        noseCone.setLength(0.06);
        noseCone.setAftRadius(0.1);
        noseCone.setAftShoulderLength(0.01);
        noseCone.setAftShoulderRadius(0.05);
        noseCone.setAftShoulderCapped(false);
        noseCone.setAftShoulderThickness(0.001);

        assertEquals(Transition.Shape.OGIVE, noseCone.getShapeType());
        assertEquals(0.06, noseCone.getLength(), EPSILON);
        assertEquals(0.1, noseCone.getAftRadius(), EPSILON);
        assertEquals(0.1, noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.1, noseCone.getAftRadius(), EPSILON);
        assertEquals(0.1, noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.01, noseCone.getAftShoulderLength(), EPSILON);
        assertEquals(0.01, noseCone.getShoulderLength(), EPSILON);
        assertEquals(0.05, noseCone.getAftShoulderRadius(), EPSILON);
        assertEquals(0.05, noseCone.getShoulderRadius(), EPSILON);
        assertFalse(noseCone.isAftShoulderCapped());
        assertFalse(noseCone.isShoulderCapped());
        assertEquals(0.001, noseCone.getAftShoulderThickness(), EPSILON);
        assertEquals(0.001, noseCone.getShoulderThickness(), EPSILON);
        assertFalse(noseCone.isAftRadiusAutomatic());

        assertEquals(0, noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getForeShoulderLength(), EPSILON);
        assertEquals(0, noseCone.getForeShoulderRadius(), EPSILON);
        assertEquals(0, noseCone.getForeShoulderThickness(), EPSILON);
        assertFalse(noseCone.isForeShoulderCapped());
        assertFalse(noseCone.isForeRadiusAutomatic());

        // Test setting the specific nose cone setters
        noseCone.setBaseRadius(0.2);
        noseCone.setShoulderLength(0.03);
        noseCone.setShoulderRadius(0.04);
        noseCone.setShoulderCapped(true);
        noseCone.setShoulderThickness(0.005);

        assertEquals(0.2, noseCone.getAftRadius(), EPSILON);
        assertEquals(0.2, noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.2, noseCone.getAftRadius(), EPSILON);
        assertEquals(0.2, noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.03, noseCone.getAftShoulderLength(), EPSILON);
        assertEquals(0.03, noseCone.getShoulderLength(), EPSILON);
        assertEquals(0.04, noseCone.getAftShoulderRadius(), EPSILON);
        assertEquals(0.04, noseCone.getShoulderRadius(), EPSILON);
        assertTrue(noseCone.isAftShoulderCapped());
        assertTrue(noseCone.isShoulderCapped());
        assertEquals(0.005, noseCone.getAftShoulderThickness(), EPSILON);
        assertEquals(0.005, noseCone.getShoulderThickness(), EPSILON);
        assertFalse(noseCone.isAftRadiusAutomatic());

        assertEquals(0, noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getForeShoulderLength(), EPSILON);
        assertEquals(0, noseCone.getForeShoulderRadius(), EPSILON);
        assertEquals(0, noseCone.getForeShoulderThickness(), EPSILON);
        assertFalse(noseCone.isForeShoulderCapped());
        assertFalse(noseCone.isForeRadiusAutomatic());
    }

    @Test
    public void testFlippedNoseCone() {
        NoseCone noseCone = new NoseCone();

        // First set the parameters using the normal transition setters (i.e. using
        // AftRadius and AftShoulder instead of Base and Shoulder)
        noseCone.setShapeType(Transition.Shape.OGIVE);
        noseCone.setLength(0.06);
        noseCone.setAftRadius(0.1);
        noseCone.setAftShoulderLength(0.01);
        noseCone.setAftShoulderRadius(0.05);
        noseCone.setAftShoulderCapped(false);
        noseCone.setAftShoulderThickness(0.001);
        noseCone.setFlipped(true);

        assertEquals(Transition.Shape.OGIVE, noseCone.getShapeType());
        assertEquals(0.06, noseCone.getLength(), EPSILON);
        assertEquals(0.1, noseCone.getForeRadius(), EPSILON);
        assertEquals(0.1, noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.1, noseCone.getForeRadius(), EPSILON);
        assertEquals(0.1, noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.01, noseCone.getForeShoulderLength(), EPSILON);
        assertEquals(0.01, noseCone.getShoulderLength(), EPSILON);
        assertEquals(0.05, noseCone.getForeShoulderRadius(), EPSILON);
        assertEquals(0.05, noseCone.getShoulderRadius(), EPSILON);
        assertFalse(noseCone.isForeShoulderCapped());
        assertFalse(noseCone.isShoulderCapped());
        assertEquals(0.001, noseCone.getForeShoulderThickness(), EPSILON);
        assertEquals(0.001, noseCone.getShoulderThickness(), EPSILON);
        assertFalse(noseCone.isForeRadiusAutomatic());

        assertEquals(0, noseCone.getAftRadius(), EPSILON);
        assertEquals(0, noseCone.getAftRadius(), EPSILON);
        assertEquals(0, noseCone.getAftShoulderLength(), EPSILON);
        assertEquals(0, noseCone.getAftShoulderRadius(), EPSILON);
        assertEquals(0, noseCone.getAftShoulderThickness(), EPSILON);
        assertFalse(noseCone.isAftShoulderCapped());
        assertFalse(noseCone.isAftRadiusAutomatic());

        // Test setting the specific nose cone setters
        noseCone.setBaseRadius(0.2);
        noseCone.setShoulderLength(0.03);
        noseCone.setShoulderRadius(0.04);
        noseCone.setShoulderCapped(true);
        noseCone.setShoulderThickness(0.005);

        assertEquals(0.2, noseCone.getForeRadius(), EPSILON);
        assertEquals(0.2, noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.2, noseCone.getForeRadius(), EPSILON);
        assertEquals(0.2, noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.03, noseCone.getForeShoulderLength(), EPSILON);
        assertEquals(0.03, noseCone.getShoulderLength(), EPSILON);
        assertEquals(0.04, noseCone.getForeShoulderRadius(), EPSILON);
        assertEquals(0.04, noseCone.getShoulderRadius(), EPSILON);
        assertTrue(noseCone.isForeShoulderCapped());
        assertTrue(noseCone.isShoulderCapped());
        assertEquals(0.005, noseCone.getForeShoulderThickness(), EPSILON);
        assertEquals(0.005, noseCone.getShoulderThickness(), EPSILON);
        assertFalse(noseCone.isForeRadiusAutomatic());

        assertEquals(0, noseCone.getAftRadius(), EPSILON);
        assertEquals(0, noseCone.getAftRadius(), EPSILON);
        assertEquals(0, noseCone.getAftShoulderLength(), EPSILON);
        assertEquals(0, noseCone.getAftShoulderRadius(), EPSILON);
        assertEquals(0, noseCone.getAftShoulderThickness(), EPSILON);
        assertFalse(noseCone.isAftShoulderCapped());
        assertFalse(noseCone.isAftRadiusAutomatic());

        // Flip back to normal
        noseCone.setFlipped(false);

        assertEquals(0.2, noseCone.getAftRadius(), EPSILON);
        assertEquals(0.2, noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.2, noseCone.getAftRadius(), EPSILON);
        assertEquals(0.2, noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.03, noseCone.getAftShoulderLength(), EPSILON);
        assertEquals(0.03, noseCone.getShoulderLength(), EPSILON);
        assertEquals(0.04, noseCone.getAftShoulderRadius(), EPSILON);
        assertEquals(0.04, noseCone.getShoulderRadius(), EPSILON);
        assertTrue(noseCone.isAftShoulderCapped());
        assertTrue(noseCone.isShoulderCapped());
        assertEquals(0.005, noseCone.getAftShoulderThickness(), EPSILON);
        assertEquals(0.005, noseCone.getShoulderThickness(), EPSILON);
        assertFalse(noseCone.isAftRadiusAutomatic());

        assertEquals(0, noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getForeShoulderLength(), EPSILON);
        assertEquals(0, noseCone.getForeShoulderRadius(), EPSILON);
        assertEquals(0, noseCone.getForeShoulderThickness(), EPSILON);
        assertFalse(noseCone.isForeShoulderCapped());
        assertFalse(noseCone.isForeRadiusAutomatic());
    }

    @Test
    public void testNormalNoseConeRadiusAutomatic() {
        Rocket rocket = OpenRocketDocumentFactory.createNewRocket().getRocket();
        AxialStage stage = rocket.getStage(0);

        NoseCone noseCone = new NoseCone(Transition.Shape.CONICAL, 0.06, 0.01);
        BodyTube tube1 = new BodyTube(0.06, 0.023);
        tube1.setOuterRadiusAutomatic(false);
        BodyTube tube2 = new BodyTube(0.06, 0.03);
        tube2.setOuterRadiusAutomatic(false);

        // Test no previous or next component
        stage.addChild(noseCone);

        assertFalse(noseCone.usesPreviousCompAutomatic());
        assertFalse(noseCone.usesNextCompAutomatic());
        assertSame(stage, noseCone.getPreviousComponent());
        assertNull(noseCone.getPreviousSymmetricComponent());
        assertNull(noseCone.getNextComponent());
        assertNull(noseCone.getNextSymmetricComponent());
        assertFalse(noseCone.isAftRadiusAutomatic());
        assertFalse(noseCone.isBaseRadiusAutomatic());
        assertFalse(noseCone.isForeRadiusAutomatic());
        assertEquals(noseCone.getAftRadius(), noseCone.getAftRadius(), EPSILON);
        assertEquals(noseCone.getBaseRadius(), noseCone.getBaseRadius(), EPSILON);
        assertEquals(noseCone.getForeRadius(), noseCone.getForeRadius(), EPSILON);
        assertEquals(0.01, noseCone.getAftRadius(), EPSILON);
        assertEquals(0, noseCone.getForeRadius(), EPSILON);

        noseCone.setAftRadiusAutomatic(true, true);
        assertFalse(noseCone.isAftRadiusAutomatic());
        assertFalse(noseCone.isBaseRadiusAutomatic());
        noseCone.setForeRadiusAutomatic(true, true);
        assertFalse(noseCone.isForeRadiusAutomatic());
        assertFalse(noseCone.isBaseRadiusAutomatic());

        // Test with next component
        stage.addChild(tube1);

        assertFalse(noseCone.usesPreviousCompAutomatic());
        assertFalse(noseCone.usesNextCompAutomatic());
        assertSame(stage, noseCone.getPreviousComponent());
        assertNull(noseCone.getPreviousSymmetricComponent());
        assertSame(tube1, noseCone.getNextComponent());
        assertSame(tube1, noseCone.getNextSymmetricComponent());
        assertFalse(noseCone.isAftRadiusAutomatic());
        assertFalse(noseCone.isBaseRadiusAutomatic());
        assertFalse(noseCone.isForeRadiusAutomatic());
        assertEquals(noseCone.getAftRadius(), noseCone.getAftRadius(), EPSILON);
        assertEquals(noseCone.getBaseRadius(), noseCone.getBaseRadius(), EPSILON);
        assertEquals(noseCone.getForeRadius(), noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getForeRadius(), EPSILON);

        noseCone.setAftRadiusAutomatic(true, true);
        assertFalse(noseCone.usesPreviousCompAutomatic());
        assertTrue(noseCone.usesNextCompAutomatic());
        assertSame(stage, noseCone.getPreviousComponent());
        assertNull(noseCone.getPreviousSymmetricComponent());
        assertSame(tube1, noseCone.getNextComponent());
        assertSame(tube1, noseCone.getNextSymmetricComponent());
        assertTrue(noseCone.isAftRadiusAutomatic());
        assertTrue(noseCone.isBaseRadiusAutomatic());
        assertFalse(noseCone.isForeRadiusAutomatic());
        assertEquals(tube1.getForeRadius(), noseCone.getAftRadius(), EPSILON);
        assertEquals(0.023, noseCone.getAftRadius(), EPSILON);
        assertEquals(tube1.getForeRadius(), noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.023, noseCone.getBaseRadius(), EPSILON);
        assertEquals(noseCone.getForeRadius(), noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getForeRadius(), EPSILON);

        noseCone.setAftRadiusAutomatic(false, true);
        assertEquals(noseCone.getAftRadius(), noseCone.getAftRadius(), EPSILON);
        assertEquals(noseCone.getBaseRadius(), noseCone.getBaseRadius(), EPSILON);
        assertEquals(noseCone.getForeRadius(), noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getForeRadius(), EPSILON);

        noseCone.setBaseRadiusAutomatic(true);
        assertEquals(0.023, noseCone.getAftRadius(), EPSILON);
        assertEquals(tube1.getForeRadius(), noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.023, noseCone.getBaseRadius(), EPSILON);
        assertEquals(noseCone.getForeRadius(), noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getForeRadius(), EPSILON);

        noseCone.setForeRadiusAutomatic(true, true);
        assertFalse(noseCone.isForeRadiusAutomatic());
        assertTrue(noseCone.isBaseRadiusAutomatic());

        // Test with previous component
        stage.addChild(tube2, 0);

        assertFalse(noseCone.usesPreviousCompAutomatic());
        assertTrue(noseCone.usesNextCompAutomatic());
        assertSame(tube2, noseCone.getPreviousComponent());
        assertSame(tube2, noseCone.getPreviousSymmetricComponent());
        assertSame(tube1, noseCone.getNextComponent());
        assertSame(tube1, noseCone.getNextSymmetricComponent());
        assertTrue(noseCone.isAftRadiusAutomatic());
        assertTrue(noseCone.isBaseRadiusAutomatic());
        assertFalse(noseCone.isForeRadiusAutomatic());
        assertEquals(tube1.getForeRadius(), noseCone.getAftRadius(), EPSILON);
        assertEquals(0.023, noseCone.getAftRadius(), EPSILON);
        assertEquals(tube1.getForeRadius(), noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.023, noseCone.getBaseRadius(), EPSILON);
        assertEquals(noseCone.getForeRadius(), noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getForeRadius(), EPSILON);

        // Do a flip
        noseCone.setFlipped(true);
        assertTrue(noseCone.isForeRadiusAutomatic());
        assertTrue(noseCone.isBaseRadiusAutomatic());
        assertFalse(noseCone.isAftRadiusAutomatic());
    }

    @Test
    public void testFlippedNoseConeRadiusAutomatic() {
        Rocket rocket = OpenRocketDocumentFactory.createNewRocket().getRocket();
        AxialStage stage = rocket.getStage(0);

        NoseCone noseCone = new NoseCone(Transition.Shape.CONICAL, 0.06, 0.01);
        noseCone.setFlipped(true);
        BodyTube tube1 = new BodyTube(0.06, 0.02);
        tube1.setOuterRadiusAutomatic(false);
        BodyTube tube2 = new BodyTube(0.06, 0.03);
        tube2.setOuterRadiusAutomatic(false);

        // Test no previous or next component
        stage.addChild(noseCone);

        assertFalse(noseCone.usesPreviousCompAutomatic());
        assertFalse(noseCone.usesNextCompAutomatic());
        assertSame(stage, noseCone.getPreviousComponent());
        assertNull(noseCone.getPreviousSymmetricComponent());
        assertNull(noseCone.getNextComponent());
        assertNull(noseCone.getNextSymmetricComponent());
        assertFalse(noseCone.isAftRadiusAutomatic());
        assertFalse(noseCone.isBaseRadiusAutomatic());
        assertFalse(noseCone.isForeRadiusAutomatic());
        assertEquals(noseCone.getAftRadius(), noseCone.getAftRadius(), EPSILON);
        assertEquals(noseCone.getBaseRadius(), noseCone.getBaseRadius(), EPSILON);
        assertEquals(noseCone.getForeRadius(), noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getAftRadius(), EPSILON);
        assertEquals(0.01, noseCone.getForeRadius(), EPSILON);

        noseCone.setAftRadiusAutomatic(true, true);
        assertFalse(noseCone.isAftRadiusAutomatic());
        assertFalse(noseCone.isBaseRadiusAutomatic());
        noseCone.setForeRadiusAutomatic(true, true);
        assertFalse(noseCone.isForeRadiusAutomatic());
        assertFalse(noseCone.isBaseRadiusAutomatic());

        // Test with previous component
        stage.addChild(tube1, 0);

        assertFalse(noseCone.usesPreviousCompAutomatic());
        assertFalse(noseCone.usesNextCompAutomatic());
        assertSame(tube1, noseCone.getPreviousComponent());
        assertSame(tube1, noseCone.getPreviousSymmetricComponent());
        assertNull(noseCone.getNextComponent());
        assertNull(noseCone.getNextSymmetricComponent());
        assertFalse(noseCone.isAftRadiusAutomatic());
        assertFalse(noseCone.isBaseRadiusAutomatic());
        assertFalse(noseCone.isForeRadiusAutomatic());
        assertEquals(noseCone.getAftRadius(), noseCone.getAftRadius(), EPSILON);
        assertEquals(noseCone.getBaseRadius(), noseCone.getBaseRadius(), EPSILON);
        assertEquals(noseCone.getForeRadius(), noseCone.getForeRadius(), EPSILON);
        assertEquals(0, noseCone.getAftRadius(), EPSILON);

        noseCone.setBaseRadiusAutomatic(true);
        assertTrue(noseCone.usesPreviousCompAutomatic());
        assertFalse(noseCone.usesNextCompAutomatic());
        assertSame(tube1, noseCone.getPreviousComponent());
        assertSame(tube1, noseCone.getPreviousSymmetricComponent());
        assertNull(noseCone.getNextComponent());
        assertNull(noseCone.getNextSymmetricComponent());
        assertFalse(noseCone.isAftRadiusAutomatic());
        assertTrue(noseCone.isBaseRadiusAutomatic());
        assertTrue(noseCone.isForeRadiusAutomatic());
        assertEquals(tube1.getAftRadius(), noseCone.getForeRadius(), EPSILON);
        assertEquals(0.02, noseCone.getForeRadius(), EPSILON);
        assertEquals(tube1.getAftRadius(), noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.02, noseCone.getBaseRadius(), EPSILON);
        assertEquals(noseCone.getAftRadius(), noseCone.getAftRadius(), EPSILON);
        assertEquals(0, noseCone.getAftRadius(), EPSILON);

        noseCone.setForeRadiusAutomatic(false, true);
        assertEquals(noseCone.getAftRadius(), noseCone.getAftRadius(), EPSILON);
        assertEquals(noseCone.getBaseRadius(), noseCone.getBaseRadius(), EPSILON);
        assertEquals(noseCone.getForeRadius(), noseCone.getForeRadius(), EPSILON);
        assertEquals(0.02, noseCone.getForeRadius(), EPSILON);

        noseCone.setBaseRadiusAutomatic(true);
        assertEquals(tube1.getAftRadius(), noseCone.getForeRadius(), EPSILON);
        assertEquals(0.02, noseCone.getForeRadius(), EPSILON);
        assertEquals(tube1.getAftRadius(), noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.02, noseCone.getBaseRadius(), EPSILON);
        assertEquals(noseCone.getAftRadius(), noseCone.getAftRadius(), EPSILON);
        assertEquals(0, noseCone.getAftRadius(), EPSILON);

        assertTrue(noseCone.isForeRadiusAutomatic());
        assertTrue(noseCone.isBaseRadiusAutomatic());
        assertFalse(noseCone.isAftRadiusAutomatic());

        // Test with next component
        stage.addChild(tube2);

        assertTrue(noseCone.usesPreviousCompAutomatic());
        assertFalse(noseCone.usesNextCompAutomatic());
        assertSame(tube1, noseCone.getPreviousComponent());
        assertSame(tube1, noseCone.getPreviousSymmetricComponent());
        assertSame(tube2, noseCone.getNextComponent());
        assertSame(tube2, noseCone.getNextSymmetricComponent());
        assertFalse(noseCone.isAftRadiusAutomatic());
        assertTrue(noseCone.isBaseRadiusAutomatic());
        assertTrue(noseCone.isForeRadiusAutomatic());
        assertEquals(tube1.getAftRadius(), noseCone.getForeRadius(), EPSILON);
        assertEquals(0.02, noseCone.getForeRadius(), EPSILON);
        assertEquals(tube1.getForeRadius(), noseCone.getBaseRadius(), EPSILON);
        assertEquals(0.02, noseCone.getBaseRadius(), EPSILON);
        assertEquals(noseCone.getAftRadius(), noseCone.getAftRadius(), EPSILON);
        assertEquals(0, noseCone.getAftRadius(), EPSILON);
    }

    /**
     * Shoulder radius clamping must be tested at and on both sides of the base
     * radius boundary, in both normal and flipped orientations.
     */
    @Test
    public void testShoulderRadiusClampingNormalAndFlipped() {
        final NoseCone noseCone = new NoseCone(Transition.Shape.CONICAL, 0.06, 0.10);

        noseCone.setShoulderThickness(0.002);
        noseCone.setShoulderRadius(0.09);
        assertEquals(0.09, noseCone.getShoulderRadius(), EPSILON,
                "A shoulder radius below the base radius should remain unchanged");

        noseCone.setShoulderRadius(0.10);
        assertEquals(0.10, noseCone.getShoulderRadius(), EPSILON,
                "A shoulder radius exactly at the base radius should be allowed");

        noseCone.setShoulderRadius(0.20);
        assertEquals(0.10, noseCone.getShoulderRadius(), EPSILON,
                "A shoulder radius above the base radius should clamp to the base radius");

        noseCone.setFlipped(true);
        noseCone.setShoulderThickness(0.002);
        noseCone.setShoulderRadius(0.09);
        assertEquals(0.09, noseCone.getShoulderRadius(), EPSILON,
                "A flipped shoulder radius below the base radius should remain unchanged");

        noseCone.setShoulderRadius(0.10);
        assertEquals(0.10, noseCone.getShoulderRadius(), EPSILON,
                "A flipped shoulder radius exactly at the base radius should be allowed");

        noseCone.setShoulderRadius(0.20);
        assertEquals(0.10, noseCone.getShoulderRadius(), EPSILON,
                "A flipped shoulder radius above the base radius should clamp to the base radius");
    }
}
