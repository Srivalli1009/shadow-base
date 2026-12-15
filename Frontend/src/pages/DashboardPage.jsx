import React from 'react';
import {
  Activity,
  CheckCircle2,
  XCircle,
  Percent,
  Database,
  Play,
  ArrowRight,
  AlertTriangle,
  ArrowRightLeft,
  RotateCcw,
  ClipboardList,
  Trash2
} from 'lucide-react';
import {
  ResponsiveContainer,
  AreaChart,
  Area,
  BarChart,
  Bar,
  PieChart,
  Pie,
  Cell,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Legend
} from 'recharts';
import StatCard from '../components/StatCard';
import { RiskBadge, StatusBadge } from '../components/Badges';

const PIE_COLORS = ['#3b82f6', '#8b5cf6', '#10b981', '#f59e0b', '#ef4444'];

export default function DashboardPage({
  stats,
  loading,
  onNavigate,
  onQuickCreateShadow,
  onQuickReplayBurst,
  onShiftToShadow,
  onRollbackToOriginal,
  onClearActions,
  actionLoading
}) {
  const activeEnv = stats?.activeEnvironment;
  const shadowRunning = Boolean(activeEnv && activeEnv.status === 'RUNNING' && activeEnv.connected);
  const routing = stats?.routingStatus || { activeTarget: 'ORIGINAL', sourceDbKey: 'ecommerce_db' };
  const isShifted = routing.activeTarget === 'SHADOWBASE';

  const timelineData = (stats?.replayTimeline || []).length
    ? stats.replayTimeline
    : [{ label: 'Now', success: 0, failed: 0 }];

  const tableChartData = Object.entries(stats?.operationsByTable || {}).map(([name, count]) => ({
    name,
    count
  }));

  const opPieData = Object.entries(stats?.operationsByType || {}).map(([name, value]) => ({
    name,
    value
  }));

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
      <div className="page-header">
        <div>
          <h2>Migration Testing Control Center</h2>
          <p>
            Monitor shadow database health, Java Kafka CDC traffic replay, tracked actions, SQL error rates, and traffic cutover.
          </p>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => onNavigate('environments')}
          >
            <Database size={15} />
            <span>Open 5 Databases</span>
          </button>
          {!shadowRunning && (
            <button
              type="button"
              className="btn btn-primary"
              onClick={onQuickCreateShadow}
              disabled={actionLoading}
            >
              <Database size={15} />
              <span>{actionLoading ? 'Provisioning...' : 'Quick Create Shadow DB'}</span>
            </button>
          )}
          {shadowRunning && (
            <button
              type="button"
              className="btn btn-primary"
              onClick={onQuickReplayBurst}
              disabled={actionLoading}
            >
              <Play size={15} />
              <span>{actionLoading ? 'Replaying...' : 'Replay 5 CDC Events'}</span>
            </button>
          )}
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => onNavigate('sql-editor')}
          >
            <span>Open SQL Editor</span>
            <ArrowRight size={15} />
          </button>
        </div>
      </div>

      {/* Live Database Cutover & Routing Strip */}
      <div className={`banner ${isShifted ? 'banner-success' : 'banner-purple'}`}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
          <ArrowRightLeft size={17} />
          <span>
            {isShifted
              ? `Traffic Shifted to ShadowBase: '${routing.shadowEnvironmentName}' (Original '${routing.sourceDbKey}' kept on standby).`
              : `Traffic currently served by Original Database ('${routing.sourceDbKey}'). Create/validate a ShadowBase and shift when ready.`}
          </span>
        </div>
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          {!isShifted && shadowRunning && (
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={() => onShiftToShadow(activeEnv.id, activeEnv.sourceDbKey || routing.sourceDbKey)}
              disabled={actionLoading}
            >
              <ArrowRightLeft size={13} />
              <span>Shift Original &rarr; ShadowBase</span>
            </button>
          )}
          {isShifted && (
            <button
              type="button"
              className="btn btn-danger btn-sm"
              onClick={onRollbackToOriginal}
              disabled={actionLoading}
            >
              <RotateCcw size={13} />
              <span>Roll Back to Original DB</span>
            </button>
          )}
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => onNavigate('shadow-creation')}
          >
            ShadowBase Creation
          </button>
        </div>
      </div>

      {/* KPI Cards */}
      <div className="kpi-grid">
        <StatCard
          label="Total Queries Replayed"
          value={loading ? '...' : stats?.totalQueriesReplayed ?? 0}
          meta={`CDC Mode: ${stats?.cdcMode || 'MOCK_MODE'}`}
          icon={Activity}
          tone="blue"
        />
        <StatCard
          label="Successful Operations"
          value={loading ? '...' : stats?.successfulOperations ?? 0}
          meta={`${stats?.successfulMigrations ?? 0} migrations applied cleanly`}
          icon={CheckCircle2}
          tone="green"
        />
        <StatCard
          label="Failed Operations"
          value={loading ? '...' : stats?.failedOperations ?? 0}
          meta={`${stats?.totalErrorsLogged ?? 0} total exceptions logged`}
          icon={XCircle}
          tone="red"
        />
        <StatCard
          label="SQL Error Rate"
          value={loading ? '...' : `${(stats?.sqlErrorRate ?? 0).toFixed(1)}%`}
          meta={`${stats?.highRiskWarningsCount ?? 0} high/critical migration warnings`}
          icon={Percent}
          tone="amber"
        />
        <StatCard
          label="Shadow Database Status"
          value={shadowRunning ? 'ONLINE' : 'OFFLINE'}
          meta={
            activeEnv
              ? `${activeEnv.name} (${activeEnv.engineMode === 'TESTCONTAINERS_DOCKER' ? 'Docker' : 'Embedded PG'})`
              : 'No active shadow container'
          }
          icon={Database}
          tone="purple"
        />
      </div>

      {/* Tracked Actions Activity Log */}
      <div className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">
              <ClipboardList size={17} color="#60a5fa" />
              <span>Tracked Platform Actions ({(stats?.recentActions || []).length})</span>
            </h3>
            <p className="card-subtitle">
              Real-time audit log of ShadowBase creation, branch operations, SQL validations, Kafka CDC replays, and traffic cutovers
            </p>
          </div>
          {(stats?.recentActions || []).length > 0 && (
            <button type="button" className="btn btn-secondary btn-sm" onClick={onClearActions}>
              <Trash2 size={13} />
              <span>Clear Activity</span>
            </button>
          )}
        </div>

        {(stats?.recentActions || []).length === 0 ? (
          <div style={{ padding: '20px 0', textAlign: 'center', color: 'var(--text-muted)', fontSize: 13 }}>
            Actions will appear here automatically as you create ShadowBases, branch databases, run SQL queries, replay CDC events, or shift traffic.
          </div>
        ) : (
          <div className="table-wrap" style={{ maxHeight: 280, overflowY: 'auto' }}>
            <table className="data-table">
              <thead>
                <tr>
                  <th>Time</th>
                  <th>Action</th>
                  <th>Module</th>
                  <th>Target</th>
                  <th>Status</th>
                  <th>Details</th>
                </tr>
              </thead>
              <tbody>
                {stats.recentActions.map((act) => (
                  <tr key={act.id}>
                    <td style={{ fontSize: 12, color: 'var(--text-secondary)', whiteSpace: 'nowrap' }}>
                      {new Date(act.occurredAt).toLocaleTimeString()}
                    </td>
                    <td className="mono-code" style={{ fontWeight: 600, fontSize: 11.5 }}>{act.actionType}</td>
                    <td><span className="badge badge-neutral">{act.module}</span></td>
                    <td className="mono-code" style={{ fontSize: 12, color: '#93c5fd' }}>{act.target}</td>
                    <td><StatusBadge status={act.status} /></td>
                    <td style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>{act.description}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Interactive Charts Row */}
      <div className="grid-2">
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Traffic Replay Timeline</h3>
              <p className="card-subtitle">Successful vs failed CDC replay executions by minute</p>
            </div>
          </div>
          <div style={{ width: '100%', height: 250 }}>
            <ResponsiveContainer>
              <AreaChart data={timelineData}>
                <defs>
                  <linearGradient id="gradOk" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#10b981" stopOpacity={0.45} />
                    <stop offset="95%" stopColor="#10b981" stopOpacity={0.02} />
                  </linearGradient>
                  <linearGradient id="gradFail" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#ef4444" stopOpacity={0.5} />
                    <stop offset="95%" stopColor="#ef4444" stopOpacity={0.02} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="rgba(148,163,184,0.12)" />
                <XAxis dataKey="label" stroke="#64748b" fontSize={12} />
                <YAxis stroke="#64748b" fontSize={12} allowDecimals={false} />
                <Tooltip
                  contentStyle={{
                    background: '#0b101d',
                    border: '1px solid rgba(99,102,241,0.4)',
                    borderRadius: 8,
                    color: '#f1f5f9'
                  }}
                />
                <Legend />
                <Area type="monotone" dataKey="success" name="Success" stroke="#10b981" fill="url(#gradOk)" strokeWidth={2} />
                <Area type="monotone" dataKey="failed" name="Failed" stroke="#ef4444" fill="url(#gradFail)" strokeWidth={2} />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </div>

        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Replayed CDC Events by Table</h3>
              <p className="card-subtitle">Distribution across production tables</p>
            </div>
          </div>
          <div style={{ width: '100%', height: 250 }}>
            {tableChartData.length === 0 ? (
              <div style={{ height: '100%', display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--text-muted)', fontSize: 13 }}>
                No CDC events replayed yet. Create a ShadowBase and trigger Traffic Replay.
              </div>
            ) : (
              <ResponsiveContainer>
                <BarChart data={tableChartData}>
                  <CartesianGrid strokeDasharray="3 3" stroke="rgba(148,163,184,0.12)" />
                  <XAxis dataKey="name" stroke="#64748b" fontSize={12} />
                  <YAxis stroke="#64748b" fontSize={12} allowDecimals={false} />
                  <Tooltip
                    contentStyle={{
                      background: '#0b101d',
                      border: '1px solid rgba(99,102,241,0.4)',
                      borderRadius: 8,
                      color: '#f1f5f9'
                    }}
                  />
                  <Bar dataKey="count" name="Events" fill="#6366f1" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>
      </div>

      {/* Bottom Breakdown Row */}
      <div className="grid-2">
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">CDC Operation Breakdown</h3>
              <p className="card-subtitle">INSERT, UPDATE, and DELETE change events</p>
            </div>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNavigate('traffic-replay')}>
              View Stream
            </button>
          </div>
          {opPieData.length === 0 ? (
            <div style={{ padding: '40px 0', textAlign: 'center', color: 'var(--text-muted)', fontSize: 13 }}>
              No operations recorded yet.
            </div>
          ) : (
            <div style={{ width: '100%', height: 220 }}>
              <ResponsiveContainer>
                <PieChart>
                  <Pie data={opPieData} dataKey="value" nameKey="name" innerRadius={50} outerRadius={80} paddingAngle={4}>
                    {opPieData.map((entry, index) => (
                      <Cell key={entry.name} fill={PIE_COLORS[index % PIE_COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip
                    contentStyle={{
                      background: '#0b101d',
                      border: '1px solid rgba(99,102,241,0.4)',
                      borderRadius: 8,
                      color: '#f1f5f9'
                    }}
                  />
                  <Legend />
                </PieChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>

        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">
                <AlertTriangle size={16} color="#f87171" />
                <span>Recent SQL Compatibility Errors</span>
              </h3>
              <p className="card-subtitle">Latest failures caught before touching production</p>
            </div>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNavigate('error-monitoring')}>
              Open Console
            </button>
          </div>
          {(stats?.recentErrors || []).length === 0 ? (
            <div style={{ padding: '40px 0', textAlign: 'center', color: 'var(--text-muted)', fontSize: 13 }}>
              Zero SQL compatibility errors recorded. Test a breaking sample query in SQL Editor!
            </div>
          ) : (
            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Category</th>
                    <th>Table</th>
                    <th>Message</th>
                  </tr>
                </thead>
                <tbody>
                  {stats.recentErrors.slice(0, 5).map((err) => (
                    <tr key={err.id}>
                      <td><span className="badge badge-danger">{err.category}</span></td>
                      <td className="mono-code">{err.tableName || '-'}</td>
                      <td style={{ fontSize: 12, color: '#fecaca', maxWidth: 280 }}>{err.errorMessage}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>

      {/* Recent Migrations */}
      <div className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">Recent Shadow Migrations</h3>
            <p className="card-subtitle">Latest schema scripts validated and tested against temporary environments</p>
          </div>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNavigate('migration-history')}>
            Full History
          </button>
        </div>
        {(stats?.recentMigrations || []).length === 0 ? (
          <div style={{ padding: '20px 0', textAlign: 'center', color: 'var(--text-muted)', fontSize: 13 }}>
            No migrations executed yet. Open SQL Editor to branch a database and run queries.
          </div>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Script</th>
                  <th>Target Shadow DB</th>
                  <th>Risk</th>
                  <th>Status</th>
                  <th>Duration</th>
                  <th>Executed At</th>
                </tr>
              </thead>
              <tbody>
                {stats.recentMigrations.map((m) => (
                  <tr key={m.id}>
                    <td className="mono-code">{m.scriptName}</td>
                    <td>{m.environmentName}</td>
                    <td><RiskBadge level={m.riskLevel} /></td>
                    <td><StatusBadge status={m.status} /></td>
                    <td>{m.executionTimeMs} ms</td>
                    <td style={{ color: 'var(--text-secondary)', fontSize: 12 }}>
                      {new Date(m.executedAt).toLocaleString()}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
