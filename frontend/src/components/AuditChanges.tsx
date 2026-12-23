/** Renders an audit event's {field: {from, to}} changes as a compact before/after list. */
export function AuditChanges({ changes }: { changes?: Record<string, unknown> }) {
  if (!changes) return null;
  const entries = Object.entries(changes);
  if (entries.length === 0) return null;
  return (
    <div className="changes">
      {entries.map(([field, value]) => {
        const change = value as { from?: unknown; to?: unknown } | unknown;
        const isDiff = typeof change === 'object' && change !== null && ('from' in change || 'to' in change);
        return (
          <FragmentRow
            key={field}
            field={field}
            from={isDiff ? (change as { from?: unknown }).from : undefined}
            to={isDiff ? (change as { to?: unknown }).to : change}
            isDiff={isDiff}
          />
        );
      })}
    </div>
  );
}

function FragmentRow({ field, from, to, isDiff }: { field: string; from: unknown; to: unknown; isDiff: boolean }) {
  return (
    <>
      <span className="muted">{label(field)}</span>
      <span>
        {isDiff && from !== null && from !== undefined && <span className="from">{show(from)}</span>}
        {isDiff && from !== null && from !== undefined && ' → '}
        <span className={isDiff ? 'to' : undefined}>{show(to)}</span>
      </span>
    </>
  );
}

function label(field: string): string {
  const s = field.replace(/([A-Z])/g, ' $1').toLowerCase();
  return s.charAt(0).toUpperCase() + s.slice(1);
}

function show(v: unknown): string {
  if (v === null || v === undefined || v === '') return '(empty)';
  if (Array.isArray(v)) return v.length ? v.join(', ') : '(none)';
  if (typeof v === 'object') return Object.values(v as Record<string, unknown>).map(String).join(', ');
  if (typeof v === 'boolean') return v ? 'Yes' : 'No';
  return String(v);
}
