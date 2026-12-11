package com.discovervancouver.mobile.ui;

import com.discovervancouver.mobile.model.Recommendation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class RecommendationCardFormatter {

    private RecommendationCardFormatter() { }

    static String displayCategory(String category) {
        if (category == null || category.isBlank()) {
            return "Place";
        }
        String normalized = category.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("cafe")) {
            return "Café";
        }
        return normalized.substring(0, 1).toUpperCase(Locale.ROOT)
            + normalized.substring(1);
    }

    static String categoryIcon(String category) {
        if (category == null) return "📍";
        return switch (category.trim().toLowerCase(Locale.ROOT)) {
            case "cafe" -> "☕";
            case "restaurant" -> "🍽";
            case "park" -> "🌳";
            case "study" -> "📚";
            case "shopping" -> "🛍";
            case "nightlife" -> "🌙";
            case "culture" -> "🎭";
            case "recreation" -> "🏃";
            case "attraction" -> "✨";
            default -> "📍";
        };
    }

    static String metadata(Recommendation recommendation) {
        List<String> parts = new ArrayList<>();
        parts.add(categoryIcon(recommendation.getCategory()) + " "
            + displayCategory(recommendation.getCategory()));
        parts.add(recommendation.getWalkingMinutes() + " min walk");
        if (recommendation.isPriceKnown()) {
            parts.add(priceLabel(recommendation.getPriceLevel()));
        }
        return String.join("  ·  ", parts);
    }

    static String friendlyDescription(Recommendation recommendation) {
        String description = recommendation.getDescription();
        if (description != null && !description.isBlank()
            && !providerGenerated(description)) {
            return description.trim();
        }

        String category = displayCategory(recommendation.getCategory())
            .toLowerCase(Locale.ROOT);
        String address = recommendation.getAddress();
        if (address != null && !address.isBlank()) {
            return "A nearby " + category + " at " + address.trim() + ".";
        }
        return "A nearby " + category + " worth exploring.";
    }

    private static boolean providerGenerated(String description) {
        String normalized = description.toLowerCase(Locale.ROOT);
        return normalized.contains("foursquare open places")
            || normalized.contains(" is listed as ")
            || description.contains(" > ");
    }

    private static String priceLabel(int priceLevel) {
        if (priceLevel <= 0) return "Free";
        return "$".repeat(Math.min(priceLevel, 3));
    }
}
