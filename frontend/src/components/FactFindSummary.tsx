import { coverLabels, formatRand, type Summary } from '../lib/factFind';

/** Totals, completeness and observations. All figures are calculated by the server. */
export function FactFindSummary({ summary, stale }: { summary: Summary; stale?: boolean }) {
  const cover = Object.entries(summary.coverByType).filter(([type]) => type !== 'MEDICAL_AID' && type !== 'SHORT_TERM');
  return (
    <div className="stack ff-summary">
      {stale && <div className="alert alert-info small">Totals update when you save.</div>}

      <div className="card">
        <div className="card-head">
          <h3>Monthly cash flow</h3>
        </div>
        <dl className="sum">
          <dt>Gross income</dt>
          <dd>{formatRand(summary.grossMonthlyIncome)}</dd>
          <dt>Net income</dt>
          <dd>{formatRand(summary.netMonthlyIncome)}</dd>
          <dt className="sub">Living expenses</dt>
          <dd className="sub">−{formatRand(summary.livingExpenses)}</dd>
          <dt className="sub">Debt repayments</dt>
          <dd className="sub">−{formatRand(summary.debtRepayments)}</dd>
          <dt className="sub">Insurance premiums</dt>
          <dd className="sub">−{formatRand(summary.insurancePremiums)}</dd>
          <dt className="sub">Savings contributions</dt>
          <dd className="sub">−{formatRand(summary.savingsContributions)}</dd>
          <dt className="total">{summary.monthlySurplus < 0 ? 'Shortfall' : 'Surplus'}</dt>
          <dd className={`total ${summary.monthlySurplus < 0 ? 'neg' : 'pos'}`}>{formatRand(summary.monthlySurplus)}</dd>
        </dl>
      </div>

      <div className="card">
        <div className="card-head">
          <h3>Net worth</h3>
        </div>
        <dl className="sum">
          <dt>Assets</dt>
          <dd>{formatRand(summary.totalAssets)}</dd>
          <dt className="sub">of which retirement</dt>
          <dd className="sub">{formatRand(summary.retirementAssets)}</dd>
          <dt>Liabilities</dt>
          <dd>−{formatRand(summary.totalLiabilities)}</dd>
          <dt className="total">Net worth</dt>
          <dd className={`total ${summary.netWorth < 0 ? 'neg' : ''}`}>{formatRand(summary.netWorth)}</dd>
        </dl>
      </div>

      {cover.length > 0 && (
        <div className="card">
          <div className="card-head">
            <h3>Cover in place</h3>
          </div>
          <dl className="sum">
            {cover.map(([type, amount]) => (
              <Pair key={type} label={coverLabels[type] ?? type} value={formatRand(amount)} />
            ))}
          </dl>
        </div>
      )}

      <div className="card card-pad">
        <h3 style={{ marginBottom: 8 }}>{summary.missing.length === 0 ? 'Ready to complete' : 'Still to capture'}</h3>
        {summary.missing.length === 0 ? (
          <div className="small" style={{ color: 'var(--green)' }}>
            ✓ Everything required is captured.
          </div>
        ) : (
          <ul className="checklist">
            {summary.missing.map((m) => (
              <li key={m}>{m}</li>
            ))}
          </ul>
        )}
        {summary.observations.length > 0 && (
          <>
            <h3 style={{ margin: '14px 0 8px' }}>Points to discuss</h3>
            <ul className="observations">
              {summary.observations.map((o) => (
                <li key={o}>{o}</li>
              ))}
            </ul>
          </>
        )}
      </div>
    </div>
  );
}

function Pair({ label, value }: { label: string; value: string }) {
  return (
    <>
      <dt>{label}</dt>
      <dd>{value}</dd>
    </>
  );
}
