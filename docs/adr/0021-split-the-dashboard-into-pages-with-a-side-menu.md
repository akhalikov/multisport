# 0021 — Split the dashboard into pages with a side menu

- **Status**: Accepted
- **Date**: 2027-01-01

## Context

Everything is on one long page (ADR 0011). The daily answer shares it with the season plan, the charts and the
gates. Artur asked what the "Weeks ahead" section is about, so the plan does not explain itself.

He wants a left menu that can collapse. Its header says "Multisport" and shows his name and his training streak.
The light / dark switch and the logout move into the menu.

## Decision

**The dashboard gets a collapsible side menu and five pages. The app opens on Today.**

![Today](../superpowers/screenshots/2027-01-01-menu-today-light.png)

### The menu

- **Top:** the logo, "Multisport", the name and the streak.
- **Middle:** the five pages.
- **Bottom:** Sync now with the last sync time, light / dark mode, Log out.
- The button next to the page title collapses the menu to icons. Each icon shows its name on hover. The browser
  remembers the choice. Below 1000 px wide the menu starts collapsed.
- A failed Garmin sync puts a mark on the sync icon, so a collapsed menu does not hide it.

![The collapsed menu](../superpowers/screenshots/2027-01-01-menu-collapsed-light.png)

### The pages

| Page | What it answers | Content |
|---|---|---|
| **Today** | What do I do today? | Readiness, today's session, this week |
| **Plan** | What comes next? | The phases to the next big goal, the weeks ahead |
| **Fitness** | How did it go? | Load, the charts, easy and hard training in past weeks |
| **Goals** | What is it all for? | The three goals, the checkpoints |
| **Time off** | When was I away? | The list, add, edit, delete |

Plan looks forward and Fitness looks back. That is why the past weeks are on Fitness.

### The Plan page explains itself

![The plan](../superpowers/screenshots/2027-01-01-plan-light.png)

- The title is the answer: "29 weeks to the Tatra Loop".
- Each phase gets one plain sentence and its dates.
- Only this week and the next four are shown. "Show all weeks" opens the rest.
- **New words in the whole app:** "Load week" becomes "Full week", "Recovery week" becomes "Easier week", and
  "Gate S1" becomes "Checkpoint: swim 400 m of crawl without a stop".

**During time off** the page says that the hours are the old plan and not advice. The note also stays for the first
7 days back after 3 or more days off. It does not show for travel, because travel allows training (ADR 0020).

![The plan on a day off](../superpowers/screenshots/2027-01-01-plan-time-off-light.png)

This ADR does not lower the planned hours after time off. That is a change in the engine and needs its own ADR.

### The streak

- It counts weeks in a row, Monday to Sunday, with **at least one activity of any type** from Garmin.
- **Time off pauses it.** A week with no activity and at least one registered day off does not add a week and does
  not end the streak. This is true for every type of time off.
- This week counts after its first activity. Until then the number stays the same, with no warning.
- **The number can differ from Strava's.** It comes from our Garmin data, because Strava's policy limits how its
  data may be used. Activities that are only on Strava do not count.

## Alternatives considered

- **Keep one page and put links in the menu.** Less work, but the page stays long.
- **Four pages, with Time off inside Fitness.** That is where it is today, and it is hard to find.
- **A daily streak.** It would push Artur to train on rest days.
- **Name, photo and streak from Strava.** Their policy is the problem, and the app would need a stored Strava token.
- **React Router.** Five pages without parameters do not need it.

## Consequences

- Today is short. The plan and the charts are one click away.
- This replaces "one page, no navigation" from ADR 0011. The rest of ADR 0011 stays.
- A new page has a clear place to go, for example the coach.
- On a 1280 px screen the open menu makes the seven days of the week narrow. Collapsing it gives the space back.

## Implementation notes

- **Web:** the page is in the address (`#plan`), so Back and bookmarks work. Icons are our own inline SVG. No new
  dependency.
- **API**, behind the login:
  - New `GET /api/athlete`: the name, the weeks of the streak, and if it is paused. The name comes from the
    `athletes` table, never from the code.
  - `GET /api/season` also returns the goals: name, date, if the date is fixed, and the priority.
- **Engine:** a `TrainingStreak` rule, and plain titles for the gates. The keys (S1, B1) stay inside the API.
- No migration and no new Railway variable.

## Verification

- Engine tests for the streak: a missed week, a paused week, a week with one activity and time off, the current
  week with and without an activity.
- Integration tests for both endpoints.
- Web tests: each page, the collapsed menu, the remembered choice, Back, the note on the Plan page during time off,
  during travel and after the return.
- Screenshots of the real dashboard in the PR, light and dark. All pictures use invented data.
