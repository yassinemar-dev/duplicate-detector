# Frontend (planned)

This folder is reserved for the React + TypeScript + Vite application. It is
**empty on purpose** during the initialisation phase: no application code,
routes or components exist yet.

## Target stack

- React + TypeScript + Vite
- Tailwind CSS
- shadcn/ui
- React Router
- TanStack Query
- Generated or hand-written API types aligned with the backend OpenAPI contract

## Planned structure

```text
frontend/
├── package.json
├── vite.config.ts
├── tailwind.config.ts
└── src/
    ├── app/             # router, providers, layout
    ├── pages/           # dashboard, records, review queue, pair detail
    ├── features/        # customers, products, duplicate review
    ├── components/      # shared UI and shadcn primitives
    ├── lib/             # API client and helpers
    └── types/           # API DTO types
```

## Planned screens (not implemented)

- Duplicate review queue (`PENDING` pairs)
- Pair detail with the two records side by side
- Confirm/reject actions
- Search and record import

The UI will call the versioned backend API and will not access PostgreSQL
directly. `VITE_API_BASE_URL` is already documented in `.env.example`.

## Current phase

Not implemented. Initialisation of the Vite project is part of a later phase,
after the backend contract is stable enough to consume.
