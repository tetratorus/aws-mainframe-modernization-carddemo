import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiError } from '../../shared/api';
import { fetchMenu, logout, selectMenuOption, type MenuResponse } from './authApi';
import './auth.css';

interface MenuScreenProps {
  menuType: 'main' | 'admin';
}

export function MenuScreen({ menuType }: MenuScreenProps) {
  const navigate = useNavigate();
  const [menu, setMenu] = useState<MenuResponse | null>(null);
  const [optionInput, setOptionInput] = useState('');
  const [message, setMessage] = useState<string | null>(null);
  const [messageTone, setMessageTone] = useState<'red' | 'green'>('red');
  const [forbidden, setForbidden] = useState(false);
  const [loading, setLoading] = useState(true);
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setMessage(null);
    setForbidden(false);

    fetchMenu(menuType)
      .then((res) => {
        if (!active) return;
        setMenu(res);
        setLoading(false);
        setTimeout(() => inputRef.current?.focus(), 0);
      })
      .catch((err) => {
        if (!active) return;
        setLoading(false);
        if (err instanceof ApiError && err.status === 401) {
          navigate('/login', { replace: true });
          return;
        }
        if (err instanceof ApiError && err.status === 403) {
          setForbidden(true);
          setMessageTone('red');
          setMessage(err.message);
          return;
        }
        setMessageTone('red');
        setMessage(err instanceof Error ? err.message : 'Unable to load menu');
      });

    return () => {
      active = false;
    };
  }, [menuType, navigate]);

  const handleExit = useCallback(async () => {
    const res = await logout();
    navigate('/login', { replace: true, state: { notice: res.message } });
  }, [navigate]);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'F3') {
        e.preventDefault();
        void handleExit();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [handleExit]);

  const submitOption = async (rawOption: string) => {
    setMessage(null);
    try {
      const res = await selectMenuOption(menuType, rawOption);
      if (res.installed && res.targetRoute) {
        navigate(res.targetRoute);
        return;
      }
      setMessageTone(res.messageColor === 'green' ? 'green' : 'red');
      setMessage(res.message ?? 'This option is not installed ...');
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        navigate('/login', { replace: true });
        return;
      }
      setMessageTone('red');
      setMessage(err instanceof Error ? err.message : 'Please enter a valid option number...');
    }
  };

  const handleFormSubmit = (e: FormEvent) => {
    e.preventDefault();
    void submitOption(optionInput);
  };

  if (loading) {
    return (
      <section className="cd-card cd-auth-card">
        <p>Loading {menuType === 'admin' ? 'Admin Menu' : 'Main Menu'}...</p>
      </section>
    );
  }

  if (forbidden) {
    return (
      <section className="cd-card cd-auth-card">
        <h1>Admin Menu</h1>
        <div role="alert" className="cd-auth-msg cd-auth-msg-red">
          {message ?? 'No access - Admin Only option...'}
        </div>
        <div className="cd-auth-actions" style={{ marginTop: '1rem' }}>
          <button type="button" className="cd-btn-primary" onClick={() => navigate('/menu')}>
            Go to Main Menu
          </button>
          <button type="button" className="cd-btn-secondary" onClick={handleExit}>
            Sign Out (F3)
          </button>
        </div>
      </section>
    );
  }

  return (
    <section className="cd-card cd-auth-card">
      {menu && (
        <div className="cd-auth-meta">
          <span>Tran: {menu.tranId}</span>
          <span>Prog: {menu.programName}</span>
          <span>Date: {menu.header.currentDate}</span>
          <span>Time: {menu.header.currentTime}</span>
        </div>
      )}

      <div className="cd-auth-titles">
        <h1>{menu?.title ?? (menuType === 'admin' ? 'Admin Menu' : 'Main Menu')}</h1>
        {menu && (
          <p>
            {menu.header.title01} — {menu.header.title02} | Signed in as <strong>{menu.user.userId}</strong> (
            {menu.user.firstName} {menu.user.lastName})
          </p>
        )}
      </div>

      {menu && (
        <>
          <ul className="cd-menu-list">
            {menu.options.map((opt) => (
              <li key={opt.optionNumber}>
                <button
                  type="button"
                  className="cd-menu-item"
                  onClick={() => {
                    setOptionInput(opt.displayNumber);
                    void submitOption(opt.displayNumber);
                  }}
                >
                  <span>
                    <span className="cd-menu-item-num">{opt.displayNumber}.</span>
                    {opt.name}
                  </span>
                  <span className="cd-menu-item-pgm">{opt.programName}</span>
                </button>
              </li>
            ))}
          </ul>

          <form className="cd-menu-select-form" onSubmit={handleFormSubmit} noValidate>
            <label htmlFor="cd-menu-option" style={{ fontWeight: 600, color: '#0f766e' }}>
              Please select an option :
            </label>
            <input
              ref={inputRef}
              id="cd-menu-option"
              name="option"
              type="text"
              maxLength={2}
              className="cd-menu-option-input"
              value={optionInput}
              onChange={(e) => setOptionInput(e.target.value)}
            />
            <button type="submit" className="cd-btn-primary">
              Continue (ENTER)
            </button>
            <button type="button" className="cd-btn-secondary" onClick={handleExit}>
              Exit (F3)
            </button>
          </form>
        </>
      )}

      {message && (
        <div
          role="alert"
          className={`cd-auth-msg ${messageTone === 'green' ? 'cd-auth-msg-green' : 'cd-auth-msg-red'}`}
        >
          {message}
        </div>
      )}

      <div className="cd-auth-footer">ENTER=Continue &nbsp; F3=Exit</div>
    </section>
  );
}
