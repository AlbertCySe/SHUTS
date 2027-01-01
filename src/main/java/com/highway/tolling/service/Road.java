package com.highway.tolling.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The shape of a highway: one or more lines of [latitude, longitude] points. A line runs in driving direction,
 * so a divided highway has one line each way.
 */
public final class Road {

    private static final double KM_PER_DEGREE = 111.195;
    /** Close enough to be on the road: allows for its width and normal GPS error. */
    static final double ON_ROAD_METERS = 50;
    /** Beyond this a point counts as nowhere near the road. */
    static final double NEAR_METERS = 200;

    private final List<Line> lines;

    public Road(List<List<double[]>> lines) {
        this.lines = lines.stream().map(Line::new).toList();
    }

    /** How far a point is from the road. Infinite if it is not even close. */
    public double distanceMeters(double lat, double lon) {
        double best = Double.POSITIVE_INFINITY;
        for (Line line : lines) {
            for (Match match : line.match(lat, lon, NEAR_METERS)) {
                best = Math.min(best, match.offsetMeters);
            }
        }
        return best;
    }

    /** A part of the road. Kilometres count in driving direction, so toKm is never smaller than fromKm. */
    public record Stretch(double fromKm, double toKm, double roadKm) {
    }

    /** Kilometres driven along the road between two points on it. */
    public double alongKm(double fromLat, double fromLon, double toLat, double toLon) {
        return stretch(fromLat, fromLon, toLat, toLon).map(stretch -> stretch.toKm - stretch.fromKm)
                .orElseGet(() -> distanceKm(fromLat, fromLon, toLat, toLon));
    }

    /** The part of the road between two points. Empty if one of them is not on it. */
    public Optional<Stretch> stretch(double fromLat, double fromLon, double toLat, double toLon) {
        Stretch best = null;
        boolean bestIsForward = false;
        double bestOffset = 0;
        for (Line line : lines) {
            Double km = null;
            double start = 0;
            double offset = 0;
            // A road that passes the same place twice gives several matches. The shortest way is the one driven.
            for (Match from : line.match(fromLat, fromLon, ON_ROAD_METERS)) {
                for (Match to : line.match(toLat, toLon, ON_ROAD_METERS)) {
                    if (km == null || Math.abs(to.km - from.km) < Math.abs(km)) {
                        km = to.km - from.km;
                        start = from.km;
                        offset = from.offsetMeters + to.offsetMeters;
                    }
                }
            }
            if (km == null) {
                continue;
            }
            // Prefer the line that runs the way the vehicle went, then the closest one
            boolean forward = km >= 0;
            if (best == null || (forward && !bestIsForward) || (forward == bestIsForward && offset < bestOffset)) {
                double length = line.km[line.km.length - 1];
                // Driven against the line, which happens on a road with one line for both directions
                best = forward ? new Stretch(start, start + km, length)
                        : new Stretch(length - start, length - start - km, length);
                bestIsForward = forward;
                bestOffset = offset;
            }
        }
        return Optional.ofNullable(best);
    }

    /** How far a place on the road is from its start, whatever the direction of the vehicle there. Empty if it is not on it. */
    public Optional<Double> kmFromStart(double lat, double lon) {
        Double km = null;
        double offset = Double.POSITIVE_INFINITY;
        for (Line line : lines) {
            double length = line.km[line.km.length - 1];
            for (Match match : line.match(lat, lon, NEAR_METERS)) {
                if (match.offsetMeters < offset) {
                    offset = match.offsetMeters;
                    // The other lines run back to the start, and are a little longer or shorter than the first
                    km = line == lines.get(0) ? match.km : (1 - match.km / length) * lengthKm();
                }
            }
        }
        return Optional.ofNullable(km);
    }

    public double lengthKm() {
        return lines.get(0).km[lines.get(0).km.length - 1];
    }

    /** The place after this many kilometres of a line. Beyond its end, the end. */
    public double[] pointAt(int line, double km) {
        Line road = lines.get(line);
        for (int i = 1; i < road.km.length; i++) {
            if (road.km[i] >= km) {
                double[] a = road.points.get(i - 1);
                double[] b = road.points.get(i);
                double length = road.km[i] - road.km[i - 1];
                double part = length == 0 ? 0 : Math.max(0, (km - road.km[i - 1]) / length);
                return new double[] { a[0] + part * (b[0] - a[0]), a[1] + part * (b[1] - a[1]) };
            }
        }
        return road.points.get(road.points.size() - 1);
    }

    public List<List<double[]>> lines() {
        return lines.stream().map(line -> line.points).toList();
    }

    private static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        return DistanceCalculatorService.haversineKm(lat1, lon1, lat2, lon2);
    }

    /** A place on a line: how far along it, and how far the point is from it. */
    private record Match(double km, double offsetMeters) {
    }

    private static final class Line {
        private final List<double[]> points;
        private final double[] km; // distance from the start of the line to each point
        private double minLat = 90, maxLat = -90, minLon = 180, maxLon = -180;

        Line(List<double[]> points) {
            if (points.size() < 2) {
                throw new IllegalArgumentException("A road needs at least two points.");
            }
            this.points = points;
            this.km = new double[points.size()];
            for (int i = 0; i < km.length; i++) {
                double[] p = points.get(i);
                if (i > 0) {
                    double[] previous = points.get(i - 1);
                    km[i] = km[i - 1] + distanceKm(previous[0], previous[1], p[0], p[1]);
                }
                minLat = Math.min(minLat, p[0]);
                maxLat = Math.max(maxLat, p[0]);
                minLon = Math.min(minLon, p[1]);
                maxLon = Math.max(maxLon, p[1]);
            }
        }

        /** The closest place on every stretch of the line that passes near the point. */
        List<Match> match(double lat, double lon, double maxOffsetMeters) {
            double lonScale = Math.cos(Math.toRadians(lat));
            double marginLat = maxOffsetMeters / 1000 / KM_PER_DEGREE;
            double marginLon = marginLat / lonScale;
            if (lat < minLat - marginLat || lat > maxLat + marginLat
                    || lon < minLon - marginLon || lon > maxLon + marginLon) {
                return List.of();
            }
            List<Match> matches = new ArrayList<>();
            Match best = null;
            for (int i = 0; i < km.length - 1; i++) {
                double[] a = points.get(i);
                double[] b = points.get(i + 1);
                // Kilometres east and north of the point: flat, which is exact enough this close
                double ax = (a[1] - lon) * lonScale * KM_PER_DEGREE;
                double ay = (a[0] - lat) * KM_PER_DEGREE;
                double dx = (b[1] - a[1]) * lonScale * KM_PER_DEGREE;
                double dy = (b[0] - a[0]) * KM_PER_DEGREE;
                double squared = dx * dx + dy * dy;
                double t = squared == 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / squared));
                double offset = Math.hypot(ax + t * dx, ay + t * dy) * 1000;
                if (offset > maxOffsetMeters) {
                    if (best != null) {
                        matches.add(best);
                        best = null;
                    }
                } else if (best == null || offset < best.offsetMeters) {
                    best = new Match(km[i] + t * (km[i + 1] - km[i]), offset);
                }
            }
            if (best != null) {
                matches.add(best);
            }
            return matches;
        }
    }

    // ---- Storage: Google's encoded polyline format (5 decimals, about 1 m), one line of text per line ----

    public String encode() {
        StringBuilder out = new StringBuilder();
        for (Line line : lines) {
            if (!out.isEmpty()) {
                out.append('\n');
            }
            long lat = 0;
            long lon = 0;
            for (double[] p : line.points) {
                long nextLat = Math.round(p[0] * 1e5);
                long nextLon = Math.round(p[1] * 1e5);
                encodeNumber(nextLat - lat, out);
                encodeNumber(nextLon - lon, out);
                lat = nextLat;
                lon = nextLon;
            }
        }
        return out.toString();
    }

    private static void encodeNumber(long value, StringBuilder out) {
        long rest = value < 0 ? ~(value << 1) : value << 1;
        while (rest >= 32) {
            out.append((char) ((32 | (rest & 31)) + 63));
            rest >>= 5;
        }
        out.append((char) (rest + 63));
    }

    public static Road decode(String text) {
        List<List<double[]>> lines = new ArrayList<>();
        for (String line : text.split("\n")) {
            List<double[]> points = new ArrayList<>();
            long[] position = new long[2];
            int i = 0;
            while (i < line.length()) {
                for (int axis = 0; axis < 2; axis++) {
                    long value = 0;
                    int shift = 0;
                    int part;
                    do {
                        part = line.charAt(i++) - 63;
                        value |= (long) (part & 31) << shift;
                        shift += 5;
                    } while (part >= 32);
                    position[axis] += (value & 1) == 1 ? ~(value >> 1) : value >> 1;
                }
                points.add(new double[] { position[0] / 1e5, position[1] / 1e5 });
            }
            lines.add(points);
        }
        return new Road(lines);
    }
}
