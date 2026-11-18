package com.farlands.g1.client;

/**
 * Shared state for the C demo: camera-only far view.
 *
 * <p>The player stays at spawn (so no movement packets / chunk tracking), while
 * {@code CameraDemoMixin} moves the render camera to the wide chunk so the gizmo
 * geometry can be inspected without stalling the integrated server.</p>
 */
public final class ClientDemoState {

    private static volatile boolean active;
    private static volatile double x;
    private static volatile double y;
    private static volatile double z;

    private ClientDemoState() {
    }

    public static void set(double px, double py, double pz) {
        x = px;
        y = py;
        z = pz;
        active = true;
    }

    public static boolean active() {
        return active;
    }

    public static double x() {
        return x;
    }

    public static double y() {
        return y;
    }

    public static double z() {
        return z;
    }

    public static void clear() {
        active = false;
    }
}
