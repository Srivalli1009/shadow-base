import React, { useEffect, useState } from 'react';
import {
  Search,
  Database,
  Copy,
  RefreshCw,
  CheckCircle2,
  Cpu,
  ArrowRightLeft,
  ShieldAlert,
  RotateCcw,
  FileCheck2,
  Download,
  Play,
  AlertTriangle
} from 'lucide-react';
import MonacoSqlEditor from './MonacoSqlEditor';
import { RiskBadge, StatusBadge } from './Badges';
import { pipelineApi, extractErrorMessage } from '../services/api';

const STEPS = [
  { num: 1, title: 'Analyze Existing DB', icon: Search },
  { num: 2, title: 'Create Shadow DB', icon: Database },
  { num: 3, title: 'Data Migration', icon: Copy },
  { num: 4, title: 'Data Synchronization', icon: RefreshCw },
  { num: 5, title: 'Data Validation', icon: CheckCircle2 },
  { num: 6, title: 'App Compatibility', icon: Cpu },
  { num: 7, title: 'Database Cutover', icon: ArrowRightLeft },
  { num: 8, title: 'Monitoring & Rollback', icon: ShieldAlert },
  { num: 9, title: 'Cleanup & Report', icon: FileCheck2 }
];

function safeParseJson(str, fallback = null) {
  if (!str) return fallback;
  try {
    return JSON.parse(str);
  } catch {
    return fallback;
  }
}

export default function MigrationPipelineWizard({
  selectedSourceDb,
  activeRunState,
  onRunUpdated,
  onNotify,
  onDataChanged
}) {
  const run = activeRunState?.run || null;
  const [viewStep, setViewStep] = useState(1);
  const [busy, setBusy] = useState(false);

  const [migrationSql, setMigrationSql] = useState('');
  const [batchSize, setBatchSize] = useState(2);
  const [cdcOp, setCdcOp] = useState('AUTO');
  const [cdcCount, setCdcCount] = useState(3);
  const [rollbackReason, setRollbackReason] = useState('Latency spike or compatibility regression detected during canary');

  useEffect(() => {
    if (run) {
      setViewStep(Math.min(9, Math.max(1, run.currentStep || 1)));
      if (run.proposedMigrationSql) {
        setMigrationSql(run.proposedMigrationSql);
      }
      if (run.batchSize) {
        setBatchSize(run.batchSize);
      }
    } else if (selectedSourceDb) {
      setViewStep(1);
      setMigrationSql(selectedSourceDb.defaultMigrationSql || '');
    }
  }, [run?.id, run?.currentStep, selectedSourceDb?.key]);

  const step1Data = activeRunState?.step1 || safeParseJson(run?.step1AnalysisJson);
  const step2Data = activeRunState?.step2;
  const step3Batches = activeRunState?.step3?.batches || safeParseJson(run?.step3BatchLogsJson, []);
  const step4Data = activeRunState?.step4;
  const step5Data = activeRunState?.step5 || safeParseJson(run?.step5ValidationJson);
  const step6Data = activeRunState?.step6 || safeParseJson(run?.step6CompatibilityJson);
  const step7Data = activeRunState?.step7;
  const step8Data = activeRunState?.step8;
  const step9Data = activeRunState?.step9 || safeParseJson(run?.finalReportJson);

  const handleStep1 = async () => {
    if (!selectedSourceDb) return;
    setBusy(true);
    try {
      const res = await pipelineApi.step1Analyze({
        sourceDbKey: selectedSourceDb.key,
        proposedMigrationSql: migrationSql
      });
      onRunUpdated(res);
      setViewStep(1);
      onNotify('success', 'Step 1 Complete', `Analyzed ${selectedSourceDb.displayName} schema, constraints, and target changes.`);
    } catch (err) {
      onNotify('error', 'Step 1 Failed', extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleStep2 = async () => {
    if (!run) return;
    setBusy(true);
    try {
      const res = await pipelineApi.step2CreateShadow(run.id, { updatedMigrationSql: migrationSql });
      onRunUpdated(res);
      setViewStep(2);
      onNotify('success', 'Step 2 Complete', `Created Shadow DB ${res.run.shadowEnvironmentName} with updated schema.`);
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Step 2 Failed', extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleStep3 = async () => {
    if (!run) return;
    setBusy(true);
    try {
      const res = await pipelineApi.step3MigrateData(run.id, Number(batchSize));
      onRunUpdated(res);
      setViewStep(3);
      onNotify('success', 'Step 3 Complete', `Copied ${res.step3.totalRowsCopied} rows in batches of ${batchSize}.`);
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Step 3 Failed', extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleStep4 = async () => {
    if (!run) return;
    setBusy(true);
    try {
      const res = await pipelineApi.step4SyncCdc(run.id, { count: Number(cdcCount), operation: cdcOp });
      onRunUpdated(res);
      setViewStep(4);
      const s4 = res.step4;
      onNotify(
        s4.failed > 0 ? 'warning' : 'success',
        'Step 4 CDC Sync Finished',
        `${s4.succeeded} succeeded, ${s4.failed} failed against Shadow DB.`
      );
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Step 4 Failed', extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleStep5 = async () => {
    if (!run) return;
    setBusy(true);
    try {
      const res = await pipelineApi.step5Validate(run.id);
      onRunUpdated(res);
      setViewStep(5);
      onNotify(
        res.step5.passed ? 'success' : 'warning',
        res.step5.passed ? 'Step 5 Data Validation Passed' : 'Step 5 Found Inconsistencies',
        res.step5.passed ? 'Record counts, types, and shared row values match 100%.' : 'Inspect mismatched tables below.'
      );
    } catch (err) {
      onNotify('error', 'Step 5 Failed', extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleStep6 = async () => {
    if (!run) return;
    setBusy(true);
    try {
      const res = await pipelineApi.step6Compatibility(run.id);
      onRunUpdated(res);
      setViewStep(6);
      onNotify(
        res.step6.passed ? 'success' : 'warning',
        res.step6.passed ? 'Step 6 App Compatibility Verified' : 'Compatibility Issues Detected',
        'Application CRUD and FK join probes completed on Shadow DB.'
      );
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Step 6 Failed', extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleStep7 = async () => {
    if (!run) return;
    setBusy(true);
    try {
      const res = await pipelineApi.step7Cutover(run.id);
      onRunUpdated(res);
      setViewStep(7);
      onNotify('success', 'Step 7 Cutover Complete', 'Active application traffic switched to Shadow DB with 0 ms downtime.');
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Step 7 Failed', extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleStep8Monitor = async () => {
    if (!run) return;
    setBusy(true);
    try {
      const res = await pipelineApi.step8Monitor(run.id);
      onRunUpdated(res);
      setViewStep(8);
      onNotify('success', 'Step 8 Health Checked', `Shadow DB latency: ${res.step8.latencyMs} ms | Errors: ${res.step8.errorCount}`);
    } catch (err) {
      onNotify('error', 'Monitoring Failed', extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleRollback = async () => {
    if (!run) return;
    setBusy(true);
    try {
      const res = await pipelineApi.step8Rollback(run.id, rollbackReason);
      onRunUpdated(res);
      setViewStep(8);
      onNotify('warning', 'Rolled Back to Old Database', `Traffic safely restored to ${run.sourceDbName}.`);
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Rollback Failed', extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleStep9 = async () => {
    if (!run) return;
    setBusy(true);
    try {
      const res = await pipelineApi.step9Cleanup(run.id);
      onRunUpdated(res);
      setViewStep(9);
      onNotify('success', 'Step 9 Migration Finalized', 'Obsolete structures archived and final migration report generated.');
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Step 9 Failed', extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const downloadReport = () => {
    if (!step9Data) return;
    const blob = new Blob([JSON.stringify(step9Data, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `shadowbase-migration-report-run-${run?.id || 'final'}.json`;
    a.click();
    URL.revokeObjectURL(url);
  };

  if (!selectedSourceDb && !run) {
    return null;
  }

  return (
    <div className="card" style={{ borderColor: 'var(--border-accent)' }}>
      <div className="card-header">
        <div>
          <h3 className="card-title">
            <span>9-Step Zero-Downtime Migration Pipeline</span>
            {run && <span className="badge badge-info">Run #{run.id}</span>}
            {run && <StatusBadge status={run.status} />}
          </h3>
          <p className="card-subtitle">
            Source: <strong>{run ? run.sourceDbName : selectedSourceDb?.displayName}</strong>
            {run?.shadowEnvironmentName && (
              <>
                {' '}
                &rarr; Shadow: <strong>{run.shadowEnvironmentName}</strong>
              </>
            )}
          </p>
        </div>

        {run && (
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <span style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>Active Traffic Target:</span>
            <span className={`badge ${run.activeTrafficTarget === 'SHADOW' ? 'badge-success' : 'badge-purple'}`}>
              {run.activeTrafficTarget === 'SHADOW' ? 'NEW SHADOW DB (LIVE)' : 'OLD SOURCE DB'}
            </span>
          </div>
        )}
      </div>

      {/* Horizontal 9-Step Stepper */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(135px, 1fr))',
          gap: 8,
          marginBottom: 18
        }}
      >
        {STEPS.map((st) => {
          const Icon = st.icon;
          const completed = run && run.currentStep >= st.num;
          const active = viewStep === st.num;
          return (
            <button
              key={st.num}
              type="button"
              onClick={() => setViewStep(st.num)}
              style={{
                padding: '9px 10px',
                borderRadius: 8,
                border: `1px solid ${
                  active
                    ? 'rgba(99, 102, 241, 0.7)'
                    : completed
                      ? 'rgba(16, 185, 129, 0.4)'
                      : 'var(--border-subtle)'
                }`,
                background: active
                  ? 'rgba(59, 130, 246, 0.16)'
                  : completed
                    ? 'rgba(16, 185, 129, 0.08)'
                    : 'var(--bg-terminal)',
                color: active ? '#fff' : completed ? '#6ee7b7' : 'var(--text-secondary)',
                cursor: 'pointer',
                textAlign: 'left',
                display: 'flex',
                flexDirection: 'column',
                gap: 4
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', fontSize: 11 }}>
                <span style={{ fontWeight: 700 }}>STEP {st.num}</span>
                <Icon size={13} />
              </div>
              <div style={{ fontSize: 11.5, fontWeight: 600 }}>{st.title}</div>
            </button>
          );
        })}
      </div>

      {/* Step Panels */}
      {viewStep === 1 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="banner banner-info">
            <span>
              <strong>Step 1 — Analyze Existing Database:</strong> Inspect tables, columns, relationships, constraints, and define the target schema changes.
            </span>
            <button type="button" className="btn btn-primary btn-sm" onClick={handleStep1} disabled={busy}>
              <Search size={14} />
              <span>{busy ? 'Analyzing...' : run ? 'Re-Analyze Existing DB' : 'Start Pipeline & Analyze DB'}</span>
            </button>
          </div>

          <div className="form-group">
            <label className="form-label">Target New Schema SQL Changes (Applied to Shadow DB in Step 2)</label>
            <MonacoSqlEditor value={migrationSql} onChange={setMigrationSql} height="170px" />
          </div>

          {step1Data && (
            <div className="grid-2">
              <div style={{ background: 'var(--bg-terminal)', padding: 14, borderRadius: 10, border: '1px solid var(--border-subtle)' }}>
                <div style={{ fontWeight: 600, fontSize: 13, marginBottom: 8 }}>
                  Existing Tables &amp; Relationships ({step1Data.foreignKeys?.length || 0} FKs)
                </div>
                {(step1Data.tables || []).map((t) => (
                  <div key={t.tableName} style={{ marginBottom: 10 }}>
                    <div className="mono-code" style={{ color: '#93c5fd', fontWeight: 600 }}>
                      {t.tableName} ({t.rowCount} rows)
                    </div>
                    <div className="mono-code" style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>
                      {t.columns.map((c) => `${c.name}:${c.type}`).join(', ')}
                    </div>
                  </div>
                ))}
                {(step1Data.foreignKeys || []).map((fk, idx) => (
                  <div key={idx} className="mono-code" style={{ fontSize: 11.5, color: '#c4b5fd' }}>
                    FK: {fk.tableName}.{fk.columnName} &rarr; {fk.referencedTable}.{fk.referencedColumn}
                  </div>
                ))}
              </div>

              <div style={{ background: 'var(--bg-terminal)', padding: 14, borderRadius: 10, border: '1px solid var(--border-subtle)' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 8 }}>
                  <span style={{ fontWeight: 600, fontSize: 13 }}>JSqlParser Schema Change Plan</span>
                  <RiskBadge level={step1Data.proposedSqlAnalysis?.overallRiskLevel || 'SAFE'} />
                </div>
                <div style={{ fontSize: 12.5, color: 'var(--text-secondary)', marginBottom: 10 }}>
                  {step1Data.proposedSqlAnalysis?.summary}
                </div>
                {(step1Data.proposedSqlAnalysis?.statements || []).map((st) => (
                  <div key={st.index} className="mono-code" style={{ fontSize: 11.5, marginBottom: 5 }}>
                    #{st.index} [{st.statementType}] &rarr; {st.targetObject}
                  </div>
                ))}
                <div style={{ marginTop: 12 }}>
                  <button type="button" className="btn btn-primary btn-sm" onClick={() => setViewStep(2)}>
                    Proceed to Step 2: Create Shadow DB &rarr;
                  </button>
                </div>
              </div>
            </div>
          )}
        </div>
      )}

      {viewStep === 2 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="banner banner-info">
            <span>
              <strong>Step 2 — Create Shadow Database:</strong> Provision an isolated Shadow DB and apply the updated schema without altering the existing database.
            </span>
            <button type="button" className="btn btn-primary btn-sm" onClick={handleStep2} disabled={busy || !run}>
              <Database size={14} />
              <span>{busy ? 'Creating Shadow DB...' : 'Create Shadow DB & Apply Schema'}</span>
            </button>
          </div>
          {!run && (
            <div className="banner banner-warning">Run Step 1 first to initialize the migration pipeline.</div>
          )}
          {run?.shadowEnvironmentName && (
            <div className="banner banner-success">
              <span>
                Shadow Database <strong>{run.shadowEnvironmentName}</strong> created with updated schema (0 rows copied yet; Source DB untouched).
              </span>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setViewStep(3)}>
                Next: Step 3 Data Migration &rarr;
              </button>
            </div>
          )}
          {step2Data?.shadowEnvironment?.tables && (
            <div className="grid-2">
              {step2Data.shadowEnvironment.tables.map((t) => (
                <div key={t.tableName} style={{ background: 'var(--bg-terminal)', padding: 12, borderRadius: 8, border: '1px solid var(--border-subtle)' }}>
                  <strong className="mono-code" style={{ color: '#6ee7b7' }}>{t.tableName}</strong> ({t.rowCount} rows)
                  <div className="mono-code" style={{ fontSize: 11.5, color: 'var(--text-secondary)', marginTop: 4 }}>
                    {t.columns.map((c) => c.name).join(', ')}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {viewStep === 3 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="banner banner-info">
            <span>
              <strong>Step 3 — Data Migration (Batches):</strong> Copy records in FK-safe topological order using configurable batch transactions.
            </span>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <label style={{ fontSize: 12 }}>Batch Size:</label>
              <select className="select" style={{ width: 90 }} value={batchSize} onChange={(e) => setBatchSize(e.target.value)}>
                <option value={1}>1 row</option>
                <option value={2}>2 rows</option>
                <option value={3}>3 rows</option>
                <option value={5}>5 rows</option>
              </select>
              <button type="button" className="btn btn-primary btn-sm" onClick={handleStep3} disabled={busy || !run?.shadowEnvironmentId}>
                <Copy size={14} />
                <span>{busy ? 'Copying Batches...' : 'Run Batched Migration'}</span>
              </button>
            </div>
          </div>

          {step3Batches && step3Batches.length > 0 && (
            <>
              <div className="banner banner-success">
                <span>Copied <strong>{run.migratedRowsCount}</strong> total rows into Shadow DB maintaining foreign key integrity.</span>
                <button type="button" className="btn btn-secondary btn-sm" onClick={() => setViewStep(4)}>
                  Next: Step 4 CDC Sync &rarr;
                </button>
              </div>
              <div className="table-wrap">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Table (FK Order)</th>
                      <th>Batch #</th>
                      <th>Rows Copied</th>
                      <th>Status</th>
                      <th>Columns Copied</th>
                    </tr>
                  </thead>
                  <tbody>
                    {step3Batches.map((b, i) => (
                      <tr key={i}>
                        <td className="mono-code">{b.table}</td>
                        <td>#{b.batchNumber}</td>
                        <td>{b.rowsCopied}</td>
                        <td><StatusBadge status={b.status === 'COMMITTED' ? 'SUCCESS' : 'SKIPPED'} /></td>
                        <td className="mono-code" style={{ fontSize: 11.5 }}>{(b.columns || []).join(', ')}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </div>
      )}

      {viewStep === 4 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="banner banner-info">
            <span>
              <strong>Step 4 — Data Synchronization (CDC):</strong> Capture live INSERT, UPDATE, and DELETE changes on Source DB and sync to Shadow DB.
            </span>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <select className="select" style={{ width: 120 }} value={cdcOp} onChange={(e) => setCdcOp(e.target.value)}>
                <option value="AUTO">Mixed Ops</option>
                <option value="INSERT">INSERT</option>
                <option value="UPDATE">UPDATE</option>
                <option value="DELETE">DELETE</option>
              </select>
              <select className="select" style={{ width: 100 }} value={cdcCount} onChange={(e) => setCdcCount(e.target.value)}>
                <option value={1}>1 Event</option>
                <option value={3}>3 Events</option>
                <option value={5}>5 Events</option>
              </select>
              <button type="button" className="btn btn-primary btn-sm" onClick={handleStep4} disabled={busy || !run?.shadowEnvironmentId}>
                <RefreshCw size={14} />
                <span>{busy ? 'Syncing CDC...' : 'Synchronize CDC Changes'}</span>
              </button>
            </div>
          </div>

          {run && (run.cdcSyncedCount > 0 || run.cdcFailedCount > 0) && (
            <div className={`banner ${run.cdcFailedCount > 0 ? 'banner-warning' : 'banner-success'}`}>
              <span>
                Cumulative CDC Sync: <strong>{run.cdcSyncedCount}</strong> succeeded, <strong>{run.cdcFailedCount}</strong> failed.
              </span>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setViewStep(5)}>
                Next: Step 5 Data Validation &rarr;
              </button>
            </div>
          )}

          {step4Data?.events && (
            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Table</th>
                    <th>Op</th>
                    <th>Status</th>
                    <th>Generated SQL</th>
                  </tr>
                </thead>
                <tbody>
                  {step4Data.events.map((ev) => (
                    <tr key={ev.id}>
                      <td className="mono-code">{ev.tableName}</td>
                      <td><span className="badge badge-info">{ev.operation}</span></td>
                      <td><StatusBadge status={ev.replayStatus} /></td>
                      <td className="mono-code" style={{ fontSize: 11.5 }}>
                        {ev.generatedSql}
                        {ev.errorMessage && <div style={{ color: '#fca5a5' }}>{ev.errorMessage}</div>}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {viewStep === 5 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="banner banner-info">
            <span>
              <strong>Step 5 — Data Validation:</strong> Compare record counts, column types, constraints, and shared row values between Source and Shadow DBs.
            </span>
            <button type="button" className="btn btn-primary btn-sm" onClick={handleStep5} disabled={busy || !run?.shadowEnvironmentId}>
              <CheckCircle2 size={14} />
              <span>{busy ? 'Validating...' : 'Run Data Validation'}</span>
            </button>
          </div>

          {step5Data && (
            <>
              <div className={`banner ${step5Data.passed ? 'banner-success' : 'banner-danger'}`}>
                <span>
                  {step5Data.passed
                    ? 'Validation Passed: Record counts and all shared row values match 100%.'
                    : 'Inconsistencies detected between Source and Shadow DB!'}
                </span>
                <button type="button" className="btn btn-secondary btn-sm" onClick={() => setViewStep(6)}>
                  Next: Step 6 App Compatibility &rarr;
                </button>
              </div>
              <div className="table-wrap">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Table</th>
                      <th>Source Rows</th>
                      <th>Shadow Rows</th>
                      <th>Count Match</th>
                      <th>Row Parity</th>
                      <th>New Columns Added</th>
                      <th>Result</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(step5Data.tables || []).map((t) => (
                      <tr key={t.tableName}>
                        <td className="mono-code">{t.tableName}</td>
                        <td>{t.sourceRows}</td>
                        <td>{t.shadowRows}</td>
                        <td>{t.countMatch ? 'YES' : 'NO'}</td>
                        <td>{t.rowDataMatch ? '100% MATCH' : `${t.mismatchedRows} DIFF`}</td>
                        <td className="mono-code" style={{ fontSize: 11.5 }}>{(t.newColumnsAdded || []).join(', ') || '-'}</td>
                        <td><StatusBadge status={t.passed ? 'SUCCESS' : 'FAILED'} /></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </div>
      )}

      {viewStep === 6 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="banner banner-info">
            <span>
              <strong>Step 6 — Application Compatibility:</strong> Update app configuration profile and run live CRUD &amp; FK join probes on Shadow DB.
            </span>
            <button type="button" className="btn btn-primary btn-sm" onClick={handleStep6} disabled={busy || !run?.shadowEnvironmentId}>
              <Cpu size={14} />
              <span>{busy ? 'Testing App Queries...' : 'Verify App Compatibility'}</span>
            </button>
          </div>

          {step6Data && (
            <>
              <div style={{ background: 'var(--bg-terminal)', padding: 12, borderRadius: 8, border: '1px solid var(--border-subtle)' }}>
                <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginBottom: 6 }}>Application Configuration Update Preview:</div>
                <div className="mono-code" style={{ fontSize: 12 }}>
                  Previous: {step6Data.configUpdate?.previousDatasource} &rarr; Target: {step6Data.configUpdate?.targetShadowDatasource}
                </div>
              </div>
              <div className="table-wrap">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Check</th>
                      <th>Status</th>
                      <th>Latency</th>
                      <th>SQL / Details</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(step6Data.checks || []).map((c, idx) => (
                      <tr key={idx}>
                        <td className="mono-code">{c.checkName}</td>
                        <td><StatusBadge status={c.passed ? 'SUCCESS' : 'FAILED'} /></td>
                        <td>{c.latencyMs} ms</td>
                        <td className="mono-code" style={{ fontSize: 11.5 }}>{c.sql} — {c.details}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {step6Data.passed && (
                <div>
                  <button type="button" className="btn btn-primary btn-sm" onClick={() => setViewStep(7)}>
                    Next: Step 7 Database Cutover &rarr;
                  </button>
                </div>
              )}
            </>
          )}
        </div>
      )}

      {viewStep === 7 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="banner banner-info">
            <span>
              <strong>Step 7 — Database Cutover:</strong> Perform final sync verification and switch application traffic to the new Shadow Database.
            </span>
            <button type="button" className="btn btn-primary btn-sm" onClick={handleStep7} disabled={busy || !run?.shadowEnvironmentId}>
              <ArrowRightLeft size={14} />
              <span>{busy ? 'Switching Traffic...' : 'Cut Over Traffic to Shadow DB'}</span>
            </button>
          </div>

          {run?.activeTrafficTarget === 'SHADOW' && (
            <div className="banner banner-success">
              <span>
                Cutover succeeded at <strong>{new Date(run.cutoverAt).toLocaleTimeString()}</strong> (0 ms downtime). Old Source DB remains on hot standby.
              </span>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setViewStep(8)}>
                Next: Step 8 Monitoring &amp; Rollback &rarr;
              </button>
            </div>
          )}
          {step7Data && (
            <div style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>
              Downtime: <strong>{step7Data.downtimeMs} ms</strong> &bull; Legacy DB State: <strong>{step7Data.oldDatabaseStatus}</strong>
            </div>
          )}
        </div>
      )}

      {viewStep === 8 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="banner banner-info">
            <span>
              <strong>Step 8 — Monitoring &amp; Rollback:</strong> Monitor live Shadow DB performance/errors while keeping the old DB ready for instant rollback.
            </span>
            <button type="button" className="btn btn-secondary btn-sm" onClick={handleStep8Monitor} disabled={busy || !run}>
              <Play size={14} />
              <span>Refresh Health Check</span>
            </button>
          </div>

          <div className="grid-2">
            <div style={{ background: 'var(--bg-terminal)', padding: 14, borderRadius: 10, border: '1px solid var(--border-subtle)' }}>
              <div style={{ fontWeight: 600, marginBottom: 8 }}>Live Cutover Telemetry</div>
              <div style={{ fontSize: 13, color: 'var(--text-secondary)', display: 'flex', flexDirection: 'column', gap: 6 }}>
                <span>Active Target: <strong>{run?.activeTrafficTarget}</strong></span>
                <span>Shadow Connection: <strong>{step8Data ? (step8Data.shadowConnected ? 'CONNECTED' : 'CHECK') : 'Click Refresh Health Check'}</strong></span>
                <span>Query Latency: <strong>{step8Data?.latencyMs ?? '-'} ms</strong></span>
                <span>Recorded Errors: <strong>{step8Data?.errorCount ?? 0}</strong></span>
                <span>Legacy Standby: <strong>{run?.sourceDbName} (Intact &amp; Ready)</strong></span>
              </div>
              {run?.activeTrafficTarget === 'SHADOW' && (
                <div style={{ marginTop: 12 }}>
                  <button type="button" className="btn btn-success btn-sm" onClick={() => setViewStep(9)}>
                    Everything Healthy &rarr; Step 9 Cleanup
                  </button>
                </div>
              )}
            </div>

            <div style={{ background: 'rgba(239,68,68,0.06)', padding: 14, borderRadius: 10, border: '1px solid rgba(239,68,68,0.3)' }}>
              <div style={{ fontWeight: 600, color: '#fca5a5', marginBottom: 8, display: 'flex', alignItems: 'center', gap: 6 }}>
                <AlertTriangle size={15} /> Emergency Rollback Control
              </div>
              <input
                className="input"
                value={rollbackReason}
                onChange={(e) => setRollbackReason(e.target.value)}
                placeholder="Rollback reason..."
                style={{ marginBottom: 10 }}
              />
              <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                <button type="button" className="btn btn-danger btn-sm" onClick={handleRollback} disabled={busy || !run}>
                  <RotateCcw size={14} />
                  <span>Roll Back to Old Database</span>
                </button>
                {run?.activeTrafficTarget === 'SOURCE' && run?.rolledBackAt && (
                  <button type="button" className="btn btn-primary btn-sm" onClick={handleStep7} disabled={busy}>
                    <ArrowRightLeft size={14} />
                    <span>Re-Cutover to Shadow DB</span>
                  </button>
                )}
              </div>
              {run?.rolledBackAt && (
                <div style={{ fontSize: 12, color: '#fde68a', marginTop: 8 }}>
                  Rolled back at {new Date(run.rolledBackAt).toLocaleTimeString()}: {run.rollbackReason}
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {viewStep === 9 && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="banner banner-info">
            <span>
              <strong>Step 9 — Cleanup &amp; Final Report:</strong> Confirm successful migration, clean up obsolete structures, and generate the final report.
            </span>
            <button type="button" className="btn btn-primary btn-sm" onClick={handleStep9} disabled={busy || !run}>
              <FileCheck2 size={14} />
              <span>{busy ? 'Generating Report...' : 'Confirm Cleanup & Generate Report'}</span>
            </button>
          </div>

          {step9Data && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
              <div className="banner banner-success">
                <span>
                  <strong>{step9Data.outcome}</strong> — Completed at {new Date(step9Data.cleanedUpAt).toLocaleString()}
                </span>
                <button type="button" className="btn btn-secondary btn-sm" onClick={downloadReport}>
                  <Download size={14} />
                  <span>Download Final Report (.json)</span>
                </button>
              </div>
              <pre className="terminal-console" style={{ margin: 0, color: '#a7f3d0', whiteSpace: 'pre-wrap' }}>
                {JSON.stringify(step9Data, null, 2)}
              </pre>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
