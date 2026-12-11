package com.discovervancouver.mobile.ui;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.discovervancouver.mobile.BuildConfig;
import com.discovervancouver.mobile.R;
import com.discovervancouver.mobile.api.FeedbackReporter;
import com.discovervancouver.mobile.data.PreferencesStore;
import com.discovervancouver.mobile.model.Recommendation;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;

public final class RecommendationAdapter
    extends RecyclerView.Adapter<RecommendationAdapter.ViewHolder> {

    private static final int FEATURED_COUNT = 5;

    private final List<Recommendation> recommendations = new ArrayList<>();
    private final PreferencesStore preferencesStore;

    public RecommendationAdapter(PreferencesStore preferencesStore) {
        this.preferencesStore = preferencesStore;
    }

    public void submitList(List<Recommendation> newRecommendations) {
        int previousSize = recommendations.size();
        recommendations.clear();
        if (previousSize > 0) {
            notifyItemRangeRemoved(0, previousSize);
        }
        recommendations.addAll(newRecommendations);
        if (!newRecommendations.isEmpty()) {
            notifyItemRangeInserted(0, newRecommendations.size());
        }
    }

    public int positionOfPlace(String placeId) {
        for (int index = 0; index < recommendations.size(); index++) {
            if (recommendations.get(index).getPlaceId().equals(placeId)) {
                return index;
            }
        }
        return RecyclerView.NO_POSITION;
    }

    public void refreshFavourites() {
        notifyItemRangeChanged(0, recommendations.size());
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(
        @NonNull ViewGroup parent,
        int viewType
    ) {
        View view = LayoutInflater.from(parent.getContext())
            .inflate(R.layout.item_recommendation, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
        @NonNull ViewHolder holder,
        int position
    ) {
        Recommendation recommendation = recommendations.get(position);
        Context context = holder.itemView.getContext();
        boolean featured = position < FEATURED_COUNT;
        int rankColor = ContextCompat.getColor(context,
            featured ? R.color.featured_rank : R.color.standard_rank);
        holder.card.setStrokeColor(ContextCompat.getColor(context,
            featured ? R.color.featured_border : R.color.mist));
        holder.match.setVisibility(position == 0 ? View.VISIBLE : View.GONE);
        holder.actions.setVisibility(featured ? View.VISIBLE : View.GONE);
        holder.rank.setTextColor(featured ? Color.WHITE : rankColor);
        holder.rank.setBackground(featured ? rankBackground(rankColor) : null);

        holder.rank.setText(context.getString(
            R.string.recommendation_rank,
            position + 1
        ));
        holder.match.setText(R.string.top_pick);
        holder.name.setText(!featured && preferencesStore.isFavourite(recommendation.getPlaceId())
            ? context.getString(R.string.favourite_place_name, recommendation.getName())
            : recommendation.getName());
        bindHours(holder, recommendation, context);
        holder.meta.setText(RecommendationCardFormatter.metadata(
            recommendation
        ));
        holder.description.setText(
            RecommendationCardFormatter.friendlyDescription(recommendation)
        );
        String reason = recommendation.getReasons().isEmpty()
            ? context.getString(R.string.default_recommendation_reason)
            : recommendation.getReasons().get(0);
        holder.reason.setText(featured
            ? context.getString(R.string.recommendation_reason, reason)
            : reason);
        updateSaveButton(holder.saveButton, recommendation);

        holder.saveButton.setOnClickListener(view -> {
            boolean saved = preferencesStore.toggleFavourite(
                recommendation.getPlaceId()
            );
            FeedbackReporter.report(
                BuildConfig.API_BASE_URL,
                recommendation.getPlaceId(),
                saved
                    ? FeedbackReporter.EventType.FAVORITED
                    : FeedbackReporter.EventType.UNFAVORITED
            );
            updateSaveButton(holder.saveButton, recommendation);
            Toast.makeText(
                context,
                saved ? R.string.favourite_saved : R.string.favourite_removed,
                Toast.LENGTH_SHORT
            ).show();
        });
        holder.directionsButton.setOnClickListener(
            view -> openDirections(context, recommendation)
        );
        holder.itemView.setOnClickListener(view -> {
            Intent intent = new Intent(context, PlaceDetailActivity.class);
            intent.putExtra(
                PlaceDetailActivity.EXTRA_RECOMMENDATION,
                recommendation
            );
            context.startActivity(intent);
        });
    }

    private void bindHours(
        ViewHolder holder,
        Recommendation recommendation,
        Context context
    ) {
        int label = !recommendation.isHoursKnown()
            ? R.string.unknown_hours_status
            : recommendation.isOpenNow()
                ? R.string.open_status
                : R.string.closed_status;
        int color = !recommendation.isHoursKnown()
            ? R.color.muted
            : recommendation.isOpenNow() ? R.color.success : R.color.closed;
        holder.openStatus.setText(label);
        holder.openStatus.setTextColor(ContextCompat.getColor(context, color));
    }

    private void updateSaveButton(
        MaterialButton button,
        Recommendation recommendation
    ) {
        boolean saved = preferencesStore.isFavourite(
            recommendation.getPlaceId()
        );
        button.setText(saved ? R.string.saved_favourite : R.string.save_favourite);
        button.setIconResource(saved
            ? android.R.drawable.btn_star_big_on
            : android.R.drawable.btn_star_big_off
        );
    }

    private GradientDrawable rankBackground(int color) {
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(color);
        return background;
    }

    private void openDirections(
        Context context,
        Recommendation recommendation
    ) {
        FeedbackReporter.report(
            BuildConfig.API_BASE_URL,
            recommendation.getPlaceId(),
            FeedbackReporter.EventType.DIRECTIONS_OPENED
        );
        Uri directions = Uri.parse(
            "https://www.google.com/maps/dir/?api=1"
        ).buildUpon()
            .appendQueryParameter(
                "destination",
                recommendation.getLatitude() + "," + recommendation.getLongitude()
            )
            .appendQueryParameter("travelmode", "walking")
            .build();
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, directions));
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(
                context,
                R.string.maps_unavailable,
                Toast.LENGTH_LONG
            ).show();
        }
    }

    @Override
    public int getItemCount() {
        return recommendations.size();
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        private final MaterialCardView card;
        private final TextView rank;
        private final TextView match;
        private final TextView name;
        private final TextView openStatus;
        private final TextView meta;
        private final TextView description;
        private final TextView reason;
        private final View actions;
        private final MaterialButton saveButton;
        private final MaterialButton directionsButton;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.recommendationCard);
            rank = itemView.findViewById(R.id.placeRank);
            match = itemView.findViewById(R.id.placeMatch);
            name = itemView.findViewById(R.id.placeName);
            openStatus = itemView.findViewById(R.id.openStatus);
            meta = itemView.findViewById(R.id.placeMeta);
            description = itemView.findViewById(R.id.placeDescription);
            reason = itemView.findViewById(R.id.placeReason);
            actions = itemView.findViewById(R.id.cardActions);
            saveButton = itemView.findViewById(R.id.saveButton);
            directionsButton = itemView.findViewById(R.id.cardDirectionsButton);
        }
    }
}
