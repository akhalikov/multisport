# Backend — engineering rules

These rules apply to code in `backend/`, on top of the repo-level [`CLAUDE.md`](../CLAUDE.md) and the
code style in `coding-policy` that it links to.

## Architecture

Hexagonal, three layers, under `multisport`:

| Package | Layer | Holds |
|---|---|---|
| `engine/` | domain | training load, goals and gates, the planner — pure Kotlin: no I/O, no Quarkus, no jOOQ |
| `application/` | use cases | Actions (writes) and Queries (reads), and their result types |
| `infrastructure/inbound/` | adapters in | REST resources, response models, mappers |
| `infrastructure/outbound/` | adapters out | jOOQ repositories, the jOOQ setup, external clients |

**`engine` imports nothing from the other two.** `application` uses `engine` and injects the concrete
repositories from `infrastructure/outbound/` (no port interface until a second implementation
exists). **`application` never imports from `infrastructure/inbound/`.**

### Layer responsibilities — hard rules

- **Resources** only parse the HTTP request (path and query params, body), check auth, call **one**
  Action or Query, and map its result to a response. They never call a repository and hold no
  business or orchestration logic.
- **An Action's or Query's input is its nested `Params` data class**, built inline in the resource.
  Mappers map results to responses, never requests to `Params`.
- **Actions and Queries own all database access**, through injected repositories. Data missing from
  `Params` is fetched inside the use case, not in the resource.
- **`@Transactional`** (`jakarta.transaction`) on an Action that writes several times and must
  succeed or fail as one. Never on a Query.
- **Side effects run after commit** — a CDI observer with `@Observes(during = TransactionPhase.AFTER_SUCCESS)`,
  never inside the transaction.
- **Repositories return engine types**, or a projection named after what it holds, declared next to
  the repository that returns it.

### Use case naming

- Writes end with `Action`, reads with `Query`. An Action is a CRUD verb plus a noun
  (`CreateGateConfirmationAction`); a Query is a **plural noun, no verb** (`GatesQuery`,
  `ActivitiesQuery`). One Query may expose several `get()` overloads.
- `Action` marks a use case that a resource (or a job) calls. A write step that only other Actions
  call drops the suffix.
- Resources end with `Resource`; repositories with `Repository`.
