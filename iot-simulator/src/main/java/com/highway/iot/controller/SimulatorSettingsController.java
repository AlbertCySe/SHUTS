package com.highway.iot.controller;

import com.highway.iot.model.SimulatorSettings;
import com.highway.iot.service.SimulatorSettingsService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/iot/settings")
public class SimulatorSettingsController {

    private final SimulatorSettingsService settingsService;

    public SimulatorSettingsController(SimulatorSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    public SimulatorSettings getSettings() {
        return settingsService.getSettings();
    }

    @PutMapping
    public SimulatorSettings updateSettings(@RequestBody SimulatorSettings settings) {
        return settingsService.updateSettings(settings);
    }

    @PostMapping("/reset")
    public SimulatorSettings resetSettings() {
        return settingsService.resetSettings();
    }

    /** Settings check themselves when they are created from the request, so the reason is wrapped. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidSettings(HttpMessageNotReadableException ex) {
        Throwable cause = ex.getMostSpecificCause();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of(
                        "success", false,
                        "message", cause instanceof IllegalArgumentException ? cause.getMessage()
                                : "The settings could not be read."));
    }
}
