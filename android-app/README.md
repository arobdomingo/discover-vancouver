# Discover Vancouver Android app

This module is the native Java client for the Spring Boot backend in the
repository root.

## Implemented

- A discovery flow with emoji-labelled category and atmosphere dropdowns plus progressive
  budget, walking range, indoor, and open-now filters.
- A fresh coarse-location request with timeout, last-known, disabled-service,
  permission-denied, and downtown Vancouver fallback paths.
- An HTTP client that calls `GET /api/recommendations` and parses its JSON.
- Orange-accented cards with save and directions actions for the top five,
  simpler cards for the remaining places, and dedicated loading, empty, and retry states.
- A pinned MapLibre preview that opens a full-screen interactive map with ranked markers,
  automatic result bounds, place previews, navigation to place details, and
  selection continuity when returning to the result list.
- A details screen showing the address, tags, and every recommendation reason.
- Persisted filters and favourite place IDs.
- Walking directions through the user's available maps or browser app.
- A downtown neighbourhood passport. Mark a place as visited in its details.
  The first visit in each of the five areas unlocks it on the full-screen map.
  Tap the passport progress button to see all five areas. Visits and progress
  are stored on the device.
- ViewModel-owned result state that survives activity recreation.
- Anonymous viewed, favourite, unfavourite, and directions-opened events that
  fail silently if analytics are unavailable.

The UI does not calculate recommendations. It gathers preferences and displays
the backend's response. This preserves the architecture from the original plan:

```text
Android UI -> HTTP/JSON -> Spring Boot -> MongoDB/weather
```

## Running it locally

1. Install Android Studio and its Android 37 SDK.
2. Open the `android-app` directory in Android Studio and let Gradle sync.
3. From the repository root, start MongoDB with `docker compose up -d`.
4. Start the backend with `mvn spring-boot:run`.
5. Run the Android app on an emulator.
6. On Android 17/API 37, allow nearby-device access when prompted. The debug
   build needs this permission only to reach the local development server.

The debug build uses `http://10.0.2.2:8080/`. Android emulators reserve
`10.0.2.2` as an alias for the development computer's localhost. A physical
phone instead needs the Mac's LAN IP in the debug `API_BASE_URL` inside
`app/build.gradle`.

Map tiles use OpenFreeMap's OpenStreetMap-derived Liberty style during
development. Set `DISCOVER_VANCOUVER_MAP_STYLE_URL` before a release build to
use a different production tile provider or a self-hosted style.

Passport boundaries use the approved preview geometry derived from City of
Vancouver [local areas](https://opendata.vancouver.ca/explore/assets/local-area-boundary/),
[business districts](https://opendata.vancouver.ca/explore/dataset/business-improvement-areas-bia/),
and [zoning polygons](https://opendata.vancouver.ca/explore/assets/zoning-districts-and-labels/).
Contains information licensed under the Open Government Licence – Vancouver.

## Code tour

- `MainActivity` coordinates the form, runtime permissions, and fresh location
  request.
- `MainViewModel` owns loading, result, and error state across configuration
  changes.
- `RecommendationRepository` is the UI-independent network boundary.
- `PreferencesStore` persists discovery filters and favourite IDs.
- `RecommendationQuery` translates the form into backend query parameters.
- `RecommendationApiClient` performs network work off the main thread.
- `Recommendation` translates each JSON object into a Java object.
- `RecommendationAdapter` binds those objects to scrolling result cards.
- `RecommendationMapActivity` displays the same results as interactive map
  markers without making another backend request.
- `PlaceDetailActivity` displays the selected result without another request.
- `FeedbackReporter` sends anonymous product events away from the UI thread.

## Next Android work

Add offline result caching, automated emulator UI tests, production API
configuration, and release monitoring.
