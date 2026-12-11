package com.discovervancouver.mobile.ui;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.transition.TransitionManager;

import com.discovervancouver.mobile.BuildConfig;
import com.discovervancouver.mobile.R;
import com.discovervancouver.mobile.api.RecommendationQuery;
import com.discovervancouver.mobile.data.DiscoveryPreferences;
import com.discovervancouver.mobile.data.PreferencesStore;
import com.discovervancouver.mobile.model.Recommendation;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;

import org.maplibre.android.MapLibre;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends AppCompatActivity {

    private static final long LOCATION_TIMEOUT_MILLIS = 10_000L;
    private static final String[] CATEGORY_VALUES = {
        null, "cafe", "food", "park", "study", "shopping", "nightlife"
    };
    private static final List<String> ATMOSPHERE_VALUES = List.of(
        "", "quiet", "social", "romantic", "lively", "outdoor"
    );
    private static final int[] CATEGORY_LABELS = {
        R.string.category_any, R.string.category_cafe, R.string.category_food,
        R.string.category_park, R.string.category_study, R.string.category_shopping,
        R.string.category_nightlife
    };
    private static final int[] ATMOSPHERE_LABELS = {
        R.string.atmosphere_any, R.string.atmosphere_quiet, R.string.atmosphere_social,
        R.string.atmosphere_romantic, R.string.atmosphere_lively, R.string.atmosphere_outdoor
    };

    private MainViewModel viewModel;
    private PreferencesStore preferencesStore;
    private RecommendationAdapter adapter;
    private NestedScrollView mainScroll;
    private MaterialCardView preferencesCard;
    private MaterialCardView stateCard;
    private Spinner categorySpinner;
    private Spinner atmosphereSpinner;
    private final List<String> atmosphereValues = new ArrayList<>(ATMOSPHERE_VALUES);
    private Spinner budgetSpinner;
    private MaterialSwitch indoorSwitch;
    private MaterialSwitch openOnlySwitch;
    private SeekBar walkingRangeSeekBar;
    private TextView walkingRangeLabel;
    private TextView locationStatus;
    private TextView stateTitle;
    private TextView messageView;
    private TextView resultsContext;
    private ProgressBar progressBar;
    private MaterialButton discoverButton;
    private MaterialButton moreFiltersButton;
    private MaterialButton retryButton;
    private View advancedFiltersContainer;
    private View resultsSection;
    private RecyclerView resultsList;
    private MapView discoveryMap;
    private MapLibreMap previewMap;
    private GeoJsonSource previewResultsSource;
    private boolean advancedFiltersVisible;
    private List<Recommendation> mapRecommendations = List.of();

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private CancellationSignal locationCancellationSignal;
    private LocationListener locationListener;
    private Runnable locationTimeout;

    private final ActivityResultLauncher<String> locationPermissionLauncher =
        registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> {
                if (LocationPermissionPolicy.afterRequest(granted)
                    == LocationPermissionPolicy.Action.USE_DEVICE_LOCATION) {
                    requestFreshLocation();
                } else {
                    locationStatus.setText(R.string.location_permission_denied);
                }
            }
        );

    private final ActivityResultLauncher<String>
        localNetworkPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> {
                if (granted) {
                    onDiscoverClicked();
                } else {
                    showError(getString(
                        R.string.local_network_permission_denied
                    ));
                }
            }
        );

    private final ActivityResultLauncher<Intent> mapLauncher =
        registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                Intent data = result.getData();
                if (data == null) {
                    return;
                }
                String placeId = data.getStringExtra(
                    RecommendationMapActivity.EXTRA_SELECTED_PLACE_ID
                );
                int position = adapter.positionOfPlace(placeId);
                if (position != RecyclerView.NO_POSITION) {
                    mainScroll.post(() -> {
                        RecyclerView.ViewHolder card =
                            resultsList.findViewHolderForAdapterPosition(position);
                        if (card == null) return;
                        Rect bounds = new Rect();
                        card.itemView.getDrawingRect(bounds);
                        mainScroll.offsetDescendantRectToMyCoords(card.itemView, bounds);
                        mainScroll.smoothScrollTo(0, bounds.top);
                    });
                }
            }
        );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MapLibre.getInstance(this);
        setContentView(R.layout.activity_main);

        preferencesStore = new PreferencesStore(this);
        viewModel = new ViewModelProvider(
            this,
            new MainViewModel.Factory(BuildConfig.API_BASE_URL)
        ).get(MainViewModel.class);

        bindViews();
        configureInputs();
        initializeMapPreview();
        viewModel.getState().observe(this, this::renderState);

        if (viewModel.isUsingDeviceLocation()) {
            locationStatus.setText(R.string.location_ready);
        }
    }

    private void bindViews() {
        mainScroll = findViewById(R.id.mainScroll);
        preferencesCard = findViewById(R.id.preferencesCard);
        stateCard = findViewById(R.id.stateCard);
        categorySpinner = findViewById(R.id.categorySpinner);
        atmosphereSpinner = findViewById(R.id.atmosphereSpinner);
        discoveryMap = findViewById(R.id.discoveryMap);
        budgetSpinner = findViewById(R.id.budgetSpinner);
        indoorSwitch = findViewById(R.id.indoorSwitch);
        openOnlySwitch = findViewById(R.id.openOnlySwitch);
        walkingRangeSeekBar = findViewById(R.id.walkingRangeSeekBar);
        walkingRangeLabel = findViewById(R.id.walkingRangeLabel);
        locationStatus = findViewById(R.id.locationStatus);
        stateTitle = findViewById(R.id.stateTitle);
        messageView = findViewById(R.id.messageView);
        resultsContext = findViewById(R.id.resultsContext);
        progressBar = findViewById(R.id.progressBar);
        discoverButton = findViewById(R.id.discoverButton);
        moreFiltersButton = findViewById(R.id.moreFiltersButton);
        retryButton = findViewById(R.id.retryButton);
        advancedFiltersContainer = findViewById(
            R.id.advancedFiltersContainer
        );
        resultsSection = findViewById(R.id.resultsSection);
        resultsList = findViewById(R.id.resultsList);

        adapter = new RecommendationAdapter(preferencesStore);
        resultsList.setLayoutManager(new LinearLayoutManager(this));
        resultsList.setAdapter(adapter);
    }

    private void configureInputs() {
        setSpinnerValues(
            budgetSpinner,
            List.of("Any budget", "Free", "Low", "Medium", "High")
        );

        DiscoveryPreferences preferences =
            preferencesStore.loadDiscoveryPreferences();
        setSpinnerValues(categorySpinner, labels(CATEGORY_LABELS));
        List<String> atmosphereLabels = labels(ATMOSPHERE_LABELS);
        String savedAtmosphere = preferences.atmosphere().trim();
        if (!savedAtmosphere.isEmpty()
            && !ATMOSPHERE_VALUES.contains(savedAtmosphere.toLowerCase(Locale.ROOT))) {
            atmosphereValues.add(savedAtmosphere);
            atmosphereLabels.add(savedAtmosphere);
        }
        setSpinnerValues(atmosphereSpinner, atmosphereLabels);
        applySavedPreferences(preferences);
        setAdvancedFiltersVisible(hasAdvancedPreferences(preferences));
        updateWalkingRangeLabel();
        walkingRangeSeekBar.setOnSeekBarChangeListener(
            new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(
                    SeekBar seekBar,
                    int progress,
                    boolean fromUser
                ) {
                    updateWalkingRangeLabel();
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) { }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) { }
            }
        );

        findViewById(R.id.locationButton).setOnClickListener(
            view -> requestLocation()
        );
        discoverButton.setOnClickListener(view -> onDiscoverClicked());
        retryButton.setOnClickListener(view -> onDiscoverClicked());
        moreFiltersButton.setOnClickListener(view -> {
            TransitionManager.beginDelayedTransition(preferencesCard);
            setAdvancedFiltersVisible(!advancedFiltersVisible);
        });
        findViewById(R.id.editFiltersButton).setOnClickListener(view -> {
            mainScroll.smoothScrollTo(0, 0);
            preferencesCard.requestFocus();
        });
        findViewById(R.id.expandMapButton).setOnClickListener(view -> openRecommendationMap());
    }

    private List<String> labels(int[] resources) {
        List<String> labels = new ArrayList<>();
        for (int resource : resources) {
            labels.add(getString(resource));
        }
        return labels;
    }

    private void setSpinnerValues(Spinner spinner, List<String> values) {
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(
            this,
            android.R.layout.simple_spinner_item,
            values
        );
        spinnerAdapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        );
        spinner.setAdapter(spinnerAdapter);
    }

    private void applySavedPreferences(DiscoveryPreferences preferences) {
        categorySpinner.setSelection(Math.max(0,
            Math.min(preferences.categoryPosition(), CATEGORY_VALUES.length - 1)));
        String savedAtmosphere = preferences.atmosphere().trim();
        int atmospherePosition = atmosphereValues.indexOf(savedAtmosphere.toLowerCase(Locale.ROOT));
        if (atmospherePosition < 0) atmospherePosition = atmosphereValues.indexOf(savedAtmosphere);
        atmosphereSpinner.setSelection(Math.max(0, atmospherePosition));
        budgetSpinner.setSelection(preferences.budgetPosition());
        indoorSwitch.setChecked(preferences.indoorPreferred());
        openOnlySwitch.setChecked(preferences.openOnly());
        walkingRangeSeekBar.setProgress(
            preferences.walkingRangeProgress()
        );
    }

    private boolean hasAdvancedPreferences(DiscoveryPreferences preferences) {
        return preferences.budgetPosition() != 0
            || preferences.indoorPreferred()
            || preferences.openOnly()
            || preferences.walkingRangeProgress()
                != DiscoveryPreferences.defaults().walkingRangeProgress();
    }

    private void setAdvancedFiltersVisible(boolean visible) {
        advancedFiltersVisible = visible;
        advancedFiltersContainer.setVisibility(
            visible ? View.VISIBLE : View.GONE
        );
        moreFiltersButton.setText(
            visible ? R.string.hide_filters : R.string.more_filters
        );
    }

    private void requestLocation() {
        boolean alreadyGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;
        if (LocationPermissionPolicy.beforeRequest(alreadyGranted)
            == LocationPermissionPolicy.Action.USE_DEVICE_LOCATION) {
            requestFreshLocation();
            return;
        }

        locationPermissionLauncher.launch(
            Manifest.permission.ACCESS_COARSE_LOCATION
        );
    }

    @SuppressWarnings("deprecation")
    private void requestFreshLocation() {
        if (ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        cancelLocationRequest();
        LocationManager manager = (LocationManager) getSystemService(
            Context.LOCATION_SERVICE
        );
        String provider = availableProvider(manager);
        if (provider == null) {
            locationStatus.setText(R.string.location_services_disabled);
            return;
        }

        locationStatus.setText(R.string.location_finding);
        locationTimeout = () -> {
            cancelLocationRequest();
            useLastKnownLocationOrDefault(manager);
        };
        mainHandler.postDelayed(locationTimeout, LOCATION_TIMEOUT_MILLIS);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            locationCancellationSignal = new CancellationSignal();
            manager.getCurrentLocation(
                provider,
                locationCancellationSignal,
                getMainExecutor(),
                location -> handleFreshLocation(manager, location)
            );
            return;
        }

        locationListener = new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                handleFreshLocation(manager, location);
            }

            @Override
            public void onStatusChanged(
                String provider,
                int status,
                Bundle extras
            ) { }

            @Override
            public void onProviderEnabled(String provider) { }

            @Override
            public void onProviderDisabled(String provider) {
                handleFreshLocation(manager, null);
            }
        };
        manager.requestSingleUpdate(
            provider,
            locationListener,
            Looper.getMainLooper()
        );
    }

    private String availableProvider(LocationManager manager) {
        if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            return LocationManager.NETWORK_PROVIDER;
        }
        if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            return LocationManager.GPS_PROVIDER;
        }
        return null;
    }

    private void handleFreshLocation(
        LocationManager manager,
        Location location
    ) {
        cancelLocationRequest();
        if (location == null) {
            useLastKnownLocationOrDefault(manager);
            return;
        }
        viewModel.updateLocation(
            location.getLatitude(),
            location.getLongitude()
        );
        locationStatus.setText(R.string.location_ready);
        updateMapPreview();
    }

    private void useLastKnownLocationOrDefault(LocationManager manager) {
        if (ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) != PackageManager.PERMISSION_GRANTED) {
            locationStatus.setText(R.string.location_default);
            return;
        }

        Location networkLocation = manager.getLastKnownLocation(
            LocationManager.NETWORK_PROVIDER
        );
        Location gpsLocation = manager.getLastKnownLocation(
            LocationManager.GPS_PROVIDER
        );
        Location location = newerLocation(networkLocation, gpsLocation);
        if (location == null) {
            locationStatus.setText(R.string.location_unavailable);
            return;
        }

        viewModel.updateLocation(
            location.getLatitude(),
            location.getLongitude()
        );
        locationStatus.setText(R.string.location_last_known);
        updateMapPreview();
    }

    private Location newerLocation(Location first, Location second) {
        if (first == null) return second;
        if (second == null) return first;
        return first.getTime() >= second.getTime() ? first : second;
    }

    private void cancelLocationRequest() {
        if (locationTimeout != null) {
            mainHandler.removeCallbacks(locationTimeout);
            locationTimeout = null;
        }
        if (locationCancellationSignal != null) {
            locationCancellationSignal.cancel();
            locationCancellationSignal = null;
        }
        if (locationListener != null) {
            LocationManager manager = (LocationManager) getSystemService(
                Context.LOCATION_SERVICE
            );
            manager.removeUpdates(locationListener);
            locationListener = null;
        }
    }

    private void onDiscoverClicked() {
        if (needsLocalNetworkPermission()) {
            localNetworkPermissionLauncher.launch(
                Manifest.permission.ACCESS_LOCAL_NETWORK
            );
            return;
        }

        DiscoveryPreferences preferences = currentPreferences();
        preferencesStore.saveDiscoveryPreferences(preferences);
        RecommendationQuery query = new RecommendationQuery(
            viewModel.getLatitude(),
            viewModel.getLongitude(),
            selectedCategory(),
            indoorSwitch.isChecked() ? Boolean.TRUE : null,
            walkingMinutes(),
            selectedValue(budgetSpinner, "Any budget"),
            selectedAtmosphere(),
            openOnlySwitch.isChecked(),
            10
        );
        viewModel.loadRecommendations(query);
    }

    private DiscoveryPreferences currentPreferences() {
        String atmosphere = selectedAtmosphere();
        return new DiscoveryPreferences(
            categorySpinner.getSelectedItemPosition(),
            budgetSpinner.getSelectedItemPosition(),
            atmosphere == null ? "" : atmosphere,
            indoorSwitch.isChecked(),
            openOnlySwitch.isChecked(),
            walkingRangeSeekBar.getProgress()
        );
    }

    private String selectedCategory() {
        return CATEGORY_VALUES[categorySpinner.getSelectedItemPosition()];
    }

    private String selectedAtmosphere() {
        int position = atmosphereSpinner.getSelectedItemPosition();
        return position > 0 ? atmosphereValues.get(position) : null;
    }

    private boolean needsLocalNetworkPermission() {
        return BuildConfig.DEBUG
            && Build.VERSION.SDK_INT >= 37
            && ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_LOCAL_NETWORK
            ) != PackageManager.PERMISSION_GRANTED;
    }

    private void renderState(DiscoveryUiState state) {
        switch (state.status()) {
            case IDLE -> {
                setLoading(false);
                stateCard.setVisibility(View.GONE);
                resultsSection.setVisibility(View.GONE);
            }
            case LOADING -> showLoading();
            case SUCCESS -> showResults(state.recommendations());
            case ERROR -> showError(getString(
                R.string.recommendations_error,
                state.errorMessage()
            ));
        }
    }

    private void showLoading() {
        setLoading(true);
        resultsSection.setVisibility(View.GONE);
        stateCard.setVisibility(View.VISIBLE);
        stateTitle.setText(R.string.loading_title);
        messageView.setText(R.string.loading_message);
        progressBar.setVisibility(View.VISIBLE);
        retryButton.setVisibility(View.GONE);
    }

    private void showResults(List<Recommendation> recommendations) {
        setLoading(false);
        adapter.submitList(recommendations);
        mapRecommendations = recommendations;
        updateMapPreview();
        progressBar.setVisibility(View.GONE);
        retryButton.setVisibility(View.GONE);

        if (recommendations.isEmpty()) {
            resultsSection.setVisibility(View.GONE);
            stateCard.setVisibility(View.VISIBLE);
            stateTitle.setText(R.string.no_results_title);
            messageView.setText(R.string.no_results);
            return;
        }

        stateCard.setVisibility(View.GONE);
        resultsSection.setVisibility(View.VISIBLE);
        resultsContext.setText(resultContext(recommendations.size()));
        mainScroll.post(() -> mainScroll.smoothScrollTo(
            0,
            resultsSection.getTop()
        ));
    }

    private void showError(String message) {
        setLoading(false);
        adapter.submitList(List.of());
        mapRecommendations = List.of();
        updateMapPreview();
        resultsSection.setVisibility(View.GONE);
        stateCard.setVisibility(View.VISIBLE);
        stateTitle.setText(R.string.error_title);
        messageView.setText(message);
        progressBar.setVisibility(View.GONE);
        retryButton.setVisibility(View.VISIBLE);
    }

    private String resultContext(int count) {
        List<String> parts = new ArrayList<>();
        parts.add(getResources().getQuantityString(
            R.plurals.result_count,
            count,
            count,
            getString(
                viewModel.isUsingDeviceLocation()
                    ? R.string.current_location_short
                    : R.string.downtown_vancouver_short
            )
        ));
        if (selectedCategory() != null) {
            parts.add(titleCase(selectedCategory()));
        }
        if (selectedAtmosphere() != null) {
            parts.add(titleCase(selectedAtmosphere()));
        }
        parts.add(getString(R.string.within_walking_minutes, walkingMinutes()));
        return String.join(" · ", parts);
    }

    private String titleCase(String value) {
        return value.substring(0, 1).toUpperCase(Locale.ROOT)
            + value.substring(1);
    }

    private String selectedValue(Spinner spinner, String emptyLabel) {
        String selected = spinner.getSelectedItem().toString();
        return selected.equals(emptyLabel)
            ? null
            : selected.toLowerCase(Locale.ROOT);
    }

    private int walkingMinutes() {
        return walkingRangeSeekBar.getProgress() + 5;
    }

    private void updateWalkingRangeLabel() {
        walkingRangeLabel.setText(getResources().getQuantityString(
            R.plurals.walking_range,
            walkingMinutes(),
            walkingMinutes()
        ));
    }

    private void setLoading(boolean loading) {
        discoverButton.setEnabled(!loading);
        retryButton.setEnabled(!loading);
    }

    private void initializeMapPreview() {
        discoveryMap.onCreate(null);
        discoveryMap.getMapAsync(map -> {
            map.getUiSettings().setAllGesturesEnabled(false);
            map.addOnMapClickListener(point -> {
                openRecommendationMap();
                return true;
            });
            map.setStyle(BuildConfig.MAP_STYLE_URL, style -> {
                previewMap = map;
                previewResultsSource = RecommendationMapLayers.addResults(style, List.of());
                updateMapPreview();
            });
        });
    }

    private void updateMapPreview() {
        if (previewResultsSource == null) return;
        List<Feature> features = RecommendationMapLayers.features(mapRecommendations);
        previewResultsSource.setGeoJson(FeatureCollection.fromFeatures(features));
        LatLng center = new LatLng(viewModel.getLatitude(), viewModel.getLongitude());
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        RecommendationMapLayers.frame(discoveryMap, previewMap, features, center, padding);
    }

    private void openRecommendationMap() {
        mapLauncher.launch(RecommendationMapActivity.createIntent(
            this, mapRecommendations, viewModel.getLatitude(), viewModel.getLongitude()));
    }

    @Override
    protected void onStart() {
        super.onStart();
        discoveryMap.onStart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        discoveryMap.onResume();
        if (adapter != null) {
            adapter.refreshFavourites();
        }
    }

    @Override
    protected void onPause() {
        discoveryMap.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        discoveryMap.onStop();
        super.onStop();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        discoveryMap.onLowMemory();
    }

    @Override
    protected void onDestroy() {
        discoveryMap.onDestroy();
        cancelLocationRequest();
        super.onDestroy();
    }
}
