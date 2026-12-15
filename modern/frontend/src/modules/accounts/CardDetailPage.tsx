import { FormEvent, useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import { CardDetailResponse, extractApiError, fetchCardDetail } from './api';
import './accounts.css';

export function CardDetailPage() {
  const { cardNum: paramCardNum } = useParams();
  const [searchParams] = useSearchParams();
  const initialCardNum = paramCardNum ?? searchParams.get('cardNum') ?? '';
  const initialAcctId = searchParams.get('acctId') ?? '';

  const [acctInput, setAcctInput] = useState(initialAcctId);
  const [cardInput, setCardInput] = useState(initialCardNum);
  const [card, setCard] = useState<CardDetailResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const loadDetail = async (cNum: string, aId?: string) => {
    setError(null);
    setLoading(true);
    try {
      const res = await fetchCardDetail(cNum, aId);
      setCard(res);
      setAcctInput(res.acctIdFormatted);
      setCardInput(res.cardNum);
    } catch (err) {
      setCard(null);
      setError(extractApiError(err).message);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (initialCardNum) {
      void loadDetail(initialCardNum, initialAcctId || undefined);
    }
  }, [initialCardNum, initialAcctId]);

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    void loadDetail(cardInput, acctInput);
  };

  return (
    <div className="cd-card acct-screen">
      <div className="acct-header">
        <div>
          <h2 className="acct-title">Credit Card Detail</h2>
          <div className="acct-meta">TRAN: CCDL | PROG: COCRDSLC</div>
        </div>
        <div className="acct-btn-group">
          <Link className="acct-btn-outline" to="/cards">
            Back to Card List (PF3)
          </Link>
          {card && (
            <>
              <Link
                className="acct-btn-outline"
                to={`/cards/${card.cardNum}/edit?acctId=${card.acctIdFormatted}`}
              >
                Update Card (CCUP)
              </Link>
              <Link className="acct-btn-outline" to={`/accounts/view/${card.acctIdFormatted}`}>
                View Account (CAVW)
              </Link>
            </>
          )}
        </div>
      </div>

      <form className="acct-search-bar" onSubmit={handleSubmit}>
        <div className="acct-field">
          <label htmlFor="card-det-acct">Account Number (11 digits)</label>
          <input
            id="card-det-acct"
            className="acct-input"
            value={acctInput}
            onChange={(e) => setAcctInput(e.target.value)}
            placeholder="00000000050"
            maxLength={11}
          />
        </div>
        <div className="acct-field">
          <label htmlFor="card-det-num">Card Number (16 digits)</label>
          <input
            id="card-det-num"
            className="acct-input"
            value={cardInput}
            onChange={(e) => setCardInput(e.target.value)}
            placeholder="0500024453765740"
            maxLength={16}
          />
        </div>
        <button className="acct-btn-primary" type="submit" disabled={loading}>
          {loading ? 'Searching...' : 'View Detail'}
        </button>
      </form>

      {error && <div className="acct-banner acct-banner-error">{error}</div>}
      {card && !error && <div className="acct-banner acct-banner-info">{card.message}</div>}

      {card && (
        <div className="acct-grid">
          <div>
            <div className="acct-kv-label">Account Number</div>
            <div className="acct-kv-value">{card.acctIdFormatted}</div>
          </div>
          <div>
            <div className="acct-kv-label">Card Number</div>
            <div className="acct-kv-value">{card.cardNum}</div>
          </div>
          <div>
            <div className="acct-kv-label">Name on Card</div>
            <div className="acct-kv-value">{card.embossedName}</div>
          </div>
          <div>
            <div className="acct-kv-label">Card Active (Y/N)</div>
            <div className="acct-kv-value">{card.activeStatus}</div>
          </div>
          <div>
            <div className="acct-kv-label">Expiry Month</div>
            <div className="acct-kv-value">{card.expiryMonth}</div>
          </div>
          <div>
            <div className="acct-kv-label">Expiry Year</div>
            <div className="acct-kv-value">{card.expiryYear}</div>
          </div>
          <div>
            <div className="acct-kv-label">Full Expiry Date</div>
            <div className="acct-kv-value">{card.expirationDate}</div>
          </div>
          <div>
            <div className="acct-kv-label">CVV Code</div>
            <div className="acct-kv-value">{String(card.cvvCd).padStart(3, '0')}</div>
          </div>
        </div>
      )}
    </div>
  );
}
