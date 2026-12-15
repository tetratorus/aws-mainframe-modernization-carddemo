import { FormEvent, useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { CardListResponse, dispatchCardAction, extractApiError, listCards } from './api';
import './accounts.css';

export function CardListPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const initialAcctId = searchParams.get('acctId') ?? '';
  const initialCardNum = searchParams.get('cardNum') ?? '';

  const [acctFilter, setAcctFilter] = useState(initialAcctId);
  const [cardFilter, setCardFilter] = useState(initialCardNum);
  const [pageData, setPageData] = useState<CardListResponse | null>(null);
  const [actionCodes, setActionCodes] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const loadPage = async (opts: {
    acctId?: string;
    cardNum?: string;
    direction?: 'FIRST' | 'NEXT' | 'PREV';
    cursor?: string | null;
    pageNum?: number;
  }) => {
    setError(null);
    setLoading(true);
    try {
      const res = await listCards(opts);
      setPageData(res);
      setActionCodes({});
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    setAcctFilter(initialAcctId);
    setCardFilter(initialCardNum);
    void loadPage({
      acctId: initialAcctId,
      cardNum: initialCardNum,
      direction: 'FIRST',
      pageNum: 1,
    });
  }, [initialAcctId, initialCardNum]);

  const handleSearch = (e: FormEvent) => {
    e.preventDefault();
    void loadPage({
      acctId: acctFilter,
      cardNum: cardFilter,
      direction: 'FIRST',
      pageNum: 1,
    });
  };

  const handlePrev = () => {
    if (!pageData) return;
    void loadPage({
      acctId: pageData.acctIdFilter,
      cardNum: pageData.cardNumFilter,
      direction: 'PREV',
      cursor: pageData.firstCardNum,
      pageNum: pageData.pageNum,
    });
  };

  const handleNext = () => {
    if (!pageData) return;
    void loadPage({
      acctId: pageData.acctIdFilter,
      cardNum: pageData.cardNumFilter,
      direction: 'NEXT',
      cursor: pageData.lastCardNum,
      pageNum: pageData.pageNum,
    });
  };

  const handleActionSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!pageData) return;
    setError(null);
    const selections = pageData.items.map((row) => ({
      cardNum: row.cardNum,
      acctId: row.acctId,
      actionCode: actionCodes[row.cardNum] ?? '',
    }));
    try {
      const dispatch = await dispatchCardAction(selections);
      navigate(dispatch.targetRoute);
    } catch (err) {
      setError(extractApiError(err).message);
    }
  };

  return (
    <div className="cd-card acct-screen">
      <div className="acct-header">
        <div>
          <h2 className="acct-title">List Credit Cards</h2>
          <div className="acct-meta">
            TRAN: CCLI | PROG: COCRDLIC | PAGE: {pageData?.pageNum ?? 1}
          </div>
        </div>
        {pageData && (
          <div className="acct-meta">
            Showing {pageData.items.length} of {pageData.totalMatching} cards (7 per page)
          </div>
        )}
      </div>

      <form className="acct-search-bar" onSubmit={handleSearch}>
        <div className="acct-field">
          <label htmlFor="card-list-acct">Account Number</label>
          <input
            id="card-list-acct"
            className="acct-input"
            value={acctFilter}
            onChange={(e) => setAcctFilter(e.target.value)}
            placeholder="11 digits (optional)"
            maxLength={11}
          />
        </div>
        <div className="acct-field">
          <label htmlFor="card-list-num">Credit Card Number</label>
          <input
            id="card-list-num"
            className="acct-input"
            value={cardFilter}
            onChange={(e) => setCardFilter(e.target.value)}
            placeholder="16 digits (optional)"
            maxLength={16}
          />
        </div>
        <button className="acct-btn-primary" type="submit" disabled={loading}>
          {loading ? 'Loading...' : 'Filter'}
        </button>
        <button
          className="acct-btn-outline"
          type="button"
          onClick={() => {
            setAcctFilter('');
            setCardFilter('');
            void loadPage({ direction: 'FIRST', pageNum: 1 });
          }}
        >
          Clear
        </button>
      </form>

      {error && <div className="acct-banner acct-banner-error">{error}</div>}
      {pageData && !error && (
        <div className="acct-banner acct-banner-info">{pageData.message}</div>
      )}

      {pageData && (
        <form className="acct-screen" onSubmit={handleActionSubmit}>
          <table className="acct-table">
            <thead>
              <tr>
                <th>Sel (S/U)</th>
                <th>Account Number</th>
                <th>Card Number</th>
                <th>Embossed Name</th>
                <th>Active</th>
                <th>Expiry</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {pageData.items.length === 0 ? (
                <tr>
                  <td colSpan={7}>No matching credit cards.</td>
                </tr>
              ) : (
                pageData.items.map((row) => (
                  <tr key={row.cardNum}>
                    <td>
                      <input
                        className="acct-input acct-action-input"
                        maxLength={1}
                        aria-label={`Action for card ${row.cardNum}`}
                        value={actionCodes[row.cardNum] ?? ''}
                        onChange={(e) =>
                          setActionCodes((prev) => ({
                            ...prev,
                            [row.cardNum]: e.target.value.toUpperCase(),
                          }))
                        }
                      />
                    </td>
                    <td>
                      <Link to={`/accounts/view/${row.acctIdFormatted}`}>
                        {row.acctIdFormatted}
                      </Link>
                    </td>
                    <td>{row.cardNum}</td>
                    <td>{row.embossedName}</td>
                    <td>{row.activeStatus}</td>
                    <td>{row.expirationDate}</td>
                    <td>
                      <div className="acct-btn-group">
                        <Link
                          className="acct-btn-outline"
                          to={`/cards/${row.cardNum}?acctId=${row.acctIdFormatted}`}
                        >
                          Detail (S)
                        </Link>
                        <Link
                          className="acct-btn-outline"
                          to={`/cards/${row.cardNum}/edit?acctId=${row.acctIdFormatted}`}
                        >
                          Update (U)
                        </Link>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>

          <div className="acct-actions-row">
            <button className="acct-btn-primary" type="submit" disabled={pageData.items.length === 0}>
              Execute Selection (Enter)
            </button>
            <div className="acct-btn-group">
              <button
                className="acct-btn-outline"
                type="button"
                onClick={handlePrev}
                disabled={loading || !pageData.hasPrevPage}
              >
                PF7 Prev Page
              </button>
              <button
                className="acct-btn-outline"
                type="button"
                onClick={handleNext}
                disabled={loading || !pageData.hasNextPage}
              >
                PF8 Next Page
              </button>
            </div>
          </div>
        </form>
      )}
    </div>
  );
}
