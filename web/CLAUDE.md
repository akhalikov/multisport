# Web — engineering rules

The **General** principles, **No dead code**, **Comments**, **Naming** and **Testing** sections of
[`../backend/CLAUDE.md`](../backend/CLAUDE.md) apply here too. On top of them:

- **The API contract is ADR 0009 / 0010 / 0017 / 0018 / 0019 / 0020 / 0021.** `src/api.ts` mirrors it by hand. Change the ADR, the
  backend and `api.ts` together.
- **No new dependency without a reason that a few lines cannot meet.** Runtime deps are React and the
  two Barlow fonts; charts are hand-drawn SVG; the pages switch on the
  address hash (`#plan`), with no router.
- **Colours come from the tokens in `styles.css`**, light and dark. The trail-blaze colours (go /
  easy / rest) mean a verdict and nothing else; the sport and zone colours are validated palettes.
  A colour never carries meaning alone: a word or a label goes with it.
- **Desktop only** (ADR 0011): design for 1280–1440 px wide. Below 1000 px the sections just stack.
- **Tests** use Testing Library and `mockFetch`, with given / when / then markers. Look at the
  dashboard at 1440 × 900 in light and dark before calling a UI change done.
