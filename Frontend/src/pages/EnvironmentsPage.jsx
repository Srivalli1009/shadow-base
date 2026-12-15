import React, { useEffect, useState } from 'react';
import {
  Database,
  Plus,
  Play,
  Square,
  Trash2,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Layers,
  CopyPlus,
  FileCode2,
  GitBranch
} from 'lucide-react';
import { environmentApi, pipelineApi, sourceDbApi, extractErrorMessage } from '../services/api';
import { StatusBadge } from '../components/Badges';
import MigrationPipelineWizard from '../components/MigrationPipelineWizard';

export default function EnvironmentsPage({
  onNotify,
  onEnvironmentsChanged,
  onCreateShadowForDb,
  onOpenBranchInEditor
}) {
  const [sourceDbDetails, setSourceDbDetails] = useState([]);
  const [selectedSourceDb, setSelectedSourceDb] = useState(null);
  const [pipelineRuns, setPipelineRuns] = useState([]);
  const [activeRunState, setActiveRunState] = useState(null);

  const [environments, setEnvironments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [creating, setCreating] = useState(false);
  const [busyId, setBusyId] = useState(null);
  const [expandedId, setExpandedId] = useState(null);

  const [name, setName] = useState('');
  const [seedBaseline, setSeedBaseline] = useState(true);
  const [forceEmbedded, setForceEmbedded] = useState(false);

  const loadData = async () => {
    setLoading(true);
    try {
      const [details, runs, envs] = await Promise.all([
        sourceDbApi.allDetails(),
        pipelineApi.listRuns(),
        environmentApi.list()
      ]);
      setSourceDbDetails(details);
      setPipelineRuns(runs);
      setEnvironments(envs);
      if (!selectedSourceDb && details.length > 0) {
        setSelectedSourceDb(details[0]);
      }
    } catch (err) {
      onNotify('error', 'Failed to load Database Environment', extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const handleLoadRun = async (runId) => {
    if (!runId) {
      setActiveRunState(null);
      return;
    }
    try {
      const state = await pipelineApi.getRun(Number(runId));
      setActiveRunState(state);
      const matchingSource = sourceDbDetails.find((s) => s.key === state.run.sourceDbKey);
      if (matchingSource) setSelectedSourceDb(matchingSource);
    } catch (err) {
      onNotify('error', 'Failed to load run', extractErrorMessage(err));
    }
  };

  const handlePipelineRunUpdated = async (newState) => {
    setActiveRunState(newState);
    try {
      const [runs, envs] = await Promise.all([pipelineApi.listRuns(), environmentApi.list()]);
      setPipelineRuns(runs);
      setEnvironments(envs);
    } catch {
      // keep active state
    }
  };

  const handleCreate = async (e) => {
    e.preventDefault();
    setCreating(true);
    try {
      const created = await environmentApi.create({
        name: name.trim() || undefined,
        seedBaseline,
        forceEmbeddedFallback: forceEmbedded
      });
      setName('');
      onNotify(
        'success',
        'Shadow Database Created',
        `${created.name} is ${created.status} (${created.engineMode})`
      );
      await loadData();
      onEnvironmentsChanged && onEnvironmentsChanged();
    } catch (err) {
      onNotify('error', 'Creation Failed', extractErrorMessage(err));
    } finally {
      setCreating(false);
    }
  };

  const handleAction = async (id, actionFn, successTitle) => {
    setBusyId(id);
    try {
      await actionFn(id);
      onNotify('success', successTitle, 'Environment updated.');
      await loadData();
      onEnvironmentsChanged && onEnvironmentsChanged();
    } catch (err) {
      onNotify('error', 'Operation Failed', extractErrorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 22 }}>
      <div className="page-header">
        <div>
          <h2>Database Environment</h2>
          <p>
            All 5 pre-created databases are open below for inspecting every table, column, relationship, and row of data.
          </p>
        </div>
        {pipelineRuns.length > 0 && (
          <div className="header-actions">
            <select
              className="select"
              style={{ width: 260 }}
              value={activeRunState?.run?.id || ''}
              onChange={(e) => handleLoadRun(e.target.value)}
            >
              <option value="">New / Active Pipeline Run</option>
              {pipelineRuns.map((r) => (
                <option key={r.id} value={r.id}>
                  Run #{r.id} — {r.sourceDbKey} (Step {r.currentStep}/9 • {r.status})
                </option>
              ))}
            </select>
          </div>
        )}
      </div>

      {/* ALL 5 DATABASES OPENED AND AVAILABLE TO INSPECT COLUMNS & ROWS */}
      <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
          <Layers size={18} color="#60a5fa" />
          <strong style={{ fontSize: 16 }}>
            5 Open Source Databases ({sourceDbDetails.length}) — Tables, Columns &amp; Live Data Rows
          </strong>
        </div>

        {loading && sourceDbDetails.length === 0 ? (
          <div className="card">Loading 5 databases...</div>
        ) : (
          sourceDbDetails.map((db, idx) => {
            const isSelected = selectedSourceDb?.key === db.key;
            return (
              <div
                key={db.key}
                className="card"
                style={{
                  borderColor: isSelected ? 'rgba(99, 102, 241, 0.65)' : 'var(--border-subtle)'
                }}
              >
                <div className="card-header">
                  <div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
                      <span className="badge badge-info">DB #{idx + 1}</span>
                      <h3 className="card-title" style={{ margin: 0 }}>{db.displayName}</h3>
                      <span className="mono-code" style={{ fontSize: 12, color: '#93c5fd' }}>({db.key})</span>
                      <span className="badge badge-success">OPEN</span>
                    </div>
                    <p className="card-subtitle" style={{ marginTop: 4 }}>
                      {db.description} &bull; <span className="mono-code" style={{ fontSize: 11.5 }}>{db.jdbcUrl}</span>
                    </p>
                  </div>

                  <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      onClick={() => onCreateShadowForDb(db.key)}
                    >
                      <CopyPlus size={13} />
                      <span>Create ShadowBase</span>
                    </button>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => onOpenBranchInEditor(db.key)}
                    >
                      <FileCode2 size={13} />
                      <span>Branch in SQL Editor</span>
                    </button>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={() => {
                        setSelectedSourceDb(db);
                        setActiveRunState(null);
                        onNotify('info', `Selected ${db.displayName}`, '9-Step Pipeline below set to this database.');
                      }}
                    >
                      <GitBranch size={13} />
                      <span>Select for 9-Step Pipeline</span>
                    </button>
                  </div>
                </div>

                {/* Foreign Key Relationships */}
                {db.foreignKeys?.length > 0 && (
                  <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginBottom: 12 }}>
                    {db.foreignKeys.map((fk, fkIdx) => (
                      <span key={fkIdx} className="badge badge-purple">
                        FK: {fk.tableName}.{fk.columnName} &rarr; {fk.referencedTable}.{fk.referencedColumn}
                      </span>
                    ))}
                  </div>
                )}

                {/* Open Tables with Columns + Sample Rows */}
                <div className="grid-2">
                  {(db.tables || []).map((tbl) => {
                    const rows = db.sampleRows?.[tbl.tableName] || [];
                    const colNames = tbl.columns.map((c) => c.name);
                    return (
                      <div
                        key={tbl.tableName}
                        style={{
                          background: 'var(--bg-terminal)',
                          border: '1px solid var(--border-subtle)',
                          borderRadius: 10,
                          padding: 12
                        }}
                      >
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
                          <strong className="mono-code" style={{ color: '#93c5fd', fontSize: 13.5 }}>
                            Table: {tbl.tableName}
                          </strong>
                          <span className="badge badge-neutral">{tbl.columns.length} cols &bull; {rows.length} rows</span>
                        </div>

                        {/* Column Schema Strip */}
                        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6, marginBottom: 10 }}>
                          {tbl.columns.map((col) => (
                            <span
                              key={col.name}
                              className="mono-code"
                              style={{
                                fontSize: 11,
                                padding: '2px 7px',
                                borderRadius: 6,
                                background: 'rgba(148,163,184,0.08)',
                                border: '1px solid rgba(148,163,184,0.16)',
                                color: '#cbd5e1'
                              }}
                            >
                              {col.name}: {col.type}
                            </span>
                          ))}
                        </div>

                        {/* Actual Rows Table */}
                        <div className="table-wrap">
                          <table className="data-table" style={{ fontSize: 12 }}>
                            <thead>
                              <tr>
                                {colNames.map((cn) => (
                                  <th key={cn}>{cn}</th>
                                ))}
                              </tr>
                            </thead>
                            <tbody>
                              {rows.map((r, rIdx) => (
                                <tr key={rIdx}>
                                  {colNames.map((cn) => (
                                    <td key={cn} className="mono-code" style={{ fontSize: 11.5 }}>
                                      {String(r[cn] ?? 'NULL')}
                                    </td>
                                  ))}
                                </tr>
                              ))}
                            </tbody>
                          </table>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>
            );
          })
        )}
      </div>

      {/* 9-Step Zero-Downtime Pipeline */}
      <MigrationPipelineWizard
        selectedSourceDb={selectedSourceDb}
        activeRunState={activeRunState}
        onRunUpdated={handlePipelineRunUpdated}
        onNotify={onNotify}
        onDataChanged={onEnvironmentsChanged}
      />

      {/* Quick Standalone Shadow Environment Management */}
      <form className="card" onSubmit={handleCreate}>
        <div className="card-header">
          <div>
            <h3 className="card-title">
              <Plus size={17} color="#a855f7" />
              <span>Quick Standalone Shadow Database</span>
            </h3>
            <p className="card-subtitle">Provision a standalone temporary Testcontainers / PostgreSQL-mode instance</p>
          </div>
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 14, alignItems: 'end' }}>
          <div className="form-group">
            <label className="form-label" htmlFor="env-name">Environment Name (optional)</label>
            <input
              id="env-name"
              className="input"
              placeholder="e.g. shadow-pr-402"
              value={name}
              onChange={(e) => setName(e.target.value)}
            />
          </div>

          <div className="form-group">
            <label className="form-label" htmlFor="env-engine">Runtime Mode</label>
            <select
              id="env-engine"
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
              checked={seedBaseline}
              onChange={(e) => setSeedBaseline(e.target.checked)}
            />
            <span>Seed baseline tables &amp; data</span>
          </label>

          <button type="submit" className="btn btn-primary" disabled={creating}>
            <Database size={15} />
            <span>{creating ? 'Provisioning...' : 'Create Shadow Environment'}</span>
          </button>
        </div>
      </form>

      {environments.length > 0 && (
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Active &amp; Past Shadow Environments ({environments.length})</h3>
          </div>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            {environments.map((env) => {
              const isExpanded = expandedId === env.id;
              const isBusy = busyId === env.id;
              return (
                <div key={env.id} style={{ background: 'var(--bg-terminal)', padding: 14, borderRadius: 10, border: '1px solid var(--border-subtle)' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 12, flexWrap: 'wrap' }}>
                    <div>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                        <strong>{env.name}</strong>
                        <StatusBadge status={env.status} />
                        {env.sourceDbKey && <span className="badge badge-info">{env.sourceDbKey}</span>}
                        {env.branchName && <span className="badge badge-purple">{env.branchName}</span>}
                        {env.activeTarget && <span className="badge badge-success">ACTIVE</span>}
                      </div>
                      <div className="mono-code" style={{ fontSize: 11.5, color: 'var(--text-secondary)', marginTop: 4 }}>
                        {env.engineMode} &bull; Tables: {env.tableCount} &bull; {env.jdbcUrl}
                      </div>
                    </div>

                    <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                      {env.status === 'STOPPED' && (
                        <button type="button" className="btn btn-success btn-sm" disabled={isBusy}
                          onClick={() => handleAction(env.id, environmentApi.start, 'Started')}>
                          <Play size={13} /><span>Start</span>
                        </button>
                      )}
                      {env.status === 'RUNNING' && (
                        <>
                          <button type="button" className="btn btn-warning btn-sm" disabled={isBusy}
                            onClick={() => handleAction(env.id, environmentApi.stop, 'Stopped')}>
                            <Square size={13} /><span>Stop</span>
                          </button>
                          {!env.activeTarget && (
                            <button type="button" className="btn btn-secondary btn-sm" disabled={isBusy}
                              onClick={() => handleAction(env.id, environmentApi.activate, 'Activated')}>
                              <CheckCircle2 size={13} /><span>Activate</span>
                            </button>
                          )}
                          <button type="button" className="btn btn-secondary btn-sm"
                            onClick={() => setExpandedId(isExpanded ? null : env.id)}>
                            {isExpanded ? <ChevronUp size={13} /> : <ChevronDown size={13} />}
                            <span>Inspect</span>
                          </button>
                        </>
                      )}
                      {env.status !== 'DESTROYED' && (
                        <button type="button" className="btn btn-danger btn-sm" disabled={isBusy}
                          onClick={() => handleAction(env.id, environmentApi.destroy, 'Destroyed')}>
                          <Trash2 size={13} /><span>Destroy</span>
                        </button>
                      )}
                    </div>
                  </div>
                  {isExpanded && env.tables && (
                    <div className="grid-2" style={{ marginTop: 12 }}>
                      {env.tables.map((t) => (
                        <div key={t.tableName} style={{ padding: 10, borderRadius: 8, border: '1px solid var(--border-subtle)' }}>
                          <strong className="mono-code" style={{ color: '#93c5fd' }}>{t.tableName}</strong> ({t.rowCount} rows)
                          <div className="mono-code" style={{ fontSize: 11, color: 'var(--text-secondary)', marginTop: 4 }}>
                            {t.columns.map((c) => `${c.name}:${c.type}`).join(', ')}
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
