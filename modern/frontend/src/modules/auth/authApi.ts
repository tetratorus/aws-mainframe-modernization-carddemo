import { apiGet, apiPost, clearStoredSession, setStoredSession } from '../../shared/api';
import type { SessionUser } from '../../shared/types';

export interface Commarea {
  fromTranId: string | null;
  fromProgram: string | null;
  toTranId: string | null;
  toProgram: string | null;
  userId: string | null;
  userType: string | null;
  pgmContext: number;
}

export interface ScreenHeader {
  title01: string;
  title02: string;
  tranId: string;
  programName: string;
  currentDate: string;
  currentTime: string;
  applId: string;
  sysId: string;
}

export interface LoginResponse {
  token: string;
  user: SessionUser;
  targetProgram: string;
  targetTranId: string;
  targetRoute: string;
  commarea: Commarea;
  header: ScreenHeader;
}

export interface MeResponse {
  user: SessionUser;
  commarea: Commarea;
}

export interface MenuOption {
  optionNumber: number;
  displayNumber: string;
  name: string;
  programName: string;
  requiredUserType: string;
  route: string;
  installed: boolean;
}

export interface MenuResponse {
  menuType: 'main' | 'admin';
  title: string;
  tranId: string;
  programName: string;
  header: ScreenHeader;
  user: SessionUser;
  commarea: Commarea;
  options: MenuOption[];
}

export interface MenuSelectResponse {
  selectedOption: number;
  optionName: string;
  targetProgram: string;
  targetRoute: string;
  installed: boolean;
  message: string | null;
  messageColor: string | null;
  commarea: Commarea;
}

export async function login(userId: string, password: string): Promise<LoginResponse> {
  const res = await apiPost<LoginResponse>('/api/auth/login', { userId, password });
  setStoredSession(res.user, res.token);
  return res;
}

export function fetchMe(): Promise<MeResponse> {
  return apiGet<MeResponse>('/api/auth/me');
}

export async function logout(): Promise<{ message: string }> {
  try {
    return await apiPost<{ message: string }>('/api/auth/logout');
  } finally {
    clearStoredSession();
  }
}

export function fetchMenu(type?: 'main' | 'admin'): Promise<MenuResponse> {
  const query = type ? `?type=${encodeURIComponent(type)}` : '';
  return apiGet<MenuResponse>(`/api/menus${query}`);
}

export function selectMenuOption(menuType: 'main' | 'admin', option: string): Promise<MenuSelectResponse> {
  return apiPost<MenuSelectResponse>('/api/menus/select', { menuType, option });
}
