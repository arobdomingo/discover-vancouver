package com.discovervancouver.mobile.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.discovervancouver.mobile.BuildConfig;
import com.discovervancouver.mobile.R;
import com.discovervancouver.mobile.data.PassportBoundaries;
import com.discovervancouver.mobile.data.PreferencesStore;
import com.discovervancouver.mobile.model.Recommendation;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import org.maplibre.android.MapLibre;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;

import static org.maplibre.android.style.layers.PropertyFactory.circleColor;
import static org.maplibre.android.style.layers.PropertyFactory.circleRadius;
import static org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor;
import static org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RecommendationMapActivity extends AppCompatActivity {

    public static final String EXTRA_SELECTED_PLACE_ID =
        "com.discovervancouver.mobile.SELECTED_PLACE_ID";

    private static final String EXTRA_RECOMMENDATIONS =
        "com.discovervancouver.mobile.RECOMMENDATION_MAP_RESULTS";
    private static final String EXTRA_LATITUDE = "discovery.latitude";
    private static final String EXTRA_LONGITUDE = "discovery.longitude";
    private static final String SELECTED_SOURCE = "selected-recommendation";
    private static final String SELECTED_LAYER = "selected-marker-halo";
    private static final int CAMERA_PADDING_PIXELS = 140;

    private final Map<String, Integer> recommendationRanks = new HashMap<>();
    private MapView mapView;
    private MaterialCardView hintCard;
    private MaterialCardView previewCard;
    private TextView previewName;
    private TextView previewMeta;
    private TextView previewReason;
    private MaterialButton previewDetailsButton;
    private GeoJsonSource selectedSource;
    private Recommendation selectedRecommendation;
    private PassportBoundaries passport;
    private PreferencesStore preferences;
    private MaterialButton passportProgress;
    private GeoJsonSource passportSource;

    public static Intent createIntent(
        Context context,
        List<Recommendation> recommendations,
        double latitude,
        double longitude
    ) {
        Intent intent = new Intent(context, RecommendationMapActivity.class);
        intent.putExtra(EXTRA_LATITUDE, latitude);
        intent.putExtra(EXTRA_LONGITUDE, longitude);
        intent.putExtra(
            EXTRA_RECOMMENDATIONS,
            new ArrayList<>(recommendations)
        );
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MapLibre.getInstance(this);
        setContentView(R.layout.activity_recommendation_map);

        MaterialToolbar toolbar = findViewById(R.id.mapToolbar);
        toolbar.setNavigationOnClickListener(view -> finish());
        bindPreviewViews();
        passport = new PassportBoundaries(this);
        preferences = new PreferencesStore(this);
        passportProgress = findViewById(R.id.passportProgress);

        List<Recommendation> recommendations = readRecommendations();
        if (RecommendationMapModel.mappable(recommendations).isEmpty()) {
            TextView hint = findViewById(R.id.mapHintText);
            hint.setText(R.string.discovery_map_hint);
        }

        mapView = findViewById(R.id.recommendationMap);
        mapView.onCreate(savedInstanceState);
        mapView.getMapAsync(map -> map.setStyle(
            BuildConfig.MAP_STYLE_URL,
            style -> showRecommendations(map, style, recommendations)
        ));
    }

    private void bindPreviewViews() {
        hintCard = findViewById(R.id.mapHintCard);
        previewCard = findViewById(R.id.mapPreviewCard);
        previewName = findViewById(R.id.mapPreviewName);
        previewMeta = findViewById(R.id.mapPreviewMeta);
        previewReason = findViewById(R.id.mapPreviewReason);
        previewDetailsButton = findViewById(R.id.mapPreviewDetailsButton);
        previewDetailsButton.setOnClickListener(view -> {
            if (selectedRecommendation != null) {
                openDetails(selectedRecommendation);
            }
        });
    }

    private void showRecommendations(
        MapLibreMap map,
        Style style,
        List<Recommendation> recommendations
    ) {
        List<Feature> features = RecommendationMapLayers.features(recommendations);
        passportSource = PassportMapLayers.addTo(style, PassportMapLayers.features(
            passport.neighbourhoods(), preferences.unlockedNeighbourhoods()));
        passportProgress.setOnClickListener(view -> framePassport(map));
        passportProgress.setEnabled(true);
        for (Feature feature : features) {
            recommendationRanks.put(
                feature.getStringProperty(RecommendationMapLayers.PLACE_ID_PROPERTY),
                Integer.parseInt(feature.getStringProperty(RecommendationMapLayers.RANK_PROPERTY))
            );
        }
        selectedSource = new GeoJsonSource(
            SELECTED_SOURCE,
            FeatureCollection.fromFeatures(new Feature[0])
        );
        style.addSource(selectedSource);
        style.addLayer(new CircleLayer(SELECTED_LAYER, SELECTED_SOURCE)
            .withProperties(
                circleColor("#5DE2CE"),
                circleRadius(17.0f),
                circleStrokeColor(Color.WHITE),
                circleStrokeWidth(3.0f)
            ));
        RecommendationMapLayers.addResults(style, features);

        map.addOnMapClickListener(point -> {
            List<Feature> selectedFeatures = map.queryRenderedFeatures(
                map.getProjection().toScreenLocation(point),
                RecommendationMapLayers.RESULTS_LAYER
            );
            if (selectedFeatures.isEmpty()) {
                clearSelection();
                return false;
            }
            String placeId = selectedFeatures.get(0).getStringProperty(
                RecommendationMapLayers.PLACE_ID_PROPERTY
            );
            Recommendation selected = findRecommendation(
                recommendations,
                placeId
            );
            if (selected == null) {
                return false;
            }
            selectRecommendation(selected, selectedFeatures.get(0));
            return true;
        });

        LatLng center = new LatLng(
            getIntent().getDoubleExtra(EXTRA_LATITUDE, MainViewModel.DEFAULT_LATITUDE),
            getIntent().getDoubleExtra(EXTRA_LONGITUDE, MainViewModel.DEFAULT_LONGITUDE)
        );
        mapView.post(() -> {
            if (features.isEmpty()) {
                framePassport(map);
            } else {
                RecommendationMapLayers.frame(mapView, map, features, center, CAMERA_PADDING_PIXELS);
            }
        });
    }

    private void framePassport(MapLibreMap map) {
        PassportMapLayers.frame(mapView, map, passport.neighbourhoods());
    }

    private void refreshPassport() {
        Set<String> unlocked = preferences.unlockedNeighbourhoods();
        var areas = passport.neighbourhoods();
        int explored = (int) areas.stream().filter(area -> unlocked.contains(area.id())).count();
        passportProgress.setText(getString(R.string.passport_map_button, explored, areas.size()));
        passportProgress.setContentDescription(getString(
            R.string.passport_map_button_description, explored, areas.size()));
        if (passportSource != null) {
            passportSource.setGeoJson(PassportMapLayers.features(areas, unlocked).toJson());
        }
    }

    void selectRecommendation(
        Recommendation recommendation,
        Feature selectedFeature
    ) {
        selectedRecommendation = recommendation;
        setResult(
            RESULT_OK,
            new Intent().putExtra(
                EXTRA_SELECTED_PLACE_ID,
                recommendation.getPlaceId()
            )
        );
        if (selectedSource != null) {
            selectedSource.setGeoJson(FeatureCollection.fromFeature(
                selectedFeature
            ));
        }
        previewName.setText(recommendation.getName());
        previewMeta.setText(previewMeta(recommendation));
        previewReason.setText(recommendation.getReasons().isEmpty()
            ? RecommendationCardFormatter.friendlyDescription(recommendation)
            : recommendation.getReasons().get(0));
        hintCard.setVisibility(View.GONE);
        previewCard.setVisibility(View.VISIBLE);
    }

    private void clearSelection() {
        selectedRecommendation = null;
        setResult(RESULT_CANCELED);
        if (selectedSource != null) {
            selectedSource.setGeoJson(FeatureCollection.fromFeatures(
                new Feature[0]
            ));
        }
        previewCard.setVisibility(View.GONE);
        hintCard.setVisibility(View.VISIBLE);
    }

    private String previewMeta(Recommendation recommendation) {
        String hours = recommendation.isHoursKnown()
            ? getString(recommendation.isOpenNow()
                ? R.string.hours_open_now
                : R.string.hours_closed_now)
            : getString(R.string.hours_unavailable);
        return getString(
            R.string.map_preview_meta,
            recommendationRank(recommendation),
            RecommendationCardFormatter.displayCategory(
                recommendation.getCategory()
            ),
            recommendation.getWalkingMinutes(),
            hours
        );
    }

    private int recommendationRank(Recommendation recommendation) {
        return recommendationRanks.getOrDefault(
            recommendation.getPlaceId(),
            1
        );
    }

    private void openDetails(Recommendation recommendation) {
        Intent detailIntent = new Intent(this, PlaceDetailActivity.class);
        detailIntent.putExtra(
            PlaceDetailActivity.EXTRA_RECOMMENDATION,
            recommendation
        );
        startActivity(detailIntent);
    }

    private Recommendation findRecommendation(
        List<Recommendation> recommendations,
        String placeId
    ) {
        for (Recommendation recommendation : recommendations) {
            if (recommendation.getPlaceId().equals(placeId)) {
                return recommendation;
            }
        }
        return null;
    }

    @SuppressWarnings({"deprecation", "unchecked"})
    private List<Recommendation> readRecommendations() {
        Serializable value;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            value = getIntent().getSerializableExtra(
                EXTRA_RECOMMENDATIONS,
                ArrayList.class
            );
        } else {
            value = getIntent().getSerializableExtra(EXTRA_RECOMMENDATIONS);
        }
        if (!(value instanceof ArrayList<?> values)) {
            return List.of();
        }

        List<Recommendation> recommendations = new ArrayList<>();
        for (Object item : values) {
            if (item instanceof Recommendation recommendation) {
                recommendations.add(recommendation);
            }
        }
        return recommendations;
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mapView != null) mapView.onStart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null) mapView.onResume();
        refreshPassport();
    }

    @Override
    protected void onPause() {
        if (mapView != null) mapView.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (mapView != null) mapView.onStop();
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) mapView.onSaveInstanceState(outState);
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) mapView.onLowMemory();
    }

    @Override
    protected void onDestroy() {
        if (mapView != null) mapView.onDestroy();
        super.onDestroy();
    }
}
