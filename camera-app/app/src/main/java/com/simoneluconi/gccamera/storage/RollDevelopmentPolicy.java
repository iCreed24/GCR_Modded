package com.simoneluconi.gccamera.storage;

/** Only evaluated between frames, never while publishing or committing a JPEG. */
public final class RollDevelopmentPolicy {
    private RollDevelopmentPolicy() {}
    public enum Stop { NONE, USER, LOW_BATTERY, THERMAL }
    public static Stop stop(boolean requested, int batteryPercent, int thermalStatus) {
        if (requested) return Stop.USER;
        // Unknown/unsupported measurements do not invent a low battery or thermal fault.
        if (batteryPercent >= 0 && batteryPercent <= 10) return Stop.LOW_BATTERY;
        // Android THERMAL_STATUS_SEVERE or worse.
        if (thermalStatus >= 3) return Stop.THERMAL;
        return Stop.NONE;
    }
}
