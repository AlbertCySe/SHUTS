package com.highway.iot.model;

/** What can be changed in the dashboard while the simulator runs. Wrong values are refused. */
public record SimulatorSettings(Trips trips, Intervals intervals, Driving driving) {

    public static SimulatorSettings defaults() {
        return new SimulatorSettings(
                new Trips(30, 0.10, 0.02, 0.20),
                new Intervals(500, 2000, 5000),
                new Driving(40, 80, 5, 30, 0.15, 0.05, 0.02));
    }

    public SimulatorSettings {
        require(trips != null && intervals != null && driving != null, "Settings are incomplete.");
    }

    /** Every checkSeconds, each vehicle gets these chances to change what it does. */
    public record Trips(int checkSeconds, double startChance, double breakChance, double resumeChance) {
        public Trips {
            require(checkSeconds >= 1 && checkSeconds <= 3600, "Check interval must be between 1 and 3600 seconds.");
            chance(startChance, "Start chance");
            chance(breakChance, "Break chance");
            chance(resumeChance, "Resume chance");
        }
    }

    public record Intervals(int moveMs, int sendMs, int saveMs) {
        public Intervals {
            interval(moveMs, "Move interval");
            interval(sendMs, "Send interval");
            interval(saveMs, "Save interval");
        }

        private static void interval(int ms, String name) {
            require(ms >= 100 && ms <= 60_000, name + " must be between 100 and 60000 ms.");
        }
    }

    public record Driving(double minKmH, double maxKmH, double trafficMinKmH, double trafficMaxKmH,
            double trafficChance, double stopChance, double detourChancePerMinute) {
        public Driving {
            speed(minKmH, maxKmH, "Driving speed");
            speed(trafficMinKmH, trafficMaxKmH, "Traffic speed");
            chance(trafficChance, "Traffic chance");
            chance(stopChance, "Stop chance");
            chance(detourChancePerMinute, "Detour chance");
            require(trafficChance + stopChance <= 1, "Traffic and stop chance together cannot be more than 1.");
        }

        private static void speed(double min, double max, String name) {
            // The backend does not charge above 200 km/h, because no real vehicle drives that fast
            require(min >= 1 && max <= 180 && min <= max, name + " must be between 1 and 180 km/h, lowest first.");
        }
    }

    private static void chance(double value, String name) {
        require(value >= 0 && value <= 1, name + " must be between 0 and 1.");
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new IllegalArgumentException(message);
        }
    }
}
