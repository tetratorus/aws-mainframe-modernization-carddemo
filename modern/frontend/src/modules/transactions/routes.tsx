import type { RouteDescriptor } from '../../shared/types';
import { BillPaymentPage } from './BillPaymentPage';
import { TransactionAddPage } from './TransactionAddPage';
import { TransactionListPage } from './TransactionListPage';
import { TransactionReportPage } from './TransactionReportPage';
import { TransactionViewPage } from './TransactionViewPage';

export const routes: RouteDescriptor[] = [
  {
    path: '/transactions',
    label: 'Transactions',
    element: <TransactionListPage />,
    navGroup: 'main',
    order: 40,
  },
  {
    path: '/transactions/view',
    label: 'View Transaction',
    element: <TransactionViewPage />,
    navGroup: 'main',
    order: 41,
  },
  {
    path: '/transactions/view/:tranId',
    label: 'View Transaction',
    element: <TransactionViewPage />,
    navGroup: 'hidden',
  },
  {
    path: '/transactions/add',
    label: 'Add Transaction',
    element: <TransactionAddPage />,
    navGroup: 'main',
    order: 42,
  },
  {
    path: '/billing',
    label: 'Bill Payment',
    element: <BillPaymentPage />,
    navGroup: 'main',
    order: 50,
  },
  {
    path: '/bill-payment',
    label: 'Bill Payment',
    element: <BillPaymentPage />,
    navGroup: 'hidden',
    order: 51,
  },
  {
    path: '/reports',
    label: 'Transaction Reports',
    element: <TransactionReportPage />,
    navGroup: 'main',
    order: 60,
  },
];

export default routes;
