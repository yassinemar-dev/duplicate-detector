import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../api";
import type { DuplicatePairResponse, DuplicateStatus, PageResponse } from "../types";

const STATUSES: (DuplicateStatus | "")[] = ["", "PENDING", "CONFIRMED", "REJECTED", "SKIPPED"];

function badge(status: DuplicateStatus) {
  const styles: Record<DuplicateStatus, string> = {
    PENDING: "bg-amber-100 text-amber-800",
    CONFIRMED: "bg-green-100 text-green-800",
    REJECTED: "bg-red-100 text-red-800",
    SKIPPED: "bg-slate-100 text-slate-700",
  };
  return <span className={`inline-flex rounded-full px-2 py-0.5 text-xs font-medium ${styles[status]}`}>{status}</span>;
}

export default function DuplicatesPage() {
  const [status, setStatus] = useState<DuplicateStatus | "">("");
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<DuplicatePairResponse> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setLoading(true);
    api.duplicates({ status, page, size: 20 })
      .then(setData)
      .catch((e) => setError(e.message))
      .finally(() => setLoading(false));
  }, [status, page]);

  return (
    <div className="space-y-4">
      <div className="flex items-end justify-between gap-4 flex-wrap">
        <div>
          <h1 className="text-2xl font-semibold">Duplicate pairs</h1>
          <p className="text-sm text-slate-500">Stored candidate pairs and their review status.</p>
        </div>
        <label className="text-sm">
          <span className="mr-2 text-slate-600">Status</span>
          <select
            className="rounded border px-3 py-2"
            value={status}
            onChange={(e) => { setPage(0); setStatus(e.target.value as DuplicateStatus | ""); }}
          >
            {STATUSES.map((s) => (
              <option key={s || "ALL"} value={s}>{s || "All"}</option>
            ))}
          </select>
        </label>
      </div>

      {error && <div className="rounded border border-red-200 bg-red-50 p-4 text-red-700">Error: {error}</div>}
      {loading && <div className="text-slate-600">Loading pairs...</div>}

      {data && (
        <>
          <div className="overflow-x-auto rounded-lg border bg-white shadow-sm">
            <table className="min-w-full text-sm">
              <thead className="bg-slate-50 text-left text-slate-600">
                <tr>
                  <th className="px-4 py-3">ID</th>
                  <th className="px-4 py-3">Customer A</th>
                  <th className="px-4 py-3">Customer B</th>
                  <th className="px-4 py-3">Similarity</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Updated</th>
                </tr>
              </thead>
              <tbody>
                {data.content.map((p) => (
                  <tr key={p.id} className="border-t hover:bg-slate-50">
                    <td className="px-4 py-3">
                      <Link className="text-blue-700 hover:underline font-medium" to={`/duplicates/${p.id}`}>#{p.id}</Link>
                    </td>
                    <td className="px-4 py-3">{p.customerA ? `${p.customerA.id} — ${p.customerA.fullName}` : "—"}</td>
                    <td className="px-4 py-3">{p.customerB ? `${p.customerB.id} — ${p.customerB.fullName}` : "—"}</td>
                    <td className="px-4 py-3 font-medium">{(p.similarity * 100).toFixed(1)}%</td>
                    <td className="px-4 py-3">{badge(p.status)}</td>
                    <td className="px-4 py-3 text-slate-500">{new Date(p.updatedAt).toLocaleString()}</td>
                  </tr>
                ))}
                {data.content.length === 0 && (
                  <tr><td className="px-4 py-8 text-center text-slate-500" colSpan={6}>No pairs found.</td></tr>
                )}
              </tbody>
            </table>
          </div>

          <div className="flex items-center justify-between text-sm text-slate-600">
            <div>Page {data.page + 1} of {Math.max(data.totalPages, 1)} — {data.totalElements} total</div>
            <div className="flex gap-2">
              <button className="rounded border px-3 py-1 disabled:opacity-50" disabled={data.first} onClick={() => setPage((p) => p - 1)}>Previous</button>
              <button className="rounded border px-3 py-1 disabled:opacity-50" disabled={data.last} onClick={() => setPage((p) => p + 1)}>Next</button>
            </div>
          </div>
        </>
      )}
    </div>
  );
}
