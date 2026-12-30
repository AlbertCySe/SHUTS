package com.highway.tolling.controller;

import java.util.Map;
import com.highway.tolling.model.Highway;
import com.highway.tolling.service.HighwayService;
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
     * Create a new highway
     * POST /api/highways
     */
    @PostMapping
    public ResponseEntity<Highway> createHighway(@RequestBody Highway highway) {
        try {
            Highway createdHighway = highwayService.createHighway(highway);
            return new ResponseEntity<>(createdHighway, HttpStatus.CREATED);
        } catch (RuntimeException e) {
            return new ResponseEntity<>(null, HttpStatus.BAD_REQUEST);
        }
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
     * Update highway information
     * PUT /api/highways/{highwayId}
     */
    @PutMapping("/{highwayId}")
    public ResponseEntity<Highway> updateHighway(@PathVariable Long highwayId, @RequestBody Highway highway) {
        try {
            Highway updatedHighway = highwayService.updateHighway(highwayId, highway);
            return new ResponseEntity<>(updatedHighway, HttpStatus.OK);
        } catch (RuntimeException e) {
            return new ResponseEntity<>(null, HttpStatus.NOT_FOUND);
        }
    }

    /**
     * Delete a highway
     * DELETE /api/highways/{highwayId}
     */
    @DeleteMapping("/{highwayId}")
    public ResponseEntity<?> deleteHighway(@PathVariable Long highwayId) {
        try {
            highwayService.deleteHighway(highwayId);
            return new ResponseEntity<>(HttpStatus.NO_CONTENT);
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
        } catch (RuntimeException e) {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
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
        try {
            return highwayService.findRoad(highwayId)
                    .map(highway -> ResponseEntity.ok(Map.<String, Object>of("success", true,
                            "message", "Road found: " + highway.getRoadLengthKm() + " km.")))
                    .orElse(ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("success", false, "message",
                            "No road was found between the two ends. Check the coordinates and the internet connection.")));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("success", false, "message", e.getMessage()));
        }
    }
}
