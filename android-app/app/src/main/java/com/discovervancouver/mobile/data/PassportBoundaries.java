package com.discovervancouver.mobile.data;

import android.content.Context;

import com.discovervancouver.mobile.R;

import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.MultiPolygon;
import org.maplibre.geojson.Point;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class PassportBoundaries {

    private static final double EDGE_TOLERANCE = 1e-9;

    private final List<Neighbourhood> neighbourhoods;

    public record Neighbourhood(String id, String name, MultiPolygon boundary, Point label) { }

    public PassportBoundaries(Context context) {
        try (InputStream input = context.getResources().openRawResource(
            R.raw.passport_neighbourhoods
        )) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                bytes.write(buffer, 0, read);
            }
            String json = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
            List<Feature> features = FeatureCollection.fromJson(json).features();
            List<Neighbourhood> areas = new ArrayList<>();
            for (Feature feature : features) {
                var label = feature.getProperty("labelCoordinates").getAsJsonArray();
                areas.add(new Neighbourhood(
                    feature.id(), feature.getStringProperty("name"),
                    (MultiPolygon) feature.geometry(),
                    Point.fromLngLat(label.get(0).getAsDouble(), label.get(1).getAsDouble())
                ));
            }
            neighbourhoods = List.copyOf(areas);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read bundled passport boundaries", exception);
        }
    }

    public List<Neighbourhood> neighbourhoods() {
        return neighbourhoods;
    }

    public Neighbourhood find(double longitude, double latitude) {
        // Use the bundled feature order to break ties on shared edges.
        for (Neighbourhood area : neighbourhoods) {
            for (List<List<Point>> polygon : area.boundary().coordinates()) {
                if (contains(polygon, longitude, latitude)) return area;
            }
        }
        return null;
    }

    private static boolean contains(List<List<Point>> polygon, double x, double y) {
        Position exterior = positionInRing(polygon.get(0), x, y);
        if (exterior != Position.INSIDE) return exterior == Position.EDGE;

        for (List<Point> hole : polygon.subList(1, polygon.size())) {
            Position interior = positionInRing(hole, x, y);
            if (interior != Position.OUTSIDE) return interior == Position.EDGE;
        }
        return true;
    }

    private static Position positionInRing(List<Point> ring, double x, double y) {
        boolean inside = false;
        // GeoJSON rings repeat their initial point at the end.
        for (int index = 1; index < ring.size(); index++) {
            Point start = ring.get(index - 1);
            Point end = ring.get(index);
            double dx = end.longitude() - start.longitude();
            double dy = end.latitude() - start.latitude();
            double px = x - start.longitude();
            double py = y - start.latitude();
            double length = Math.hypot(dx, dy);
            if (length == 0) continue;

            double projection = (px * dx + py * dy) / length;
            if (projection >= -EDGE_TOLERANCE && projection <= length + EDGE_TOLERANCE
                && Math.abs(px * dy - py * dx) <= EDGE_TOLERANCE * length) {
                return Position.EDGE;
            }
            if ((start.latitude() > y) != (end.latitude() > y)
                && px < dx * py / dy) {
                inside = !inside;
            }
        }
        return inside ? Position.INSIDE : Position.OUTSIDE;
    }

    private enum Position { OUTSIDE, INSIDE, EDGE }
}
