import React from 'react';

export default function StatCard({ label, value, meta, icon: Icon, tone = 'blue' }) {
  return (
    <div className="kpi-card">
      <div className="kpi-top">
        <span>{label}</span>
        {Icon && (
          <div className={`kpi-icon ${tone}`}>
            <Icon size={17} />
          </div>
        )}
      </div>
      <div className="kpi-value">{value}</div>
      {meta && <div className="kpi-meta">{meta}</div>}
    </div>
  );
}
