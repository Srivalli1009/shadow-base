import React, { useState } from 'react';
import { ShieldCheck, AlertTriangle, ArrowRight, Sparkles } from 'lucide-react';
import MonacoSqlEditor from '../components/MonacoSqlEditor';
import { RiskBadge } from '../components/Badges';
import { sqlApi, extractErrorMessage } from '../services/api';

const PRESETS = [
  {
    label: 'Drop Column (High Risk)',
    sql: 'ALTER TABLE orders DROP COLUMN shipping_address;'
  },
  {
    label: 'Drop Table (Critical)',
    sql: 'DROP TABLE payments;'
  },
  {
    label: 'NOT NULL Without Default',
    sql: 'ALTER TABLE payments ADD COLUMN currency_code VARCHAR(3) NOT NULL;'
  },
  {
    label: 'Unbounded DELETE',
    sql: 'DELETE FROM audit_logs;'
  },
  {
    label: 'Safe Additive Migration',
    sql: 'ALTER TABLE customers ADD COLUMN loyalty_points INT DEFAULT 0;\nCREATE INDEX idx_customers_tier ON customers (tier);'
  }
];

export default function SqlAnalysisPage({ onNotify, onSendToEditor }) {
  const [sqlContent, setSqlContent] = useState(PRESETS[0].sql);
  const [analysis, setAnalysis] = useState(null);
  const [analyzing, setAnalyzing] = useState(false);

  const handleAnalyze = async (customSql) => {
    const target = typeof customSql === 'string' ? customSql : sqlContent;
    setAnalyzing(true);
    try {
      const res = await sqlApi.analyze(target);
      setAnalysis(res);
      onNotify(
        res.warnings?.length ? 'warning' : 'success',
        `JSqlParser Risk: ${res.overallRiskLevel}`,
        res.summary
      );
    } catch (err) {
      onNotify('error', 'Analysis Failed', extractErrorMessage(err));
    } finally {
      setAnalyzing(false);
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      <div className="page-header">
        <div>
          <h2>JSqlParser Static SQL Analysis</h2>
          <p>
            Parse DDL &amp; DML scripts via AST inspection to detect DROP COLUMN, DROP TABLE, and zero-downtime hazards before execution.
          </p>
        </div>
        <div className="header-actions">
          <button type="button" className="btn btn-secondary" onClick={() => onSendToEditor(sqlContent)}>
            <span>Open in SQL Editor</span>
            <ArrowRight size={15} />
          </button>
          <button type="button" className="btn btn-primary" onClick={() => handleAnalyze()} disabled={analyzing}>
            <ShieldCheck size={15} />
            <span>{analyzing ? 'Analyzing AST...' : 'Analyze SQL Script'}</span>
          </button>
        </div>
      </div>

      {/* Quick Presets */}
      <div className="card">
        <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
          <span style={{ fontSize: 12.5, fontWeight: 600, color: 'var(--text-secondary)', display: 'inline-flex', alignItems: 'center', gap: 5 }}>
            <Sparkles size={14} /> Presets:
          </span>
          {PRESETS.map((p) => (
            <button
              key={p.label}
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => {
                setSqlContent(p.sql);
                handleAnalyze(p.sql);
              }}
            >
              {p.label}
            </button>
          ))}
        </div>
        <div style={{ marginTop: 14 }}>
          <MonacoSqlEditor value={sqlContent} onChange={setSqlContent} height="220px" />
        </div>
      </div>

      {analysis && (
        <>
          <div className="kpi-grid">
            <div className="kpi-card">
              <div className="kpi-top"><span>Syntax Validity</span></div>
              <div className="kpi-value" style={{ fontSize: 22, color: analysis.valid ? '#6ee7b7' : '#fca5a5' }}>
                {analysis.valid ? 'VALID SQL' : 'SYNTAX ERROR'}
              </div>
              <div className="kpi-meta">{analysis.syntaxError || `${analysis.statementCount} AST statement(s) parsed`}</div>
            </div>
            <div className="kpi-card">
              <div className="kpi-top"><span>Overall Risk Level</span></div>
              <div style={{ marginTop: 4 }}><RiskBadge level={analysis.overallRiskLevel} /></div>
              <div className="kpi-meta">{analysis.summary}</div>
            </div>
            <div className="kpi-card">
              <div className="kpi-top"><span>Risk Score</span></div>
              <div className="kpi-value">{analysis.riskScore} / 100</div>
              <div className="kpi-meta">{analysis.warnings?.length || 0} warning(s) detected</div>
            </div>
          </div>

          {/* Warnings */}
          <div className="card">
            <div className="card-header">
              <h3 className="card-title">
                <AlertTriangle size={17} color="#fbbf24" />
                <span>Detected Risk Warnings ({analysis.warnings?.length || 0})</span>
              </h3>
            </div>
            {!analysis.warnings || analysis.warnings.length === 0 ? (
              <div className="banner banner-success">
                No destructive or backwards-incompatible operations detected by JSqlParser.
              </div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                {analysis.warnings.map((w, idx) => (
                  <div key={idx} className="console-entry" style={{ marginBottom: 0 }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 6 }}>
                      <span className="badge badge-neutral">Stmt #{w.statementIndex}</span>
                      <strong>{w.ruleCode}</strong>
                      <RiskBadge level={w.riskLevel} />
                      <span className="mono-code" style={{ marginLeft: 'auto' }}>{w.targetObject}</span>
                    </div>
                    <div style={{ fontSize: 13, marginBottom: 4 }}>{w.message}</div>
                    <div style={{ fontSize: 12.5, color: '#93c5fd' }}>Recommendation: {w.recommendation}</div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Parsed Statement Table */}
          {analysis.statements?.length > 0 && (
            <div className="card">
              <div className="card-header">
                <h3 className="card-title">Parsed Statement Breakdown</h3>
              </div>
              <div className="table-wrap">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>#</th>
                      <th>Statement Type</th>
                      <th>Target</th>
                      <th>Risk</th>
                      <th>SQL Preview</th>
                    </tr>
                  </thead>
                  <tbody>
                    {analysis.statements.map((st) => (
                      <tr key={st.index}>
                        <td>{st.index}</td>
                        <td><span className="badge badge-info">{st.statementType}</span></td>
                        <td className="mono-code">{st.targetObject}</td>
                        <td><RiskBadge level={st.riskLevel} /></td>
                        <td className="mono-code" style={{ fontSize: 12 }}>{st.previewSql}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
}
