import { formatRand } from '../lib/factFind';

export type ColumnKind = 'text' | 'money' | 'number' | 'percent' | 'date' | 'select';

export interface Column<T> {
  key: keyof T & string;
  label: string;
  kind: ColumnKind;
  options?: Record<string, string>;
  width?: number | string;
  placeholder?: string;
}

/**
 * Editable table for a repeating fact-find section (income, assets, ...). Money columns get a
 * total row. In read-only mode it renders plain values.
 */
export function ListEditor<T extends { id: string }>({
  rows,
  columns,
  onChange,
  newRow,
  addLabel,
  readOnly,
  emptyText,
}: {
  rows: T[];
  columns: Column<T>[];
  onChange: (rows: T[]) => void;
  newRow: () => T;
  addLabel: string;
  readOnly?: boolean;
  emptyText: string;
}) {
  const moneyCols = columns.filter((c) => c.kind === 'money');

  function update(id: string, key: keyof T, value: unknown) {
    onChange(rows.map((r) => (r.id === id ? { ...r, [key]: value } : r)));
  }

  return (
    <div>
      {rows.length === 0 ? (
        <div className="muted" style={{ padding: '4px 0 12px' }}>
          {emptyText}
        </div>
      ) : (
        <div style={{ overflowX: 'auto' }}>
          <table className="table ff-table">
            <thead>
              <tr>
                {columns.map((c) => (
                  <th key={c.key} style={{ width: c.width }} className={isNumeric(c.kind) ? 'num' : undefined}>
                    {c.label}
                  </th>
                ))}
                {!readOnly && <th style={{ width: 40 }} />}
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.id}>
                  {columns.map((c) => (
                    <td key={c.key} className={isNumeric(c.kind) ? 'num' : undefined}>
                      {readOnly ? (
                        <ReadCell column={c} value={row[c.key]} />
                      ) : (
                        <EditCell column={c} value={row[c.key]} onChange={(v) => update(row.id, c.key, v)} />
                      )}
                    </td>
                  ))}
                  {!readOnly && (
                    <td>
                      <button
                        type="button"
                        className="btn btn-ghost btn-sm"
                        aria-label="Remove row"
                        title="Remove"
                        onClick={() => onChange(rows.filter((r) => r.id !== row.id))}
                      >
                        ✕
                      </button>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
            {moneyCols.length > 0 && rows.length > 1 && (
              <tfoot>
                <tr>
                  {columns.map((c, i) => (
                    <td key={c.key} className={isNumeric(c.kind) ? 'num' : undefined} style={{ fontWeight: 600 }}>
                      {c.kind === 'money'
                        ? formatRand(rows.reduce((sum, r) => sum + (Number(r[c.key]) || 0), 0))
                        : i === 0
                          ? 'Total'
                          : ''}
                    </td>
                  ))}
                  {!readOnly && <td />}
                </tr>
              </tfoot>
            )}
          </table>
        </div>
      )}
      {!readOnly && (
        <button type="button" className="btn btn-sm" onClick={() => onChange([...rows, newRow()])} style={{ marginTop: 8 }}>
          + {addLabel}
        </button>
      )}
    </div>
  );
}

function isNumeric(kind: ColumnKind) {
  return kind === 'money' || kind === 'number' || kind === 'percent';
}

function ReadCell<T>({ column, value }: { column: Column<T>; value: unknown }) {
  if (value === null || value === undefined || value === '') return <span className="muted">—</span>;
  switch (column.kind) {
    case 'money':
      return <>{formatRand(Number(value))}</>;
    case 'percent':
      return <>{String(value)}%</>;
    case 'select':
      return <>{column.options?.[String(value)] ?? String(value)}</>;
    default:
      return <>{String(value)}</>;
  }
}

function EditCell<T>({ column, value, onChange }: { column: Column<T>; value: unknown; onChange: (v: unknown) => void }) {
  const label = column.label;
  if (column.kind === 'select') {
    return (
      <select aria-label={label} value={(value as string) ?? ''} onChange={(e) => onChange(e.target.value || null)}>
        {Object.entries(column.options ?? {}).map(([v, l]) => (
          <option key={v} value={v}>
            {l}
          </option>
        ))}
      </select>
    );
  }
  if (column.kind === 'date') {
    return <input aria-label={label} type="date" value={(value as string) ?? ''} onChange={(e) => onChange(e.target.value || null)} />;
  }
  if (isNumeric(column.kind)) {
    return (
      <input
        aria-label={label}
        type="number"
        min={0}
        max={column.kind === 'percent' ? 100 : undefined}
        step={column.kind === 'number' ? 1 : 0.01}
        inputMode="decimal"
        className="num-input"
        value={value === null || value === undefined ? '' : String(value)}
        placeholder={column.placeholder}
        onChange={(e) => onChange(e.target.value === '' ? null : Number(e.target.value))}
      />
    );
  }
  return (
    <input aria-label={label} value={(value as string) ?? ''} placeholder={column.placeholder} onChange={(e) => onChange(e.target.value || null)} />
  );
}
