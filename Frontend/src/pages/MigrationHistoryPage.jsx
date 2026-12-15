import React, { useEffect, useState } from 'react';
import { History, FileCode2, ChevronDown, ChevronUp } from 'lucide-react';
import { environmentApi, migrationApi, extractErrorMessage } from '../services/api';
import { RiskBadge, StatusBadge } from '../components/Badges';

export default function MigrationHistoryPage({ onNotify, onLoadIntoEditor }) {
  const [history, setHistory] = useState([]);
  const [environments, setEnvironments] = useState([]);
  const [envFilter, setEnvFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [expandedId, setExpandedId] = useState(null);
  const [loading, setLoading] = useState(true);

  const loadHistory = async () => {
    setLoading(true);
    try {
      const [hist, envs] = await Promise.all([
        migrationApi.history(envFilter ? Number(envFilter) : null),
        environmentApi.list()
      ]);
      setHistory(hist);
      setEnvironments(envs);
    } catch (err) {
      onNotify('error', 'Failed to load migration history', extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadHistory();
  }, [envFilter]);

  const filtered = history.filter((h) => statusFilter === 'ALL' || h.status === statusFilter);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      <div className="page-header">
        <div>
          <h2>Migration Execution History</h2>
          <p>Audit trail of every SQL migration script tested across temporary Shadow Databases.</p>
        </div>
      </div>

      <div className="card">
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 12 }}>
          <div className="form-group">
            <label className="form-label">Filter by Shadow Environment</label>
            <select className="select" value={envFilter} onChange={(e) => setEnvFilter(e.target.value)}>
              <option value="">All Environments</option>
              {environments.map((env) => (
                <option key={env.id} value={env.id}>{env.name}</option>
              ))}
            </select>
          </div>
          <div className="form-group">
            <label className="form-label">Filter by Status</label>
            <select className="select" value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
              <option value="ALL">All Statuses</option>
              <option value="SUCCESS">SUCCESS</option>
              <option value="FAILED">FAILED</option>
            </select>
          </div>
        </div>
      </div>

      <div className="card">
        <div className="card-header">
          <h3 className="card-title">
            <History size={17} color="#60a5fa" />
            <span>Execution Log ({filtered.length})</span>
          </h3>
        </div>

        {loading ? (
          <div style={{ padding: 24, textAlign: 'center', color: 'var(--text-secondary)' }}>Loading history...</div>
        ) : filtered.length === 0 ? (
          <div style={{ padding: 32, textAlign: 'center', color: 'var(--text-muted)', fontSize: 13 }}>
            No migration executions found. Execute a migration in SQL Editor to record history.
          </div>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Script</th>
                  <th>Shadow DB</th>
                  <th>Status</th>
                  <th>Risk</th>
                  <th>Warnings</th>
                  <th>Duration</th>
                  <th>Executed At</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((item) => {
                  const open = expandedId === item.id;
                  return (
                    <React.Fragment key={item.id}>
                      <tr>
                        <td className="mono-code">{item.scriptName}</td>
                        <td>{item.environmentName}</td>
                        <td><StatusBadge status={item.status} /></td>
                        <td><RiskBadge level={item.riskLevel} /></td>
                        <td>{item.warningCount}</td>
                        <td>{item.executionTimeMs} ms</td>
                        <td style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                          {new Date(item.executedAt).toLocaleString()}
                        </td>
                        <td style={{ display: 'flex', gap: 6 }}>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            onClick={() => setExpandedId(open ? null : item.id)}
                          >
                            {open ? <ChevronUp size={13} /> : <ChevronDown size={13} />}
                            <span>Details</span>
                          </button>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            onClick={() => onLoadIntoEditor(item.sqlContent)}
                          >
                            <FileCode2 size={13} />
                            <span>Edit</span>
                          </button>
                        </td>
                      </tr>
                      {open && (
                        <tr>
                          <td colSpan={8} style={{ background: 'var(--bg-terminal)', padding: 14 }}>
                            <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginBottom: 6 }}>Executed SQL:</div>
                            <pre className="mono-code" style={{ margin: 0, whiteSpace: 'pre-wrap', color: '#bfdbfe' }}>
                              {item.sqlContent}
                            </pre>
                            {item.warningsSummary && (
                              <div style={{ marginTop: 10, fontSize: 12, color: '#fcd34d', whiteSpace: 'pre-wrap' }}>
                                Warnings: {item.warningsSummary}
                              </div>
                            )}
                            {item.errorMessage && (
                              <div style={{ marginTop: 10, fontSize: 12, color: '#fca5a5' }}>
                                Error: {item.errorMessage}
                              </div>
                            )}
                          </td>
                        </tr>
                      )}
                    </React.Fragment>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
