import { useState } from "react";
import { api, ApiError } from "../api";
import type { DuplicateDetectionResponse } from "../types";

export default function DetectionPage() {
  const [customerId, setCustomerId] = useState("");
  const [page, setPage] = useState("0");
  const [size, setSize] = useState("100");
  const [loading, setLoading] = useState<"DRY_RUN" | "PERSIST" | null>(null);
  const [result, setResult] = useState<DuplicateDetectionResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [persistBlocked, setPersistBlocked] = useState<string | null>(null);

  const run = async (mode: "DRY_RUN" | "PERSIST") => {
    setError(null);
    setPersistBlocked(null);
    if (mode === "DRY_RUN") setResult(null);
    setLoading(mode);
    try {
      const params = {
        mode,
        customerId: customerId.trim() ? Number(customerId) : undefined,
        page: Number(page || "0"),
        size: Number(size || "100"),
      };
      const res = await api.detect(params);
      setResult(res);
    } catch (e: any) {
      if (e instanceof ApiError && e.status === 409) {
        setPersistBlocked(e.message);
      } else if (e instanceof ApiError && e.status === 401) {
        setError("Unauthorized (401). Set VITE_API_KEY to the backend API_KEY to run detection.");
      } else {
        setError(e.message || "Detection failed");
      }
    } finally {
      setLoading(null);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold">Detection</h1>
        <p className="text-sm text-slate-500">
          Controlled detection. Dry run writes nothing. Persist inserts only new qualifying canonical pairs as PENDING and is guarded by default.
        </p>
      </div>

      <div className="rounded-lg border bg-white p-4 shadow-sm space-y-4">
        <div className="grid gap-4 sm:grid-cols-3">
          <label className="text-sm">
            <div className="mb-1 text-slate-600">Customer ID (optional)</div>
            <input className="w-full rounded border px-3 py-2" value={customerId} onChange={(e) => setCustomerId(e.target.value)} placeholder="leave empty to scan a page" />
          </label>
          <label className="text-sm">
            <div className="mb-1 text-slate-600">Page (all-customers scan)</div>
            <input className="w-full rounded border px-3 py-2" value={page} onChange={(e) => setPage(e.target.value)} />
          </label>
          <label className="text-sm">
            <div className="mb-1 text-slate-600">Size</div>
            <input className="w-full rounded border px-3 py-2" value={size} onChange={(e) => setSize(e.target.value)} />
          </label>
        </div>

        <div className="flex gap-2 flex-wrap">
          <button disabled={!!loading} onClick={() => run("DRY_RUN")} className="rounded bg-slate-900 px-4 py-2 text-sm font-medium text-white disabled:opacity-50">
            {loading === "DRY_RUN" ? "Running..." : "Dry run"}
          </button>
          <button disabled={!!loading} onClick={() => run("PERSIST")} className="rounded border border-amber-400 bg-amber-50 px-4 py-2 text-sm font-medium text-amber-900 disabled:opacity-50">
            {loading === "PERSIST" ? "Running..." : "Persist (guarded)"}
          </button>
        </div>

        <p className="text-xs text-slate-500">
          Persist is disabled by default (`DUPLICATE_DETECT_PERSIST_ENABLED=false`). Enabling it is for synthetic-only controlled runs; it is not production-authorized.
        </p>
      </div>

      {error && <div className="rounded border border-red-200 bg-red-50 p-4 text-red-700">Error: {error}</div>}
      {persistBlocked && (
        <div className="rounded border border-amber-300 bg-amber-50 p-4 text-amber-900">
          <div className="font-semibold">Persist blocked (409)</div>
          <div className="mt-1 text-sm">{persistBlocked}</div>
        </div>
      )}

      {result && (
        <div className="space-y-4">
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {[
              ["Mode", result.mode],
              ["Sources scanned", result.sourcesScanned],
              ["Candidates evaluated", result.candidatesEvaluated],
              ["Qualifying pairs", result.qualifying],
              ["Inserted", result.inserted],
              ["Already existing", result.alreadyExisting],
              ["Skipped (no embedding)", result.skippedNoEmbedding],
              ["Threshold used", result.thresholdUsed],
            ].map(([label, value]) => (
              <div key={String(label)} className="rounded-lg border bg-white p-4 shadow-sm">
                <div className="text-sm text-slate-500">{label}</div>
                <div className="mt-1 text-2xl font-semibold">{String(value)}</div>
              </div>
            ))}
          </div>

          <div className="rounded-lg border bg-white shadow-sm">
            <div className="border-b px-4 py-3">
              <h2 className="text-lg font-semibold">Qualifying sample</h2>
              <p className="text-sm text-slate-500">Sample of canonical pairs returned by the run.</p>
            </div>
            <div className="overflow-x-auto">
              <table className="min-w-full text-sm">
                <thead className="bg-slate-50 text-left text-slate-600">
                  <tr>
                    <th className="px-4 py-3">Customer A</th>
                    <th className="px-4 py-3">Customer B</th>
                    <th className="px-4 py-3">Similarity</th>
                  </tr>
                </thead>
                <tbody>
                  {result.sample.map((p, i) => (
                    <tr key={i} className="border-t">
                      <td className="px-4 py-3">{p.customerAId}</td>
                      <td className="px-4 py-3">{p.customerBId}</td>
                      <td className="px-4 py-3">{(p.similarity * 100).toFixed(2)}%</td>
                    </tr>
                  ))}
                  {result.sample.length === 0 && (
                    <tr><td className="px-4 py-6 text-center text-slate-500" colSpan={3}>No qualifying pairs in sample.</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
