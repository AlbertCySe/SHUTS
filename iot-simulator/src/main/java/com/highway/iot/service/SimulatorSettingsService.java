package com.highway.iot.service;

import com.highway.iot.model.SimulatorSettings;
import org.springframework.stereotype.Service;

/** The current settings. They go back to the defaults when the simulator restarts. */
@Service
public class SimulatorSettingsService {

    private volatile SimulatorSettings settings = SimulatorSettings.defaults();

    public SimulatorSettings getSettings() {
        return settings;
    }

    public SimulatorSettings updateSettings(SimulatorSettings updated) {
        settings = updated;
        return settings;
    }

    public SimulatorSettings resetSettings() {
        return updateSettings(SimulatorSettings.defaults());
    }
}
