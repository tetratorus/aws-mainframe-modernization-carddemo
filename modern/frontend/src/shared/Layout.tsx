import { useEffect, useState, type ReactNode } from 'react';
import { NavLink, useNavigate } from 'react-router-dom';
import { clearStoredSession, getStoredUser } from './api';
import type { RouteDescriptor, SessionUser } from './types';

interface LayoutProps {
  routes: RouteDescriptor[];
  children: ReactNode;
}

export function Layout({ routes, children }: LayoutProps) {
  const [user, setUser] = useState<SessionUser | null>(() => getStoredUser());
  const navigate = useNavigate();

  useEffect(() => {
    const sync = () => setUser(getStoredUser());
    window.addEventListener('carddemo-session-change', sync);
    window.addEventListener('storage', sync);
    return () => {
      window.removeEventListener('carddemo-session-change', sync);
      window.removeEventListener('storage', sync);
    };
  }, []);

  const visibleRoutes = routes
    .filter((r) => r.navGroup !== 'hidden')
    .filter((r) => !r.adminOnly || user?.userType === 'A')
    .sort((a, b) => (a.order ?? 100) - (b.order ?? 100));

  const mainNav = visibleRoutes.filter((r) => (r.navGroup ?? 'main') === 'main');
  const adminNav = visibleRoutes.filter((r) => r.navGroup === 'admin');

  const handleSignOut = () => {
    clearStoredSession();
    navigate('/');
  };

  return (
    <div className="cd-shell">
      <header className="cd-header">
        <div className="cd-brand">
          <span className="cd-brand-title">CardDemo</span>
          <span className="cd-brand-sub">Modernized Mainframe Credit Card Suite</span>
        </div>
        <div className="cd-header-user">
          {user ? (
            <>
              <span className="cd-user-badge">
                {user.userId} ({user.userType === 'A' ? 'Admin' : 'User'})
              </span>
              <button type="button" className="cd-btn-secondary" onClick={handleSignOut}>
                Sign Out
              </button>
            </>
          ) : (
            <span className="cd-user-muted">Not signed in</span>
          )}
        </div>
      </header>

      <div className="cd-body">
        <aside className="cd-sidebar">
          <nav>
            <div className="cd-nav-section">
              <div className="cd-nav-heading">Navigation</div>
              <NavLink to="/" end className={({ isActive }) => (isActive ? 'cd-nav-link active' : 'cd-nav-link')}>
                Dashboard
              </NavLink>
              {mainNav.map((route) => (
                <NavLink
                  key={route.path}
                  to={route.path}
                  className={({ isActive }) => (isActive ? 'cd-nav-link active' : 'cd-nav-link')}
                >
                  {route.label}
                </NavLink>
              ))}
            </div>

            {adminNav.length > 0 && (
              <div className="cd-nav-section">
                <div className="cd-nav-heading">Administration</div>
                {adminNav.map((route) => (
                  <NavLink
                    key={route.path}
                    to={route.path}
                    className={({ isActive }) => (isActive ? 'cd-nav-link active' : 'cd-nav-link')}
                  >
                    {route.label}
                  </NavLink>
                ))}
              </div>
            )}
          </nav>
        </aside>

        <main className="cd-main">{children}</main>
      </div>
    </div>
  );
}
