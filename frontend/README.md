# Frontend (MVP)

Minimal React + TypeScript + Vite + Tailwind UI for the Smart Duplicate Detection demo.

## Pages

- **Dashboard** — `GET /api/dashboard/stats` and `GET /api/embeddings/stats`
- **Duplicates** — paginated list with status filter and similarity %
- **Pair detail** — side-by-side customer comparison, differing fields highlighted, review history, Confirm/Reject/Skip actions
- **Detection** — dry-run counts/sample and guarded Persist button (shows 409 message when disabled)

## Run locally

```bash
cd frontend
npm install
cp .env.example .env   # optional: set VITE_API_KEY if backend API_KEY is enabled
npm run dev
```

The Vite dev server proxies `/api` to `http://localhost:8080` (see `vite.config.ts`).

## Build

```bash
npm run build
```

## Environment

| Variable | Purpose |
| --- | --- |
| `VITE_API_KEY` | Sent as `X-API-Key` for mutating requests (reviews, detect, embeddings). Leave empty when backend has no API key / local profile. |

## Notes

- This is a demo MVP (no frontend tests, no auth UI beyond the API key header).
- The backend PERSIST guard is disabled by default; the UI surfaces the 409 explanation.
