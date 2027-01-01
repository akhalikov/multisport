# 0020 — Register time off, and let it win over readiness

- **Status**: Accepted
- **Date**: 2027-01-01

## Context

Artur wants to register periods without training, such as sickness, travel or a family event, so that the
app shows the full picture.

Today the app only sees the load fall. This gives two wrong answers:

- **During a break it can say "Go".** When the last 7 days are under 0.8 of the usual week, the engine says
  "Fresh — fine for quality if the plan says so." It says the same on the first day back.
- **The charts show a gap without a reason.**

The app must not judge health. It never says that Artur is ill or has recovered. He sets both dates.

## Decision

**Artur registers periods of "Time off" with a type and dates. On a day without training, the daily call is
"Off", whatever the readiness numbers say. After a longer break the first days back stay easy. The training
numbers themselves do not change.**

### Name and types

The app calls it **Time off**. "Periods without training" is not quite true for travel, and it is long for a
button. The type says why, and it also decides what the app does:

| Type | Training on these days | Daily call |
|---|---|---|
| Sickness, Injury, Family, Other | No | Off |
| Travel | Possible | As usual, from readiness |

If a trip leaves no room for training, register it as Other. If some training is possible on a family day,
do not register the day. There is no extra switch for this.

![The form](../superpowers/screenshots/2027-01-01-time-off-form-light.png)

### Dates

- The first and last day both belong to the period. One day is fine.
- **No end date yet** is allowed. The period then runs until today, and grows by one day each day.
  **"I'm back today"** sets the last day to yesterday. On the first day this button is hidden; delete the
  period instead. The app never ends a period by itself.
- **Past periods** can be added at any time. **Future periods** need a last day.
- **Overlap:** two different types may overlap, for example sickness during travel. On such a day
  "no training" wins. Two periods of the same type may not overlap: the app refuses the second one.
- Every period can be edited and deleted.

### During the period

![A day off](../superpowers/screenshots/2027-01-01-time-off-day-off-light.png)

- **Readiness** shows "Off", the type and the start date. The question about the legs is hidden. "Why" shows
  only the time off, because advice such as "make today easy" makes no sense on that day.
- **Today's session** keeps its text and gets the call "Off". There is no swap, not even an easy walk.
- **This week** marks each day with the type. The sessions stay as the coach wrote them. The app does not
  track done or missed sessions yet. When it does, a session on a day off must not count as missed.
- **An activity on a day off** still counts as load. It happened, so the numbers include it.

### Charts

![The charts and the list](../superpowers/screenshots/2027-01-01-time-off-charts-light.png)

- The days are shaded with the type on top, in both charts. The daily value shows the type too.
- Fitness, fatigue and form do not change. Fitness really does fall without training.
- The list of all periods sits under the charts. Periods are added, edited and deleted there.

### The first days back

![The first days back](../superpowers/screenshots/2027-01-01-time-off-first-days-back-light.png)

After **3 or more** days without training, the verdict is **Easy at best** for as many days as the break
lasted, **7 at most**. "Why" says "Day 3 of 7 back after 9 days off." Days off that follow each other count as
one break, also when the types differ. A worse verdict (Rest) still wins. Travel does not count as a break.

This is a training rule about load. It is the same for a family event and for sickness, and it says nothing
about health. The numbers 3 and 7 are our choice, not science. They are close to common advice:
[TrainingPeaks](https://www.trainingpeaks.com/blog/how-to-get-sick-like-a-pro/) keeps the first two to three
days easy, and [The Conversation](https://theconversation.com/ive-been-sick-when-can-i-start-exercising-again-233130)
says that the way back may take about as long as the break.

### What does not change

- **The season plan.** Hours per week and recovery weeks stay as they are, also in a week off.
- **Gates.** Their target months do not move.
- **The weekly rules.** A week can still hold sessions on days off.

### What the coach will read later

The coach will get the type, the dates and the number of days: every period in the last 6 weeks and every
future one. **It will not get the note.** The note can hold health details, and the coach does not need them
to plan. The coach's own ADR decides how it plans around a period.

### Private data

Periods and notes live only in the database, behind the login. Notes are never logged, and no error message
repeats them. Tests, fixtures and screenshots use invented periods.

## Alternatives considered

- **Sickness only.** Travel and family events leave the same gap in the charts.
- **All types mean "no training".** Simpler, but the app would say "Off" on a trip with a run in the plan.
- **A "can I train?" switch on each period.** It fits every case, but it is one more question each time. Add
  it if the types turn out too coarse.
- **Find breaks automatically.** The app could only guess the reason, and that is close to judging health.
- **Freeze fitness during a break.** The chart would look better than the truth, and the return too hard.
- **Move or delete the planned sessions.** The plan would stop saying what was planned (ADR 0016).
- **No rule for the first days back.** The app would say "Fresh" on day one after two weeks off.

## Consequences

- The daily advice is right during a break, and the charts explain themselves.
- **The return can stay slow after the easy days.** A long break lowers the "usual week", so a normal week
  then looks like a load spike. Example: 400 TSS a week, 10 days off, 7 easy days at half load, then one
  normal week. That week is 1.9 times the usual one, and the existing rule says "Rest" above 1.5. This ADR
  keeps that rule. Look at it again after a real return.
- After a sickness, resting heart rate and HRV are compared with the last 7 nights, which include the sick
  nights. Their warnings can be less exact for about a week.
- A forgotten open period keeps the app on "Off" until Artur ends it.
- If the weekly hours should follow a long break, that needs a new ADR.

## Implementation notes

- **Migration V9**, table `time_off_periods`: `period_id`, `athlete_id`, `type`, `first_day`, `last_day`
  (NULL = no end yet), `note`, timestamps, and a check that `last_day` is not before `first_day`. It only adds
  a table.
- **Engine:** `TimeOffType` (with `allowsTraining`) and `TimeOffPeriod`. `ReadinessCalculator` takes the
  periods. New verdict `TIME_OFF`, new call `OFF`.
- **API**, behind the login, with the error shape of ADR 0009:

| Endpoint | Answer |
|---|---|
| `GET /api/time-off` | All periods, newest first |
| `POST /api/time-off` | 201 with the period |
| `PUT /api/time-off/{id}` | 200 with the period |
| `DELETE /api/time-off/{id}` | 204 |

  Wrong dates give 400, an unknown id 404, an overlap of the same type 409. `GET /api/today` can answer the
  verdict `TIME_OFF` and the call `OFF`. Each period also has `allowsTraining`, so
  the web does not copy the rule. The other endpoints do not change: the web draws the shading and the
  day marks from `GET /api/time-off`.
- **Web:** the form, the list, the shading in `LineChart`, the marks in `WeekPanel`, the "Off" state in
  `TodayPanel` and `SessionPanel`.
- No Railway variable changes.

## Verification

- Engine tests: each type, an open period, an overlap of travel and sickness, breaks of 2, 3 and 9 days, two
  breaks in a row, and Rest winning over the easy days.
- Use case tests: wrong dates, a future period without an end, an overlap of the same type.
- Integration tests for the four endpoints, and for `GET /api/today` on a day off.
- Web tests: add, edit, delete, "I'm back today", the shading and the "Off" state.
- The pictures above show the built dashboard with invented data.
