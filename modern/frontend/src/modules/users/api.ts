import { apiFetch, getStoredUser } from '../../shared/api';
import type {
  UserActionResponse,
  UserCreateRequest,
  UserDetail,
  UserListResponse,
  UserSelectionResponse,
  UserUpdateRequest,
} from './types';

function adminHeaders(): Record<string, string> {
  const user = getStoredUser();
  if (!user) return {};
  return {
    'X-User-Id': user.userId,
    'X-User-Type': user.userType,
  };
}

export interface ListUsersParams {
  search?: string;
  direction?: 'forward' | 'backward';
  cursor?: string;
  pageNum?: number;
  hasNextPage?: boolean;
}

export function listUsers(params: ListUsersParams = {}): Promise<UserListResponse> {
  const qs = new URLSearchParams();
  if (params.search !== undefined && params.search !== '') qs.set('search', params.search);
  if (params.direction) qs.set('direction', params.direction);
  if (params.cursor) qs.set('cursor', params.cursor);
  if (params.pageNum !== undefined) qs.set('pageNum', String(params.pageNum));
  if (params.hasNextPage !== undefined) qs.set('hasNextPage', String(params.hasNextPage));
  const query = qs.toString();
  return apiFetch<UserListResponse>(`/api/users${query ? `?${query}` : ''}`, {
    method: 'GET',
    headers: adminHeaders(),
  });
}

export function selectUserRow(selection: string, userId: string): Promise<UserSelectionResponse> {
  return apiFetch<UserSelectionResponse>('/api/users/select', {
    method: 'POST',
    headers: adminHeaders(),
    body: JSON.stringify({ selection, userId }),
  });
}

export function getUser(userId: string, mode: 'update' | 'delete' = 'update'): Promise<UserDetail> {
  const encoded = encodeURIComponent(userId.trim());
  return apiFetch<UserDetail>(`/api/users/${encoded}?mode=${mode}`, {
    method: 'GET',
    headers: adminHeaders(),
  });
}

export function createUser(payload: UserCreateRequest): Promise<UserActionResponse> {
  return apiFetch<UserActionResponse>('/api/users', {
    method: 'POST',
    headers: adminHeaders(),
    body: JSON.stringify(payload),
  });
}

export function updateUser(userId: string, payload: UserUpdateRequest): Promise<UserActionResponse> {
  const encoded = encodeURIComponent(userId.trim());
  return apiFetch<UserActionResponse>(`/api/users/${encoded}`, {
    method: 'PUT',
    headers: adminHeaders(),
    body: JSON.stringify(payload),
  });
}

export function deleteUser(userId: string): Promise<UserActionResponse> {
  const encoded = encodeURIComponent(userId.trim());
  return apiFetch<UserActionResponse>(`/api/users/${encoded}`, {
    method: 'DELETE',
    headers: adminHeaders(),
  });
}
