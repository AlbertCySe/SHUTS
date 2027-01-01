package com.highway.tolling.controller;

import java.util.Map;
import com.highway.tolling.dto.HighwayForms;
import com.highway.tolling.model.Highway;
import com.highway.tolling.service.HighwayService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.NoSuchElementException;

/**
 * Highway Controller
 * REST API endpoints for highway management
 */
@RestController
@RequestMapping("/api/highways")
public class HighwayController {

    private final HighwayService highwayService;

    @Autowired
    public HighwayController(HighwayService highwayService) {
        this.highwayService = highwayService;
    }

    /**
     * Add a highway (admin). Charging must be started afterwards.
     * POST /api/highways
     */
    @PostMapping
    public ResponseEntity<Highway> addHighway(@Valid @RequestBody HighwayForms.NewHighway form) {
        return ResponseEntity.status(HttpStatus.CREATED).body(highwayService.addHighway(form));
    }

    /**
     * Get all highways
     * GET /api/highways
     */
    @GetMapping
    public ResponseEntity<List<Highway>> getAllHighways() {
        List<Highway> highways = highwayService.getAllHighways();
        return new ResponseEntity<>(highways, HttpStatus.OK);
    }

    /**
     * Get highway by ID
     * GET /api/highways/{highwayId}
     */
    @GetMapping("/{highwayId}")
    public ResponseEntity<Highway> getHighwayById(@PathVariable Long highwayId) {
        return highwayService.getHighwayById(highwayId)
                .map(highway -> new ResponseEntity<>(highway, HttpStatus.OK))
                .orElse(new ResponseEntity<>(HttpStatus.NOT_FOUND));
    }

    /**
     * Get highway by name
     * GET /api/highways/search?name={highwayName}
     */
    @GetMapping("/search")
    public ResponseEntity<Highway> getHighwayByName(@RequestParam String name) {
        return highwayService.getHighwayByName(name)
                .map(highway -> new ResponseEntity<>(highway, HttpStatus.OK))
                .orElse(new ResponseEntity<>(HttpStatus.NOT_FOUND));
    }

    /**
     * Change the prices per kilometre (admin). Only trips that begin afterwards use them.
     * PUT /api/highways/{highwayId}/prices
     */
    @PutMapping("/{highwayId}/prices")
    public Highway changePrices(@PathVariable Long highwayId, @Valid @RequestBody HighwayForms.Prices prices) {
        return highwayService.changePrices(highwayId, prices);
    }

    /**
     * Delete a highway that has no trips and does not charge (admin)
     * DELETE /api/highways/{highwayId}
     */
    @DeleteMapping("/{highwayId}")
    public ResponseEntity<Void> deleteHighway(@PathVariable Long highwayId) {
        highwayService.deleteHighway(highwayId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Get the shape used for detection
     * GET /api/highways/{highwayId}/road
     * Lines of [latitude, longitude] points, one per driving direction
     */
    @GetMapping("/{highwayId}/road")
    public ResponseEntity<?> getRoad(@PathVariable Long highwayId) {
        return highwayService.getRoad(highwayId)
                .map(road -> ResponseEntity.ok(Map.of("lengthKm", road.lengthKm(), "lines", road.lines())))
                .orElse(new ResponseEntity<>(HttpStatus.NOT_FOUND));
    }

    /**
     * Look up the real road again (admin)
     * POST /api/highways/{highwayId}/road
     */
    @PostMapping("/{highwayId}/road")
    public ResponseEntity<Map<String, Object>> findRoad(@PathVariable Long highwayId) {
        return highwayService.findRoad(highwayId)
                .map(highway -> ResponseEntity.ok(Map.<String, Object>of("success", true,
                        "message", "Road found: " + highway.getRoadLengthKm() + " km.")))
                .orElse(ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("success", false, "message",
                        "No road was found between the two ends. Check the internet connection and try again.")));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> notFound(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("success", false, "message", e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> refused(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
    }
}
