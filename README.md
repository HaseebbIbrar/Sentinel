<p align="center"><img src="docs/banner.png" alt="Sentinel: Crime Hotspot Intelligence" width="720"></p>

# Sentinel: Crime Hotspot Intelligence

An Android app (Java) with a Spring Boot backend (Java) that finds **crime hotspots with K-means clustering**
and forecasts **how risky each hotspot is at each hour of the week**. It supports the whole workflow from a
citizen's report to a closed case. Both models are written from scratch in plain Java and trained on our own
database. **No AI API or ML library is used anywhere.** An outside service (the City of Chicago open-data portal)
is used for one thing only: importing historical crime *records* into the database on first start.

## What it does

| Role | Signs in as | Can do |
|---|---|---|
| **Citizen** | signs up in the app | Report a crime (map pin, time, optional anonymity) · follow own reports · **Safety Radar** · hotspot map |
| **Investigating Officer** | created by admin | Own cases · update status · case notes · **crime-series check** · patrol route · hotspot map |
| **Station Supervisor (SHO)** | created by admin | Verify / reject the station's citizen reports (verifying opens a case) · assign officers · **patrol planner** |
| **Department Head (SP)** | created by admin | All stations · analytics dashboard · **retrain the models** · patrol planner for any station |
| **Administrator** | created by admin | Create and deactivate accounts · stations |

Officer accounts can't sign up themselves. Only the administrator creates them.

### The trained models (backend `ml/` package)

1. **K-means hotspot zones**: `KMeans.java` (k-means++ initialisation and Lloyd iterations, written from scratch).
   Every crime becomes a point in kilometres (`GeoUtil.toKm`). The trainer fits k = 4 … 28 and picks k with the
   **elbow method** on the inertia curve (`Elbow.java`, Kneedle rule); the **silhouette score** (`Silhouette.java`)
   of every k is reported as a quality check. Each zone gets a centre, a radius (75th-percentile
   distance), crime density, top crime types, busiest hour and day, and arrest rate.
2. **Time-aware risk forecaster**: `RiskForecaster.java`. For every zone and each of the 168 hours of the week,
   it learns the expected number of crimes, with Bayesian smoothing:
   `rate = (count + β·zone_avg) / (weeks + β)`. It is **evaluated on the most recent 4 weeks held out from training**
   and compared with a flat baseline; the error and the improvement are shown in the app.
3. **Patrol planner**: `PatrolPlanner.java`. Picks the zones with the most forecast crime for a shift and orders
   them into the shortest loop from the station (nearest-neighbour, then 2-opt).
4. **Support chat model**: `IntentClassifier.java`. A text classifier written from scratch: each message becomes
   a TF-IDF vector of word unigrams, word bigrams and character trigrams (so typos still match), and a softmax
   (multinomial logistic) regression trained with SGD and L2 regularisation picks one of 35 topics. It learns from
   about 1,000 example questions written for this app (`resources/chat/intents.txt`), is scored on 20 % of them held
   out from training, and retrains in under a second when the server starts. `ChatService` then answers from the
   app's live data: the user's own reports and cases, the station's review queue, and the hotspot forecast.

Verified citizen reports are added to the training data, so **retraining** (Department Head → Analytics) learns
from new incidents too.

### Signature features

* **Safety Radar**: an animated radar that shows real nearby hotspots at their true bearing and distance. The ring
  colour is the forecast risk for *this hour*, with an hour-by-hour chart for today and practical advice.
* **Crime-series detection**: on any case, finds past crimes of the same type within 1 km and 45 days, scores them
  by closeness in space, time and hour, and flags a possible series.
* **Forecast-driven patrol routes** drawn on the map with arrival times and the share of forecast crime covered.
* **Support chat** for every role: "status of my report", "is it safe here now", "pending reports", "my cases",
  "where should we patrol now", safety tips and how-to help. When it isn't sure, it offers the closest topics.

## Project layout

```
Sentinel/
├── app/                      Android app (Java, Material 3, OpenStreetMap via osmdroid, Retrofit)
│   └── src/main/java/com/sentinel/app/
│       ├── data/             API client, models, session
│       ├── ui/               17 screens (splash, login, role dashboards, map, radar, cases, …)
│       └── view/             RadarView (animated), BarChartView
├── backend/                  Spring Boot 3 REST API (Java 21, PostgreSQL, JWT)
│   └── src/main/java/com/sentinel/backend/
│       ├── ml/               KMeans, Silhouette, RiskForecaster, PatrolPlanner, GeoUtil  ← the models
│       ├── domain/ repo/     JPA entities and repositories
│       ├── service/          training, data import, reports, cases, patrol, analytics
│       └── web/              REST controllers + DTOs
└── docs/                     logo and banner
```

## Running it

**Requirements:** JDK 21, PostgreSQL (default port 5432), Android Studio.

1. **Database password.** Copy `backend/config/application.properties.example` to
   `backend/config/application.properties` and put your PostgreSQL password in it. The file is git-ignored.
   You don't need to create anything in PostgreSQL: the backend creates its own `sentinel` schema.
2. **Backend.** Open the `backend/` folder in Android Studio (File → Open), let Gradle sync, then run the
   **Sentinel Backend** run configuration (or `gradlew bootRun` in `backend/`). On the first start it creates the
   stations and demo accounts, imports about 60,000 crime records, and trains the first model (1–3 minutes).
   The API listens on port **8081**.
3. **App.** Open the `Sentinel/` folder in Android Studio and run **app**. By default it talks to the hosted backend
   (`https://sentinel-backend-cemz.onrender.com/`). To use the backend on your PC instead, tap the settings icon on
   the sign-in screen and set the server to `http://10.0.2.2:8081/` (emulator) or `http://<your PC's Wi-Fi IP>:8081/`
   (phone on the same Wi-Fi).

### Hosting the backend online (phone use without the PC)

`backend/Dockerfile` builds the backend into a container. It runs on Render's free web service with a free Neon
PostgreSQL database. Settings come from environment variables set in the host's dashboard, never from the repository:

| Variable | Value |
|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://<neon host>/<database>?sslmode=require` |
| `SPRING_DATASOURCE_USERNAME` | the Neon database user |
| `SPRING_DATASOURCE_PASSWORD` | the Neon database password |
| `SENTINEL_JWT_SECRET` | a long random value (Render's *Generate* button) |

The port comes from `$PORT`. On a free plan the server sleeps after a while without requests, so the first request
after a break takes about a minute. The model is stored in the database, so waking up does not retrain it.

### Starter accounts (created on first start)

| Role | Email | Password |
|---|---|---|
| Citizen (Ahmed Raza) | citizen@sentinel.test | Citizen@123 |
| More citizens | fatima@, hassan@, mehwish@, danish@, rabia@sentinel.test | Citizen@123 |
| Investigating Officer | officer1@sentinel.test … officer8@ | Officer@123 |
| Station Supervisor | supervisor1@sentinel.test … supervisor4@ | Super@123 |
| Department Head | head@sentinel.test | Head@123 |
| Administrator | admin@sentinel.test | Admin@123 |

The sign-in screen has quick sign-in buttons for these.

### Sample activity

On first start the backend also adds 40 citizen reports from six citizens over the last 30 days (9 waiting
for review, 6 rejected with a reason, 25 verified) and the 25 cases opened from them at every stage: unassigned,
assigned, in progress, solved and unsolved, with officers' notes. The people and their stories are fictional; the
places are real street corners in the data area. Turn it off with `sentinel.seed-sample-activity=false`.

### Tests

`backend/src/test/.../ModelsTest.java` checks the models on synthetic data with a known answer: K-means recovers
the planted clusters, the silhouette picks the true k, the forecaster learns a night-time pattern and beats the
flat baseline, and 2-opt never lengthens a route. Run them with the **Sentinel Backend Tests** configuration or
`gradlew test`.

## Data

Crime records come from the City of Chicago's *Crimes – 2001 to Present* open dataset (central Chicago, the most
recent ~60,000 incidents within a year). Chicago was chosen because it publishes detailed, geocoded incident data
openly. The four stations are fictional and placed inside the data area. Risk levels describe **places and hours**,
never people.
