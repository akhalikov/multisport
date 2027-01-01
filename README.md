# Multisport

A personal training engine. It reads one athlete's Garmin data and answers three questions every
morning: **How ready am I? What is today's session? What does the week look like?**

The plan covers several goals in a row: a long gravel time attempt, a sprint triathlon, then an
IRONMAN 70.3.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/superpowers/screenshots/2027-01-01-menu-today-dark.png">
  <img alt="The dashboard: the side menu, readiness, today's session and this week, with invented data" src="docs/superpowers/screenshots/2027-01-01-menu-today-light.png">
</picture>

## What it shows

- **Readiness**: go, easy or rest, with the reasons (training load, heart rate variability, sleep,
  and how the legs feel).
- **Today's session**: the planned steps, and whether to do the session. On a tired day it can
  offer an easier swap.
- **This week**: the sessions, day by day. A week that breaks a training rule is refused.
- **Fitness**: fitness, fatigue and form over time.
- **Plan**: the phases up to the next big goal, and the weeks ahead with hours per sport.
- **Easy vs hard**: how each week splits between easy and hard training.
- **Goals**: the races ahead, and the checkpoints on the way to the 70.3.

## How it works

```
Garmin ──▶ Backend (daily sync + training engine + JSON API) ◀──▶ Web dashboard
                                  ▲
                                  ▼
                               Postgres
```

- **[Backend](backend/README.md)**: Kotlin, Quarkus, jOOQ and Flyway. The training engine is plain
  Kotlin, with no database or web code in it. It computes the answers on every read.
  Three times a day it reads new data from Garmin's Personal API.
- **[Web](web/README.md)**: a desktop dashboard in React and TypeScript, with hand-drawn SVG charts.

One Docker image serves both. It runs on Railway.

## Run it locally

You need JDK 21, Node 22 and a running Docker.

**1. Write the login settings** (once). The login uses Strava, so put in the values of your own
[Strava API app](https://www.strava.com/settings/api), with `localhost` as its callback domain, and your
Strava athlete ID. The numbers below only let the backend start:

```bash
cat > backend/.env <<EOF
APP_URL=http://localhost:5173
SESSION_SECRET=$(openssl rand -hex 32)
STRAVA_CLIENT_ID=1
STRAVA_CLIENT_SECRET=change-me
STRAVA_ATHLETE_ID=1
EOF
```

**2. Start the backend** on http://localhost:8080. It starts its own Postgres in Docker and creates
the tables:

```bash
cd backend
./gradlew quarkusDev
```

**3. Start the dashboard** in a second terminal:

```bash
cd web
npm install
npm run dev
```

Open http://localhost:5173 in Chrome or Firefox and log in with Strava.

A new database has no athlete and no training data, so most panels show an error at first. That is
expected: the repo ships no personal data. To fill it with your own, insert a row into `athletes` and
add `GARMIN_API_KEY` to `backend/.env`. You create the key in
[Garmin Connect](https://connect.garmin.com/app/settings/personalApiToken). The sync runs at 07:30, 10:30
and 21:30, Warsaw time, or when you press **Sync now** in the dashboard.

## Run the tests

```bash
cd backend && ./gradlew build   # needs Docker
```

```bash
cd web && npm test
```

## Privacy

This repo holds code only. Training notes, health records and the athlete's own numbers are kept
outside it. GPS positions are never stored, not even in the database.

## Licence

[MIT](LICENSE)
