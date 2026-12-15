import React from 'react';
import { AlertTriangle, ShieldAlert, X } from 'lucide-react';
import { RiskBadge } from './Badges';

export default function ConfirmRiskModal({ open, analysis, onCancel, onConfirm, executing }) {
  if (!open || !analysis) return null;

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true">
      <div className="modal-card">
        <div className="card-header" style={{ marginBottom: 12 }}>
          <h3 className="card-title" style={{ color: '#fca5a5' }}>
            <ShieldAlert size={20} />
            <span>Destructive / High-Risk Migration Detected</span>
          </h3>
          <button type="button" className="btn btn-secondary btn-sm" onClick={onCancel}>
            <X size={15} />
          </button>
        </div>

        <p style={{ fontSize: 13.5, color: 'var(--text-secondary)', marginTop: 0 }}>
          JSqlParser static analysis flagged potential zero-downtime compatibility risks in this script.
          It will execute <strong>only against your isolated Shadow Database</strong>—never production.
        </p>

        <div style={{ display: 'flex', alignItems: 'center', gap: 10, marginBottom: 14 }}>
          <span style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>Overall Risk:</span>
          <RiskBadge level={analysis.overallRiskLevel} />
          <span className="badge badge-neutral">Risk Score: {analysis.riskScore}/100</span>
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: 10, marginBottom: 18 }}>
          {(analysis.warnings || []).map((w, idx) => (
            <div key={idx} className="console-entry" style={{ marginBottom: 0 }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 6 }}>
                <AlertTriangle size={14} color="#fca5a5" />
                <strong style={{ fontSize: 12.5 }}>{w.ruleCode}</strong>
                <RiskBadge level={w.riskLevel} />
                <span className="mono-code" style={{ marginLeft: 'auto' }}>{w.targetObject}</span>
              </div>
              <div style={{ fontSize: 12.5, color: '#fecaca', marginBottom: 4 }}>{w.message}</div>
              <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                Tip: {w.recommendation}
              </div>
            </div>
          ))}
        </div>

        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10 }}>
          <button type="button" className="btn btn-secondary" onClick={onCancel} disabled={executing}>
            Cancel &amp; Revise SQL
          </button>
          <button type="button" className="btn btn-danger" onClick={onConfirm} disabled={executing}>
            {executing ? 'Executing...' : 'Confirm & Execute on Shadow DB'}
          </button>
        </div>
      </div>
    </div>
  );
}
