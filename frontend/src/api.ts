import type {
  DashboardStats,
  DuplicateDetectionResponse,
  DuplicatePairDetailResponse,
  DuplicatePairResponse,
  DuplicateReviewResponse,
  DuplicateReviewSubmissionResponse,
  DuplicateStatus,
  EmbeddingStats,
  PageResponse,
} from "./types";

const API_KEY = import.meta.env.VITE_API_KEY as string | undefined;

export class ApiError extends Error {
  status: number;
  body: unknown;
  constructor(status: number, message: string, body: unknown) {
    super(message);
    this.status = status;
    this.body = body;
  }
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  if (init.body && !headers.has("Content-Type")) headers.set("Content-Type", "application/json");
  if (API_KEY) headers.set("X-API-Key", API_KEY);
  const res = await fetch(path, { ...init, headers });
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) {
    const detail = (data && (data.detail || data.title || data.message)) || `Request failed (${res.status})`;
    throw new ApiError(res.status, String(detail), data);
  }
  return data as T;
}

export const api = {
  dashboard: () => request<DashboardStats>("/api/dashboard/stats"),
  embeddingStats: () => request<EmbeddingStats>("/api/embeddings/stats"),
  duplicates: (params: { status?: DuplicateStatus | ""; page?: number; size?: number }) => {
    const q = new URLSearchParams();
    if (params.status) q.set("status", params.status);
    q.set("page", String(params.page ?? 0));
    q.set("size", String(params.size ?? 20));
    q.set("sort", "createdAt,desc");
    return request<PageResponse<DuplicatePairResponse>>(`/api/duplicates?${q.toString()}`);
  },
  duplicate: (id: number) => request<DuplicatePairDetailResponse>(`/api/duplicates/${id}`),
  reviews: (id: number) => request<PageResponse<DuplicateReviewResponse>>(`/api/duplicates/${id}/reviews?size=50&sort=createdAt,desc`),
  submitReview: (id: number, body: { decision: "CONFIRMED" | "REJECTED" | "SKIPPED"; reviewer: string; comment?: string }) =>
    request<DuplicateReviewSubmissionResponse>(`/api/duplicates/${id}/reviews`, {
      method: "POST",
      body: JSON.stringify(body),
    }),
  detect: (params: { mode: "DRY_RUN" | "PERSIST"; customerId?: number; page?: number; size?: number }) => {
    const q = new URLSearchParams();
    q.set("mode", params.mode);
    if (params.customerId) q.set("customerId", String(params.customerId));
    if (params.page !== undefined) q.set("page", String(params.page));
    if (params.size !== undefined) q.set("size", String(params.size));
    return request<DuplicateDetectionResponse>(`/api/duplicates/detect?${q.toString()}`, { method: "POST" });
  },
};
