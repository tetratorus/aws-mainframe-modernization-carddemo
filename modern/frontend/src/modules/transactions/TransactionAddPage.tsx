import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError } from '../../shared/api';
import {
  fetchLastTransactionTemplate,
  submitAddTransaction,
  type TransactionAddRequest,
} from './api';
import './styles.css';

const EMPTY_FORM: TransactionAddRequest = {
  acctId: '',
  cardNum: '',
  tranTypeCd: '',
  tranCatCd: '',
  tranSource: '',
  tranDesc: '',
  tranAmt: '',
  origDate: '',
  procDate: '',
  merchantId: '',
  merchantName: '',
  merchantCity: '',
  merchantZip: '',
  confirm: '',
};

export function TransactionAddPage() {
  const navigate = useNavigate();
  const [form, setForm] = useState<TransactionAddRequest>(EMPTY_FORM);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [createdTranId, setCreatedTranId] = useState<string | null>(null);
  const [info, setInfo] = useState('');
  const [loading, setLoading] = useState(false);

  const updateField = (key: keyof TransactionAddRequest, value: string) => {
    setForm((prev) => ({ ...prev, [key]: value }));
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError('');
    setSuccess('');
    setInfo('');
    setCreatedTranId(null);

    try {
      const res = await submitAddTransaction(form);
      if (res.created) {
        setSuccess(res.message);
        setCreatedTranId(res.tranId);
        setForm(EMPTY_FORM);
      } else if (res.confirmationRequired) {
        setForm((prev) => ({
          ...prev,
          acctId: res.acctId || prev.acctId,
          cardNum: res.cardNum || prev.cardNum,
          tranAmt: res.tranAmtFormatted || prev.tranAmt,
        }));
        setInfo(res.message);
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Unable to Add Transaction...');
    } finally {
      setLoading(false);
    }
  };

  const handleCopyLast = async () => {
    setLoading(true);
    setError('');
    setSuccess('');
    setInfo('');
    try {
      const last = await fetchLastTransactionTemplate();
      setForm((prev) => ({
        ...prev,
        tranTypeCd: last.tranTypeCd,
        tranCatCd: last.tranCatCd,
        tranSource: last.tranSource,
        tranAmt: last.tranAmtFormatted,
        tranDesc: last.tranDesc,
        origDate: last.origDate,
        procDate: last.procDate,
        merchantId: last.merchantId,
        merchantName: last.merchantName,
        merchantCity: last.merchantCity,
        merchantZip: last.merchantZip,
      }));
      setInfo('Copied last transaction data. Enter Account # or Card # and confirm (Y/N).');
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Unable to lookup Transaction...');
    } finally {
      setLoading(false);
    }
  };

  const handleClear = () => {
    setForm(EMPTY_FORM);
    setError('');
    setSuccess('');
    setInfo('');
    setCreatedTranId(null);
  };

  return (
    <section className="cd-card">
      <div className="tx-header-row">
        <h1>Add Transaction</h1>
        <span className="tx-meta">CT02 / COTRN02C</span>
      </div>

      {error && <div className="tx-banner tx-banner-error">{error}</div>}
      {success && (
        <div className="tx-banner tx-banner-success">
          {success}{' '}
          {createdTranId && (
            <Link to={`/transactions/view/${encodeURIComponent(createdTranId)}`}>
              View Transaction
            </Link>
          )}
        </div>
      )}
      {!error && !success && info && <div className="tx-banner tx-banner-info">{info}</div>}

      <form onSubmit={handleSubmit}>
        <div className="tx-grid">
          <div className="tx-field">
            <label htmlFor="tx-add-acct">Enter Acct #</label>
            <input
              id="tx-add-acct"
              maxLength={11}
              value={form.acctId}
              onChange={(e) => updateField('acctId', e.target.value)}
              placeholder="11-digit Account ID"
            />
          </div>
          <div className="tx-field">
            <label htmlFor="tx-add-card">(or) Card #</label>
            <input
              id="tx-add-card"
              maxLength={16}
              value={form.cardNum}
              onChange={(e) => updateField('cardNum', e.target.value)}
              placeholder="16-digit Card Number"
            />
          </div>
          <div className="tx-field">
            <label htmlFor="tx-add-type">Type CD</label>
            <input
              id="tx-add-type"
              maxLength={2}
              value={form.tranTypeCd}
              onChange={(e) => updateField('tranTypeCd', e.target.value)}
              placeholder="e.g. 01"
            />
          </div>
          <div className="tx-field">
            <label htmlFor="tx-add-cat">Category CD</label>
            <input
              id="tx-add-cat"
              maxLength={4}
              value={form.tranCatCd}
              onChange={(e) => updateField('tranCatCd', e.target.value)}
              placeholder="e.g. 0001"
            />
          </div>
          <div className="tx-field">
            <label htmlFor="tx-add-src">Source</label>
            <input
              id="tx-add-src"
              maxLength={10}
              value={form.tranSource}
              onChange={(e) => updateField('tranSource', e.target.value)}
              placeholder="e.g. POS TERM"
            />
          </div>
          <div className="tx-field tx-grid-wide">
            <label htmlFor="tx-add-desc">Description</label>
            <input
              id="tx-add-desc"
              maxLength={60}
              value={form.tranDesc}
              onChange={(e) => updateField('tranDesc', e.target.value)}
              placeholder="Transaction description"
            />
          </div>
          <div className="tx-field">
            <label htmlFor="tx-add-amt">Amount</label>
            <input
              id="tx-add-amt"
              maxLength={12}
              value={form.tranAmt}
              onChange={(e) => updateField('tranAmt', e.target.value)}
              placeholder="+00000100.00"
            />
            <span className="tx-hint">Format: (-99999999.99)</span>
          </div>
          <div className="tx-field">
            <label htmlFor="tx-add-orig">Orig Date</label>
            <input
              id="tx-add-orig"
              maxLength={10}
              value={form.origDate}
              onChange={(e) => updateField('origDate', e.target.value)}
              placeholder="YYYY-MM-DD"
            />
            <span className="tx-hint">(YYYY-MM-DD)</span>
          </div>
          <div className="tx-field">
            <label htmlFor="tx-add-proc">Proc Date</label>
            <input
              id="tx-add-proc"
              maxLength={10}
              value={form.procDate}
              onChange={(e) => updateField('procDate', e.target.value)}
              placeholder="YYYY-MM-DD"
            />
            <span className="tx-hint">(YYYY-MM-DD)</span>
          </div>
          <div className="tx-field">
            <label htmlFor="tx-add-mid">Merchant ID</label>
            <input
              id="tx-add-mid"
              maxLength={9}
              value={form.merchantId}
              onChange={(e) => updateField('merchantId', e.target.value)}
              placeholder="9-digit numeric"
            />
          </div>
          <div className="tx-field">
            <label htmlFor="tx-add-mname">Merchant Name</label>
            <input
              id="tx-add-mname"
              maxLength={30}
              value={form.merchantName}
              onChange={(e) => updateField('merchantName', e.target.value)}
            />
          </div>
          <div className="tx-field">
            <label htmlFor="tx-add-mcity">Merchant City</label>
            <input
              id="tx-add-mcity"
              maxLength={25}
              value={form.merchantCity}
              onChange={(e) => updateField('merchantCity', e.target.value)}
            />
          </div>
          <div className="tx-field">
            <label htmlFor="tx-add-mzip">Merchant Zip</label>
            <input
              id="tx-add-mzip"
              maxLength={10}
              value={form.merchantZip}
              onChange={(e) => updateField('merchantZip', e.target.value)}
            />
          </div>
        </div>

        <div className="tx-confirm-box">
          <label htmlFor="tx-add-confirm">
            You are about to add this transaction. Please confirm (Y/N):
          </label>
          <input
            id="tx-add-confirm"
            className="tx-sel-input"
            maxLength={1}
            value={form.confirm}
            onChange={(e) => updateField('confirm', e.target.value)}
          />
        </div>

        <div className="tx-actions">
          <button type="submit" className="tx-btn-primary" disabled={loading}>
            ENTER = Continue
          </button>
          <button type="button" className="tx-btn-outline" disabled={loading} onClick={handleCopyLast}>
            F5 = Copy Last Tran.
          </button>
          <button type="button" className="tx-btn-outline" disabled={loading} onClick={handleClear}>
            F4 = Clear
          </button>
          <button type="button" className="tx-btn-outline" onClick={() => navigate('/transactions')}>
            F3 = Back
          </button>
        </div>
      </form>
    </section>
  );
}
