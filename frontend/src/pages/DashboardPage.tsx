import { useEffect, useState } from "react";
import { api } from "../api";
import type { DashboardStats, EmbeddingStats } from "../types";

function StatCard({ label, value, hint }: { label: string; value: string | number; hint?: string }) {
  return (
    <div className="rounded-lg border bg-white p-4 shadow-sm">
      <div className="text-sm text-slate-500">{label}</div>
      <div className="mt-1 text-2xl font-semibold">{value}</div>
      {hint && <div className="mt-1 text-xs text-slate-500">{hint}</div>}
    </div>
  );
}

export default function DashboardPage() {
  const [stats, setStats] = useState<DashboardStats | null>(null);
  const [emb, setEmb] = useState<EmbeddingStats | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    Promise.all([api.dashboard(), api.embeddingStats()])
      .then(([s, e]) => { setStats(s); setEmb(e); })
      .catch((e) => setError(e.message))
      .finally(() => setLoading(false));
  }, []);

  if (loading) return <div className="text-slate-600">Loading dashboard...</div>;
  if (error) return <div className="rounded border border-red-200 bg-red-50 p-4 text-red-700">Error: {error}</div>;
  if (!stats || !emb) return null;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold">Dashboard</h1>
        <p className="text-sm text-slate-500">Overview of customers, embeddings and duplicate review state.</p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Customers" value={stats.totalCustomers} />
        <StatCard label="Pending pairs" value={stats.pendingDuplicatePairs} />
        <StatCard label="Confirmed pairs" value={stats.confirmedDuplicatePairs} />
        <StatCard label="Rejected / Skipped" value={`${stats.rejectedDuplicatePairs} / ${stats.skippedDuplicatePairs}`} />
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Average similarity" value={stats.averageSimilarity != null ? `${(stats.averageSimilarity * 100).toFixed(1)}%` : "—"} />
        <StatCard label="Confirmed reviews" value={stats.confirmedReviews} />
        <StatCard label="Rejected reviews" value={stats.rejectedReviews} />
        <StatCard label="Products" value={stats.totalProducts} />
      </div>

      <div>
        <h2 className="text-lg font-semibold mb-3">Embeddings</h2>
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <StatCard label="Model" value={emb.model} hint={`${emb.dimensions} dimensions`} />
          <StatCard label="Active customer embeddings" value={emb.activeCustomerEmbeddings} hint={`of ${emb.totalCustomers} customers`} />
          <StatCard label="Missing embeddings" value={emb.missingCustomerEmbeddings} />
          <StatCard label="Total embeddings" value={emb.totalEmbeddings} />
        </div>
      </div>
    </div>
  );
}
