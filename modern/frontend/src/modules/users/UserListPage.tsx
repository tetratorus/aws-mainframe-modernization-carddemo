import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiError } from '../../shared/api';
import { AdminGuard } from './AdminGuard';
import { listUsers, selectUserRow } from './api';
import type { BannerTone, UserNavState, UserSummary } from './types';
import './users.css';

function UserListContent() {
  const navigate = useNavigate();

  const [searchInput, setSearchInput] = useState('');
  const [users, setUsers] = useState<UserSummary[]>([]);
  const [selections, setSelections] = useState<Record<string, string>>({});
  const [pageNum, setPageNum] = useState(0);
  const [hasNextPage, setHasNextPage] = useState(false);
  const [firstUserId, setFirstUserId] = useState('');
  const [lastUserId, setLastUserId] = useState('');
  const [message, setMessage] = useState('');
  const [tone, setTone] = useState<BannerTone>('neutral');
  const [loading, setLoading] = useState(false);

  const applyListResponse = useCallback(
    (res: Awaited<ReturnType<typeof listUsers>>, keepExistingIfEmpty: boolean) => {
      if (res.users.length > 0 || !keepExistingIfEmpty) {
        setUsers(res.users);
        setSelections({});
        setPageNum(res.pageNum);
        setHasNextPage(res.hasNextPage);
        setFirstUserId(res.firstUserId);
        setLastUserId(res.lastUserId);
      }
      setMessage(res.message);
      setTone(res.message ? 'error' : 'neutral');
    },
    [],
  );

  const loadInitialOrSearch = useCallback(
    async (search: string) => {
      setLoading(true);
      try {
        const res = await listUsers({ search });
        applyListResponse(res, false);
        setSearchInput('');
      } catch (err) {
        setMessage(err instanceof ApiError ? err.message : 'Unable to lookup User...');
        setTone('error');
      } finally {
        setLoading(false);
      }
    },
    [applyListResponse],
  );

  useEffect(() => {
    void loadInitialOrSearch('');
  }, [loadInitialOrSearch]);

  const handlePageForward = useCallback(async () => {
    setLoading(true);
    try {
      const res = await listUsers({
        direction: 'forward',
        cursor: lastUserId,
        pageNum,
        hasNextPage,
      });
      applyListResponse(res, true);
    } catch (err) {
      setMessage(err instanceof ApiError ? err.message : 'Unable to lookup User...');
      setTone('error');
    } finally {
      setLoading(false);
    }
  }, [applyListResponse, hasNextPage, lastUserId, pageNum]);

  const handlePageBackward = useCallback(async () => {
    setLoading(true);
    try {
      const res = await listUsers({
        direction: 'backward',
        cursor: firstUserId,
        pageNum,
      });
      applyListResponse(res, true);
    } catch (err) {
      setMessage(err instanceof ApiError ? err.message : 'Unable to lookup User...');
      setTone('error');
    } finally {
      setLoading(false);
    }
  }, [applyListResponse, firstUserId, pageNum]);

  const navigateWithSelection = useCallback(
    (targetRoute: string, selectedUserId: string) => {
      const state: UserNavState = { from: '/users', selectedUserId };
      navigate(`${targetRoute}?userId=${encodeURIComponent(selectedUserId)}`, { state });
    },
    [navigate],
  );

  const handleEnter = async (e: FormEvent) => {
    e.preventDefault();

    // COUSR00C PROCESS-ENTER-KEY: first non-blank SEL0001..SEL0010 wins
    const selectedRow = users.find((u) => (selections[u.userId] ?? '').trim() !== '');
    if (selectedRow) {
      const selValue = (selections[selectedRow.userId] ?? '').trim();
      setLoading(true);
      try {
        const result = await selectUserRow(selValue, selectedRow.userId);
        navigateWithSelection(result.targetRoute, result.userId);
        return;
      } catch (err) {
        setMessage(err instanceof ApiError ? err.message : 'Invalid selection. Valid values are U and D');
        setTone('error');
        setLoading(false);
        return;
      }
    }

    await loadInitialOrSearch(searchInput.trim());
  };

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'F3') {
        e.preventDefault();
        navigate('/');
      } else if (e.key === 'F7') {
        e.preventDefault();
        void handlePageBackward();
      } else if (e.key === 'F8') {
        e.preventDefault();
        void handlePageForward();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [handlePageBackward, handlePageForward, navigate]);

  return (
    <section className="cd-card">
      <div className="cd-users-header">
        <h2 className="cd-users-title">List Users</h2>
        <div className="cd-users-meta">
          <span>Tran: CU00</span>
          <span>Prog: COUSR00C</span>
          <span>Page: {pageNum}</span>
        </div>
      </div>

      <form onSubmit={handleEnter}>
        <div className="cd-users-search-bar">
          <label htmlFor="usridin" className="cd-users-label">
            Search User ID:
          </label>
          <input
            id="usridin"
            type="text"
            maxLength={8}
            className="cd-users-input cd-users-mono"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            placeholder="8 chars"
          />
          <button type="submit" className="cd-users-btn cd-users-btn-primary" disabled={loading}>
            ENTER = Continue
          </button>
          <button
            type="button"
            className="cd-users-btn"
            onClick={() => navigate('/users/add', { state: { from: '/users' } satisfies UserNavState })}
          >
            + Add User (CU01)
          </button>
        </div>

        <table className="cd-users-table">
          <thead>
            <tr>
              <th>Sel</th>
              <th>User ID</th>
              <th>First Name</th>
              <th>Last Name</th>
              <th>Type</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            {users.length === 0 ? (
              <tr>
                <td colSpan={6} style={{ textAlign: 'center', color: '#6b7280' }}>
                  No users to display.
                </td>
              </tr>
            ) : (
              users.map((u) => (
                <tr key={u.userId}>
                  <td>
                    <input
                      type="text"
                      maxLength={1}
                      aria-label={`Selection for ${u.userId}`}
                      className="cd-users-input cd-users-sel-input"
                      value={selections[u.userId] ?? ''}
                      onChange={(e) =>
                        setSelections((prev) => ({ ...prev, [u.userId]: e.target.value }))
                      }
                    />
                  </td>
                  <td className="cd-users-mono">{u.userId}</td>
                  <td>{u.firstName}</td>
                  <td>{u.lastName}</td>
                  <td>
                    <span className={u.userType === 'A' ? 'cd-users-badge-admin' : 'cd-users-badge-user'}>
                      {u.userType}
                    </span>
                  </td>
                  <td>
                    <div className="cd-users-row-actions">
                      <button
                        type="button"
                        className="cd-users-btn cd-users-btn-sm"
                        onClick={() => navigateWithSelection('/users/update', u.userId)}
                      >
                        Update (U)
                      </button>
                      <button
                        type="button"
                        className="cd-users-btn cd-users-btn-sm cd-users-btn-danger"
                        onClick={() => navigateWithSelection('/users/delete', u.userId)}
                      >
                        Delete (D)
                      </button>
                    </div>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>

        {message && <div className={`cd-users-banner cd-users-banner-${tone}`}>{message}</div>}

        <div className="cd-users-actions">
          <button type="submit" className="cd-users-btn cd-users-btn-primary" disabled={loading}>
            ENTER = Continue
          </button>
          <button type="button" className="cd-users-btn" onClick={() => navigate('/')}>
            F3 = Back
          </button>
          <button type="button" className="cd-users-btn" onClick={handlePageBackward} disabled={loading}>
            F7 = Backward
          </button>
          <button type="button" className="cd-users-btn" onClick={handlePageForward} disabled={loading}>
            F8 = Forward
          </button>
        </div>

        <div className="cd-users-footer-hint">
          Type &apos;U&apos; to Update or &apos;D&apos; to Delete a User from the list
        </div>
      </form>
    </section>
  );
}

export function UserListPage() {
  return (
    <AdminGuard>
      <UserListContent />
    </AdminGuard>
  );
}
