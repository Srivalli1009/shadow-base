import React from 'react';
import { Menu, RefreshCw, Database, Radio, ArrowRightLeft } from 'lucide-react';
import { MENU_ITEMS } from './Sidebar';

export default function TopBar({ activePage, systemStatus, onRefresh, refreshing, onOpenMobileMenu }) {
  const currentMenu = MENU_ITEMS.find((m) => m.id === activePage);
  const activeEnv = systemStatus?.activeEnvironment;
  const shadowConnected = Boolean(activeEnv && activeEnv.connected && activeEnv.status === 'RUNNING');
  const mockMode = systemStatus?.mockMode ?? true;
  const routingTarget = systemStatus?.routingStatus?.activeTarget || 'ORIGINAL';
  const routingShadow = systemStatus?.routingStatus?.shadowEnvironmentName;

  return (
    <header className="topbar">
      <div className="topbar-left">
        <button
          type="button"
          className="mobile-menu-btn"
          onClick={onOpenMobileMenu}
          aria-label="Open menu"
        >
          <Menu size={18} />
        </button>
        <h1 className="topbar-title">{currentMenu?.label || 'ShadowBase'}</h1>
      </div>

      <div className="topbar-right">
        <div
          className={`status-pill ${routingTarget === 'SHADOWBASE' ? 'online' : 'mock'}`}
          title="Current application database routing target"
        >
          <ArrowRightLeft size={14} />
          <span>
            {routingTarget === 'SHADOWBASE'
              ? `Traffic: ShadowBase (${routingShadow || 'LIVE'})`
              : 'Traffic: Original DB'}
          </span>
        </div>

        <div
          className={`status-pill ${shadowConnected ? 'online' : 'offline'}`}
          title={activeEnv ? `${activeEnv.name} (${activeEnv.engineMode})` : 'No active shadow environment'}
        >
          <span className="pulse-dot" />
          <Database size={14} />
          <span>
            {shadowConnected
              ? `Shadow DB: ${activeEnv.name}`
              : 'Shadow DB: Not Running'}
          </span>
        </div>

        <div
          className={`status-pill ${mockMode ? 'mock' : 'kafka'}`}
          title={mockMode ? 'Kafka/Debezium offline or mock mode enabled' : 'Connected to live Kafka + Debezium stream'}
        >
          <Radio size={14} />
          <span>{mockMode ? 'CDC: MOCK MODE' : 'CDC: LIVE KAFKA'}</span>
        </div>

        <button
          type="button"
          className="btn btn-secondary btn-sm"
          onClick={onRefresh}
          disabled={refreshing}
        >
          <RefreshCw size={14} className={refreshing ? 'spin' : ''} />
          <span>Refresh</span>
        </button>
      </div>
    </header>
  );
}
