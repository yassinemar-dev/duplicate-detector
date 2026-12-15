export type DuplicateStatus = "PENDING" | "CONFIRMED" | "REJECTED" | "SKIPPED";

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
  sort: string | null;
}

export interface DashboardStats {
  totalCustomers: number;
  seedDuplicates: number;
  originalCustomers: number;
  totalProducts: number;
  activeProducts: number;
  totalEmbeddings: number;
  activeEmbeddings: number;
  totalDuplicatePairs: number;
  pendingDuplicatePairs: number;
  confirmedDuplicatePairs: number;
  rejectedDuplicatePairs: number;
  skippedDuplicatePairs: number;
  totalReviews: number;
  averageSimilarity: number | null;
}

export interface EmbeddingStats {
  model: string;
  dimensions: number;
  totalCustomers: number;
  customersWithActiveEmbedding: number;
  customersWithoutActiveEmbedding: number;
  totalEmbeddings: number;
  activeEmbeddings: number;
  inactiveEmbeddings: number;
}

export interface CustomerSummary {
  id: number;
  fullName: string;
  email: string | null;
  phone: string | null;
  city: string | null;
  seedDuplicate: boolean;
  originalId: number | null;
}

export interface CustomerResponse extends CustomerSummary {
  address: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ProductSummary {
  id: number;
  sku: string | null;
  name: string;
  brand: string | null;
  category: string | null;
  price: number | null;
  currency: string | null;
  active: boolean;
}

export interface ProductResponse extends ProductSummary {
  description: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface DuplicatePairResponse {
  id: number;
  type: "CUSTOMER" | "PRODUCT";
  customerA: CustomerSummary | null;
  customerB: CustomerSummary | null;
  productA: ProductSummary | null;
  productB: ProductSummary | null;
  similarity: number;
  status: DuplicateStatus;
  createdAt: string;
  updatedAt: string;
}

export interface DuplicatePairDetailResponse {
  id: number;
  type: "CUSTOMER" | "PRODUCT";
  customerA: CustomerResponse | null;
  customerB: CustomerResponse | null;
  productA: ProductResponse | null;
  productB: ProductResponse | null;
  similarity: number;
  status: DuplicateStatus;
  createdAt: string;
  updatedAt: string;
}

export interface DuplicateReviewResponse {
  id: number;
  duplicatePairId: number;
  reviewer: string;
  decision: "CONFIRMED" | "REJECTED" | "SKIPPED";
  comment: string | null;
  createdAt: string;
}

export interface DuplicateReviewSubmissionResponse {
  pair: DuplicatePairDetailResponse;
  review: DuplicateReviewResponse;
}

export interface DuplicateDetectionPair {
  customerAId: number;
  customerBId: number;
  similarity: number;
}

export interface DuplicateDetectionResponse {
  mode: "DRY_RUN" | "PERSIST";
  sourcesScanned: number;
  candidatesEvaluated: number;
  qualifying: number;
  inserted: number;
  alreadyExisting: number;
  skippedNoEmbedding: number;
  thresholdUsed: number;
  sample: DuplicateDetectionPair[];
}
