package com.highway.iot.service;

import com.highway.iot.model.Ping;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Ping Sender
 * Sends GPS data to the main backend in the order it was recorded. While the backend cannot be reached, the data waits
 * here, with fewer pings per vehicle.
 */
@Service
public class PingSender {

    private static final Logger logger = LoggerFactory.getLogger(PingSender.class);

    /** About 4 hours for 30 vehicles. After that the oldest are dropped. */
    private static final int MAX_WAITING = 50_000;
    private static final long OFFLINE_INTERVAL_MS = 10_000;
    private static final long RETRY_AFTER_MS = 5_000;

    private final BackendClient backend;
    private final Deque<Ping> waiting = new ArrayDeque<>();
    private final Map<Long, Long> lastAdded = new HashMap<>();
    private String problem; // null while everything arrives
    private long retryAt;

    public PingSender(BackendClient backend) {
        this.backend = backend;
    }

    /** Adds a regular ping. While offline, only one every 10 seconds is kept per vehicle. */
    public synchronized void add(Ping ping) {
        long now = System.currentTimeMillis();
        if (problem == null || now - lastAdded.getOrDefault(ping.vehicleId(), 0L) >= OFFLINE_INTERVAL_MS) {
            addAlways(ping);
        }
    }

    /** Adds a ping that must not be left out, such as the last one before parking. */
    public synchronized void addAlways(Ping ping) {
        if (waiting.size() >= MAX_WAITING) {
            waiting.removeFirst();
        }
        waiting.addLast(ping);
        lastAdded.put(ping.vehicleId(), System.currentTimeMillis());
    }

    /** Sends everything that is waiting, until the backend stops answering. */
    public void sendWaiting() {
        if (System.currentTimeMillis() < retryAt) {
            return;
        }
        Ping ping;
        while ((ping = first()) != null) {
            try {
                backend.send(ping);
            } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden e) {
                stopped("The main backend refuses the GPS data. IOT_API_KEY must be the same in both apps.");
                return;
            } catch (HttpClientErrorException e) {
                // The backend is fine, but does not want this ping, for example because the vehicle was deleted
                logger.debug("Ping of vehicle {} refused: {}", ping.vehicleId(), e.getMessage());
            } catch (RestClientException e) {
                stopped("The main backend cannot be reached at " + backend.address() + ".");
                return;
            }
            sent(ping);
        }
    }

    private synchronized Ping first() {
        return waiting.peekFirst();
    }

    private synchronized void sent(Ping ping) {
        if (waiting.peekFirst() == ping) { // otherwise it was dropped in the meantime
            waiting.removeFirst();
        }
        if (problem != null) {
            logger.info("Connected again. Sending {} waiting pings.", waiting.size());
            problem = null;
        }
    }

    private synchronized void stopped(String reason) {
        if (!reason.equals(problem)) {
            logger.warn("{} GPS data is kept and sent later.", reason);
        }
        problem = reason;
        retryAt = System.currentTimeMillis() + RETRY_AFTER_MS;
    }

    public synchronized int waiting() {
        return waiting.size();
    }

    public synchronized String problem() {
        return problem;
    }
}
