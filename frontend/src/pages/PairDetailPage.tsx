import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { api, ApiError } from "../api";
import type { CustomerResponse, DuplicatePairDetailResponse, DuplicateReviewResponse, DuplicateStatus } from "../types";

function Badge({ status }: { status: DuplicateStatus }) {
  const styles: Record<DuplicateStatus, string> = {
    PENDING: "bg-amber-100 text-amber-800",
    CONFIRMED: "bg-green-100 text-green-800",
    REJECTED: "bg-red-100 text-red-800",
    SKIPPED: "bg-slate-100 text-slate-700",
  };
  return <span className={`inline-flex rounded-full px-3 py-1 text-sm font-medium ${styles[status]}`}>{status}</span>;
}

function Field({ label, a, b }: { label: string; a: string | null | undefined; b: string | null | undefined }) {
  const aVal = a ?? "—";
  const bVal = b ?? "—";
  const different = aVal !== bVal;
  return (
    <div className={`grid grid-cols-3 gap-3 px-4 py-3 text-sm ${different ? "bg-amber-50" : ""}`}>
      <div className="font-medium text-slate-600">{label}</div>
      <div className={different ? "font-medium text-amber-900" : "text-slate-800"}>{aVal}</div>
      <div className={different ? "font-medium text-amber-900" : "text-slate-800"}>{bVal}</div>
    </div>
  );
}

function SideBySide({ a, b }: { a: CustomerResponse; b: CustomerResponse }) {
  return (
    <div className="overflow-hidden rounded-lg border bg-white shadow-sm">
      <div className="grid grid-cols-3 gap-3 bg-slate-50 px-4 py-3 text-sm font-semibold text-slate-700 border-b">
        <div>Field</div>
        <div>Customer A (#{a.id})</div>
        <div>Customer B (#{b.id})</div>
      </div>
      <div className="divide-y">
        <Field label="Full name" a={a.fullName} b={b.fullName} />
        <Field label="Email" a={a.email} b={b.email} />
        <Field label="Phone" a={a.phone} b={b.phone} />
        <Field label="Address" a={a.address} b={b.address} />
        <Field label="City" a={a.city} b={b.city} />
        <Field label="Seed duplicate" a={String(a.seedDuplicate)} b={String(b.seedDuplicate)} />
        <Field label="Original ID" a={a.originalId != null ? String(a.originalId) : "—"} b={b.originalId != null ? String(b.originalId) : "—"} />
      </div>
    </div>
  );
}

export default function PairDetailPage() {
  const { id } = useParams();
  const pairId = Number(id);
  const [pair, setPair] = useState<DuplicatePairDetailResponse | null>(null);
  const [reviews, setReviews] = useState<DuplicateReviewResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [reviewer, setReviewer] = useState("demo.reviewer");
  const [comment, setComment] = useState("");
  const [submitting, setSubmitting] = useState<"CONFIRMED" | "REJECTED" | "SKIPPED" | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const load = async () => {
    setLoading(true);
    setError(null);
    try {
      const [p, r] = await Promise.all([api.duplicate(pairId), api.reviews(pairId)]);
      setPair(p);
      setReviews(r.content);
    } catch (e: any) {
      setError(e.message || "Failed to load pair");
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, [pairId]);

  const submit = async (decision: "CONFIRMED" | "REJECTED" | "SKIPPED") => {
    setSubmitError(null);
    setSubmitting(decision);
    try {
      const res = await api.submitReview(pairId, { decision, reviewer, comment: comment || undefined });
      setPair(res.pair);
      setReviews((prev) => [res.review, ...prev]);
      setComment("");
    } catch (e: any) {
      if (e instanceof ApiError && e.status === 401) {
        setSubmitError("Unauthorized (401). Set VITE_API_KEY to the backend API_KEY to submit reviews.");
      } else {
        setSubmitError(e.message || "Review failed");
      }
    } finally {
      setSubmitting(null);
    }
  };

  if (loading) return <div className="text-slate-600">Loading pair...</div>;
  if (error) return <div className="space-y-3"><div className="rounded border border-red-200 bg-red-50 p-4 text-red-700">Error: {error}</div><Link to="/duplicates" className="text-blue-700 hover:underline">Back to list</Link></div>;
  if (!pair) return null;

  return (
    <div className="space-y-6">
      <div className="flex items-start justify-between gap-4 flex-wrap">
        <div>
          <Link to="/duplicates" className="text-sm text-blue-700 hover:underline">← Back to duplicates</Link>
          <h1 className="mt-2 text-2xl font-semibold">Pair #{pair.id}</h1>
          <p className="text-sm text-slate-500">Similarity {(pair.similarity * 100).toFixed(2)}% — review history is append-only.</p>
        </div>
        <div className="flex items-center gap-3">
          <Badge status={pair.status} />
          <div className="text-sm text-slate-500">Updated {new Date(pair.updatedAt).toLocaleString()}</div>
        </div>
      </div>

      {pair.customerA && pair.customerB ? (
        <SideBySide a={pair.customerA} b={pair.customerB} />
      ) : (
        <div className="rounded border bg-white p-4 text-sm text-slate-600">Product pair detail is not the demo focus.</div>
      )}

      <div className="rounded-lg border bg-white p-4 shadow-sm space-y-4">
        <div>
          <h2 className="text-lg font-semibold">Submit review</h2>
          <p className="text-sm text-slate-500">Decision updates pair status and appends a review row (transactional).</p>
        </div>
        {submitError && <div className="rounded border border-red-200 bg-red-50 p-3 text-sm text-red-700">{submitError}</div>}
        <div className="grid gap-4 sm:grid-cols-2">
          <label className="text-sm">
            <div className="mb-1 text-slate-600">Reviewer (required)</div>
            <input className="w-full rounded border px-3 py-2" value={reviewer} onChange={(e) => setReviewer(e.target.value)} maxLength={120} />
          </label>
          <label className="text-sm">
            <div className="mb-1 text-slate-600">Comment (optional)</div>
            <input className="w-full rounded border px-3 py-2" value={comment} onChange={(e) => setComment(e.target.value)} maxLength={4000} placeholder="Why is this a duplicate / not a duplicate?" />
          </label>
        </div>
        <div className="flex gap-2 flex-wrap">
          <button disabled={!!submitting || !reviewer.trim()} onClick={() => submit("CONFIRMED")} className="rounded bg-green-700 px-4 py-2 text-sm font-medium text-white disabled:opacity-50 hover:bg-green-800">
            {submitting === "CONFIRMED" ? "Submitting..." : "Confirm"}
          </button>
          <button disabled={!!submitting || !reviewer.trim()} onClick={() => submit("REJECTED")} className="rounded bg-red-700 px-4 py-2 text-sm font-medium text-white disabled:opacity-50 hover:bg-red-800">
            {submitting === "REJECTED" ? "Submitting..." : "Reject"}
          </button>
          <button disabled={!!submitting || !reviewer.trim()} onClick={() => submit("SKIPPED")} className="rounded bg-slate-700 px-4 py-2 text-sm font-medium text-white disabled:opacity-50 hover:bg-slate-800">
            {submitting === "SKIPPED" ? "Submitting..." : "Skip"}
          </button>
        </div>
      </div>

      <div className="rounded-lg border bg-white shadow-sm">
        <div className="border-b px-4 py-3">
          <h2 className="text-lg font-semibold">Review history</h2>
          <p className="text-sm text-slate-500">Newest first. Older entries are never modified or deleted.</p>
        </div>
        <div className="divide-y">
          {reviews.map((r) => (
            <div key={r.id} className="px-4 py-3 text-sm flex flex-col gap-1">
              <div className="flex items-center gap-2 flex-wrap">
                <Badge status={r.decision as DuplicateStatus} />
                <span className="font-medium">{r.reviewer}</span>
                <span className="text-slate-500">{new Date(r.createdAt).toLocaleString()}</span>
                <span className="text-slate-400">#{r.id}</span>
              </div>
              {r.comment && <div className="text-slate-700">{r.comment}</div>}
            </div>
          ))}
          {reviews.length === 0 && <div className="px-4 py-8 text-center text-slate-500 text-sm">No reviews yet.</div>}
        </div>
      </div>
    </div>
  );
}
