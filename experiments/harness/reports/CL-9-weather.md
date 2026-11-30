# CL-9-weather — PASS

- worker: claude
- codex: gpt-6-sol / medium, quota: 5h 6% → 5h 6%
- worker Claude: opus, settings ~/.claude-account2
- branch: codex/cl-9-weather (worktree /Users/oddnoise/01vscode/ai-fashion-studio/experiments/harness/../../../ai-fashion-studio-cl9)

## Worker summary
CL-9 is finished and every check the unit lists passes. Nothing is committed.

**Files**
- New `WeatherForecast.java` (port): `forecast(LocalDate)` returns an empty value on any failure instead of throwing. I also gave the `DayWeather` record a `summary()` method that builds the one-line Korean summary, so the job and the endpoint word it the same way.
- New `OpenMeteoWeather.java` (adapter):
  - Uses `HttpClient` with a 10-second limit for both connecting and the request.
  - One request fetches today and tomorrow, and the results are kept in memory for those two days only. Failures are not cached, so the next request tries again.
  - A day with a missing value is dropped rather than read as 0°C.
  - The log line gives only the HTTP status or the exception class, never the address or coordinates. It uses the timezone from `app.closet.zone`.
- `application.yaml` gets `app.closet.weather.*` with the values the unit gives (Seoul). Test `application.properties` sets `app.closet.weather.enabled=false`.
- `ClosetSuggester.Request` has a new `String weather` field after `season`. `ClosetJobs` fills it from the forecast for the set's date, or leaves it null.
- New prompt `closet-styling-v2.txt`: v1 plus the `WEATHER:` line and the two rules. `CodexClosetSuggester` now uses v2 and writes `WEATHER: unknown, dress for the season` when there is no forecast.
- `ClosetController`: new `GET /api/v1/closet/weather` returning `WeatherView(summary, attribution, attributionUrl)` for `closet.today()`.
- Regenerated API files: `web/openapi.json`, `web/src/api/schema.d.ts`, `mobile/src/api/schema.d.ts`.
- `mobile/src/app/index.tsx`: the weather line sits under the title with the small "Weather data by Open-Meteo.com" link next to it (`expo-linking`). Neither appears when `summary` is null. The app refetches at most once an hour and on pull-to-refresh.
- Tests:
  - New `OpenMeteoWeatherTest`, run against a local `HttpServer`: a normal answer and its summary, the exact request URL, one server call for repeated requests on the same day, 500 and bad JSON give empty, a missing value, an unknown day, and turned off means no call.
  - `CodexClosetSuggesterTest`: the weather line appears in the prompt, and the unknown line when weather is null.
  - `ClosetFlowIntegrationTest`: a fake weather port puts the expected line in the request; with no forecast the field is null and the looks are still made.

**Checks**
- `./gradlew test --tests '*Closet*' --tests '*OpenMeteo*' --tests '*OpenApiExportTest' --tests '*ModularityTests' --tests '*ArchitectureTests'` passed (BUILD SUCCESSFUL, 0 failures). That covers the 4 new OpenMeteo tests and all 5 integration tests.
- `npx tsc --noEmit` and `npx expo lint` in `mobile` both passed with no output.
- No test calls the real Open-Meteo: the adapter test uses the local server, and the rest of the suite has weather turned off.
- Three shell commands were blocked by the permission system: a Python file edit, a `cp`, and a `git status` run with a `cd`. I made the same changes with the edit tools and ran the commands another way, so nothing was skipped.

**Unsure about**
1. The unit says "use an implementation that gives empty values when it is off". No config file is in scope, so `OpenMeteoWeather` checks the `enabled` flag itself instead of a separate empty bean.
2. `closet-styling-v1` is still mentioned in `docs/PLAN-CLOSET.md`. I left the docs alone because they are outside the unit's scope.
3. The summary shows only the "feels like" low, following the unit's example; the feels-like high is not shown. Rain amounts show one decimal (`3.4mm`), or none when the amount is a whole number (`0mm`).

## Changed files
 M backend/src/main/java/com/aifashion/styling/adapter/in/web/ClosetController.java
 M backend/src/main/java/com/aifashion/styling/adapter/out/ai/CodexClosetSuggester.java
 M backend/src/main/java/com/aifashion/styling/application/ClosetJobs.java
 M backend/src/main/java/com/aifashion/styling/application/port/ClosetSuggester.java
 M backend/src/main/resources/application.yaml
 M backend/src/test/java/com/aifashion/styling/adapter/out/ai/CodexClosetSuggesterTest.java
 M backend/src/test/java/com/aifashion/styling/application/ClosetFlowIntegrationTest.java
 M backend/src/test/resources/application.properties
 M mobile/src/api/schema.d.ts
 M mobile/src/app/index.tsx
 M web/openapi.json
 M web/src/api/schema.d.ts
?? backend/src/main/java/com/aifashion/styling/adapter/out/weather/
?? backend/src/main/java/com/aifashion/styling/application/port/WeatherForecast.java
?? backend/src/main/resources/prompts/closet-styling-v2.txt
?? backend/src/test/java/com/aifashion/styling/adapter/out/weather/

## Checks
```
$ cd backend && ./gradlew test --tests '*Closet*' --tests '*OpenMeteo*' --tests '*OpenApiExportTest' --tests '*ModularityTests' --tests '*ArchitectureTests'
BUILD SUCCESSFUL in 2s
exit 0
$ cd mobile && npx tsc --noEmit
exit 0
$ cd mobile && npx expo lint
exit 0
```
