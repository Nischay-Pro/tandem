# Troubleshooting

| Symptom                                                   | Check                                                                                                                                                         |
| --------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `/extension/v1/health/ready` returns 503                  | The service can't reach PostgreSQL. Check `docker compose logs tandem-postgres`.                                                                              |
| The app shows planning sync waiting                       | The service is unreachable or `/extension/v1/` isn't routed. Budget sync is unaffected.                                                                       |
| Requests return 401 `sign_in_required`                    | The `x-actual-token` header is missing, expired, or rejected by Actual. Sign in again in the app.                                                             |
| Requests return 403 `budget_forbidden`                    | The signed-in Actual account can't open that budget.                                                                                                          |
| Requests return 409 `key_conflict` or `revision_conflict` | Another device updated the wrapped planning key or record revision first. Let the app pull the latest key or changes and merge; retry from the app.           |
| Requests return 429 `rate_limited`                        | A client exceeded the per-IP rate limit, or `TRUST_PROXY` in `.env` is unset/misconfigured so all clients behind a reverse proxy share one rate-limit bucket. |
| Requests return 503 `actual_unavailable`                  | `ACTUAL_SERVER_URL` is wrong or Actual is down.                                                                                                               |
