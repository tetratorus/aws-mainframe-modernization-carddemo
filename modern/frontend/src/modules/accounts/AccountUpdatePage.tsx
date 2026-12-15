import { FormEvent, useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import {
  AccountPayload,
  AccountViewResponse,
  extractApiError,
  fetchAccountForUpdate,
  updateAccount,
} from './api';
import './accounts.css';

export function AccountUpdatePage() {
  const { acctId: paramAcctId } = useParams();
  const [searchParams] = useSearchParams();
  const initialAcctId = paramAcctId ?? searchParams.get('acctId') ?? '';

  const [acctInput, setAcctInput] = useState(initialAcctId);
  const [record, setRecord] = useState<AccountViewResponse | null>(null);
  const [original, setOriginal] = useState<AccountPayload | null>(null);
  const [form, setForm] = useState<AccountPayload | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);

  const loadAccount = async (id: string) => {
    setError(null);
    setMessage(null);
    setFieldErrors({});
    setLoading(true);
    try {
      const res = await fetchAccountForUpdate(id);
      setRecord(res);
      setOriginal(res.data);
      setForm({ ...res.data });
      setMessage(res.message);
    } catch (err) {
      setRecord(null);
      setOriginal(null);
      setForm(null);
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (initialAcctId) {
      setAcctInput(initialAcctId);
      void loadAccount(initialAcctId);
    }
  }, [initialAcctId]);

  const handleLookup = (e: FormEvent) => {
    e.preventDefault();
    void loadAccount(acctInput);
  };

  const setField = <K extends keyof AccountPayload>(key: K, value: AccountPayload[K]) => {
    setForm((prev) => (prev ? { ...prev, [key]: value } : prev));
  };

  const handleSave = async (e: FormEvent) => {
    e.preventDefault();
    if (!record || !original || !form) return;

    setError(null);
    setMessage(null);
    setFieldErrors({});
    setSaving(true);
    try {
      const saved = await updateAccount(record.acctIdFormatted, {
        original,
        updated: form,
      });
      setRecord(saved);
      setOriginal(saved.data);
      setForm({ ...saved.data });
      setMessage(saved.message);
    } catch (err) {
      const apiErr = extractApiError<AccountViewResponse>(err);
      setError(apiErr.message);
      setFieldErrors(apiErr.fieldErrors);
      if (apiErr.status === 409 && apiErr.latestData) {
        setRecord(apiErr.latestData);
        setOriginal(apiErr.latestData.data);
        setForm({ ...apiErr.latestData.data });
      }
    } finally {
      setSaving(false);
    }
  };

  const handleReset = () => {
    if (original) {
      setForm({ ...original });
      setFieldErrors({});
      setError(null);
      setMessage('Changes cancelled. Restored fetched values.');
    }
  };

  const renderInput = (
    key: keyof AccountPayload,
    label: string,
    maxLength?: number
  ) => {
    if (!form) return null;
    const err = fieldErrors[key];
    return (
      <div className="acct-field">
        <label htmlFor={`acct-upd-${key}`}>{label}</label>
        <input
          id={`acct-upd-${key}`}
          className={`acct-input${err ? ' acct-input-error' : ''}`}
          value={form[key] == null ? '' : String(form[key])}
          maxLength={maxLength}
          onChange={(e) => {
            if (key === 'ficoCreditScore') {
              const raw = e.target.value.trim();
              setField(key, raw === '' ? null : Number(raw));
            } else {
              setField(key, e.target.value as AccountPayload[typeof key]);
            }
          }}
        />
        {err && <span className="acct-field-error">{err}</span>}
      </div>
    );
  };

  return (
    <div className="cd-card acct-screen">
      <div className="acct-header">
        <div>
          <h2 className="acct-title">Update Account</h2>
          <div className="acct-meta">TRAN: CAUP | PROG: COACTUPC</div>
        </div>
        {record && (
          <Link className="acct-btn-outline" to={`/accounts/view/${record.acctIdFormatted}`}>
            View Account (CAVW)
          </Link>
        )}
      </div>

      <form className="acct-search-bar" onSubmit={handleLookup}>
        <div className="acct-field">
          <label htmlFor="acct-upd-lookup">Account Number (11 digits)</label>
          <input
            id="acct-upd-lookup"
            className="acct-input"
            value={acctInput}
            onChange={(e) => setAcctInput(e.target.value)}
            placeholder="00000000001"
            maxLength={11}
          />
        </div>
        <button className="acct-btn-primary" type="submit" disabled={loading}>
          {loading ? 'Loading...' : 'Fetch Account'}
        </button>
      </form>

      {error && <div className="acct-banner acct-banner-error">{error}</div>}
      {message && !error && <div className="acct-banner acct-banner-success">{message}</div>}

      {record && form && (
        <form className="acct-screen" onSubmit={handleSave}>
          <h3 className="acct-section-title">Account Information ({record.acctIdFormatted})</h3>
          <div className="acct-grid">
            {renderInput('activeStatus', 'Active Status (Y/N)', 1)}
            {renderInput('openDate', 'Open Date (YYYY-MM-DD)', 10)}
            {renderInput('expirationDate', 'Expiry Date (YYYY-MM-DD)', 10)}
            {renderInput('reissueDate', 'Reissue Date (YYYY-MM-DD)', 10)}
            {renderInput('creditLimit', 'Credit Limit')}
            {renderInput('cashCreditLimit', 'Cash Credit Limit')}
            {renderInput('currBal', 'Current Balance')}
            {renderInput('currCycCredit', 'Current Cycle Credit')}
            {renderInput('currCycDebit', 'Current Cycle Debit')}
            {renderInput('groupId', 'Account Group', 10)}
          </div>

          <h3 className="acct-section-title">Customer Information ({record.custIdFormatted})</h3>
          <div className="acct-grid">
            {renderInput('firstName', 'First Name', 25)}
            {renderInput('middleName', 'Middle Name', 25)}
            {renderInput('lastName', 'Last Name', 25)}
            {renderInput('ssn', 'SSN (XXX-XX-XXXX)', 11)}
            {renderInput('dobYyyyMmDd', 'Date of Birth (YYYY-MM-DD)', 10)}
            {renderInput('ficoCreditScore', 'FICO Score (300-850)', 3)}
            {renderInput('addrLine1', 'Address Line 1', 50)}
            {renderInput('addrLine2', 'Address Line 2', 50)}
            {renderInput('addrLine3', 'City', 50)}
            {renderInput('addrStateCd', 'State (2-letter)', 2)}
            {renderInput('addrZip', 'ZIP Code', 10)}
            {renderInput('addrCountryCd', 'Country (3-letter)', 3)}
            {renderInput('phoneNum1', 'Phone 1 ((999)999-9999)', 15)}
            {renderInput('phoneNum2', 'Phone 2 ((999)999-9999)', 15)}
            {renderInput('govtIssuedId', 'Govt Issued ID', 20)}
            {renderInput('eftAccountId', 'EFT Account ID (10 digits)', 10)}
            {renderInput('priCardHolderInd', 'Primary Card Holder (Y/N)', 1)}
          </div>

          <div className="acct-actions-row">
            <div className="acct-btn-group">
              <button className="acct-btn-primary" type="submit" disabled={saving}>
                {saving ? 'Saving...' : 'Save Changes (PF5)'}
              </button>
              <button className="acct-btn-outline" type="button" onClick={handleReset} disabled={saving}>
                Cancel Changes (PF12)
              </button>
            </div>
          </div>
        </form>
      )}
    </div>
  );
}
