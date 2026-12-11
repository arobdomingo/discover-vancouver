package com.discovervancouver.mobile.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.discovervancouver.mobile.TestRecommendations;
import com.discovervancouver.mobile.model.Recommendation;

import org.junit.Test;

import java.util.List;

public class RecommendationCardFormatterTest {

    @Test
    public void metadataUsesFriendlyCategoryDistanceAndKnownPrice() {
        String metadata = RecommendationCardFormatter.metadata(
            TestRecommendations.sample()
        );

        assertTrue(metadata.contains("☕ Café"));
        assertTrue(metadata.contains("5 min walk"));
        assertTrue(metadata.contains("$"));
        assertFalse(metadata.contains("score"));
    }

    @Test
    public void providerTaxonomyIsReplacedWithLocationSummary() {
        Recommendation recommendation = recommendation(
            "A Place is listed as a Dining > Bistro in Foursquare Open Places."
        );

        assertEquals(
            "A nearby restaurant at 100 Robson Street.",
            RecommendationCardFormatter.friendlyDescription(recommendation)
        );
    }

    private Recommendation recommendation(String description) {
        return new Recommendation(
            "place-2", "Example Bistro", "restaurant", description,
            "100 Robson Street", 2, true, false, List.of("bistro"),
            20, 200, 3, 49.28, -123.12, false,
            List.of("About 3 minutes away"), false, true, false,
            "foursquare-open-places"
        );
    }
}
