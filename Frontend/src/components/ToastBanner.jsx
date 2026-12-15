import React from 'react';
import { CheckCircle2, AlertCircle, AlertTriangle, X } from 'lucide-react';

export default function ToastBanner({ toasts, onDismiss }) {
  if (!toasts || toasts.length === 0) return null;

  return (
    <div className="toast-container">
      {toasts.map((t) => (
        <div key={t.id} className={`toast ${t.type || 'success'}`}>
          {t.type === 'error' && <AlertCircle size={17} color="#f87171" style={{ flexShrink: 0, marginTop: 2 }} />}
          {t.type === 'warning' && <AlertTriangle size={17} color="#fbbf24" style={{ flexShrink: 0, marginTop: 2 }} />}
          {(!t.type || t.type === 'success') && (
            <CheckCircle2 size={17} color="#34d399" style={{ flexShrink: 0, marginTop: 2 }} />
          )}
          <div style={{ flex: 1 }}>
            {t.title && <div style={{ fontWeight: 600, marginBottom: 2 }}>{t.title}</div>}
            <div style={{ color: 'var(--text-secondary)', fontSize: 12.5 }}>{t.message}</div>
          </div>
          <button
            type="button"
            onClick={() => onDismiss(t.id)}
            style={{
              background: 'none',
              border: 'none',
              color: 'var(--text-muted)',
              cursor: 'pointer',
              padding: 2
            }}
          >
            <X size={14} />
          </button>
        </div>
      ))}
    </div>
  );
}
