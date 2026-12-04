package com.cookandroid.runcatch.ui.record;

import com.cookandroid.runcatch.core.domain.GpsPoint;

import java.util.ArrayList;
import java.util.List;

public final class RunPaceSeries {

    private static final double EARTH_RADIUS_METERS = 6371000.0;
    private static final double MIN_TOTAL_METERS = 200.0;
    private static final double MIN_SEGMENT_METERS = 100.0;
    private static final int MAX_SEGMENTS = 40;
    private static final float MAX_PACE_SECONDS = 1200f;

    public final float[] distanceKm;
    public final float[] paceSeconds;

    private RunPaceSeries(float[] distanceKm, float[] paceSeconds) {
        this.distanceKm = distanceKm;
        this.paceSeconds = paceSeconds;
    }

    public static RunPaceSeries empty() {
        return new RunPaceSeries(new float[0], new float[0]);
    }

    public boolean isEmpty() {
        return distanceKm.length < 2;
    }

    public static RunPaceSeries from(List<GpsPoint> points) {
        List<double[]> track = new ArrayList<>();
        GpsPoint previous = null;
        double total = 0;
        for (GpsPoint point : points) {
            if (point.elapsedMillis < 0) {
                continue;
            }
            if (previous != null) {
                if (point.elapsedMillis < previous.elapsedMillis) {
                    continue;
                }
                if (point.elapsedMillis > previous.elapsedMillis) {
                    total += distanceMeters(previous, point);
                }
            }
            track.add(new double[]{total, point.elapsedMillis});
            previous = point;
        }

        if (track.size() < 2 || total < MIN_TOTAL_METERS) {
            return empty();
        }

        double segment = Math.max(MIN_SEGMENT_METERS, total / MAX_SEGMENTS);
        List<Float> distances = new ArrayList<>();
        List<Float> paces = new ArrayList<>();

        double boundary = segment;
        double segmentStartDistance = 0;
        double segmentStartTime = track.get(0)[1];
        for (int i = 1; i < track.size(); i++) {
            double[] from = track.get(i - 1);
            double[] to = track.get(i);
            while (to[0] >= boundary && to[0] > from[0]) {
                double ratio = (boundary - from[0]) / (to[0] - from[0]);
                double time = from[1] + (to[1] - from[1]) * ratio;
                addSegment(distances, paces, boundary, boundary - segmentStartDistance,
                        time - segmentStartTime);
                segmentStartDistance = boundary;
                segmentStartTime = time;
                boundary += segment;
            }
        }

        double[] last = track.get(track.size() - 1);
        double rest = last[0] - segmentStartDistance;
        if (rest >= segment / 2) {
            addSegment(distances, paces, last[0], rest, last[1] - segmentStartTime);
        }

        if (paces.isEmpty()) {
            return empty();
        }

        float[] distanceKm = new float[paces.size() + 1];
        float[] paceSeconds = new float[paces.size() + 1];
        paceSeconds[0] = paces.get(0);
        for (int i = 0; i < paces.size(); i++) {
            distanceKm[i + 1] = distances.get(i);
            paceSeconds[i + 1] = paces.get(i);
        }
        return new RunPaceSeries(distanceKm, paceSeconds);
    }

    private static void addSegment(List<Float> distances, List<Float> paces,
                                   double endMeters, double meters, double millis) {
        float pace = (float) ((millis / 1000.0) / (meters / 1000.0));
        distances.add((float) (endMeters / 1000.0));
        paces.add(Math.min(Math.max(pace, 0f), MAX_PACE_SECONDS));
    }

    private static double distanceMeters(GpsPoint a, GpsPoint b) {
        double lat1 = Math.toRadians(a.latitude);
        double lat2 = Math.toRadians(b.latitude);
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(b.longitude - a.longitude);
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.min(1, Math.sqrt(h)));
    }
}
