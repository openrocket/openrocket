package info.openrocket.swing.gui.figure3d.scene.controllers;

import info.openrocket.core.rocketcomponent.BodyTube;
import info.openrocket.core.rocketcomponent.NoseCone;
import info.openrocket.core.rocketcomponent.Rocket;
import info.openrocket.swing.gui.figure3d.math.Raycaster;
import info.openrocket.swing.gui.figure3d.input.InputState;
import info.openrocket.swing.gui.figure3d.scene.graph.Camera;
import info.openrocket.swing.gui.figure3d.scene.graph.Scene;
import info.openrocket.swing.gui.figure3d.scene.graph.SceneObject;
import info.openrocket.swing.gui.figure3d.scene.properties.RenderingConfiguration;
import info.openrocket.swing.gui.figure3d.scene.properties.ViewportDimensions;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import javax.swing.JPanel;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DefaultSceneInputProcessorTest {

    @Test
    void rotatingRocketDoesNotTriggerRefit() {
        TestContext context = createProcessor();

        context.processor.getInputState().addDrag(12.0f, 6.0f, InputState.DragMode.ORBIT, true);
        context.processor.processInput();

        verify(context.cameraControls, never()).focusOnRocket();
    }

    @Test
    void queuedGesturesRetainTheirModesAndBoundariesUntilTheNextFrame() {
        TestContext context = createProcessor();
        InputState state = context.processor.getInputState();
        state.addDrag(2, 4, InputState.DragMode.PAN, true);
        state.addDrag(3, 5, InputState.DragMode.PAN, false);
        state.addDrag(9, 8, InputState.DragMode.PAN, true);
        state.addDrag(12, 6, InputState.DragMode.ORBIT, true);
        state.addDrag(6, 2, InputState.DragMode.PAN, true);

        context.processor.processInput();

        InOrder order = inOrder(context.cameraControls);
        order.verify(context.cameraControls).handlePan(5, 9, 0, 0);
        order.verify(context.cameraControls).handlePan(9, 8, 0, 0);
        order.verify(context.cameraControls).handlePan(6, 2, 0, 0);
    }

    @Test
    void zeroNetDeltaOrbitStartStillCapturesRocketPivot() {
        TestContext context = createProcessor();
        InputState state = context.processor.getInputState();
        state.addDrag(4, 0, InputState.DragMode.ORBIT, true);
        state.addDrag(-4, 0, InputState.DragMode.ORBIT, false);

        context.processor.processInput();

        verify(context.scene).updateRocketPivotFromCamera();
    }

    @Test
    void queuedClicksProcessInOrderWithTheirOwnPointsModifiersAndEvents() {
        RenderingConfiguration renderingConfiguration = new RenderingConfiguration();
        Camera camera = Camera.builder()
                .withAspectRatio(1.0f)
                .withFixedCenterOfInterest(false)
                .build();
        Scene scene = new Scene(mock(Rocket.class), camera, renderingConfiguration);
        SceneObject bodyObject = mock(SceneObject.class);
        when(bodyObject.getRocketComponent()).thenReturn(mock(BodyTube.class));
        SceneObject noseObject = mock(SceneObject.class);
        when(noseObject.getRocketComponent()).thenReturn(mock(NoseCone.class));
        scene.addObject(bodyObject);
        scene.addObject(noseObject);

        CameraControls cameraControls = mock(CameraControls.class);
        when(cameraControls.getCamera()).thenReturn(camera);

        InputState inputState = new InputState();
        Raycaster raycaster = mock(Raycaster.class);
        DefaultSceneInputProcessor processor =
                new DefaultSceneInputProcessor(inputState, raycaster, scene, cameraControls, renderingConfiguration);
        ViewportDimensions viewport = new ViewportDimensions(400, 300, 800, 600);
        processor.updateDimensions(viewport);

        List<Float> raycastXs = new ArrayList<>();
        org.mockito.Mockito.doAnswer(invocation -> {
            raycastXs.add(invocation.getArgument(0, Float.class));
            return null;
        }).when(raycaster).update(
                org.mockito.ArgumentMatchers.anyFloat(),
                org.mockito.ArgumentMatchers.anyFloat(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(Camera.class));

        when(raycaster.getIntersectedObject(anyList()))
                .thenReturn(null, bodyObject, noseObject);

        JPanel source = new JPanel();
        MouseEvent noOpShiftClick = new MouseEvent(source, MouseEvent.MOUSE_RELEASED, 1L,
                InputEvent.SHIFT_DOWN_MASK, 10, 20, 1, false, MouseEvent.BUTTON1);
        MouseEvent firstSelectClick = new MouseEvent(source, MouseEvent.MOUSE_RELEASED, 2L,
                0, 100, 120, 1, false, MouseEvent.BUTTON1);
        MouseEvent secondMultiSelectClick = new MouseEvent(source, MouseEvent.MOUSE_RELEASED, 3L,
                InputEvent.SHIFT_DOWN_MASK, 220, 120, 1, false, MouseEvent.BUTTON1);

        Point mutablePoint = new Point(10, 20);
        inputState.addClick(mutablePoint, true, noOpShiftClick);
        mutablePoint.setLocation(100, 120);
        inputState.addClick(mutablePoint, false, firstSelectClick);
        mutablePoint.setLocation(220, 120);
        inputState.addClick(mutablePoint, true, secondMultiSelectClick);

        List<MouseEvent> observedEvents = new ArrayList<>();
        List<List<SceneObject>> observedSelections = new ArrayList<>();
        scene.addSelectionListener(selection -> {
            observedEvents.add(inputState.consumeActiveClickEvent());
            observedSelections.add(List.copyOf(selection));
        });

        processor.processInput();

        assertEquals(List.of(20.0f, 200.0f, 440.0f), raycastXs);
        assertEquals(List.of(firstSelectClick, secondMultiSelectClick), observedEvents);
        assertEquals(List.of(List.of(bodyObject), List.of(bodyObject, noseObject)), observedSelections);
        assertNull(inputState.consumeActiveClickEvent());
    }

    private TestContext createProcessor() {
        RenderingConfiguration renderingConfiguration = new RenderingConfiguration();
        renderingConfiguration.getVisualEffects().setRotateRocketOnDrag(true);

        Camera camera = Camera.builder()
                .withAspectRatio(1.0f)
                .withFixedCenterOfInterest(false)
                .build();
        Scene scene = spy(new Scene(mock(Rocket.class), camera, renderingConfiguration));

        CameraControls cameraControls = mock(CameraControls.class);
        when(cameraControls.getCamera()).thenReturn(camera);

        InputState inputState = new InputState();
        Raycaster raycaster = mock(Raycaster.class);
        DefaultSceneInputProcessor processor =
                new DefaultSceneInputProcessor(inputState, raycaster, scene, cameraControls, renderingConfiguration);
        return new TestContext(processor, cameraControls, scene);
    }

    private record TestContext(DefaultSceneInputProcessor processor, CameraControls cameraControls, Scene scene) {
    }
}
