import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { ApiError } from '../../shared/api';
import { AdminGuard } from './AdminGuard';
import { createUser } from './api';
import type { BannerTone, UserNavState } from './types';
import './users.css';

function UserAddContent() {
  const navigate = useNavigate();
  const location = useLocation();
  const navState = (location.state as UserNavState | null) ?? null;
  const backTarget = navState?.from ?? '/';

  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [userId, setUserId] = useState('');
  const [password, setPassword] = useState('');
  const [userType, setUserType] = useState('');
  const [message, setMessage] = useState('');
  const [tone, setTone] = useState<BannerTone>('neutral');
  const [submitting, setSubmitting] = useState(false);

  const firstNameRef = useRef<HTMLInputElement>(null);
  const lastNameRef = useRef<HTMLInputElement>(null);
  const userIdRef = useRef<HTMLInputElement>(null);
  const passwordRef = useRef<HTMLInputElement>(null);
  const userTypeRef = useRef<HTMLInputElement>(null);

  const focusField = useCallback((field?: string) => {
    switch (field) {
      case 'firstName':
        firstNameRef.current?.focus();
        break;
      case 'lastName':
        lastNameRef.current?.focus();
        break;
      case 'userId':
        userIdRef.current?.focus();
        break;
      case 'password':
        passwordRef.current?.focus();
        break;
      case 'userType':
        userTypeRef.current?.focus();
        break;
      default:
        firstNameRef.current?.focus();
    }
  }, []);

  const clearFields = useCallback((clearMsg = true) => {
    setFirstName('');
    setLastName('');
    setUserId('');
    setPassword('');
    setUserType('');
    if (clearMsg) {
      setMessage('');
      setTone('neutral');
    }
    firstNameRef.current?.focus();
  }, []);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    try {
      const res = await createUser({
        firstName,
        lastName,
        userId,
        password,
        userType: userType.toUpperCase(),
      });
      clearFields(false);
      setMessage(res.message);
      setTone('success');
    } catch (err) {
      if (err instanceof ApiError) {
        setMessage(err.message);
        setTone('error');
        const body = err.body as { field?: string } | null;
        focusField(body?.field);
      } else {
        setMessage('Unable to Add User...');
        setTone('error');
      }
    } finally {
      setSubmitting(false);
    }
  };

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'F3' || e.key === 'F12') {
        e.preventDefault();
        navigate(backTarget);
      } else if (e.key === 'F4') {
        e.preventDefault();
        clearFields(true);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [backTarget, clearFields, navigate]);

  return (
    <section className="cd-card">
      <div className="cd-users-header">
        <h2 className="cd-users-title">Add User</h2>
        <div className="cd-users-meta">
          <span>Tran: CU01</span>
          <span>Prog: COUSR01C</span>
        </div>
      </div>

      <form onSubmit={handleSubmit}>
        <div className="cd-users-form-grid">
          <div className="cd-users-field">
            <label htmlFor="add-fname" className="cd-users-label">
              First Name:
            </label>
            <input
              ref={firstNameRef}
              id="add-fname"
              type="text"
              maxLength={20}
              className="cd-users-input"
              value={firstName}
              onChange={(e) => setFirstName(e.target.value)}
              autoFocus
            />
          </div>

          <div className="cd-users-field">
            <label htmlFor="add-lname" className="cd-users-label">
              Last Name:
            </label>
            <input
              ref={lastNameRef}
              id="add-lname"
              type="text"
              maxLength={20}
              className="cd-users-input"
              value={lastName}
              onChange={(e) => setLastName(e.target.value)}
            />
          </div>

          <div className="cd-users-field">
            <label htmlFor="add-userid" className="cd-users-label">
              User ID:
            </label>
            <input
              ref={userIdRef}
              id="add-userid"
              type="text"
              maxLength={8}
              className="cd-users-input cd-users-mono"
              value={userId}
              onChange={(e) => setUserId(e.target.value)}
            />
            <span className="cd-users-hint">(8 Char)</span>
          </div>

          <div className="cd-users-field">
            <label htmlFor="add-passwd" className="cd-users-label">
              Password:
            </label>
            <input
              ref={passwordRef}
              id="add-passwd"
              type="password"
              maxLength={8}
              className="cd-users-input cd-users-mono"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
            <span className="cd-users-hint">(8 Char)</span>
          </div>

          <div className="cd-users-field">
            <label htmlFor="add-usrtype" className="cd-users-label">
              User Type:
            </label>
            <input
              ref={userTypeRef}
              id="add-usrtype"
              type="text"
              maxLength={1}
              className="cd-users-input cd-users-mono"
              value={userType}
              onChange={(e) => setUserType(e.target.value.toUpperCase())}
              placeholder="A or U"
            />
            <span className="cd-users-hint">(A=Admin, U=User)</span>
          </div>
        </div>

        {message && <div className={`cd-users-banner cd-users-banner-${tone}`}>{message}</div>}

        <div className="cd-users-actions">
          <button type="submit" className="cd-users-btn cd-users-btn-primary" disabled={submitting}>
            ENTER = Add User
          </button>
          <button type="button" className="cd-users-btn" onClick={() => navigate(backTarget)}>
            F3 = Back
          </button>
          <button type="button" className="cd-users-btn" onClick={() => clearFields(true)}>
            F4 = Clear
          </button>
          <button type="button" className="cd-users-btn" onClick={() => navigate('/')}>
            F12 = Exit
          </button>
        </div>
      </form>
    </section>
  );
}

export function UserAddPage() {
  return (
    <AdminGuard>
      <UserAddContent />
    </AdminGuard>
  );
}
