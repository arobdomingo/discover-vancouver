# Recommendation evaluation

The repository includes a repeatable black-box evaluation that sends 150
requests to a running backend. It combines five Vancouver neighbourhoods, all
six Android discovery categories, and default, indoor, free, quiet, and
open-only variants.

Start MongoDB and the API, then run:

```bash
docker compose up -d
RATE_LIMIT_REQUESTS_PER_MINUTE=600 mvn spring-boot:run

./scripts/evaluate-recommendations.rb
```

The evaluator prints a summary and writes `output/recommendation-evaluation.json`
plus `output/recommendation-evaluation-queries.json`. The second file includes
query keys, request parameters, status, and the full ranked results.
Use `RECOMMENDATION_EVALUATION_BASE_URL` to point at another backend,
`RECOMMENDATION_EVALUATION_OUTPUT` to save a separate comparison run, or
`RECOMMENDATION_EVALUATION_DETAILS` to set the detailed output path explicitly.
The raised rate limit is for the evaluation server session.

The report measures HTTP failures, empty queries, latency, top-result success,
precision at five, category violations, unknown price/hour exposure, and a
nightlife-specific taxonomy check. These metrics are regression indicators;
they do not replace review of individual results.

## Review-based ranking evaluation

The [calibration judgments](../data/evaluation/recommendation-judgments.json)
cover six searches. They were assessed by Codex from the captured place evidence,
with ranking scores and recommendation explanations hidden during review.
Use the query intent, place name, description, source, and available metadata.
Assign `2` for a strong fit, `1` for a plausible fit, `0` for a poor fit,
or `null` when evidence is insufficient. Record a short reason for each grade.
Do not treat an API flag as independent confirmation of hours or public access.

Score an existing capture without another API run:

```bash
ruby scripts/recommendation-judgments.rb \
  output/recommendation-evaluation-queries.json \
  data/evaluation/recommendation-judgments.json
```

To include the same scoring in a fresh summary:

```bash
RECOMMENDATION_EVALUATION_JUDGMENTS=data/evaluation/recommendation-judgments.json \
RECOMMENDATION_EVALUATION_OUTPUT=output/recommendation-experiment.json \
./scripts/evaluate-recommendations.rb
```

Compare top-one and top-five counts, both overall and by query. The report keeps
poor fits, uncertain fits, unjudged places, and empty responses distinct. Add
judgments for new places before interpreting a change in strong-fit counts.
Grades are keyed by query and place ID. If you rebuild the dataset and IDs
change, verify place identities before moving the grades. Keep the dataset and
search conditions comparable, and use a separate reviewed set to validate
changes after tuning on this sample.
