import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiError } from '../../shared/api';
import {
  fetchReportJob,
  fetchReportJobs,
  submitTransactionReport,
  type ReportJobSummary,
} from './api';
import './styles.css';

export function TransactionReportPage() {
  const navigate = useNavigate();
  const [reportType, setReportType] = useState<'MONTHLY' | 'YEARLY' | 'CUSTOM' | ''>('');
  const [startMonth, setStartMonth] = useState('');
  const [startDay, setStartDay] = useState('');
  const [startYear, setStartYear] = useState('');
  const [endMonth, setEndMonth] = useState('');
  const [endDay, setEndDay] = useState('');
  const [endYear, setEndYear] = useState('');
  const [confirm, setConfirm] = useState('');

  const [error, setError] = useState('');
  const [info, setInfo] = useState('');
  const [success, setSuccess] = useState('');
  const [loading, setLoading] = useState(false);

  const [jobs, setJobs] = useState<ReportJobSummary[]>([]);
  const [selectedJob, setSelectedJob] = useState<ReportJobSummary | null>(null);

  const refreshJobs = async () => {
    try {
      const list = await fetchReportJobs();
      setJobs(list);
    } catch {
      // Ignore background refresh errors
    }
  };

  useEffect(() => {
    void refreshJobs();
  }, []);

  const resetForm = () => {
    setReportType('');
    setStartMonth('');
    setStartDay('');
    setStartYear('');
    setEndMonth('');
    setEndDay('');
    setEndYear('');
    setConfirm('');
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError('');
    setInfo('');
    setSuccess('');

    try {
      const res = await submitTransactionReport({
        reportType,
        startMonth,
        startDay,
        startYear,
        endMonth,
        endDay,
        endYear,
        confirm,
      });

      if (res.cleared) {
        resetForm();
      } else if (res.confirmationRequired) {
        setInfo(res.message);
      } else if (res.submitted) {
        setSuccess(res.message);
        resetForm();
        setTimeout(() => {
          void refreshJobs();
        }, 150);
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Unable to submit report job...');
    } finally {
      setLoading(false);
    }
  };

  const handleInspectJob = async (jobId: string) => {
    try {
      const job = await fetchReportJob(jobId);
      setSelectedJob(job);
      void refreshJobs();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Unable to load report job...');
    }
  };

  const badgeClass = (status: string) => {
    if (status === 'COMPLETED') return 'tx-badge tx-badge-completed';
    if (status === 'RUNNING' || status === 'SUBMITTED') return 'tx-badge tx-badge-running';
    if (status === 'FAILED') return 'tx-badge tx-badge-failed';
    return 'tx-badge';
  };

  return (
    <section className="cd-card">
      <div className="tx-header-row">
        <h1>Transaction Reports</h1>
        <span className="tx-meta">CR00 / CORPT00C</span>
      </div>

      {error && <div className="tx-banner tx-banner-error">{error}</div>}
      {success && <div className="tx-banner tx-banner-success">{success}</div>}
      {!error && !success && info && <div className="tx-banner tx-banner-info">{info}</div>}

      <form onSubmit={handleSubmit}>
        <div className="tx-radio-group">
          <label className="tx-radio-option">
            <input
              type="radio"
              name="reportType"
              checked={reportType === 'MONTHLY'}
              onChange={() => setReportType('MONTHLY')}
            />
            Monthly (Current Month)
          </label>
          <label className="tx-radio-option">
            <input
              type="radio"
              name="reportType"
              checked={reportType === 'YEARLY'}
              onChange={() => setReportType('YEARLY')}
            />
            Yearly (Current Year)
          </label>
          <label className="tx-radio-option">
            <input
              type="radio"
              name="reportType"
              checked={reportType === 'CUSTOM'}
              onChange={() => setReportType('CUSTOM')}
            />
            Custom (Date Range)
          </label>
        </div>

        {reportType === 'CUSTOM' && (
          <div className="tx-grid">
            <div className="tx-field">
              <label>Start Date (MM/DD/YYYY)</label>
              <div className="tx-date-parts">
                <input
                  aria-label="Start Month"
                  maxLength={2}
                  placeholder="MM"
                  value={startMonth}
                  onChange={(e) => setStartMonth(e.target.value)}
                />
                <span>/</span>
                <input
                  aria-label="Start Day"
                  maxLength={2}
                  placeholder="DD"
                  value={startDay}
                  onChange={(e) => setStartDay(e.target.value)}
                />
                <span>/</span>
                <input
                  aria-label="Start Year"
                  className="tx-year"
                  maxLength={4}
                  placeholder="YYYY"
                  value={startYear}
                  onChange={(e) => setStartYear(e.target.value)}
                />
              </div>
            </div>
            <div className="tx-field">
              <label>End Date (MM/DD/YYYY)</label>
              <div className="tx-date-parts">
                <input
                  aria-label="End Month"
                  maxLength={2}
                  placeholder="MM"
                  value={endMonth}
                  onChange={(e) => setEndMonth(e.target.value)}
                />
                <span>/</span>
                <input
                  aria-label="End Day"
                  maxLength={2}
                  placeholder="DD"
                  value={endDay}
                  onChange={(e) => setEndDay(e.target.value)}
                />
                <span>/</span>
                <input
                  aria-label="End Year"
                  className="tx-year"
                  maxLength={4}
                  placeholder="YYYY"
                  value={endYear}
                  onChange={(e) => setEndYear(e.target.value)}
                />
              </div>
            </div>
          </div>
        )}

        <div className="tx-confirm-box">
          <label htmlFor="rpt-confirm">
            The Report will be submitted for printing. Please confirm (Y/N):
          </label>
          <input
            id="rpt-confirm"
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
          <button type="button" className="tx-btn-outline" onClick={refreshJobs}>
            Refresh Jobs
          </button>
          <button type="button" className="tx-btn-outline" onClick={() => navigate('/')}>
            F3 = Back
          </button>
        </div>
      </form>

      {jobs.length > 0 && (
        <div style={{ marginTop: '1.5rem' }}>
          <h2>Submitted Report Jobs</h2>
          <table className="tx-table">
            <thead>
              <tr>
                <th>Job ID</th>
                <th>Type</th>
                <th>Date Range</th>
                <th>Status</th>
                <th className="tx-num">Transactions</th>
                <th className="tx-num">Total Amount</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              {jobs.map((job) => (
                <tr key={job.jobId}>
                  <td className="tx-mono">{job.jobId}</td>
                  <td>{job.reportName}</td>
                  <td className="tx-mono">
                    {job.startDate} to {job.endDate}
                  </td>
                  <td>
                    <span className={badgeClass(job.status)}>{job.status}</span>
                  </td>
                  <td className="tx-num">{job.transactionCount}</td>
                  <td className="tx-num">{Number(job.totalAmount).toFixed(2)}</td>
                  <td>
                    <button
                      type="button"
                      className="tx-btn-outline"
                      onClick={() => void handleInspectJob(job.jobId)}
                    >
                      Inspect
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {selectedJob && (
        <div style={{ marginTop: '1.25rem' }}>
          <h3>
            Job {selectedJob.jobId} ({selectedJob.reportName}: {selectedJob.startDate} to{' '}
            {selectedJob.endDate})
          </h3>
          {selectedJob.transactions.length === 0 ? (
            <p>No transactions matched this date range.</p>
          ) : (
            <table className="tx-table">
              <thead>
                <tr>
                  <th>Transaction ID</th>
                  <th>Card Number</th>
                  <th>Date</th>
                  <th>Description</th>
                  <th className="tx-num">Amount</th>
                </tr>
              </thead>
              <tbody>
                {selectedJob.transactions.slice(0, 25).map((tx) => (
                  <tr key={tx.tranId}>
                    <td className="tx-mono">{tx.tranId}</td>
                    <td className="tx-mono">{tx.cardNum}</td>
                    <td className="tx-mono">{tx.date}</td>
                    <td>{tx.tranDesc}</td>
                    <td className="tx-num">{tx.tranAmtFormatted}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
          {selectedJob.reportLines && selectedJob.reportLines.length > 0 && (
            <details style={{ marginTop: '1rem' }}>
              <summary>CBTRN03C 133-column TRANREPT output ({selectedJob.reportLines.length} lines)</summary>
              <pre className="tx-mono" style={{ overflowX: 'auto', fontSize: '0.75rem', padding: '0.75rem', background: '#0f172a', color: '#e2e8f0', borderRadius: '4px' }}>
                {selectedJob.reportLines.join('\n')}
              </pre>
            </details>
          )}
        </div>
      )}
    </section>
  );
}
