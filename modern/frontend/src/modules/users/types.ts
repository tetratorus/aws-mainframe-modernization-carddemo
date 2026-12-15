export interface UserSummary {
  userId: string;
  firstName: string;
  lastName: string;
  userType: string;
}

export interface UserDetail {
  userId: string;
  firstName: string;
  lastName: string;
  password: string | null;
  userType: string;
  message: string;
}

export interface UserListResponse {
  users: UserSummary[];
  pageNum: number;
  hasNextPage: boolean;
  firstUserId: string;
  lastUserId: string;
  message: string;
}

export interface UserCreateRequest {
  userId: string;
  firstName: string;
  lastName: string;
  password: string;
  userType: string;
}

export interface UserUpdateRequest {
  firstName: string;
  lastName: string;
  password: string;
  userType: string;
}

export interface UserActionResponse {
  userId: string;
  message: string;
  user: UserSummary;
}

export interface UserSelectionResponse {
  action: 'UPDATE' | 'DELETE';
  targetProgram: string;
  targetRoute: string;
  userId: string;
}

export interface UserNavState {
  from?: string;
  selectedUserId?: string;
}

export type BannerTone = 'neutral' | 'error' | 'success';
