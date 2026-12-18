package com.discovervancouver.mobile.ui;

import static org.maplibre.android.style.expressions.Expression.eq;
import static org.maplibre.android.style.expressions.Expression.get;
import static org.maplibre.android.style.expressions.Expression.has;
import static org.maplibre.android.style.layers.PropertyFactory.fillColor;
import static org.maplibre.android.style.layers.PropertyFactory.fillOpacity;
import static org.maplibre.android.style.layers.PropertyFactory.lineColor;
import static org.maplibre.android.style.layers.PropertyFactory.lineDasharray;
import static org.maplibre.android.style.layers.PropertyFactory.lineWidth;
import static org.maplibre.android.style.layers.PropertyFactory.textColor;
import static org.maplibre.android.style.layers.PropertyFactory.textField;
import static org.maplibre.android.style.layers.PropertyFactory.textFont;
import static org.maplibre.android.style.layers.PropertyFactory.textHaloColor;
import static org.maplibre.android.style.layers.PropertyFactory.textHaloWidth;
import static org.maplibre.android.style.layers.PropertyFactory.textSize;

import com.discovervancouver.mobile.data.PassportBoundaries.Neighbourhood;

import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.FillLayer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.Point;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class PassportMapLayers {

    static final String SOURCE = "passport-neighbourhoods";
    static final String EXPLORED = "explored";
    private static final String LABEL = "label";
    private static final String PASSPORT_GREEN = "#167568";

    private PassportMapLayers() { }

    static GeoJsonSource addTo(Style style, FeatureCollection initial) {
        GeoJsonSource source = new GeoJsonSource(SOURCE, initial.toJson());
        String[] fonts = labelFonts(style);
        style.addSource(source);
        style.addLayer(new FillLayer("passport-fill", SOURCE)
            .withFilter(eq(get(EXPLORED), true))
            .withProperties(fillColor(PASSPORT_GREEN), fillOpacity(0.25f)));
        style.addLayer(new LineLayer("passport-unexplored", SOURCE)
            .withProperties(lineColor("#5C6B67"), lineWidth(2f), lineDasharray(new Float[]{2f, 2f})));
        style.addLayer(new LineLayer("passport-explored", SOURCE)
            .withFilter(eq(get(EXPLORED), true))
            .withProperties(lineColor(PASSPORT_GREEN), lineWidth(2.5f)));
        style.addLayer(new SymbolLayer("passport-labels", SOURCE)
            .withFilter(has(LABEL))
            .withProperties(textField(get(LABEL)), textFont(fonts), textColor("#17211F"), textSize(14f),
                textHaloColor("#FFFFFF"), textHaloWidth(1.5f)));
        return source;
    }

    private static String[] labelFonts(Style style) {
        for (Layer layer : style.getLayers()) {
            if (layer instanceof SymbolLayer symbol) {
                String[] fonts = symbol.getTextFont().getValue();
                if (fonts != null && fonts.length > 0) return fonts;
            }
        }
        return new String[]{"Noto Sans Regular"};
    }

    static FeatureCollection features(List<Neighbourhood> areas, Set<String> unlocked) {
        List<Feature> features = new ArrayList<>();
        for (Neighbourhood area : areas) {
            boolean explored = unlocked.contains(area.id());
            Feature region = Feature.fromGeometry(area.boundary(), null, area.id());
            region.addBooleanProperty(EXPLORED, explored);
            features.add(region);
            Feature label = Feature.fromGeometry(area.label());
            label.addStringProperty(LABEL, explored ? "✓ " + area.name() : area.name());
            features.add(label);
        }
        return FeatureCollection.fromFeatures(features);
    }

    static void frame(MapView view, MapLibreMap map, List<Neighbourhood> areas) {
        LatLngBounds.Builder bounds = new LatLngBounds.Builder();
        for (Neighbourhood area : areas) {
            for (List<List<Point>> polygon : area.boundary().coordinates()) {
                for (Point point : polygon.get(0)) {
                    bounds.include(new LatLng(point.latitude(), point.longitude()));
                }
            }
        }
        int padding = Math.min(view.getWidth(), view.getHeight()) / 8;
        map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), padding));
    }
}
