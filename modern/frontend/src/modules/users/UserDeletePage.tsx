import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { ApiError } from '../../shared/api';
import { AdminGuard } from './AdminGuard';
import { deleteUser, getUser } from './api';
import type { BannerTone, UserNavState } from './types';
import './users.css';

function UserDeleteContent() {
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const navState = (location.state as UserNavState | null) ?? null;
  const backTarget = navState?.from ?? '/';
  const preselectedUserId = navState?.selectedUserId ?? searchParams.get('userId') ?? '';

  const [userId, setUserId] = useState(preselectedUserId);
  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [userType, setUserType] = useState('');
  const [message, setMessage] = useState('');
  const [tone, setTone] = useState<BannerTone>('neutral');
  const [busy, setBusy] = useState(false);

  const userIdRef = useRef<HTMLInputElement>(null);

  const clearFields = useCallback((clearMsg = true) => {
    setUserId('');
    setFirstName('');
    setLastName('');
    setUserType('');
    if (clearMsg) {
      setMessage('');
      setTone('neutral');
    }
    userIdRef.current?.focus();
  }, []);

  const fetchUser = useCallback(async (targetId: string) => {
    const trimmed = targetId.trim();
    if (!trimmed) {
      setMessage('User ID can NOT be empty...');
      setTone('error');
      userIdRef.current?.focus();
      return;
    }

    setBusy(true);
    setFirstName('');
    setLastName('');
    setUserType('');
    try {
      const detail = await getUser(trimmed, 'delete');
      setUserId(detail.userId);
      setFirstName(detail.firstName ?? '');
      setLastName(detail.lastName ?? '');
      setUserType(detail.userType ?? '');
      setMessage(detail.message);
      setTone('neutral');
    } catch (err) {
      if (err instanceof ApiError) {
        setMessage(err.message);
        setTone('error');
      } else {
        setMessage('Unable to lookup User...');
        setTone('error');
      }
      userIdRef.current?.focus();
    } finally {
      setBusy(false);
    }
  }, []);

  useEffect(() => {
    if (preselectedUserId.trim()) {
      void fetchUser(preselectedUserId);
    }
  }, [fetchUser, preselectedUserId]);

  const handleFetchSubmit = (e: FormEvent) => {
    e.preventDefault();
    void fetchUser(userId);
  };

  const handleDelete = useCallback(async () => {
    const trimmed = userId.trim();
    if (!trimmed) {
      setMessage('User ID can NOT be empty...');
      setTone('error');
      userIdRef.current?.focus();
      return;
    }

    setBusy(true);
    try {
      const res = await deleteUser(trimmed);
      clearFields(false);
      setMessage(res.message);
      setTone('success');
    } catch (err) {
      if (err instanceof ApiError) {
        setMessage(err.message);
        setTone('error');
      } else {
        setMessage('Unable to Update User...');
        setTone('error');
      }
      userIdRef.current?.focus();
    } finally {
      setBusy(false);
    }
  }, [clearFields, userId]);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'F3') {
        e.preventDefault();
        navigate(backTarget);
      } else if (e.key === 'F4') {
        e.preventDefault();
        clearFields(true);
      } else if (e.key === 'F5') {
        e.preventDefault();
        void handleDelete();
      } else if (e.key === 'F12') {
        e.preventDefault();
        navigate('/');
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [backTarget, clearFields, handleDelete, navigate]);

  return (
    <section className="cd-card">
      <div className="cd-users-header">
        <h2 className="cd-users-title">Delete User</h2>
        <div className="cd-users-meta">
          <span>Tran: CU03</span>
          <span>Prog: COUSR03C</span>
        </div>
      </div>

      <form onSubmit={handleFetchSubmit}>
        <div className="cd-users-search-bar">
          <label htmlFor="del-userid" className="cd-users-label">
            Enter User ID:
          </label>
          <input
            ref={userIdRef}
            id="del-userid"
            type="text"
            maxLength={8}
            className="cd-users-input cd-users-mono"
            value={userId}
            onChange={(e) => setUserId(e.target.value)}
            autoFocus
          />
          <button type="submit" className="cd-users-btn cd-users-btn-primary" disabled={busy}>
            ENTER = Fetch
          </button>
        </div>

        <hr className="cd-users-divider" />

        <div className="cd-users-form-grid">
          <div className="cd-users-field">
            <label htmlFor="del-fname" className="cd-users-label">
              First Name:
            </label>
            <input
              id="del-fname"
              type="text"
              readOnly
              className="cd-users-input"
              value={firstName}
            />
          </div>

          <div className="cd-users-field">
            <label htmlFor="del-lname" className="cd-users-label">
              Last Name:
            </label>
            <input
              id="del-lname"
              type="text"
              readOnly
              className="cd-users-input"
              value={lastName}
            />
          </div>

          <div className="cd-users-field">
            <label htmlFor="del-usrtype" className="cd-users-label">
              User Type:
            </label>
            <input
              id="del-usrtype"
              type="text"
              readOnly
              className="cd-users-input cd-users-mono"
              value={userType}
            />
            <span className="cd-users-hint">(A=Admin, U=User)</span>
          </div>
        </div>

        {message && <div className={`cd-users-banner cd-users-banner-${tone}`}>{message}</div>}

        <div className="cd-users-actions">
          <button type="submit" className="cd-users-btn" disabled={busy}>
            ENTER = Fetch
          </button>
          <button
            type="button"
            className="cd-users-btn cd-users-btn-danger"
            onClick={() => void handleDelete()}
            disabled={busy}
          >
            F5 = Delete
          </button>
          <button type="button" className="cd-users-btn" onClick={() => navigate(backTarget)}>
            F3 = Back
          </button>
          <button type="button" className="cd-users-btn" onClick={() => clearFields(true)}>
            F4 = Clear
          </button>
        </div>
      </form>
    </section>
  );
}

export function UserDeletePage() {
  return (
    <AdminGuard>
      <UserDeleteContent />
    </AdminGuard>
  );
}
