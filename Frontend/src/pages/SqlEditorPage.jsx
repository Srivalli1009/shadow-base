import React, { useEffect, useState } from 'react';
import {
  Play,
  ShieldCheck,
  Save,
  Download,
  Trash2,
  FilePlus,
  CheckCircle2,
  AlertTriangle,
  XCircle,
  GitBranch,
  ArrowRightLeft,
  Sparkles
} from 'lucide-react';
import MonacoSqlEditor from '../components/MonacoSqlEditor';
import ConfirmRiskModal from '../components/ConfirmRiskModal';
import { RiskBadge, StatusBadge } from '../components/Badges';
import {
  environmentApi,
  migrationApi,
  scriptApi,
  sourceDbApi,
  sqlApi,
  workspaceApi,
  extractErrorMessage
} from '../services/api';

const DEFAULT_SQL = `-- Branch & Test SQL Migrations safely
SELECT * FROM customers;
`;

export default function SqlEditorPage({
  onNotify,
  initialSql,
  selectedSourceDbKey,
  onSelectSourceDbKey,
  selectedShadowEnvId,
  onDataChanged
}) {
  const [sourceDbs, setSourceDbs] = useState([]);
  const [branches, setBranches] = useState([]);
  const [sampleQueriesMap, setSampleQueriesMap] = useState({});
  const [scripts, setScripts] = useState([]);
  const [environments, setEnvironments] = useState([]);
  const [selectedEnvId, setSelectedEnvId] = useState(selectedShadowEnvId ? String(selectedShadowEnvId) : '');

  const [newBranchName, setNewBranchName] = useState('');
  const [creatingBranch, setCreatingBranch] = useState(false);

  const [activeScriptId, setActiveScriptId] = useState(null);
  const [scriptName, setScriptName] = useState('branch_migration.sql');
  const [description, setDescription] = useState('');
  const [tags, setTags] = useState('branch');
  const [sqlContent, setSqlContent] = useState(initialSql || DEFAULT_SQL);

  const [analysis, setAnalysis] = useState(null);
  const [executionResult, setExecutionResult] = useState(null);
  const [validating, setValidating] = useState(false);
  const [executing, setExecuting] = useState(false);
  const [shifting, setShifting] = useState(false);
  const [saving, setSaving] = useState(false);
  const [riskModalOpen, setRiskModalOpen] = useState(false);
  const [pendingRiskAnalysis, setPendingRiskAnalysis] = useState(null);
  const [showSavedDrawer, setShowSavedDrawer] = useState(false);

  const activeSourceKey = selectedSourceDbKey || (sourceDbs[0]?.key ?? 'ecommerce_db');

  const loadAll = async () => {
    try {
      const [dbs, branchList, samples, scriptList, envList] = await Promise.all([
        sourceDbApi.list(),
        workspaceApi.listBranches(),
        workspaceApi.sampleQueries(),
        scriptApi.list(),
        environmentApi.list()
      ]);
      setSourceDbs(dbs);
      setBranches(branchList);
      setSampleQueriesMap(samples);
      setScripts(scriptList);

      const running = envList.filter((e) => e.status === 'RUNNING');
      setEnvironments(running);

      if (!selectedSourceDbKey && dbs.length > 0) {
        onSelectSourceDbKey && onSelectSourceDbKey(dbs[0].key);
      }
      if (selectedShadowEnvId && running.some((r) => String(r.id) === String(selectedShadowEnvId))) {
        setSelectedEnvId(String(selectedShadowEnvId));
      } else if (!selectedEnvId && running.length > 0) {
        const active = running.find((e) => e.activeTarget) || running[0];
        setSelectedEnvId(String(active.id));
      }
    } catch (err) {
      onNotify('error', 'Failed to load SQL Editor workspace', extractErrorMessage(err));
    }
  };

  useEffect(() => {
    loadAll();
  }, [selectedShadowEnvId]);

  useEffect(() => {
    if (initialSql) {
      setSqlContent(initialSql);
      setActiveScriptId(null);
      setScriptName('analyzed_migration.sql');
    }
  }, [initialSql]);

  const handleCreateBranch = async (e) => {
    e.preventDefault();
    setCreatingBranch(true);
    try {
      const res = await workspaceApi.createBranch({
        sourceDbKey: activeSourceKey,
        branchName: newBranchName.trim() || undefined,
        baseShadowId: selectedEnvId ? Number(selectedEnvId) : null
      });
      setNewBranchName('');
      setSelectedEnvId(String(res.environment.id));
      onNotify(
        'success',
        `Branch '${res.branch.branchName}' Created`,
        `Isolated branch DB '${res.environment.name}' is active in SQL Editor.`
      );
      await loadAll();
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Branch Creation Failed', extractErrorMessage(err));
    } finally {
      setCreatingBranch(false);
    }
  };

  const handleValidate = async (overrideSql) => {
    const sqlToCheck = typeof overrideSql === 'string' ? overrideSql : sqlContent;
    setValidating(true);
    try {
      const res = await sqlApi.analyze(sqlToCheck);
      setAnalysis(res);
      if (!res.valid) {
        onNotify('error', 'SQL Syntax Error', res.syntaxError);
      } else if (res.warnings.length > 0) {
        onNotify('warning', `Risk Level: ${res.overallRiskLevel}`, res.summary);
      } else {
        onNotify('success', 'Validation Passed', res.summary);
      }
      return res;
    } catch (err) {
      onNotify('error', 'Validation Failed', extractErrorMessage(err));
      return null;
    } finally {
      setValidating(false);
    }
  };

  const runExecute = async (forceExecute = false, overrideSql = null, overrideName = null) => {
    const sqlToRun = typeof overrideSql === 'string' ? overrideSql : sqlContent;
    const nameToRun = overrideName || scriptName;
    setExecuting(true);
    try {
      const result = await migrationApi.execute({
        scriptId: activeScriptId,
        scriptName: nameToRun,
        sqlContent: sqlToRun,
        environmentId: selectedEnvId ? Number(selectedEnvId) : null,
        forceExecute
      });
      setExecutionResult(result);
      setRiskModalOpen(false);
      if (result.status === 'SUCCESS') {
        onNotify(
          'success',
          'Executed on Shadow/Branch DB',
          `${result.scriptName} completed in ${result.executionTimeMs} ms`
        );
      } else {
        onNotify('error', 'Execution Failed', result.errorMessage);
      }
      onDataChanged && onDataChanged();
    } catch (err) {
      if (err.response?.status === 409 && err.response?.data?.details?.requiresConfirmation) {
        setPendingRiskAnalysis(err.response.data.details.analysis);
        setRiskModalOpen(true);
      } else {
        onNotify('error', 'Execution Blocked', extractErrorMessage(err));
      }
    } finally {
      setExecuting(false);
    }
  };

  const handleShiftToShadowBase = async () => {
    if (!selectedEnvId) {
      onNotify('warning', 'No Active ShadowBase/Branch', 'Create a Branch or ShadowBase first before shifting.');
      return;
    }
    setShifting(true);
    try {
      const res = await workspaceApi.shiftToShadowBase({
        shadowEnvironmentId: Number(selectedEnvId),
        sourceDbKey: activeSourceKey
      });
      onNotify(
        'success',
        'Shifted from Original DB to ShadowBase',
        `Traffic is now routed to '${res.shadowEnvironmentName}' (Original '${res.sourceDbKey}' on standby).`
      );
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Shift Failed', extractErrorMessage(err));
    } finally {
      setShifting(false);
    }
  };

  const handleLoadSample = async (sample, executeImmediately = false) => {
    setSqlContent(sample.sql);
    setScriptName(`${sample.id}_${sample.category.toLowerCase()}.sql`);
    setActiveScriptId(null);
    setExecutionResult(null);
    await handleValidate(sample.sql);
    if (executeImmediately) {
      await runExecute(false, sample.sql, `${sample.id}_${sample.category.toLowerCase()}.sql`);
    }
  };

  const handleSaveScript = async () => {
    setSaving(true);
    try {
      const payload = { name: scriptName, description, sqlContent, tags };
      let saved;
      if (activeScriptId) {
        saved = await scriptApi.update(activeScriptId, payload);
        onNotify('success', 'Script Updated', saved.name);
      } else {
        saved = await scriptApi.create(payload);
        setActiveScriptId(saved.id);
        onNotify('success', 'Script Saved', saved.name);
      }
      await loadAll();
    } catch (err) {
      onNotify('error', 'Save Failed', extractErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const handleExport = async () => {
    if (activeScriptId) {
      try {
        await scriptApi.exportSql(activeScriptId, scriptName);
        onNotify('success', 'Exported .sql File', `Downloaded ${scriptName}`);
      } catch (err) {
        onNotify('error', 'Export Failed', extractErrorMessage(err));
      }
      return;
    }
    const blob = new Blob([sqlContent], { type: 'application/sql' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = scriptName.endsWith('.sql') ? scriptName : `${scriptName}.sql`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const dbSamples = sampleQueriesMap[activeSourceKey] || [];
  const riskySamples = dbSamples.filter((q) => q.category === 'RISKY');
  const safeSamples = dbSamples.filter((q) => q.category === 'SAFE');
  const filteredBranches = branches.filter((b) => b.sourceDbKey === activeSourceKey);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      <div className="page-header">
        <div>
          <h2>SQL Editor — Database Branches &amp; Sample Queries</h2>
          <p>
            Create isolated branches of any database, test risky &amp; safe sample queries in Monaco Editor, and shift traffic to ShadowBase.
          </p>
        </div>
        <div className="header-actions">
          <button type="button" className="btn btn-secondary" onClick={() => setShowSavedDrawer((p) => !p)}>
            <FilePlus size={15} />
            <span>Saved Scripts ({scripts.length})</span>
          </button>
          <button type="button" className="btn btn-secondary" onClick={handleExport}>
            <Download size={15} />
            <span>Export .sql</span>
          </button>
          <button
            type="button"
            className="btn btn-success"
            onClick={handleShiftToShadowBase}
            disabled={shifting || !selectedEnvId}
            title="Shift live routing from Original Database to this ShadowBase/Branch"
          >
            <ArrowRightLeft size={15} />
            <span>{shifting ? 'Shifting...' : 'Shift Original -> ShadowBase'}</span>
          </button>
        </div>
      </div>

      {/* Branch Creation & Target Selector Bar */}
      <form className="card" onSubmit={handleCreateBranch}>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: 12, alignItems: 'end' }}>
          <div className="form-group">
            <label className="form-label">Selected Source Database</label>
            <select
              className="select"
              value={activeSourceKey}
              onChange={(e) => onSelectSourceDbKey && onSelectSourceDbKey(e.target.value)}
            >
              {sourceDbs.map((db) => (
                <option key={db.key} value={db.key}>
                  {db.displayName} ({db.key})
                </option>
              ))}
            </select>
          </div>

          <div className="form-group">
            <label className="form-label">New Branch Name</label>
            <input
              className="input mono"
              placeholder="e.g. feature/test-drop-col"
              value={newBranchName}
              onChange={(e) => setNewBranchName(e.target.value)}
            />
          </div>

          <button type="submit" className="btn btn-primary" disabled={creatingBranch}>
            <GitBranch size={15} />
            <span>{creatingBranch ? 'Creating Branch...' : 'Create Database Branch'}</span>
          </button>

          <div className="form-group">
            <label className="form-label">Active Working Branch / ShadowBase</label>
            <select
              className="select"
              value={selectedEnvId}
              onChange={(e) => setSelectedEnvId(e.target.value)}
            >
              {environments.length === 0 && <option value="">Create a branch or ShadowBase first</option>}
              {environments.map((env) => (
                <option key={env.id} value={env.id}>
                  {env.branchName ? `[${env.branchName}] ` : ''}
                  {env.name} {env.sourceDbKey ? `(${env.sourceDbKey})` : ''}
                </option>
              ))}
            </select>
          </div>
        </div>

        {filteredBranches.length > 0 && (
          <div style={{ marginTop: 12, display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
            <span style={{ fontSize: 12, color: 'var(--text-muted)' }}>Branches for {activeSourceKey}:</span>
            {filteredBranches.map((br) => (
              <button
                key={br.id}
                type="button"
                className={`btn btn-sm ${String(br.shadowEnvironmentId) === selectedEnvId ? 'btn-primary' : 'btn-secondary'}`}
                onClick={() => setSelectedEnvId(String(br.shadowEnvironmentId))}
              >
                <GitBranch size={12} />
                <span>{br.branchName}</span>
              </button>
            ))}
          </div>
        )}
      </form>

      {/* Main Split: Monaco Editor (Left) + Sample Queries Side Panel (Right) */}
      <div style={{ display: 'grid', gridTemplateColumns: 'minmax(0, 1.45fr) minmax(320px, 1fr)', gap: 18, alignItems: 'start' }}>
        {/* Left: Monaco Editor & Results */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          <div className="card">
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10, marginBottom: 12 }}>
              <div className="form-group">
                <label className="form-label">Script Name</label>
                <input className="input mono" value={scriptName} onChange={(e) => setScriptName(e.target.value)} />
              </div>
              <div className="form-group">
                <label className="form-label">Description</label>
                <input
                  className="input"
                  placeholder="Optional note"
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                />
              </div>
            </div>

            <MonacoSqlEditor value={sqlContent} onChange={setSqlContent} height="300px" />

            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: 14, gap: 10, flexWrap: 'wrap' }}>
              <button type="button" className="btn btn-secondary" onClick={handleSaveScript} disabled={saving}>
                <Save size={15} />
                <span>{saving ? 'Saving...' : activeScriptId ? 'Update Script' : 'Save Script'}</span>
              </button>

              <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
                <button type="button" className="btn btn-secondary" onClick={() => handleValidate()} disabled={validating}>
                  <ShieldCheck size={15} />
                  <span>{validating ? 'Validating...' : 'Validate Script'}</span>
                </button>
                <button type="button" className="btn btn-primary" onClick={() => runExecute(false)} disabled={executing}>
                  <Play size={15} />
                  <span>{executing ? 'Executing...' : 'Execute Migration'}</span>
                </button>
              </div>
            </div>
          </div>

          {/* Execution Result (including SELECT Query Table Results!) */}
          {executionResult && (
            <div className="card">
              <div className="card-header">
                <h3 className="card-title">
                  {executionResult.status === 'SUCCESS' ? (
                    <CheckCircle2 size={18} color="#34d399" />
                  ) : (
                    <XCircle size={18} color="#f87171" />
                  )}
                  <span>Execution Result</span>
                </h3>
                <StatusBadge status={executionResult.status} />
              </div>
              <div style={{ display: 'flex', gap: 14, flexWrap: 'wrap', fontSize: 13, color: 'var(--text-secondary)', marginBottom: 10 }}>
                <span>Target: <strong>{executionResult.environmentName}</strong></span>
                <span>Statements: <strong>{executionResult.statementsExecuted}</strong></span>
                <span>Duration: <strong>{executionResult.executionTimeMs} ms</strong></span>
                <span>Risk: <RiskBadge level={executionResult.riskLevel} /></span>
              </div>

              {executionResult.errorMessage && (
                <div className="terminal-console" style={{ color: '#fca5a5', borderColor: 'rgba(239,68,68,0.4)' }}>
                  {executionResult.errorMessage}
                </div>
              )}

              {executionResult.resultRows && executionResult.resultColumns && (
                <div className="table-wrap">
                  <table className="data-table">
                    <thead>
                      <tr>
                        {executionResult.resultColumns.map((col) => (
                          <th key={col}>{col}</th>
                        ))}
                      </tr>
                    </thead>
                    <tbody>
                      {executionResult.resultRows.map((row, idx) => (
                        <tr key={idx}>
                          {executionResult.resultColumns.map((col) => (
                            <td key={col} className="mono-code" style={{ fontSize: 12 }}>
                              {String(row[col] ?? 'NULL')}
                            </td>
                          ))}
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          )}

          {/* JSqlParser Analysis Panel */}
          {analysis && (
            <div className="card">
              <div className="card-header">
                <h3 className="card-title">JSqlParser Risk &amp; Syntax Report</h3>
                <div style={{ display: 'flex', gap: 8 }}>
                  <RiskBadge level={analysis.overallRiskLevel} />
                  <span className="badge badge-neutral">Score: {analysis.riskScore}/100</span>
                </div>
              </div>
              <p style={{ margin: '0 0 10px', fontSize: 13, color: 'var(--text-secondary)' }}>{analysis.summary}</p>
              {(analysis.warnings || []).map((w, i) => (
                <div key={i} className="console-entry">
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 4 }}>
                    <AlertTriangle size={14} color="#fcd34d" />
                    <strong>{w.ruleCode}</strong>
                    <RiskBadge level={w.riskLevel} />
                    <span className="mono-code" style={{ marginLeft: 'auto' }}>{w.targetObject}</span>
                  </div>
                  <div style={{ fontSize: 12.5 }}>{w.message}</div>
                  <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 3 }}>
                    Tip: {w.recommendation}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Right Side: Sample Queries Panel (Risky Main Table + Normal Safe Queries) */}
        <div className="card" style={{ position: 'sticky', top: 76 }}>
          <div className="card-header">
            <div>
              <h3 className="card-title">
                <Sparkles size={16} color="#c084fc" />
                <span>Sample Queries ({activeSourceKey})</span>
              </h3>
              <p className="card-subtitle">Click Load or Run against your active branch</p>
            </div>
          </div>

          <div style={{ display: 'flex', flexDirection: 'column', gap: 16, maxHeight: 650, overflowY: 'auto' }}>
            {/* Risky Queries Section */}
            <div>
              <div style={{ fontSize: 12, fontWeight: 700, color: '#fca5a5', textTransform: 'uppercase', letterSpacing: '0.06em', marginBottom: 8 }}>
                Risky Queries (Affect Main Table — Shows Risk)
              </div>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                {riskySamples.map((q) => (
                  <div
                    key={q.id}
                    style={{
                      padding: 10,
                      borderRadius: 8,
                      background: 'rgba(239, 68, 68, 0.06)',
                      border: '1px solid rgba(239, 68, 68, 0.28)'
                    }}
                  >
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 6, marginBottom: 5 }}>
                      <strong style={{ fontSize: 12.5 }}>{q.title}</strong>
                      <RiskBadge level={q.riskLevel} />
                    </div>
                    <pre className="mono-code" style={{ margin: '0 0 6px', fontSize: 11.5, color: '#fecaca', whiteSpace: 'pre-wrap' }}>
                      {q.sql}
                    </pre>
                    <div style={{ fontSize: 11.5, color: 'var(--text-secondary)', marginBottom: 8 }}>{q.description}</div>
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => handleLoadSample(q, false)}>
                        Load in Editor
                      </button>
                      <button type="button" className="btn btn-danger btn-sm" onClick={() => handleLoadSample(q, true)}>
                        Test Risk &amp; Run
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </div>

            {/* Normal Safe Queries Section */}
            <div>
              <div style={{ fontSize: 12, fontWeight: 700, color: '#6ee7b7', textTransform: 'uppercase', letterSpacing: '0.06em', marginBottom: 8 }}>
                Normal Safe Queries (Zero-Downtime)
              </div>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                {safeSamples.map((q) => (
                  <div
                    key={q.id}
                    style={{
                      padding: 10,
                      borderRadius: 8,
                      background: 'rgba(16, 185, 129, 0.06)',
                      border: '1px solid rgba(16, 185, 129, 0.25)'
                    }}
                  >
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 6, marginBottom: 5 }}>
                      <strong style={{ fontSize: 12.5 }}>{q.title}</strong>
                      <RiskBadge level={q.riskLevel} />
                    </div>
                    <pre className="mono-code" style={{ margin: '0 0 6px', fontSize: 11.5, color: '#a7f3d0', whiteSpace: 'pre-wrap' }}>
                      {q.sql}
                    </pre>
                    <div style={{ fontSize: 11.5, color: 'var(--text-secondary)', marginBottom: 8 }}>{q.description}</div>
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => handleLoadSample(q, false)}>
                        Load in Editor
                      </button>
                      <button type="button" className="btn btn-success btn-sm" onClick={() => handleLoadSample(q, true)}>
                        Run Query
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Collapsible Saved Scripts Repository */}
      {showSavedDrawer && (
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Saved Script Repository ({scripts.length})</h3>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => setShowSavedDrawer(false)}>
              Hide
            </button>
          </div>
          <div className="grid-3">
            {scripts.map((s) => (
              <div
                key={s.id}
                onClick={() => {
                  setActiveScriptId(s.id);
                  setScriptName(s.name);
                  setDescription(s.description || '');
                  setSqlContent(s.sqlContent);
                }}
                style={{
                  padding: 12,
                  borderRadius: 8,
                  border: '1px solid var(--border-subtle)',
                  background: 'var(--bg-terminal)',
                  cursor: 'pointer'
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <strong className="mono-code" style={{ fontSize: 12 }}>{s.name}</strong>
                  <button
                    type="button"
                    className="btn btn-danger btn-sm"
                    onClick={async (e) => {
                      e.stopPropagation();
                      await scriptApi.remove(s.id);
                      await loadAll();
                    }}
                  >
                    <Trash2 size={12} />
                  </button>
                </div>
                <div style={{ fontSize: 11.5, color: 'var(--text-secondary)', margin: '6px 0' }}>{s.description}</div>
                <RiskBadge level={s.lastRiskLevel || 'SAFE'} />
              </div>
            ))}
          </div>
        </div>
      )}

      <ConfirmRiskModal
        open={riskModalOpen}
        analysis={pendingRiskAnalysis}
        onCancel={() => setRiskModalOpen(false)}
        onConfirm={() => runExecute(true)}
        executing={executing}
      />
    </div>
  );
}
