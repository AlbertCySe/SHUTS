package com.highway.iot.model;

import java.util.List;

/** One driving direction of a highway in the main backend: a line of [latitude, longitude] points. */
public final class Route {

    private static final double KM_PER_DEGREE = 111.195;

    private final long highwayId;
    private final int direction;
    private final String name;
    private final List<double[]> points;
    private final List<List<double[]>> road;
    private final double[] km; // distance from the start to each point

    /** @param road all lines of the highway, including the one for the other direction */
    public Route(long highwayId, int direction, String name, List<double[]> points, List<List<double[]>> road) {
        if (points.size() < 2) {
            throw new IllegalArgumentException("A route needs at least two points.");
        }
        this.highwayId = highwayId;
        this.direction = direction;
        this.name = name;
        this.points = points;
        this.road = road;
        this.km = new double[points.size()];
        for (int i = 1; i < km.length; i++) {
            km[i] = km[i - 1] + distanceKm(points.get(i - 1), points.get(i));
        }
    }

    public long highwayId() {
        return highwayId;
    }

    public int direction() {
        return direction;
    }

    public String name() {
        return name;
    }

    public double lengthKm() {
        return km[km.length - 1];
    }

    public double[] start() {
        return points.get(0);
    }

    /** The place this many kilometres from the start. */
    public double[] at(double distance) {
        int i = segmentAt(distance);
        double length = km[i + 1] - km[i];
        double t = length == 0 ? 0 : Math.max(0, Math.min(1, (distance - km[i]) / length));
        double[] a = points.get(i);
        double[] b = points.get(i + 1);
        return new double[] { a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1]) };
    }

    private int segmentAt(double distance) {
        int low = 0;
        int high = km.length - 2;
        while (low < high) {
            int middle = (low + high + 1) >>> 1;
            if (km[middle] <= distance) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return low;
    }

    /** The place beside the road, this far to the left (or right, if negative) as seen at a point of the route. */
    public double[] beside(double[] place, double headingAtKm, double offsetKm) {
        double[] from = at(Math.max(0, headingAtKm - 0.1));
        double[] to = at(Math.min(lengthKm(), headingAtKm + 0.1));
        double lonScale = Math.cos(Math.toRadians(place[0]));
        double north = to[0] - from[0];
        double east = (to[1] - from[1]) * lonScale;
        double length = Math.hypot(north, east);
        if (length == 0) {
            north = 1;
            length = 1;
        }
        double degrees = offsetKm / KM_PER_DEGREE;
        return new double[] { place[0] + east / length * degrees, place[1] - north / length * degrees / lonScale };
    }

    /** Distance from a place to the highway, whichever direction is closer. */
    public double distanceKmTo(double[] place) {
        double lonScale = Math.cos(Math.toRadians(place[0]));
        double best = Double.POSITIVE_INFINITY;
        for (List<double[]> line : road) {
            for (int i = 0; i < line.size() - 1; i++) {
                double[] a = line.get(i);
                double[] b = line.get(i + 1);
                double ax = (a[1] - place[1]) * lonScale;
                double ay = a[0] - place[0];
                double dx = (b[1] - a[1]) * lonScale;
                double dy = b[0] - a[0];
                double squared = dx * dx + dy * dy;
                double t = squared == 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / squared));
                best = Math.min(best, Math.hypot(ax + t * dx, ay + t * dy));
            }
        }
        return best * KM_PER_DEGREE;
    }

    public static double distanceKm(double[] a, double[] b) {
        double lat = Math.sin(Math.toRadians(b[0] - a[0]) / 2);
        double lon = Math.sin(Math.toRadians(b[1] - a[1]) / 2);
        double h = lat * lat + Math.cos(Math.toRadians(a[0])) * Math.cos(Math.toRadians(b[0])) * lon * lon;
        return 2 * 6371 * Math.asin(Math.sqrt(h));
    }
}
