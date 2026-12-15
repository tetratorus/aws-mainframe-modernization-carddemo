import type { RouteDescriptor } from '../../shared/types';
import { AccountUpdatePage } from './AccountUpdatePage';
import { AccountViewPage } from './AccountViewPage';
import { CardDetailPage } from './CardDetailPage';
import { CardListPage } from './CardListPage';
import { CardUpdatePage } from './CardUpdatePage';

export const routes: RouteDescriptor[] = [
  {
    path: '/accounts/view',
    label: 'Account View',
    element: <AccountViewPage />,
    navGroup: 'main',
    order: 20,
  },
  {
    path: '/accounts/view/:acctId',
    label: 'Account View',
    element: <AccountViewPage />,
    navGroup: 'hidden',
    order: 21,
  },
  {
    path: '/accounts/update',
    label: 'Account Update',
    element: <AccountUpdatePage />,
    navGroup: 'main',
    order: 22,
  },
  {
    path: '/accounts/update/:acctId',
    label: 'Account Update',
    element: <AccountUpdatePage />,
    navGroup: 'hidden',
    order: 23,
  },
  {
    path: '/cards',
    label: 'Credit Card List',
    element: <CardListPage />,
    navGroup: 'main',
    order: 30,
  },
  {
    path: '/cards/detail',
    label: 'Credit Card Detail',
    element: <CardDetailPage />,
    navGroup: 'main',
    order: 31,
  },
  {
    path: '/cards/view',
    label: 'Credit Card View',
    element: <CardDetailPage />,
    navGroup: 'hidden',
    order: 31,
  },
  {
    path: '/cards/:cardNum',
    label: 'Credit Card Detail',
    element: <CardDetailPage />,
    navGroup: 'hidden',
    order: 32,
  },
  {
    path: '/cards/update',
    label: 'Credit Card Update',
    element: <CardUpdatePage />,
    navGroup: 'main',
    order: 33,
  },
  {
    path: '/cards/:cardNum/edit',
    label: 'Credit Card Update',
    element: <CardUpdatePage />,
    navGroup: 'hidden',
    order: 34,
  },
];

export default routes;
