import type { RouteDescriptor } from '../../shared/types';
import { MenuScreen } from './MenuScreen';
import { SignOnScreen } from './SignOnScreen';

export const routes: RouteDescriptor[] = [
  {
    path: '/login',
    label: 'Sign On',
    element: <SignOnScreen />,
    navGroup: 'main',
    order: 1,
    requiresAuth: false,
  },
  {
    path: '/menu',
    label: 'Main Menu',
    element: <MenuScreen menuType="main" />,
    navGroup: 'main',
    order: 2,
    requiresAuth: true,
  },
  {
    path: '/admin-menu',
    label: 'Admin Menu',
    element: <MenuScreen menuType="admin" />,
    navGroup: 'admin',
    order: 1,
    requiresAuth: true,
    adminOnly: true,
  },
];
