import { ApiError, apiGet, apiPost, apiPut } from '../../shared/api';

export interface AccountPayload {
  activeStatus: string;
  currBal: string;
  creditLimit: string;
  cashCreditLimit: string;
  openDate: string;
  expirationDate: string;
  reissueDate: string;
  currCycCredit: string;
  currCycDebit: string;
  groupId: string;
  firstName: string;
  middleName: string;
  lastName: string;
  addrLine1: string;
  addrLine2: string;
  addrLine3: string;
  addrStateCd: string;
  addrCountryCd: string;
  addrZip: string;
  phoneNum1: string;
  phoneNum2: string;
  ssn: string;
  govtIssuedId: string;
  dobYyyyMmDd: string;
  eftAccountId: string;
  priCardHolderInd: string;
  ficoCreditScore: number | null;
}

export interface AccountViewResponse {
  acctId: number;
  acctIdFormatted: string;
  custId: number;
  custIdFormatted: string;
  cardNum: string;
  transactionId: string;
  programName: string;
  message: string;
  data: AccountPayload;
}

export interface AccountUpdateRequest {
  original: AccountPayload;
  updated: AccountPayload;
}

export interface CardRow {
  cardNum: string;
  acctId: number;
  acctIdFormatted: string;
  activeStatus: string;
  embossedName: string;
  expirationDate: string;
}

export interface CardListResponse {
  items: CardRow[];
  pageNum: number;
  pageSize: number;
  totalMatching: number;
  firstCardNum: string | null;
  lastCardNum: string | null;
  hasNextPage: boolean;
  hasPrevPage: boolean;
  acctIdFilter: string;
  cardNumFilter: string;
  transactionId: string;
  programName: string;
  message: string;
}

export interface CardEditablePayload {
  embossedName: string;
  activeStatus: string;
  expiryMonth: string;
  expiryYear: string;
}

export interface CardDetailResponse {
  cardNum: string;
  acctId: number;
  acctIdFormatted: string;
  cvvCd: number;
  embossedName: string;
  expirationDate: string;
  expiryYear: string;
  expiryMonth: string;
  expiryDay: string;
  activeStatus: string;
  transactionId: string;
  programName: string;
  message: string;
  editable: CardEditablePayload;
}

export interface CardUpdateRequest {
  acctId?: string;
  original: CardEditablePayload;
  updated: CardEditablePayload;
}

export interface CardActionDispatchResponse {
  actionCode: string;
  targetProgram: string;
  targetRoute: string;
  cardNum: string;
  acctId: number;
}

export interface ApiErrorBody<T = unknown> {
  status: number;
  message: string;
  fieldErrors?: Record<string, string>;
  latestData?: T;
}

export function extractApiError<T = unknown>(err: unknown): {
  status: number;
  message: string;
  fieldErrors: Record<string, string>;
  latestData?: T;
} {
  if (err instanceof ApiError) {
    const body = (err.body && typeof err.body === 'object' ? err.body : {}) as Partial<ApiErrorBody<T>>;
    return {
      status: err.status,
      message: body.message ?? err.message,
      fieldErrors: body.fieldErrors ?? {},
      latestData: body.latestData,
    };
  }
  return {
    status: 500,
    message: err instanceof Error ? err.message : 'Unexpected error',
    fieldErrors: {},
  };
}

export function fetchAccountView(acctId: string): Promise<AccountViewResponse> {
  return apiGet<AccountViewResponse>(`/api/accounts/${encodeURIComponent(acctId.trim())}`);
}

export function fetchAccountForUpdate(acctId: string): Promise<AccountViewResponse> {
  return apiGet<AccountViewResponse>(`/api/accounts/${encodeURIComponent(acctId.trim())}/edit`);
}

export function updateAccount(acctId: string, request: AccountUpdateRequest): Promise<AccountViewResponse> {
  return apiPut<AccountViewResponse>(`/api/accounts/${encodeURIComponent(acctId.trim())}`, request);
}

export function listCards(params: {
  acctId?: string;
  cardNum?: string;
  direction?: 'FIRST' | 'NEXT' | 'PREV';
  cursor?: string | null;
  pageNum?: number;
}): Promise<CardListResponse> {
  const qs = new URLSearchParams();
  if (params.acctId) qs.set('acctId', params.acctId.trim());
  if (params.cardNum) qs.set('cardNum', params.cardNum.trim());
  if (params.direction) qs.set('direction', params.direction);
  if (params.cursor) qs.set('cursor', params.cursor);
  if (params.pageNum) qs.set('pageNum', String(params.pageNum));
  const query = qs.toString();
  return apiGet<CardListResponse>(`/api/cards${query ? `?${query}` : ''}`);
}

export function dispatchCardAction(
  selections: Array<{ cardNum: string; acctId: number; actionCode: string }>
): Promise<CardActionDispatchResponse> {
  return apiPost<CardActionDispatchResponse>('/api/cards/action', { selections });
}

export function fetchCardDetail(cardNum: string, acctId?: string): Promise<CardDetailResponse> {
  if (acctId !== undefined && acctId !== '') {
    const qs = new URLSearchParams({ acctId: acctId.trim(), cardNum: cardNum.trim() });
    return apiGet<CardDetailResponse>(`/api/cards/detail?${qs.toString()}`);
  }
  return apiGet<CardDetailResponse>(`/api/cards/${encodeURIComponent(cardNum.trim())}`);
}

export function updateCard(cardNum: string, request: CardUpdateRequest): Promise<CardDetailResponse> {
  return apiPut<CardDetailResponse>(`/api/cards/${encodeURIComponent(cardNum.trim())}`, request);
}
