import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiError } from '../../shared/api';
import { fetchTransactions, type TransactionListResponse } from './api';
import './styles.css';

export function TransactionListPage() {
  const navigate = useNavigate();
  const [searchTranId, setSearchTranId] = useState('');
  const [data, setData] = useState<TransactionListResponse | null>(null);
  const [selections, setSelections] = useState<Record<string, string>>({});
  const [error, setError] = useState('');
  const [info, setInfo] = useState('');
  const [loading, setLoading] = useState(false);

  const loadPage = async (params: Parameters<typeof fetchTransactions>[0]) => {
    setLoading(true);
    setError('');
    setInfo('');
    try {
      const res = await fetchTransactions(params);
      setData(res);
      setSelections({});
      if (res.message) {
        setInfo(res.message);
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Unable to lookup transaction...');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadPage({ direction: 'INITIAL' });
  }, []);

  const handleEnter = (e: FormEvent) => {
    e.preventDefault();
    setError('');

    // Check row selection first (matches COTRN00C PROCESS-ENTER-KEY)
    const selectedEntry = Object.entries(selections).find(([, val]) => val.trim() !== '');
    if (selectedEntry) {
      const [tranId, flag] = selectedEntry;
      if (flag.trim().toUpperCase() === 'S') {
        navigate(`/transactions/view/${encodeURIComponent(tranId)}`);
        return;
      }
      setError('Invalid selection. Valid value is S');
      return;
    }

    void loadPage({ tranId: searchTranId.trim() || undefined, direction: 'INITIAL' });
  };

  const handlePrevPage = () => {
    if (!data) return;
    void loadPage({
      direction: 'PREV',
      cursor: data.firstTranId,
      pageNum: data.pageNum,
    });
  };

  const handleNextPage = () => {
    if (!data) return;
    void loadPage({
      direction: 'NEXT',
      cursor: data.lastTranId,
      pageNum: data.pageNum,
      hasNextPage: data.hasNextPage,
    });
  };

  return (
    <section className="cd-card">
      <div className="tx-header-row">
        <h1>List Transactions</h1>
        <span className="tx-meta">
          CT00 / COTRN00C &middot; Page: {data?.pageNum ?? 1}
        </span>
      </div>

      {error && <div className="tx-banner tx-banner-error">{error}</div>}
      {!error && info && <div className="tx-banner tx-banner-info">{info}</div>}

      <form onSubmit={handleEnter}>
        <div className="tx-toolbar">
          <div className="tx-field">
            <label htmlFor="tx-search-id">Search Tran ID</label>
            <input
              id="tx-search-id"
              type="text"
              maxLength={16}
              value={searchTranId}
              onChange={(e) => setSearchTranId(e.target.value)}
              placeholder="e.g. 0000000000683580"
            />
          </div>
          <button type="submit" className="tx-btn-primary" disabled={loading}>
            Enter / Search
          </button>
          <button
            type="button"
            className="tx-btn-outline"
            disabled={loading}
            onClick={() => {
              setSearchTranId('');
              void loadPage({ direction: 'INITIAL' });
            }}
          >
            Reset
          </button>
          <button
            type="button"
            className="tx-btn-outline"
            onClick={() => navigate('/transactions/add')}
          >
            Add Transaction
          </button>
        </div>

        <table className="tx-table">
          <thead>
            <tr>
              <th>Sel</th>
              <th>Transaction ID</th>
              <th>Date</th>
              <th>Description</th>
              <th className="tx-num">Amount</th>
              <th>Action</th>
            </tr>
          </thead>
          <tbody>
            {data && data.items.length > 0 ? (
              data.items.map((item) => (
                <tr key={item.tranId}>
                  <td>
                    <input
                      aria-label={`Select ${item.tranId}`}
                      className="tx-sel-input"
                      maxLength={1}
                      value={selections[item.tranId] ?? ''}
                      onChange={(e) =>
                        setSelections((prev) => ({ ...prev, [item.tranId]: e.target.value }))
                      }
                    />
                  </td>
                  <td className="tx-mono">{item.tranId}</td>
                  <td className="tx-mono">{item.date}</td>
                  <td>{item.tranDesc}</td>
                  <td className="tx-num">{item.tranAmtFormatted}</td>
                  <td>
                    <button
                      type="button"
                      className="tx-btn-outline"
                      onClick={() => navigate(`/transactions/view/${encodeURIComponent(item.tranId)}`)}
                    >
                      View (S)
                    </button>
                  </td>
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={6}>
                  {loading ? 'Loading transactions...' : 'No transactions to display.'}
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </form>

      <div className="tx-actions">
        <button
          type="button"
          className="tx-btn-outline"
          disabled={loading}
          onClick={handlePrevPage}
        >
          F7 = Backward
        </button>
        <button
          type="button"
          className="tx-btn-outline"
          disabled={loading}
          onClick={handleNextPage}
        >
          F8 = Forward
        </button>
        <button type="button" className="tx-btn-outline" onClick={() => navigate('/')}>
          F3 = Back
        </button>
      </div>
    </section>
  );
}
