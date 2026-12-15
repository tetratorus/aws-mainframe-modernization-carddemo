import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { ApiError } from '../../shared/api';
import { fetchTransactionById, type TransactionDetail } from './api';
import './styles.css';

export function TransactionViewPage() {
  const { tranId: routeTranId } = useParams<{ tranId?: string }>();
  const navigate = useNavigate();

  const [tranIdInput, setTranIdInput] = useState(routeTranId ?? '');
  const [detail, setDetail] = useState<TransactionDetail | null>(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const loadTransaction = async (id: string) => {
    setLoading(true);
    setError('');
    try {
      const res = await fetchTransactionById(id);
      setDetail(res);
    } catch (err) {
      setDetail(null);
      setError(err instanceof ApiError ? err.message : 'Unable to lookup Transaction...');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (routeTranId) {
      setTranIdInput(routeTranId);
      void loadTransaction(routeTranId);
    }
  }, [routeTranId]);

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    void loadTransaction(tranIdInput);
  };

  const handleClear = () => {
    setTranIdInput('');
    setDetail(null);
    setError('');
  };

  return (
    <section className="cd-card">
      <div className="tx-header-row">
        <h1>View Transaction</h1>
        <span className="tx-meta">CT01 / COTRN01C</span>
      </div>

      {error && <div className="tx-banner tx-banner-error">{error}</div>}

      <form onSubmit={handleSubmit} className="tx-toolbar">
        <div className="tx-field">
          <label htmlFor="tx-view-id">Enter Tran ID</label>
          <input
            id="tx-view-id"
            type="text"
            maxLength={16}
            value={tranIdInput}
            onChange={(e) => setTranIdInput(e.target.value)}
            placeholder="16-digit Transaction ID"
          />
        </div>
        <button type="submit" className="tx-btn-primary" disabled={loading}>
          ENTER = Fetch
        </button>
        <button type="button" className="tx-btn-outline" onClick={handleClear}>
          F4 = Clear
        </button>
        <button
          type="button"
          className="tx-btn-outline"
          onClick={() => navigate('/transactions')}
        >
          F5 = Browse Tran.
        </button>
        <button type="button" className="tx-btn-outline" onClick={() => navigate(-1)}>
          F3 = Back
        </button>
      </form>

      <div className="tx-grid">
        <div className="tx-field">
          <label>Transaction ID</label>
          <div className="tx-detail-value">{detail?.tranId ?? ''}</div>
        </div>
        <div className="tx-field">
          <label>Card Number</label>
          <div className="tx-detail-value">{detail?.cardNum ?? ''}</div>
        </div>
        <div className="tx-field">
          <label>Type CD</label>
          <div className="tx-detail-value">{detail?.tranTypeCd ?? ''}</div>
        </div>
        <div className="tx-field">
          <label>Category CD</label>
          <div className="tx-detail-value">
            {detail?.tranCatCd !== undefined ? String(detail.tranCatCd).padStart(4, '0') : ''}
          </div>
        </div>
        <div className="tx-field">
          <label>Source</label>
          <div className="tx-detail-value">{detail?.tranSource ?? ''}</div>
        </div>
        <div className="tx-field">
          <label>Amount</label>
          <div className="tx-detail-value">{detail?.tranAmtFormatted ?? ''}</div>
        </div>
        <div className="tx-field tx-grid-wide">
          <label>Description</label>
          <div className="tx-detail-value">{detail?.tranDesc ?? ''}</div>
        </div>
        <div className="tx-field">
          <label>Orig Date / Timestamp</label>
          <div className="tx-detail-value">{detail?.origTs ?? ''}</div>
        </div>
        <div className="tx-field">
          <label>Proc Date / Timestamp</label>
          <div className="tx-detail-value">{detail?.procTs ?? ''}</div>
        </div>
        <div className="tx-field">
          <label>Merchant ID</label>
          <div className="tx-detail-value">
            {detail?.merchantId !== undefined ? String(detail.merchantId) : ''}
          </div>
        </div>
        <div className="tx-field">
          <label>Merchant Name</label>
          <div className="tx-detail-value">{detail?.merchantName ?? ''}</div>
        </div>
        <div className="tx-field">
          <label>Merchant City</label>
          <div className="tx-detail-value">{detail?.merchantCity ?? ''}</div>
        </div>
        <div className="tx-field">
          <label>Merchant Zip</label>
          <div className="tx-detail-value">{detail?.merchantZip ?? ''}</div>
        </div>
      </div>
    </section>
  );
}
