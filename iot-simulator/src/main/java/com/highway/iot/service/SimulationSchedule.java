package com.highway.iot.service;

import com.highway.iot.model.SimulatorSettings;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

import java.time.Duration;
import java.time.Instant;
import java.util.function.ToLongFunction;

/** Runs the simulation. The intervals are read before every run, so a changed setting works at once. */
@Configuration
@ConditionalOnProperty(name = "simulator.schedule", matchIfMissing = true)
class SimulationSchedule implements SchedulingConfigurer {

    private final SimulationService simulation;
    private final PingSender sender;
    private final SimulatorSettingsService settings;

    SimulationSchedule(SimulationService simulation, PingSender sender, SimulatorSettingsService settings) {
        this.simulation = simulation;
        this.sender = sender;
        this.settings = settings;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar tasks) {
        // Every 5 seconds until the backend answers, then every minute
        repeat(tasks, simulation::sync, s -> simulation.vehicles().isEmpty() ? 5_000 : 60_000);
        repeat(tasks, simulation::move, s -> s.intervals().moveMs());
        repeat(tasks, simulation::recordPings, s -> s.intervals().sendMs());
        repeat(tasks, sender::sendWaiting, s -> 200);
        repeat(tasks, simulation::changeTrips, s -> s.trips().checkSeconds() * 1000L);
        repeat(tasks, simulation::savePositions, s -> s.intervals().saveMs());
    }

    private void repeat(ScheduledTaskRegistrar tasks, Runnable task, ToLongFunction<SimulatorSettings> intervalMs) {
        tasks.addTriggerTask(task, context -> {
            Instant last = context.lastCompletion();
            return last == null ? Instant.now()
                    : last.plus(Duration.ofMillis(intervalMs.applyAsLong(settings.getSettings())));
        });
    }
}
