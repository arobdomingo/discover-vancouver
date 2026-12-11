package com.discovervancouver.mobile.ui;

import android.graphics.Color;

import com.discovervancouver.mobile.model.Recommendation;

import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.Point;

import java.util.ArrayList;
import java.util.List;

import static org.maplibre.android.style.expressions.Expression.get;
import static org.maplibre.android.style.layers.PropertyFactory.circleColor;
import static org.maplibre.android.style.layers.PropertyFactory.circleRadius;
import static org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor;
import static org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth;
import static org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap;
import static org.maplibre.android.style.layers.PropertyFactory.textColor;
import static org.maplibre.android.style.layers.PropertyFactory.textField;
import static org.maplibre.android.style.layers.PropertyFactory.textIgnorePlacement;
import static org.maplibre.android.style.layers.PropertyFactory.textSize;

final class RecommendationMapLayers {

    static final String PLACE_ID_PROPERTY = "placeId";
    static final String RANK_PROPERTY = "rank";
    static final String RESULTS_LAYER = "recommendation-markers";

    private static final String RESULTS_SOURCE = "recommendation-results";
    private static final String COLOR_PROPERTY = "markerColor";

    private RecommendationMapLayers() { }

    static List<Feature> features(List<Recommendation> recommendations) {
        List<Feature> features = new ArrayList<>();
        for (Recommendation place : RecommendationMapModel.mappable(recommendations)) {
            Feature feature = Feature.fromGeometry(
                Point.fromLngLat(place.getLongitude(), place.getLatitude()));
            feature.addStringProperty(PLACE_ID_PROPERTY, place.getPlaceId());
            feature.addStringProperty(COLOR_PROPERTY,
                RecommendationMapModel.markerColor(place.getCategory()));
            feature.addStringProperty(RANK_PROPERTY,
                Integer.toString(recommendations.indexOf(place) + 1));
            features.add(feature);
        }
        return features;
    }

    static GeoJsonSource addResults(Style style, List<Feature> features) {
        GeoJsonSource source = new GeoJsonSource(
            RESULTS_SOURCE, FeatureCollection.fromFeatures(features));
        style.addSource(source);
        style.addLayer(new CircleLayer(RESULTS_LAYER, RESULTS_SOURCE)
            .withProperties(
                circleColor(get(COLOR_PROPERTY)),
                circleRadius(11.0f),
                circleStrokeColor(Color.WHITE),
                circleStrokeWidth(2.5f)
            ));
        style.addLayer(new SymbolLayer("recommendation-ranks", RESULTS_SOURCE)
            .withProperties(
                textField(get(RANK_PROPERTY)),
                textColor(Color.WHITE),
                textSize(12.0f),
                textAllowOverlap(true),
                textIgnorePlacement(true)
            ));
        return source;
    }

    static void frame(
        MapView view, MapLibreMap map, List<Feature> features, LatLng fallback, int padding
    ) {
        if (features.isEmpty()) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(fallback, 13.5));
            return;
        }

        Point first = (Point) features.get(0).geometry();
        LatLng firstPosition = new LatLng(first.latitude(), first.longitude());
        LatLngBounds.Builder bounds = new LatLngBounds.Builder();
        boolean multipleCoordinates = false;
        for (Feature feature : features) {
            Point point = (Point) feature.geometry();
            LatLng position = new LatLng(point.latitude(), point.longitude());
            bounds.include(position);
            multipleCoordinates |= !firstPosition.equals(position);
        }
        int safePadding = Math.min(padding, Math.min(view.getWidth(), view.getHeight()) / 4);
        map.moveCamera(multipleCoordinates
            ? CameraUpdateFactory.newLatLngBounds(bounds.build(), safePadding)
            : CameraUpdateFactory.newLatLngZoom(firstPosition, 15.0));
    }
}
