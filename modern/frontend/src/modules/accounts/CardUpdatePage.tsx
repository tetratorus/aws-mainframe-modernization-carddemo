import { FormEvent, useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import {
  CardDetailResponse,
  CardEditablePayload,
  extractApiError,
  fetchCardDetail,
  updateCard,
} from './api';
import './accounts.css';

export function CardUpdatePage() {
  const { cardNum: paramCardNum } = useParams();
  const [searchParams] = useSearchParams();
  const initialCardNum = paramCardNum ?? searchParams.get('cardNum') ?? '';
  const initialAcctId = searchParams.get('acctId') ?? '';

  const [acctInput, setAcctInput] = useState(initialAcctId);
  const [cardInput, setCardInput] = useState(initialCardNum);
  const [card, setCard] = useState<CardDetailResponse | null>(null);
  const [original, setOriginal] = useState<CardEditablePayload | null>(null);
  const [form, setForm] = useState<CardEditablePayload | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);

  const loadCard = async (cNum: string, aId?: string) => {
    setError(null);
    setMessage(null);
    setFieldErrors({});
    setLoading(true);
    try {
      const res = await fetchCardDetail(cNum, aId);
      setCard(res);
      setOriginal(res.editable);
      setForm({ ...res.editable });
      setAcctInput(res.acctIdFormatted);
      setCardInput(res.cardNum);
      setMessage('Found card for update');
    } catch (err) {
      setCard(null);
      setOriginal(null);
      setForm(null);
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (initialCardNum) {
      void loadCard(initialCardNum, initialAcctId || undefined);
    }
  }, [initialCardNum, initialAcctId]);

  const handleLookup = (e: FormEvent) => {
    e.preventDefault();
    void loadCard(cardInput, acctInput || undefined);
  };

  const handleSave = async (e: FormEvent) => {
    e.preventDefault();
    if (!card || !original || !form) return;

    setError(null);
    setMessage(null);
    setFieldErrors({});
    setSaving(true);
    try {
      const updated = await updateCard(card.cardNum, {
        acctId: card.acctIdFormatted,
        original,
        updated: form,
      });
      setCard(updated);
      setOriginal(updated.editable);
      setForm({ ...updated.editable });
      setMessage(updated.message);
    } catch (err) {
      const apiErr = extractApiError<CardDetailResponse>(err);
      setError(apiErr.message);
      setFieldErrors(apiErr.fieldErrors);
      if (apiErr.status === 409 && apiErr.latestData) {
        setCard(apiErr.latestData);
        setOriginal(apiErr.latestData.editable);
        setForm({ ...apiErr.latestData.editable });
      }
    } finally {
      setSaving(false);
    }
  };

  const handleCancel = () => {
    if (original) {
      setForm({ ...original });
      setFieldErrors({});
      setError(null);
      setMessage('Changes cancelled. Restored fetched values.');
    }
  };

  return (
    <div className="cd-card acct-screen">
      <div className="acct-header">
        <div>
          <h2 className="acct-title">Credit Card Update</h2>
          <div className="acct-meta">TRAN: CCUP | PROG: COCRDUPC</div>
        </div>
        <div className="acct-btn-group">
          <Link className="acct-btn-outline" to="/cards">
            Back to Card List (PF3)
          </Link>
          {card && (
            <Link
              className="acct-btn-outline"
              to={`/cards/${card.cardNum}?acctId=${card.acctIdFormatted}`}
            >
              View Detail (CCDL)
            </Link>
          )}
        </div>
      </div>

      <form className="acct-search-bar" onSubmit={handleLookup}>
        <div className="acct-field">
          <label htmlFor="card-upd-acct">Account Number (11 digits)</label>
          <input
            id="card-upd-acct"
            className="acct-input"
            value={acctInput}
            onChange={(e) => setAcctInput(e.target.value)}
            placeholder="00000000050"
            maxLength={11}
          />
        </div>
        <div className="acct-field">
          <label htmlFor="card-upd-num">Card Number (16 digits)</label>
          <input
            id="card-upd-num"
            className="acct-input"
            value={cardInput}
            onChange={(e) => setCardInput(e.target.value)}
            placeholder="0500024453765740"
            maxLength={16}
          />
        </div>
        <button className="acct-btn-primary" type="submit" disabled={loading}>
          {loading ? 'Loading...' : 'Fetch Card'}
        </button>
      </form>

      {error && <div className="acct-banner acct-banner-error">{error}</div>}
      {message && !error && <div className="acct-banner acct-banner-success">{message}</div>}

      {card && form && (
        <form className="acct-screen" onSubmit={handleSave}>
          <div className="acct-grid">
            <div className="acct-field">
              <label htmlFor="card-upd-name">Name on Card</label>
              <input
                id="card-upd-name"
                className={`acct-input${fieldErrors.embossedName ? ' acct-input-error' : ''}`}
                value={form.embossedName}
                maxLength={50}
                onChange={(e) => setForm({ ...form, embossedName: e.target.value })}
              />
              {fieldErrors.embossedName && (
                <span className="acct-field-error">{fieldErrors.embossedName}</span>
              )}
            </div>

            <div className="acct-field">
              <label htmlFor="card-upd-status">Card Active (Y/N)</label>
              <input
                id="card-upd-status"
                className={`acct-input${fieldErrors.activeStatus ? ' acct-input-error' : ''}`}
                value={form.activeStatus}
                maxLength={1}
                onChange={(e) => setForm({ ...form, activeStatus: e.target.value.toUpperCase() })}
              />
              {fieldErrors.activeStatus && (
                <span className="acct-field-error">{fieldErrors.activeStatus}</span>
              )}
            </div>

            <div className="acct-field">
              <label htmlFor="card-upd-month">Expiry Month (01-12)</label>
              <input
                id="card-upd-month"
                className={`acct-input${fieldErrors.expiryMonth ? ' acct-input-error' : ''}`}
                value={form.expiryMonth}
                maxLength={2}
                onChange={(e) => setForm({ ...form, expiryMonth: e.target.value })}
              />
              {fieldErrors.expiryMonth && (
                <span className="acct-field-error">{fieldErrors.expiryMonth}</span>
              )}
            </div>

            <div className="acct-field">
              <label htmlFor="card-upd-year">Expiry Year (1950-2099)</label>
              <input
                id="card-upd-year"
                className={`acct-input${fieldErrors.expiryYear ? ' acct-input-error' : ''}`}
                value={form.expiryYear}
                maxLength={4}
                onChange={(e) => setForm({ ...form, expiryYear: e.target.value })}
              />
              {fieldErrors.expiryYear && (
                <span className="acct-field-error">{fieldErrors.expiryYear}</span>
              )}
            </div>
          </div>

          <div className="acct-actions-row">
            <div className="acct-btn-group">
              <button className="acct-btn-primary" type="submit" disabled={saving}>
                {saving ? 'Saving...' : 'Save Changes (PF5)'}
              </button>
              <button className="acct-btn-outline" type="button" onClick={handleCancel} disabled={saving}>
                Cancel Changes (PF12)
              </button>
            </div>
          </div>
        </form>
      )}
    </div>
  );
}
