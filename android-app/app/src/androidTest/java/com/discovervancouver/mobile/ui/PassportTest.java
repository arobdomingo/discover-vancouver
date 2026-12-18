package com.discovervancouver.mobile.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.discovervancouver.mobile.R;
import com.discovervancouver.mobile.data.PassportBoundaries;
import com.discovervancouver.mobile.data.PreferencesStore;
import com.discovervancouver.mobile.model.Recommendation;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.maplibre.geojson.Point;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@RunWith(AndroidJUnit4.class)
public class PassportTest {

    @Test
    public void bundledAreasMatchTheirLabelsAndIncludeAnEdge() {
        Context context = ApplicationProvider.getApplicationContext();
        var passport = new PassportBoundaries(context);
        var areas = passport.neighbourhoods();
        assertEquals(5, areas.size());
        for (var area : areas) {
            Point label = area.label();
            var match = passport.find(label.longitude(), label.latitude());
            assertNotNull(area.name() + " label should be inside its boundary", match);
            assertEquals(area.id(), match.id());
        }

        var westEnd = areas.get(0);
        Point westEndEdge = westEnd.boundary().coordinates().get(0).get(0).get(0);
        assertEquals(westEnd.id(),
            passport.find(westEndEdge.longitude(), westEndEdge.latitude()).id());
        assertNull(passport.find(-123.17, 49.26));
    }

    @Test
    public void visitsUnlockOnceAndPersistAcrossScreenRecreation() {
        Context context = ApplicationProvider.getApplicationContext();
        SharedPreferences raw = context.getSharedPreferences("discovery_preferences", Context.MODE_PRIVATE);
        String visitsKey = "passport_visited_places";
        String unlocksKey = "passport_unlocked_neighbourhoods";
        Set<String> originalVisits = new HashSet<>(raw.getStringSet(visitsKey, Set.of()));
        Set<String> originalUnlocks = new HashSet<>(raw.getStringSet(unlocksKey, Set.of()));
        assertTrue(raw.edit().remove(visitsKey).remove(unlocksKey).commit());
        try {
            verifyVisit(context, "west-end-one", -123.1358, 49.2845, R.string.passport_unlocked);
            verifyVisit(context, "west-end-two", -123.136, 49.2844, R.string.passport_visited);
            verifyVisit(context, "out-of-area", -123.17, 49.26, R.string.passport_outside);

            var preferences = new PreferencesStore(context);
            assertEquals(Set.of("west-end"), preferences.unlockedNeighbourhoods());
            assertTrue(preferences.hasPassportVisit("west-end-two"));
            try (ActivityScenario<RecommendationMapActivity> scenario = ActivityScenario.launch(
                RecommendationMapActivity.createIntent(context, List.of(), 49.2827, -123.1207)
            )) {
                scenario.recreate();
                scenario.onActivity(activity -> {
                    TextView progress = activity.findViewById(R.id.passportProgress);
                    assertEquals(activity.getString(R.string.passport_map_button, 1, 5),
                        progress.getText().toString());
                });
            }
            var areas = new PassportBoundaries(context).neighbourhoods();
            var features = PassportMapLayers.features(areas, preferences.unlockedNeighbourhoods())
                .features();
            long exploredPolygons = features.stream().filter(feature ->
                feature.hasProperty(PassportMapLayers.EXPLORED)
                    && feature.getBooleanProperty(PassportMapLayers.EXPLORED)).count();
            assertEquals(1, exploredPolygons);
            assertTrue(features.stream().anyMatch(feature ->
                "west-end".equals(feature.id())
                    && feature.getBooleanProperty(PassportMapLayers.EXPLORED)));
        } finally {
            raw.edit().putStringSet(visitsKey, originalVisits)
                .putStringSet(unlocksKey, originalUnlocks).commit();
        }
    }

    private void verifyVisit(Context context, String id, double lng, double lat, int message) {
        Recommendation place = new Recommendation(
            id, "Example place", "cafe", "", "", 1, true, true,
            List.of(), 10, 300, 4, lat, lng, false, List.of()
        );
        Intent intent = new Intent(context, PlaceDetailActivity.class)
            .putExtra(PlaceDetailActivity.EXTRA_RECOMMENDATION, place);
        try (ActivityScenario<PlaceDetailActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                View visit = activity.findViewById(R.id.passportVisitButton);
                TextView status = activity.findViewById(R.id.passportVisitStatus);
                if (message != R.string.passport_outside) {
                    assertEquals(View.VISIBLE, visit.getVisibility());
                    visit.performClick();
                }
                assertEquals(activity.getString(message, "West End"), status.getText().toString());
                assertEquals(View.GONE, visit.getVisibility());
            });
            if (message != R.string.passport_outside) {
                scenario.recreate();
                scenario.onActivity(activity ->
                    assertEquals(View.GONE,
                        activity.findViewById(R.id.passportVisitButton).getVisibility()));
            }
        }
    }
}
