import React from 'react';
import {
  LayoutDashboard,
  Database,
  CopyPlus,
  FileCode2,
  Activity,
  AlertTriangle,
  ShieldCheck,
  History,
  Settings,
  Layers
} from 'lucide-react';

export const MENU_ITEMS = [
  { id: 'dashboard', label: 'Dashboard', icon: LayoutDashboard, section: 'Overview' },
  { id: 'environments', label: 'Database Environment', icon: Database, section: 'Infrastructure' },
  { id: 'shadow-creation', label: 'ShadowBase Creation', icon: CopyPlus, section: 'Infrastructure' },
  { id: 'sql-editor', label: 'SQL Editor', icon: FileCode2, section: 'Migrations' },
  { id: 'traffic-replay', label: 'Traffic Replay', icon: Activity, section: 'Streaming CDC' },
  { id: 'error-monitoring', label: 'Error Monitoring', icon: AlertTriangle, section: 'Observability' },
  { id: 'sql-analysis', label: 'SQL Analysis', icon: ShieldCheck, section: 'Migrations' },
  { id: 'migration-history', label: 'Migration History', icon: History, section: 'Observability' },
  { id: 'settings', label: 'Settings', icon: Settings, section: 'System' }
];

export default function Sidebar({ activePage, onNavigate, errorCount, open, onClose }) {
  return (
    <aside className={`sidebar ${open ? 'open' : ''}`}>
      <div className="sidebar-brand">
        <div className="brand-logo">
          <Layers size={20} />
        </div>
        <div>
          <div className="brand-title">ShadowBase</div>
          <div className="brand-subtitle">Zero-Downtime Migration</div>
        </div>
      </div>

      <nav className="sidebar-nav" aria-label="Main navigation">
        <div className="nav-section-label">Workspace</div>
        {MENU_ITEMS.map((item) => {
          const Icon = item.icon;
          const isActive = activePage === item.id;
          return (
            <button
              key={item.id}
              type="button"
              className={`nav-item ${isActive ? 'active' : ''}`}
              onClick={() => {
                onNavigate(item.id);
                if (onClose) onClose();
              }}
            >
              <Icon size={17} />
              <span>{item.label}</span>
              {item.id === 'error-monitoring' && errorCount > 0 && (
                <span className="nav-item-badge">{errorCount}</span>
              )}
            </button>
          );
        })}
      </nav>

      <div className="sidebar-footer">
        <div className="safety-pill">
          <ShieldCheck size={15} />
          <span>Production DB Isolated</span>
        </div>
      </div>
    </aside>
  );
}
