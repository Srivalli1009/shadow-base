import React, { useEffect, useState } from 'react';
import {
  CopyPlus,
  Database,
  Play,
  Square,
  Trash2,
  ArrowRightLeft,
  FileCode2,
  ChevronDown,
  ChevronUp
} from 'lucide-react';
import { environmentApi, sourceDbApi, workspaceApi, extractErrorMessage } from '../services/api';
import { StatusBadge } from '../components/Badges';

export default function ShadowCreationPage({
  selectedSourceDbKey,
  onSelectSourceDbKey,
  onNotify,
  onDataChanged,
  onOpenSqlBranch
}) {
  const [sourceDbs, setSourceDbs] = useState([]);
  const [environments, setEnvironments] = useState([]);
  const [routing, setRouting] = useState(null);
  const [shadowName, setShadowName] = useState('');
  const [copyData, setCopyData] = useState(true);
  const [forceEmbedded, setForceEmbedded] = useState(false);
  const [creating, setCreating] = useState(false);
  const [busyId, setBusyId] = useState(null);
  const [expandedId, setExpandedId] = useState(null);

  const activeDbKey = selectedSourceDbKey || (sourceDbs[0]?.key ?? 'ecommerce_db');

  const loadAll = async () => {
    try {
      const [dbs, envs, route] = await Promise.all([
        sourceDbApi.list(),
        environmentApi.list(),
        workspaceApi.routingStatus()
      ]);
      setSourceDbs(dbs);
      setEnvironments(envs);
      setRouting(route);
      if (!selectedSourceDbKey && dbs.length > 0) {
        onSelectSourceDbKey(dbs[0].key);
      }
    } catch (err) {
      onNotify('error', 'Failed to load ShadowBase workspace', extractErrorMessage(err));
    }
  };

  useEffect(() => {
    loadAll();
  }, []);

  const selectedDb = sourceDbs.find((d) => d.key === activeDbKey);

  const handleCreateShadowBase = async (e) => {
    e.preventDefault();
    setCreating(true);
    try {
      const created = await workspaceApi.createShadowBase({
        sourceDbKey: activeDbKey,
        shadowName: shadowName.trim() || undefined,
        copyData,
        forceEmbeddedFallback: forceEmbedded
      });
      setShadowName('');
      onNotify(
        'success',
        'Separate ShadowBase Created',
        `${created.name} created from ${activeDbKey} (${created.tableCount} tables).`
      );
      await loadAll();
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'ShadowBase Creation Failed', extractErrorMessage(err));
    } finally {
      setCreating(false);
    }
  };

  const handleShiftToShadow = async (env) => {
    setBusyId(env.id);
    try {
      const updatedRoute = await workspaceApi.shiftToShadowBase({
        shadowEnvironmentId: env.id,
        sourceDbKey: env.sourceDbKey || activeDbKey
      });
      setRouting(updatedRoute);
      onNotify(
        'success',
        'Traffic Shifted to ShadowBase',
        `Traffic switched from Original DB to ShadowBase '${env.name}' with 0 ms downtime.`
      );
      await loadAll();
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Cutover Failed', extractErrorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  const handleRollback = async () => {
    try {
      const updated = await workspaceApi.rollbackToOriginal('Operator rolled back from ShadowBase Creation');
      setRouting(updated);
      onNotify('warning', 'Rolled Back to Original DB', `Traffic restored to ${updated.sourceDbKey}.`);
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Rollback Failed', extractErrorMessage(err));
    }
  };

  const handleEnvAction = async (id, fn, msg) => {
    setBusyId(id);
    try {
      await fn(id);
      onNotify('success', msg, 'ShadowBase state updated.');
      await loadAll();
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Action Failed', extractErrorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
      <div className="page-header">
        <div>
          <h2>ShadowBase Creation</h2>
          <p>
            Select any database from Database Environment to create an isolated ShadowBase replica and manage live traffic cutover.
          </p>
        </div>
        {routing && (
          <div className="header-actions">
            <span className={`badge ${routing.activeTarget === 'SHADOWBASE' ? 'badge-success' : 'badge-purple'}`}>
              Routing: {routing.activeTarget} {routing.shadowEnvironmentName ? `(${routing.shadowEnvironmentName})` : ''}
            </span>
            {routing.activeTarget === 'SHADOWBASE' && (
              <button type="button" className="btn btn-danger btn-sm" onClick={handleRollback}>
                Roll Back to Original
              </button>
            )}
          </div>
        )}
      </div>

      {/* Create ShadowBase Form */}
      <form className="card" onSubmit={handleCreateShadowBase}>
        <div className="card-header">
          <div>
            <h3 className="card-title">
              <CopyPlus size={17} color="#a855f7" />
              <span>Create Separate ShadowBase from Selected Database</span>
            </h3>
            <p className="card-subtitle">
              Clones the selected database schema and rows into an isolated Testcontainers/PostgreSQL-mode ShadowBase
            </p>
          </div>
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(210px, 1fr))', gap: 14, alignItems: 'end' }}>
          <div className="form-group">
            <label className="form-label">Select Source Database</label>
            <select
              className="select"
              value={activeDbKey}
              onChange={(e) => onSelectSourceDbKey(e.target.value)}
            >
              {sourceDbs.map((db) => (
                <option key={db.key} value={db.key}>
                  {db.displayName} ({db.key} — {db.tableCount} tables, {db.totalRows} rows)
                </option>
              ))}
            </select>
          </div>

          <div className="form-group">
            <label className="form-label">ShadowBase Name (optional)</label>
            <input
              className="input"
              placeholder={`shadow-${activeDbKey}-01`}
              value={shadowName}
              onChange={(e) => setShadowName(e.target.value)}
            />
          </div>

          <div className="form-group">
            <label className="form-label">Provisioning Mode</label>
            <select
              className="select"
              value={forceEmbedded ? 'embedded' : 'auto'}
              onChange={(e) => setForceEmbedded(e.target.value === 'embedded')}
            >
              <option value="auto">Auto (Testcontainers Docker if available)</option>
              <option value="embedded">Embedded PostgreSQL-Mode (Instant)</option>
            </select>
          </div>

          <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 13, cursor: 'pointer', paddingBottom: 9 }}>
            <input
              type="checkbox"
              checked={copyData}
              onChange={(e) => setCopyData(e.target.checked)}
            />
            <span>Copy existing table rows</span>
          </label>

          <button type="submit" className="btn btn-primary" disabled={creating}>
            <Database size={15} />
            <span>{creating ? 'Creating ShadowBase...' : 'Create Separate ShadowBase'}</span>
          </button>
        </div>

        {selectedDb && (
          <div style={{ marginTop: 14, padding: 12, borderRadius: 8, background: 'var(--bg-terminal)', border: '1px solid var(--border-subtle)', fontSize: 12.5 }}>
            <strong style={{ color: '#93c5fd' }}>Source Preview ({selectedDb.key}):</strong>{' '}
            {(selectedDb.tables || []).map((t) => `${t.tableName} (${t.rowCount} rows: ${t.columns.map((c) => c.name).join(', ')})`).join(' | ')}
          </div>
        )}
      </form>

      {/* Created ShadowBases List */}
      <div className="card">
        <div className="card-header">
          <h3 className="card-title">Provisioned ShadowBases ({environments.length})</h3>
        </div>
        {environments.length === 0 ? (
          <div style={{ padding: 24, textAlign: 'center', color: 'var(--text-muted)', fontSize: 13 }}>
            No ShadowBases created yet. Select a source database above and click <strong>Create Separate ShadowBase</strong>.
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            {environments.map((env) => {
              const isBusy = busyId === env.id;
              const isExpanded = expandedId === env.id;
              return (
                <div
                  key={env.id}
                  style={{
                    background: 'var(--bg-terminal)',
                    border: '1px solid var(--border-subtle)',
                    borderRadius: 10,
                    padding: 14
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', gap: 14, flexWrap: 'wrap', alignItems: 'center' }}>
                    <div>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                        <strong style={{ fontSize: 15 }}>{env.name}</strong>
                        <StatusBadge status={env.status} />
                        {env.sourceDbKey && <span className="badge badge-info">Source: {env.sourceDbKey}</span>}
                        {env.branchName && <span className="badge badge-purple">Branch: {env.branchName}</span>}
                        {env.activeTarget && <span className="badge badge-success">ACTIVE</span>}
                      </div>
                      <div className="mono-code" style={{ fontSize: 11.5, color: 'var(--text-secondary)', marginTop: 4 }}>
                        {env.engineMode} &bull; Tables: {env.tableCount} &bull; {env.jdbcUrl}
                      </div>
                    </div>

                    <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                      {env.status === 'RUNNING' && (
                        <>
                          <button
                            type="button"
                            className="btn btn-primary btn-sm"
                            disabled={isBusy}
                            onClick={() => handleShiftToShadow(env)}
                          >
                            <ArrowRightLeft size={13} />
                            <span>Shift Original &rarr; ShadowBase</span>
                          </button>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            onClick={() => onOpenSqlBranch(env.sourceDbKey || activeDbKey, env.id)}
                          >
                            <FileCode2 size={13} />
                            <span>SQL Editor / Branch</span>
                          </button>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            onClick={() => setExpandedId(isExpanded ? null : env.id)}
                          >
                            {isExpanded ? <ChevronUp size={13} /> : <ChevronDown size={13} />}
                            <span>Schema</span>
                          </button>
                          <button
                            type="button"
                            className="btn btn-warning btn-sm"
                            disabled={isBusy}
                            onClick={() => handleEnvAction(env.id, environmentApi.stop, 'ShadowBase Stopped')}
                          >
                            <Square size={13} />
                            <span>Stop</span>
                          </button>
                        </>
                      )}
                      {env.status === 'STOPPED' && (
                        <button
                          type="button"
                          className="btn btn-success btn-sm"
                          disabled={isBusy}
                          onClick={() => handleEnvAction(env.id, environmentApi.start, 'ShadowBase Started')}
                        >
                          <Play size={13} />
                          <span>Start</span>
                        </button>
                      )}
                      {env.status !== 'DESTROYED' && (
                        <button
                          type="button"
                          className="btn btn-danger btn-sm"
                          disabled={isBusy}
                          onClick={() => handleEnvAction(env.id, environmentApi.destroy, 'ShadowBase Destroyed')}
                        >
                          <Trash2 size={13} />
                          <span>Destroy</span>
                        </button>
                      )}
                    </div>
                  </div>

                  {isExpanded && env.tables && (
                    <div className="grid-2" style={{ marginTop: 12, paddingTop: 12, borderTop: '1px solid var(--border-subtle)' }}>
                      {env.tables.map((t) => (
                        <div key={t.tableName} style={{ padding: 10, borderRadius: 8, background: 'rgba(255,255,255,0.02)', border: '1px solid var(--border-subtle)' }}>
                          <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 6 }}>
                            <strong className="mono-code" style={{ color: '#93c5fd' }}>{t.tableName}</strong>
                            <span className="badge badge-neutral">{t.rowCount} rows</span>
                          </div>
                          <div className="mono-code" style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>
                            {t.columns.map((c) => `${c.name} (${c.type})`).join(', ')}
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}
