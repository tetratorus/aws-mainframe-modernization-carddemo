import type { RouteDescriptor } from '../../shared/types';
import { UserAddPage } from './UserAddPage';
import { UserDeletePage } from './UserDeletePage';
import { UserListPage } from './UserListPage';
import { UserUpdatePage } from './UserUpdatePage';

export const routes: RouteDescriptor[] = [
  {
    path: '/users',
    label: 'User List (CU00)',
    element: <UserListPage />,
    navGroup: 'admin',
    order: 10,
    requiresAuth: true,
    adminOnly: true,
  },
  {
    path: '/users/add',
    label: 'Add User (CU01)',
    element: <UserAddPage />,
    navGroup: 'admin',
    order: 11,
    requiresAuth: true,
    adminOnly: true,
  },
  {
    path: '/users/update',
    label: 'Update User (CU02)',
    element: <UserUpdatePage />,
    navGroup: 'admin',
    order: 12,
    requiresAuth: true,
    adminOnly: true,
  },
  {
    path: '/users/delete',
    label: 'Delete User (CU03)',
    element: <UserDeletePage />,
    navGroup: 'admin',
    order: 13,
    requiresAuth: true,
    adminOnly: true,
  },
  {
    path: '/admin/users',
    label: 'User List (CU00)',
    element: <UserListPage />,
    navGroup: 'hidden',
    requiresAuth: true,
    adminOnly: true,
  },
  {
    path: '/admin/users/add',
    label: 'Add User (CU01)',
    element: <UserAddPage />,
    navGroup: 'hidden',
    requiresAuth: true,
    adminOnly: true,
  },
  {
    path: '/admin/users/update',
    label: 'Update User (CU02)',
    element: <UserUpdatePage />,
    navGroup: 'hidden',
    requiresAuth: true,
    adminOnly: true,
  },
  {
    path: '/admin/users/delete',
    label: 'Delete User (CU03)',
    element: <UserDeletePage />,
    navGroup: 'hidden',
    requiresAuth: true,
    adminOnly: true,
  },
];
