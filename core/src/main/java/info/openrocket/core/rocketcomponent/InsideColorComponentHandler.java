package info.openrocket.core.rocketcomponent;

import info.openrocket.core.appearance.Appearance;

/**
 * This component handles the necessary functionalities of an
 * InsideColorComponent.
 *
 * @author Sibo Van Gool <sibo.vangool@hotmail.com>
 */
public class InsideColorComponentHandler {
    private final RocketComponent component;
    private Appearance insideAppearance = null;
    private boolean separateInsideOutside = false; // Flag for separate inside and outside appearance
    private boolean edgesSameAsInside = false; // Flag for setting the edge appearance to the inside (true) or outside
                                               // (false) appearance

    public InsideColorComponentHandler(RocketComponent component) {
        this.component = component;
    }

    /**
     * Get the realistic inside appearance of this component.
     * <code>null</code> = use the default for this material
     *
     * @return The component's realistic inner appearance, or <code>null</code>
     */
    public Appearance getInsideAppearance() {
        return this.insideAppearance;
    }

    /**
     * Set the realistic inside appearance of this component.
     * Use <code>null</code> for default.
     *
     * @param appearance the inner appearance to be set
     */
    public void setInsideAppearance(Appearance appearance) {
        for (RocketComponent listener : component.configListeners) {
            if (listener instanceof InsideColorComponent) {
                ((InsideColorComponent) listener).getInsideColorComponentHandler().setInsideAppearance(appearance);
            }
        }

        component.detachDecalListeners();
        this.insideAppearance = appearance;
        component.attachDecalListeners();
        component.fireComponentChangeEvent(ComponentChangeEvent.NONFUNCTIONAL_CHANGE);
    }

    /**
     * Checks whether the component uses for the edges the same appearance as the
     * inside (return true) or as the
     * outside (return false)
     *
     * @return true if edges should use the same appearance as the inside,
     *         false if edges should use the same appearance as the outside
     */
    public boolean isEdgesSameAsInside() {
        return this.edgesSameAsInside;
    }

    /**
     * Sets the new state for edgesUseInsideAppearance to newState
     *
     * @param newState new edgesUseInsideAppearance value
     */
    public void setEdgesSameAsInside(boolean newState) {
        boolean changed = this.edgesSameAsInside != newState;
        for (RocketComponent listener : component.configListeners) {
            if (listener instanceof InsideColorComponent) {
                ((InsideColorComponent) listener).getInsideColorComponentHandler().setEdgesSameAsInside(newState);
            }
        }
        if (!changed) {
            return;
        }

        this.edgesSameAsInside = newState;
        component.fireComponentChangeEvent(ComponentChangeEvent.GRAPHIC_CHANGE);
    }

    /**
     * Checks whether the component should use a separate appearance for the inside
     * and outside.
     *
     * @return true if a separate inside and outside appearance should be used,
     *         false if the inside should have the outside appearance
     */
    public boolean isSeparateInsideOutside() {
        return this.separateInsideOutside;
    }

    /**
     * Sets the new state for separateInsideOutside to newState
     *
     * @param newState new separateInsideOutside value
     */
    public void setSeparateInsideOutside(boolean newState) {
        boolean changed = this.separateInsideOutside != newState;
        for (RocketComponent listener : component.configListeners) {
            if (listener instanceof InsideColorComponent) {
                ((InsideColorComponent) listener).getInsideColorComponentHandler().setSeparateInsideOutside(newState);
            }
        }
        if (!changed) {
            return;
        }

        this.separateInsideOutside = newState;
        component.fireComponentChangeEvent(ComponentChangeEvent.GRAPHIC_CHANGE);
    }

    public void copyFrom(InsideColorComponentHandler src) {
        this.insideAppearance = src.insideAppearance;
        this.separateInsideOutside = src.separateInsideOutside;
        this.edgesSameAsInside = src.edgesSameAsInside;
    }
}
