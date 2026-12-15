import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError } from '../../shared/api';
import { submitBillPayment } from './api';
import './styles.css';

export function BillPaymentPage() {
  const navigate = useNavigate();
  const [acctId, setAcctId] = useState('');
  const [currentBalanceFormatted, setCurrentBalanceFormatted] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState('');
  const [info, setInfo] = useState('');
  const [success, setSuccess] = useState('');
  const [paidTranId, setPaidTranId] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError('');
    setInfo('');
    setSuccess('');
    setPaidTranId(null);

    try {
      const res = await submitBillPayment(acctId, confirm);
      if (res.cleared) {
        setAcctId('');
        setCurrentBalanceFormatted('');
        setConfirm('');
      } else if (res.paid) {
        setSuccess(res.message);
        setPaidTranId(res.tranId);
        setAcctId('');
        setCurrentBalanceFormatted('');
        setConfirm('');
      } else if (res.confirmationRequired) {
        setAcctId(res.acctId);
        setCurrentBalanceFormatted(res.currentBalanceFormatted);
        setInfo(res.message);
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Unable to process Bill Payment...');
    } finally {
      setLoading(false);
    }
  };

  const handleClear = () => {
    setAcctId('');
    setCurrentBalanceFormatted('');
    setConfirm('');
    setError('');
    setInfo('');
    setSuccess('');
    setPaidTranId(null);
  };

  return (
    <section className="cd-card">
      <div className="tx-header-row">
        <h1>Bill Payment</h1>
        <span className="tx-meta">CB00 / COBIL00C</span>
      </div>

      {error && <div className="tx-banner tx-banner-error">{error}</div>}
      {success && (
        <div className="tx-banner tx-banner-success">
          {success}{' '}
          {paidTranId && (
            <Link to={`/transactions/view/${encodeURIComponent(paidTranId)}`}>
              View Transaction
            </Link>
          )}
        </div>
      )}
      {!error && !success && info && <div className="tx-banner tx-banner-info">{info}</div>}

      <form onSubmit={handleSubmit}>
        <div className="tx-grid">
          <div className="tx-field">
            <label htmlFor="bill-acct-id">Enter Acct ID</label>
            <input
              id="bill-acct-id"
              maxLength={11}
              value={acctId}
              onChange={(e) => setAcctId(e.target.value)}
              placeholder="e.g. 00000000001"
            />
          </div>
          <div className="tx-field">
            <label>Your current balance is</label>
            <div className="tx-detail-value">{currentBalanceFormatted || '—'}</div>
          </div>
        </div>

        <div className="tx-confirm-box">
          <label htmlFor="bill-confirm">
            Do you want to pay your balance now. Please confirm (Y/N):
          </label>
          <input
            id="bill-confirm"
            className="tx-sel-input"
            maxLength={1}
            value={confirm}
            onChange={(e) => setConfirm(e.target.value)}
          />
        </div>

        <div className="tx-actions">
          <button type="submit" className="tx-btn-primary" disabled={loading}>
            ENTER = Continue
          </button>
          <button type="button" className="tx-btn-outline" onClick={handleClear}>
            F4 = Clear
          </button>
          <button type="button" className="tx-btn-outline" onClick={() => navigate('/')}>
            F3 = Back
          </button>
        </div>
      </form>
    </section>
  );
}
