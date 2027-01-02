# Backend — engineering rules

These rules apply to code in `backend/`, on top of the repo-level [`CLAUDE.md`](../CLAUDE.md) and
`coding-policy` that it links to. The layers, their responsibilities and the use case naming are in its
**Backend apps** section.

- **The domain package is `engine/`**, under `multisport`: training load, goals and gates, the planner.
  Pure Kotlin: no I/O, no Quarkus, no jOOQ.
- **Repositories use jOOQ** and live in `infrastructure/outbound/`, next to the jOOQ setup.
