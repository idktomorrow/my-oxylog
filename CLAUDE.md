# My OxyLog

## Communication

- Talk to the user in Korean.
- The user makes decisions and does not write code; Claude implements. Ask only about real decisions, always with a recommended option, and explain technical terms in plain language.

## Project rules

- **No diagnosis or medical judgment.** The app records and shares measurements only. Alert thresholds must be values set by the treating doctor, never computed or suggested by the app.
- **Never commit real health data, measurement photos, passwords, or API keys.** This repo is public. Keep secrets in untracked env files and keep sample data synthetic.
- **The primary user is an older adult.** Design for large text, large tap targets, and as few steps as possible.
- **Never push directly to `master`.** Work on a branch and merge through a pull request.

## Agent skills

### Issue tracker

Issues and specs live in GitHub Issues (`idktomorrow/my-oxylog`), managed with the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

Default five-role vocabulary: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.
