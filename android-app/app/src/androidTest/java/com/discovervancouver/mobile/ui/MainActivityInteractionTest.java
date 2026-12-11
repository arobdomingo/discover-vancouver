package com.discovervancouver.mobile.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.view.View;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.discovervancouver.mobile.R;
import com.discovervancouver.mobile.data.PreferencesStore;
import com.discovervancouver.mobile.model.Recommendation;
import com.google.android.material.card.MaterialCardView;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class MainActivityInteractionTest {

    @Test
    public void dropdownsAndProgressiveFiltersAreUsable() {
        try (ActivityScenario<MainActivity> scenario =
                 ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                Spinner categories = activity.findViewById(R.id.categorySpinner);
                Spinner atmosphere = activity.findViewById(R.id.atmosphereSpinner);
                categories.setSelection(6);
                assertEquals(activity.getString(R.string.category_nightlife),
                    categories.getSelectedItem());
                assertEquals(activity.getString(R.string.atmosphere_quiet),
                    atmosphere.getItemAtPosition(1));

                View filters = activity.findViewById(R.id.advancedFiltersContainer);
                boolean initiallyOpen = filters.getVisibility() == View.VISIBLE;
                activity.findViewById(R.id.moreFiltersButton).performClick();
                assertEquals(initiallyOpen ? View.GONE : View.VISIBLE, filters.getVisibility());
                assertTrue(activity.findViewById(R.id.discoveryMap).isShown());
                assertTrue(activity.findViewById(R.id.expandMapButton).isClickable());
            });
        }
    }

    @Test
    public void mapExpandsBeforeSearch() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                RecommendationMapActivity.class.getName(), null, false);
            try {
                scenario.onActivity(activity ->
                    activity.findViewById(R.id.expandMapButton).performClick());
                Activity map = instrumentation.waitForMonitorWithTimeout(monitor, 10_000);
                assertNotNull(map);
                instrumentation.runOnMainSync(() -> {
                    try {
                        TextView hint = map.findViewById(R.id.mapHintText);
                        assertEquals(map.getString(R.string.discovery_map_hint), hint.getText());
                    } finally {
                        map.finish();
                    }
                });
            } finally {
                instrumentation.removeMonitor(monitor);
            }
        }
    }

    @Test
    public void recycledCardsUseTheRightStyleOnEitherSideOfRankFive() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                Recommendation place = new Recommendation(
                    "test-place", "Example Café", "cafe", "A café", "Vancouver", 1,
                    true, true, List.of(), 10, 300, 4, 49.28, -123.12, false, List.of()
                );
                RecommendationAdapter adapter = new RecommendationAdapter(
                    new PreferencesStore(activity));
                adapter.submitList(Collections.nCopies(6, place));
                RecyclerView parent = activity.findViewById(R.id.resultsList);
                RecommendationAdapter.ViewHolder holder = adapter.onCreateViewHolder(parent, 0);
                MaterialCardView card = (MaterialCardView) holder.itemView;
                View actions = card.findViewById(R.id.cardActions);
                TextView rank = card.findViewById(R.id.placeRank);

                adapter.onBindViewHolder(holder, 4);
                assertEquals(activity.getString(R.string.recommendation_rank, 5), rank.getText());
                assertEquals(ContextCompat.getColor(activity, R.color.featured_border),
                    card.getStrokeColorStateList().getDefaultColor());
                assertEquals(View.VISIBLE, actions.getVisibility());

                adapter.onBindViewHolder(holder, 5);
                assertEquals(activity.getString(R.string.recommendation_rank, 6), rank.getText());
                assertEquals(ContextCompat.getColor(activity, R.color.standard_rank),
                    rank.getCurrentTextColor());
                assertEquals(ContextCompat.getColor(activity, R.color.mist),
                    card.getStrokeColorStateList().getDefaultColor());
                assertEquals(View.GONE, actions.getVisibility());
            });
        }
    }
}
