import React, { useEffect, useState } from 'react';
import { AlertTriangle, Trash2, RefreshCw, Terminal, ShieldAlert } from 'lucide-react';
import { errorApi, extractErrorMessage } from '../services/api';
import StatCard from '../components/StatCard';

const CATEGORIES = [
  'ALL',
  'MISSING_COLUMN',
  'MISSING_TABLE',
  'NOT_NULL_VIOLATION',
  'FOREIGN_KEY_VIOLATION',
  'UNIQUE_VIOLATION',
  'TYPE_MISMATCH',
  'SYNTAX_ERROR',
  'CONNECTION_ERROR',
  'UNKNOWN'
];

export default function ErrorMonitoringPage({ onNotify, onDataChanged }) {
  const [errors, setErrors] = useState([]);
  const [summary, setSummary] = useState({});
  const [categoryFilter, setCategoryFilter] = useState('ALL');
  const [sourceFilter, setSourceFilter] = useState('');
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [autoRefresh, setAutoRefresh] = useState(true);

  const loadErrors = async (silent = false) => {
    if (!silent) setLoading(true);
    try {
      const params = {};
      if (categoryFilter !== 'ALL') params.category = categoryFilter;
      if (sourceFilter) params.sourceType = sourceFilter;
      const [list, sum] = await Promise.all([errorApi.list(params), errorApi.summary()]);
      setErrors(list);
      setSummary(sum);
    } catch (err) {
      if (!silent) onNotify('error', 'Failed to load error console', extractErrorMessage(err));
    } finally {
      if (!silent) setLoading(false);
    }
  };

  useEffect(() => {
    loadErrors(false);
  }, [categoryFilter, sourceFilter]);

  useEffect(() => {
    if (!autoRefresh) return undefined;
    const id = setInterval(() => loadErrors(true), 4000);
    return () => clearInterval(id);
  }, [autoRefresh, categoryFilter, sourceFilter]);

  const handleClear = async () => {
    try {
      await errorApi.clear();
      setErrors([]);
      setSummary({});
      onNotify('success', 'Error Console Cleared', 'All logged SQL exceptions removed.');
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Failed to clear errors', extractErrorMessage(err));
    }
  };

  const filtered = errors.filter((e) => {
    if (!search.trim()) return true;
    const q = search.toLowerCase();
    return (
      (e.errorMessage || '').toLowerCase().includes(q) ||
      (e.tableName || '').toLowerCase().includes(q) ||
      (e.failedSql || '').toLowerCase().includes(q)
    );
  });

  const compatCount = (summary.MISSING_COLUMN || 0)
    + (summary.MISSING_TABLE || 0)
    + (summary.NOT_NULL_VIOLATION || 0)
    + (summary.TYPE_MISMATCH || 0);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      <div className="page-header">
        <div>
          <h2>Error Monitoring &amp; Live SQL Console</h2>
          <p>
            Track real-time SQL exceptions, schema compatibility failures, timestamps, and remediation recommendations.
          </p>
        </div>
        <div className="header-actions">
          <label style={{ display: 'flex', alignItems: 'center', gap: 7, fontSize: 13, cursor: 'pointer' }}>
            <input type="checkbox" checked={autoRefresh} onChange={(e) => setAutoRefresh(e.target.checked)} />
            <span>Live Tail (4s)</span>
          </label>
          <button type="button" className="btn btn-secondary" onClick={() => loadErrors(false)}>
            <RefreshCw size={15} />
            <span>Refresh</span>
          </button>
          <button type="button" className="btn btn-danger" onClick={handleClear}>
            <Trash2 size={15} />
            <span>Clear Console</span>
          </button>
        </div>
      </div>

      <div className="kpi-grid">
        <StatCard
          label="Total Failed Operations Logged"
          value={errors.length}
          meta="Combined replay & migration exceptions"
          icon={AlertTriangle}
          tone="red"
        />
        <StatCard
          label="Schema Compatibility Issues"
          value={compatCount}
          meta="Missing columns/tables, NOT NULL & type conflicts"
          icon={ShieldAlert}
          tone="amber"
        />
        <StatCard
          label="Constraint Violations"
          value={(summary.FOREIGN_KEY_VIOLATION || 0) + (summary.UNIQUE_VIOLATION || 0)}
          meta="Foreign key or duplicate PK collisions"
          icon={Terminal}
          tone="purple"
        />
      </div>

      {/* Filters */}
      <div className="card">
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: 12 }}>
          <div className="form-group">
            <label className="form-label">Error Category</label>
            <select className="select" value={categoryFilter} onChange={(e) => setCategoryFilter(e.target.value)}>
              {CATEGORIES.map((c) => (
                <option key={c} value={c}>{c}</option>
              ))}
            </select>
          </div>
          <div className="form-group">
            <label className="form-label">Source Type</label>
            <select className="select" value={sourceFilter} onChange={(e) => setSourceFilter(e.target.value)}>
              <option value="">All Sources</option>
              <option value="TRAFFIC_REPLAY">Traffic Replay (CDC)</option>
              <option value="MIGRATION_EXECUTION">Migration Execution</option>
            </select>
          </div>
          <div className="form-group">
            <label className="form-label">Search Message / Table / SQL</label>
            <input
              className="input"
              placeholder="Filter logs..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
        </div>
      </div>

      {/* Live Error Console */}
      <div className="card">
        <div className="card-header">
          <h3 className="card-title">
            <Terminal size={17} color="#f87171" />
            <span>Live SQL Exception Stream ({filtered.length})</span>
          </h3>
        </div>

        <div className="terminal-console">
          {loading ? (
            <div style={{ color: 'var(--text-secondary)', padding: 16 }}>Reading SQL exception stream...</div>
          ) : filtered.length === 0 ? (
            <div style={{ color: '#6ee7b7', padding: 16 }}>
              [OK] No SQL errors detected matching the current filter.
            </div>
          ) : (
            filtered.map((err) => (
              <div key={err.id} className="console-entry">
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap', marginBottom: 6 }}>
                  <span style={{ color: '#94a3b8', fontSize: 11.5 }}>
                    [{new Date(err.occurredAt).toISOString()}]
                  </span>
                  <span className="badge badge-danger">{err.category}</span>
                  <span className="badge badge-neutral">{err.sourceType}</span>
                  {err.tableName && <span className="badge badge-info">table: {err.tableName}</span>}
                  {err.sqlState && <span className="badge badge-warning">SQLSTATE: {err.sqlState}</span>}
                  {err.environmentName && (
                    <span style={{ marginLeft: 'auto', fontSize: 11.5, color: 'var(--text-secondary)' }}>
                      Env: {err.environmentName}
                    </span>
                  )}
                </div>
                <div style={{ color: '#fecaca', fontWeight: 600, marginBottom: 6 }}>{err.errorMessage}</div>
                {err.failedSql && (
                  <div style={{ color: '#cbd5e1', background: 'rgba(0,0,0,0.35)', padding: '6px 10px', borderRadius: 6, marginBottom: 6 }}>
                    SQL&gt; {err.failedSql}
                  </div>
                )}
                {err.remediationHint && (
                  <div style={{ color: '#93c5fd', fontSize: 12 }}>
                    Remediation: {err.remediationHint}
                  </div>
                )}
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
}
