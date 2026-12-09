# Backend — engineering rules

These rules apply to code in `backend/`. The repo-level `CLAUDE.md` (knowledge base, ADRs,
commits and PRs, plain English) still applies.

## General

**Think before coding.** State your assumptions; if uncertain, ask. Present every plausible interpretation instead of silently picking one. Say so when a simpler approach exists, and push back when warranted. When something is unclear, stop and name what confuses you.

**Simplicity first.** Write the minimum code that solves the problem: no unasked features, no abstraction for single-use code, no speculative flexibility or configurability, no error handling for impossible cases. If 200 lines could be 50, rewrite them. Would a senior engineer call it overcomplicated? Then simplify.

**Surgical changes.** Every changed line traces to the request. Do not improve adjacent code, comments or formatting, do not refactor what is not broken, and match the existing style even when you would do it differently. Remove only the imports, variables and functions your own change orphaned; mention pre-existing dead code instead of deleting it.

**Goal-driven execution.** Turn the task into a verifiable goal first: "add validation" → write tests for invalid inputs, then make them pass; "fix the bug" → write a test that reproduces it, then make it pass; "refactor X" → tests pass before and after. For a multi-step task, state each step with its check. Weak criteria ("make it work") need constant clarification; strong ones let you loop on your own.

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

## Design

### Rich domain model

A domain object owns its state transitions and the values it can derive from its own fields. A service returns values, never a mutated domain object: it computes the external data it owns and the caller passes that into the domain method. A private helper that reads only one object's fields is a method of that object.

### No dead code — slice to the smallest *working* unit

Every change ships live, exercised code — no scaffolding ahead of its use. No placeholder interfaces or throwing stubs "for a later PR". If a slice forces a stub, you sliced a consumer before its producer — re-slice vertically so the producer ships in the same change. A single implementation is a concrete class; an interface waits until a second real implementation arrives.

## Code conventions

### Comments

- **No comments in production code or tests** — clear naming documents the code. No header comments, no KDoc/Javadoc on internal classes, no equation breakdowns, no "what" explanations, no task or PR cross-references.
- Tests carry the mandated `// given` / `// when` / `// then` markers and nothing more (`// given: 1000 EUR goods, 200 EUR flat` → just `// given`).
- A non-obvious **WHY** - hidden constraint, subtle invariant, workaround for a specific bug — may take one short line at most.

### Naming

- **Reuse existing domain vocabulary.** Search the codebase for a similar name before coining one — consistency across the repo beats a locally better but unique name.
- **Stay close to CRUD wording**: `create`, `update`, `delete`, `get`, plus the noun they touch. Do not coin `override`, `apply`, `sync`, `adjust`, `reconcile`, `mark` or `register` when a CRUD verb already says what happens to the data. Another verb fits only a real domain transition that the domain names that way. Test names follow the same rule.
- **No shortened local names.** A name says what it holds, including a map's key: `activityIdToZones`, not `zones`; `goalsByKey`, not `map`. `it`, `id` and index variables stay inside one-line lambdas.
- **Name a value after what it holds, never after a generic role.**

## Testing

- **One API call per integration test.** Seed the start state through repositories, not through other endpoints.
- **Negative scenarios go to unit tests.** An integration test covers the happy path; error cases (400, 403, 404, 409) are unit tests.
