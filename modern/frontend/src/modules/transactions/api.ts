import { apiGet, apiPost } from '../../shared/api';

export interface TransactionListItem {
  tranId: string;
  date: string;
  tranDesc: string;
  tranAmt: number;
  tranAmtFormatted: string;
  cardNum: string;
}

export interface TransactionListResponse {
  items: TransactionListItem[];
  pageNum: number;
  hasNextPage: boolean;
  hasPrevPage: boolean;
  firstTranId: string;
  lastTranId: string;
  message: string;
}

export interface TransactionDetail {
  tranId: string;
  cardNum: string;
  tranTypeCd: string;
  tranCatCd: number;
  tranSource: string;
  tranAmt: number;
  tranAmtFormatted: string;
  tranDesc: string;
  origTs: string;
  procTs: string;
  merchantId: number;
  merchantName: string;
  merchantCity: string;
  merchantZip: string;
}

export interface TransactionLastTemplate {
  tranTypeCd: string;
  tranCatCd: string;
  tranSource: string;
  tranAmtFormatted: string;
  tranDesc: string;
  origDate: string;
  procDate: string;
  merchantId: string;
  merchantName: string;
  merchantCity: string;
  merchantZip: string;
}

export interface TransactionAddRequest {
  acctId: string;
  cardNum: string;
  tranTypeCd: string;
  tranCatCd: string;
  tranSource: string;
  tranDesc: string;
  tranAmt: string;
  origDate: string;
  procDate: string;
  merchantId: string;
  merchantName: string;
  merchantCity: string;
  merchantZip: string;
  confirm: string;
}

export interface TransactionAddResponse {
  created: boolean;
  confirmationRequired: boolean;
  tranId: string | null;
  acctId: string;
  cardNum: string;
  tranAmtFormatted: string;
  message: string;
}

export interface BillPaymentLookupResponse {
  acctId: string;
  currentBalance: number;
  currentBalanceFormatted: string;
  payable: boolean;
  message: string;
}

export interface BillPaymentResponse {
  paid: boolean;
  confirmationRequired: boolean;
  cleared: boolean;
  acctId: string;
  currentBalance: number;
  currentBalanceFormatted: string;
  tranId: string | null;
  message: string;
}

export interface ReportSubmitRequest {
  reportType: string;
  startMonth?: string;
  startDay?: string;
  startYear?: string;
  endMonth?: string;
  endDay?: string;
  endYear?: string;
  confirm: string;
}

export interface ReportSubmitResponse {
  submitted: boolean;
  confirmationRequired: boolean;
  cleared: boolean;
  jobId: string | null;
  reportType: string;
  reportName: string;
  startDate: string;
  endDate: string;
  status: string;
  message: string;
}

export interface ReportJobSummary {
  jobId: string;
  reportType: string;
  reportName: string;
  startDate: string;
  endDate: string;
  status: string;
  submittedAt: string;
  completedAt: string | null;
  transactionCount: number;
  totalAmount: number;
  errorMessage: string | null;
  transactions: TransactionListItem[];
  reportLines?: string[];
}

export function fetchTransactions(params: {
  tranId?: string;
  direction?: 'INITIAL' | 'NEXT' | 'PREV';
  cursor?: string;
  pageNum?: number;
  hasNextPage?: boolean;
}): Promise<TransactionListResponse> {
  const qs = new URLSearchParams();
  if (params.tranId) qs.set('tranId', params.tranId);
  if (params.direction) qs.set('direction', params.direction);
  if (params.cursor) qs.set('cursor', params.cursor);
  if (params.pageNum !== undefined) qs.set('pageNum', String(params.pageNum));
  if (params.hasNextPage !== undefined) qs.set('hasNextPage', String(params.hasNextPage));
  const query = qs.toString();
  return apiGet<TransactionListResponse>(`/api/transactions${query ? `?${query}` : ''}`);
}

export function fetchTransactionById(tranId: string): Promise<TransactionDetail> {
  if (!tranId.trim()) {
    return apiGet<TransactionDetail>('/api/transactions/view?tranId=');
  }
  return apiGet<TransactionDetail>(`/api/transactions/${encodeURIComponent(tranId.trim())}`);
}

export function fetchLastTransactionTemplate(): Promise<TransactionLastTemplate> {
  return apiGet<TransactionLastTemplate>('/api/transactions/last');
}

export function submitAddTransaction(payload: TransactionAddRequest): Promise<TransactionAddResponse> {
  return apiPost<TransactionAddResponse>('/api/transactions', payload);
}

export function lookupBillPayment(acctId: string): Promise<BillPaymentLookupResponse> {
  return apiGet<BillPaymentLookupResponse>(`/api/billing/${encodeURIComponent(acctId.trim())}`);
}

export function submitBillPayment(acctId: string, confirm: string): Promise<BillPaymentResponse> {
  return apiPost<BillPaymentResponse>('/api/billing/pay', { acctId, confirm });
}

export function submitTransactionReport(payload: ReportSubmitRequest): Promise<ReportSubmitResponse> {
  return apiPost<ReportSubmitResponse>('/api/reports/transactions', payload);
}

export function fetchReportJobs(): Promise<ReportJobSummary[]> {
  return apiGet<ReportJobSummary[]>('/api/reports/jobs');
}

export function fetchReportJob(jobId: string): Promise<ReportJobSummary> {
  return apiGet<ReportJobSummary>(`/api/reports/jobs/${encodeURIComponent(jobId)}`);
}
