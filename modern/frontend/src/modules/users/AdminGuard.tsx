import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { getStoredUser } from '../../shared/api';
import './users.css';

interface AdminGuardProps {
  children: ReactNode;
}

export function AdminGuard({ children }: AdminGuardProps) {
  const user = getStoredUser();

  if (!user) {
    return (
      <section className="cd-card">
        <h2 className="cd-users-title">Admin Authentication Required</h2>
        <div className="cd-users-banner cd-users-banner-error" style={{ marginTop: '0.75rem' }}>
          Admin authentication required... Please sign in with an Admin (Type A) account to access User Security Administration.
        </div>
        <Link to="/" className="cd-users-btn">
          Return to Dashboard
        </Link>
      </section>
    );
  }

  if (user.userType !== 'A') {
    return (
      <section className="cd-card">
        <h2 className="cd-users-title">Access Denied</h2>
        <div className="cd-users-banner cd-users-banner-error" style={{ marginTop: '0.75rem' }}>
          Access denied. Admin privileges required... (Signed in as {user.userId}, Type {user.userType})
        </div>
        <Link to="/" className="cd-users-btn">
          Return to Dashboard
        </Link>
      </section>
    );
  }

  return <>{children}</>;
}
