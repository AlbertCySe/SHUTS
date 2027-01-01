package com.highway.tolling.service;

import com.highway.tolling.model.AnomalySeverity;
import com.highway.tolling.model.AnomalyType;
import com.highway.tolling.model.DataAnomaly;
import com.highway.tolling.repository.DataAnomalyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Alert Service
 * Problems with GPS data that an admin should look at. A vehicle has at most one open alert of each type;
 * if the problem returns, that alert counts it.
 */
@Service
public class AlertService {

    /** The same problem within this time is the same occurrence. */
    private static final Duration SAME_OCCURRENCE = Duration.ofMinutes(30);
    private static final int HIGH_AFTER = 3;

    private final DataAnomalyRepository alerts;

    public AlertService(DataAnomalyRepository alerts) {
        this.alerts = alerts;
    }

    static String format(LocalDateTime time) {
        return time.format(DateTimeFormatter.ofPattern("d MMM yyyy HH:mm"));
    }

    @Transactional
    public void raise(Long vehicleId, AnomalyType type, AnomalySeverity severity, String description) {
        DataAnomaly alert = alerts.findFirstByVehicleIdAndAnomalyTypeAndReviewedAtIsNullOrderByIdDesc(vehicleId, type)
                .orElse(null);
        if (alert == null) {
            alerts.save(new DataAnomaly(vehicleId, type, description, severity));
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        if (alert.getLastSeenAt().isAfter(now.minus(SAME_OCCURRENCE))) {
            return;
        }
        alert.setOccurrences(alert.getOccurrences() + 1);
        alert.setLastSeenAt(now);
        alert.setDescription(description);
        if (alert.getOccurrences() >= HIGH_AFTER) {
            alert.setSeverity(AnomalySeverity.HIGH);
        }
        alerts.save(alert);
    }

    public List<DataAnomaly> getOpen() {
        return alerts.findTop200ByReviewedAtIsNullOrderByLastSeenAtDesc();
    }

    @Transactional
    public void review(Long id) {
        close(alerts.findById(id).orElseThrow(() -> new NoSuchElementException("Alert not found.")));
    }

    /** A vehicle is in use again, so it is fine that it drives. */
    @Transactional
    public void vehicleResumed(Long vehicleId) {
        alerts.findFirstByVehicleIdAndAnomalyTypeAndReviewedAtIsNullOrderByIdDesc(vehicleId, AnomalyType.INACTIVE_VEHICLE)
                .ifPresent(this::close);
    }

    private void close(DataAnomaly alert) {
        alert.setReviewedAt(LocalDateTime.now());
        alerts.save(alert);
    }

    @Transactional
    public int reviewAll() {
        return alerts.reviewAll(LocalDateTime.now());
    }
}
