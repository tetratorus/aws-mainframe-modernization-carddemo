import { FormEvent, useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import { AccountViewResponse, extractApiError, fetchAccountView } from './api';
import './accounts.css';

export function AccountViewPage() {
  const { acctId: paramAcctId } = useParams();
  const [searchParams] = useSearchParams();
  const initialAcctId = paramAcctId ?? searchParams.get('acctId') ?? '';

  const [acctInput, setAcctInput] = useState(initialAcctId);
  const [record, setRecord] = useState<AccountViewResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const loadAccount = async (id: string) => {
    setError(null);
    setLoading(true);
    try {
      const res = await fetchAccountView(id);
      setRecord(res);
    } catch (err) {
      setRecord(null);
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

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    void loadAccount(acctInput);
  };

  return (
    <div className="cd-card acct-screen">
      <div className="acct-header">
        <div>
          <h2 className="acct-title">View Account</h2>
          <div className="acct-meta">TRAN: CAVW | PROG: COACTVWC</div>
        </div>
        {record && (
          <div className="acct-btn-group">
            <Link className="acct-btn-outline" to={`/accounts/update/${record.acctIdFormatted}`}>
              Update Account (CAUP)
            </Link>
            <Link className="acct-btn-outline" to={`/cards?acctId=${record.acctIdFormatted}`}>
              View Cards (CCLI)
            </Link>
          </div>
        )}
      </div>

      <form className="acct-search-bar" onSubmit={handleSubmit}>
        <div className="acct-field">
          <label htmlFor="acct-view-input">Account Number (11 digits)</label>
          <input
            id="acct-view-input"
            className="acct-input"
            value={acctInput}
            onChange={(e) => setAcctInput(e.target.value)}
            placeholder="00000000001"
            maxLength={11}
          />
        </div>
        <button className="acct-btn-primary" type="submit" disabled={loading}>
          {loading ? 'Searching...' : 'Search'}
        </button>
      </form>

      {error && <div className="acct-banner acct-banner-error">{error}</div>}
      {record && !error && <div className="acct-banner acct-banner-info">{record.message}</div>}

      {record && (
        <>
          <h3 className="acct-section-title">Account Details</h3>
          <div className="acct-grid">
            <div>
              <div className="acct-kv-label">Account Number</div>
              <div className="acct-kv-value">{record.acctIdFormatted}</div>
            </div>
            <div>
              <div className="acct-kv-label">Active Status</div>
              <div className="acct-kv-value">{record.data.activeStatus}</div>
            </div>
            <div>
              <div className="acct-kv-label">Current Balance</div>
              <div className="acct-kv-value">${record.data.currBal}</div>
            </div>
            <div>
              <div className="acct-kv-label">Credit Limit</div>
              <div className="acct-kv-value">${record.data.creditLimit}</div>
            </div>
            <div>
              <div className="acct-kv-label">Cash Credit Limit</div>
              <div className="acct-kv-value">${record.data.cashCreditLimit}</div>
            </div>
            <div>
              <div className="acct-kv-label">Opened Date</div>
              <div className="acct-kv-value">{record.data.openDate}</div>
            </div>
            <div>
              <div className="acct-kv-label">Expiry Date</div>
              <div className="acct-kv-value">{record.data.expirationDate}</div>
            </div>
            <div>
              <div className="acct-kv-label">Reissue Date</div>
              <div className="acct-kv-value">{record.data.reissueDate}</div>
            </div>
            <div>
              <div className="acct-kv-label">Current Cycle Credit</div>
              <div className="acct-kv-value">${record.data.currCycCredit}</div>
            </div>
            <div>
              <div className="acct-kv-label">Current Cycle Debit</div>
              <div className="acct-kv-value">${record.data.currCycDebit}</div>
            </div>
            <div>
              <div className="acct-kv-label">Account Group</div>
              <div className="acct-kv-value">{record.data.groupId}</div>
            </div>
            <div>
              <div className="acct-kv-label">Primary Card</div>
              <div className="acct-kv-value">
                <Link to={`/cards/${record.cardNum}?acctId=${record.acctIdFormatted}`}>
                  {record.cardNum}
                </Link>
              </div>
            </div>
          </div>

          <h3 className="acct-section-title">Customer Details</h3>
          <div className="acct-grid">
            <div>
              <div className="acct-kv-label">Customer ID</div>
              <div className="acct-kv-value">{record.custIdFormatted}</div>
            </div>
            <div>
              <div className="acct-kv-label">Name</div>
              <div className="acct-kv-value">
                {[record.data.firstName, record.data.middleName, record.data.lastName]
                  .filter(Boolean)
                  .join(' ')}
              </div>
            </div>
            <div>
              <div className="acct-kv-label">SSN</div>
              <div className="acct-kv-value">{record.data.ssn}</div>
            </div>
            <div>
              <div className="acct-kv-label">Date of Birth</div>
              <div className="acct-kv-value">{record.data.dobYyyyMmDd}</div>
            </div>
            <div>
              <div className="acct-kv-label">FICO Score</div>
              <div className="acct-kv-value">{record.data.ficoCreditScore ?? ''}</div>
            </div>
            <div>
              <div className="acct-kv-label">Address</div>
              <div className="acct-kv-value">
                {[record.data.addrLine1, record.data.addrLine2].filter(Boolean).join(', ')}
              </div>
            </div>
            <div>
              <div className="acct-kv-label">City / State / Zip / Country</div>
              <div className="acct-kv-value">
                {record.data.addrLine3}, {record.data.addrStateCd} {record.data.addrZip} ({record.data.addrCountryCd})
              </div>
            </div>
            <div>
              <div className="acct-kv-label">Phone 1</div>
              <div className="acct-kv-value">{record.data.phoneNum1 || '-'}</div>
            </div>
            <div>
              <div className="acct-kv-label">Phone 2</div>
              <div className="acct-kv-value">{record.data.phoneNum2 || '-'}</div>
            </div>
            <div>
              <div className="acct-kv-label">Govt Issued ID</div>
              <div className="acct-kv-value">{record.data.govtIssuedId || '-'}</div>
            </div>
            <div>
              <div className="acct-kv-label">EFT Account ID</div>
              <div className="acct-kv-value">{record.data.eftAccountId}</div>
            </div>
            <div>
              <div className="acct-kv-label">Primary Card Holder</div>
              <div className="acct-kv-value">{record.data.priCardHolderInd}</div>
            </div>
          </div>
        </>
      )}
    </div>
  );
}
