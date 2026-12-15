import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { ApiError } from '../../shared/api';
import { login, logout } from './authApi';
import './auth.css';

const KICSLAND_NOTE = [
  '+========================================+',
  '|%%%%%%%  NATIONAL RESERVE NOTE  %%%%%%%%|',
  '|%(1)  THE UNITED STATES OF KICSLAND (1)%|',
  '|%$$              ___       ********  $$%|',
  '|%$    {x}       (o o)                 $%|',
  '|%$     ******  (  V  )      O N E     $%|',
  '|%(1)          ---m-m---             (1)%|',
  '|%%~~~~~~~~~~~ ONE DOLLAR ~~~~~~~~~~~~~%%|',
  '+========================================+',
].join('\n');

export function SignOnScreen() {
  const navigate = useNavigate();
  const location = useLocation();
  const initialNotice = (location.state as { notice?: string } | null)?.notice ?? null;

  const [userId, setUserId] = useState('');
  const [password, setPassword] = useState('');
  const [message, setMessage] = useState<string | null>(initialNotice);
  const [messageTone, setMessageTone] = useState<'red' | 'green'>(initialNotice ? 'green' : 'red');
  const [submitting, setSubmitting] = useState(false);

  const userIdRef = useRef<HTMLInputElement>(null);
  const passwordRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    userIdRef.current?.focus();
  }, []);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setMessage(null);
    setSubmitting(true);

    try {
      const res = await login(userId, password);
      navigate(res.targetRoute, { replace: true });
    } catch (err) {
      setMessageTone('red');
      if (err instanceof ApiError) {
        setMessage(err.message);
        const body = err.body as { field?: string } | null;
        if (body?.field === 'password') {
          passwordRef.current?.focus();
        } else {
          userIdRef.current?.focus();
        }
      } else {
        setMessage('Unable to verify the User ...');
        userIdRef.current?.focus();
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleExit = async () => {
    const res = await logout();
    setUserId('');
    setPassword('');
    setMessageTone('green');
    setMessage(res.message);
  };

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'F3') {
        e.preventDefault();
        void handleExit();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, []);

  return (
    <section className="cd-card cd-auth-card">
      <div className="cd-auth-meta">
        <span>Tran: CC00</span>
        <span>Prog: COSGN00C</span>
        <span>AppID: CARDDEMO</span>
        <span>SysID: CICS</span>
      </div>

      <div className="cd-auth-titles">
        <h1>AWS Mainframe Modernization — CardDemo</h1>
        <p>This is a Credit Card Demo Application for Mainframe Modernization</p>
      </div>

      <pre className="cd-auth-ascii" aria-label="National Reserve Note banner">
        {KICSLAND_NOTE}
      </pre>

      <form className="cd-auth-form" onSubmit={handleSubmit} noValidate>
        <p style={{ margin: 0, fontSize: '0.9rem', color: '#0f766e', fontWeight: 600 }}>
          Type your User ID and Password, then press ENTER:
        </p>

        <div className="cd-auth-field">
          <label htmlFor="cd-userid">User ID :</label>
          <input
            ref={userIdRef}
            id="cd-userid"
            name="userId"
            type="text"
            maxLength={8}
            autoComplete="username"
            value={userId}
            onChange={(e) => setUserId(e.target.value)}
          />
          <span className="cd-auth-hint">(8 Char)</span>
        </div>

        <div className="cd-auth-field">
          <label htmlFor="cd-password">Password :</label>
          <input
            ref={passwordRef}
            id="cd-password"
            name="password"
            type="password"
            maxLength={8}
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
          <span className="cd-auth-hint">(8 Char)</span>
        </div>

        <div className="cd-auth-actions">
          <button type="submit" className="cd-btn-primary" disabled={submitting}>
            {submitting ? 'Signing on...' : 'Sign On (ENTER)'}
          </button>
          <button type="button" className="cd-btn-secondary" onClick={handleExit}>
            Exit (F3)
          </button>
        </div>
      </form>

      {message && (
        <div
          role="alert"
          className={`cd-auth-msg ${messageTone === 'green' ? 'cd-auth-msg-green' : 'cd-auth-msg-red'}`}
        >
          {message}
        </div>
      )}

      <div className="cd-auth-footer">ENTER=Sign-on &nbsp; F3=Exit</div>
    </section>
  );
}
