import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { ApiError } from '../../shared/api';
import { AdminGuard } from './AdminGuard';
import { getUser, updateUser } from './api';
import type { BannerTone, UserNavState } from './types';
import './users.css';

function UserUpdateContent() {
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const navState = (location.state as UserNavState | null) ?? null;
  const backTarget = navState?.from ?? '/';
  const preselectedUserId = navState?.selectedUserId ?? searchParams.get('userId') ?? '';

  const [userId, setUserId] = useState(preselectedUserId);
  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [password, setPassword] = useState('');
  const [userType, setUserType] = useState('');
  const [message, setMessage] = useState('');
  const [tone, setTone] = useState<BannerTone>('neutral');
  const [busy, setBusy] = useState(false);

  const userIdRef = useRef<HTMLInputElement>(null);
  const firstNameRef = useRef<HTMLInputElement>(null);
  const lastNameRef = useRef<HTMLInputElement>(null);
  const passwordRef = useRef<HTMLInputElement>(null);
  const userTypeRef = useRef<HTMLInputElement>(null);

  const focusField = useCallback((field?: string) => {
    switch (field) {
      case 'userId':
        userIdRef.current?.focus();
        break;
      case 'firstName':
        firstNameRef.current?.focus();
        break;
      case 'lastName':
        lastNameRef.current?.focus();
        break;
      case 'password':
        passwordRef.current?.focus();
        break;
      case 'userType':
        userTypeRef.current?.focus();
        break;
      default:
        userIdRef.current?.focus();
    }
  }, []);

  const clearFields = useCallback(() => {
    setUserId('');
    setFirstName('');
    setLastName('');
    setPassword('');
    setUserType('');
    setMessage('');
    setTone('neutral');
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
    setPassword('');
    setUserType('');
    try {
      const detail = await getUser(trimmed, 'update');
      setUserId(detail.userId);
      setFirstName(detail.firstName ?? '');
      setLastName(detail.lastName ?? '');
      setPassword(detail.password ?? '');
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

  const handleSave = useCallback(
    async (exitAfterSave: boolean) => {
      const trimmedId = userId.trim();
      if (!trimmedId) {
        setMessage('User ID can NOT be empty...');
        setTone('error');
        userIdRef.current?.focus();
        return;
      }

      setBusy(true);
      try {
        const res = await updateUser(trimmedId, {
          firstName,
          lastName,
          password,
          userType: userType.toUpperCase(),
        });
        setMessage(res.message);
        setTone('success');
        if (exitAfterSave) {
          navigate(backTarget);
        }
      } catch (err) {
        if (err instanceof ApiError) {
          setMessage(err.message);
          setTone('error');
          const body = err.body as { field?: string } | null;
          focusField(body?.field);
        } else {
          setMessage('Unable to Update User...');
          setTone('error');
        }
      } finally {
        setBusy(false);
      }
    },
    [backTarget, firstName, focusField, lastName, navigate, password, userId, userType],
  );

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'F3') {
        e.preventDefault();
        void handleSave(true);
      } else if (e.key === 'F4') {
        e.preventDefault();
        clearFields();
      } else if (e.key === 'F5') {
        e.preventDefault();
        void handleSave(false);
      } else if (e.key === 'F12') {
        e.preventDefault();
        navigate('/');
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [clearFields, handleSave, navigate]);

  return (
    <section className="cd-card">
      <div className="cd-users-header">
        <h2 className="cd-users-title">Update User</h2>
        <div className="cd-users-meta">
          <span>Tran: CU02</span>
          <span>Prog: COUSR02C</span>
        </div>
      </div>

      <form onSubmit={handleFetchSubmit}>
        <div className="cd-users-search-bar">
          <label htmlFor="upd-userid" className="cd-users-label">
            Enter User ID:
          </label>
          <input
            ref={userIdRef}
            id="upd-userid"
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
            <label htmlFor="upd-fname" className="cd-users-label">
              First Name:
            </label>
            <input
              ref={firstNameRef}
              id="upd-fname"
              type="text"
              maxLength={20}
              className="cd-users-input"
              value={firstName}
              onChange={(e) => setFirstName(e.target.value)}
            />
          </div>

          <div className="cd-users-field">
            <label htmlFor="upd-lname" className="cd-users-label">
              Last Name:
            </label>
            <input
              ref={lastNameRef}
              id="upd-lname"
              type="text"
              maxLength={20}
              className="cd-users-input"
              value={lastName}
              onChange={(e) => setLastName(e.target.value)}
            />
          </div>

          <div className="cd-users-field">
            <label htmlFor="upd-passwd" className="cd-users-label">
              Password:
            </label>
            <input
              ref={passwordRef}
              id="upd-passwd"
              type="password"
              maxLength={8}
              className="cd-users-input cd-users-mono"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
            <span className="cd-users-hint">(8 Char)</span>
          </div>

          <div className="cd-users-field">
            <label htmlFor="upd-usrtype" className="cd-users-label">
              User Type:
            </label>
            <input
              ref={userTypeRef}
              id="upd-usrtype"
              type="text"
              maxLength={1}
              className="cd-users-input cd-users-mono"
              value={userType}
              onChange={(e) => setUserType(e.target.value.toUpperCase())}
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
            className="cd-users-btn cd-users-btn-primary"
            onClick={() => void handleSave(false)}
            disabled={busy}
          >
            F5 = Save
          </button>
          <button
            type="button"
            className="cd-users-btn cd-users-btn-primary"
            onClick={() => void handleSave(true)}
            disabled={busy}
          >
            F3 = Save&amp;Exit
          </button>
          <button type="button" className="cd-users-btn" onClick={clearFields}>
            F4 = Clear
          </button>
          <button type="button" className="cd-users-btn" onClick={() => navigate(backTarget)}>
            F12 = Cancel
          </button>
        </div>
      </form>
    </section>
  );
}

export function UserUpdatePage() {
  return (
    <AdminGuard>
      <UserUpdateContent />
    </AdminGuard>
  );
}
