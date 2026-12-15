import type { ReactNode } from 'react';

export interface RouteDescriptor {
  path: string;
  label: string;
  element: ReactNode;
  navGroup?: 'main' | 'admin' | 'hidden';
  order?: number;
  requiresAuth?: boolean;
  adminOnly?: boolean;
}

export interface SessionUser {
  userId: string;
  firstName: string;
  lastName: string;
  userType: 'A' | 'U' | string;
}
