import React, { useCallback, useEffect, useState } from 'react';
import Sidebar from './components/Sidebar';
import TopBar from './components/TopBar';
import ToastBanner from './components/ToastBanner';
import StartPage from './pages/StartPage';
import DashboardPage from './pages/DashboardPage';
import EnvironmentsPage from './pages/EnvironmentsPage';
import ShadowCreationPage from './pages/ShadowCreationPage';
import SqlEditorPage from './pages/SqlEditorPage';
import TrafficReplayPage from './pages/TrafficReplayPage';
import ErrorMonitoringPage from './pages/ErrorMonitoringPage';
import SqlAnalysisPage from './pages/SqlAnalysisPage';
import MigrationHistoryPage from './pages/MigrationHistoryPage';
import SettingsPage from './pages/SettingsPage';
import { cdcApi, dashboardApi, workspaceApi, extractErrorMessage } from './services/api';

export default function App() {
  const [started, setStarted] = useState(false);
  const [activePage, setActivePage] = useState('dashboard');
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [stats, setStats] = useState(null);
  const [loadingStats, setLoadingStats] = useState(true);
  const [actionLoading, setActionLoading] = useState(false);
  const [editorInitialSql, setEditorInitialSql] = useState('');
  const [selectedSourceDbKey, setSelectedSourceDbKey] = useState('ecommerce_db');
  const [selectedShadowEnvId, setSelectedShadowEnvId] = useState(null);
  const [toasts, setToasts] = useState([]);

  const notify = useCallback((type, title, message) => {
    const id = Date.now() + Math.random();
    setToasts((prev) => [...prev.slice(-3), { id, type, title, message }]);
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 5200);
  }, []);

  const dismissToast = useCallback((id) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const refreshStats = useCallback(async (silent = false) => {
    if (!silent) setLoadingStats(true);
    try {
      const data = await dashboardApi.getStats();
      setStats(data);
    } catch (err) {
      if (!silent) {
        notify('error', 'Backend Unreachable', extractErrorMessage(err, 'Unable to reach ShadowBase API on port 8080.'));
      }
    } finally {
      if (!silent) setLoadingStats(false);
    }
  }, [notify]);

  useEffect(() => {
    refreshStats(false);
    const id = setInterval(() => refreshStats(true), 6000);
    return () => clearInterval(id);
  }, [refreshStats]);

  const handleQuickCreateShadow = async () => {
    setActionLoading(true);
    try {
      const env = await workspaceApi.createShadowBase({
        sourceDbKey: selectedSourceDbKey || 'ecommerce_db',
        copyData: true
      });
      setSelectedShadowEnvId(env.id);
      notify('success', 'ShadowBase Ready', `${env.name} created from ${env.sourceDbKey}.`);
      await refreshStats(true);
    } catch (err) {
      notify('error', 'Failed to create ShadowBase', extractErrorMessage(err));
    } finally {
      setActionLoading(false);
    }
  };

  const handleQuickReplayBurst = async () => {
    setActionLoading(true);
    try {
      const events = await cdcApi.generate({
        count: 5,
        tableName: 'AUTO',
        operation: 'AUTO',
        sourceDbKey: selectedSourceDbKey || 'ecommerce_db'
      });
      const failed = events.filter((e) => e.replayStatus === 'FAILED').length;
      if (failed > 0) {
        notify('warning', `Replayed 5 Events (${failed} Failed)`, 'Compatibility issues captured in Error Monitoring.');
      } else {
        notify('success', 'Replayed 5 CDC Events', 'All captured changes succeeded on ShadowBase.');
      }
      await refreshStats(true);
    } catch (err) {
      notify('error', 'Traffic Replay Error', extractErrorMessage(err));
    } finally {
      setActionLoading(false);
    }
  };

  const handleShiftToShadow = async (shadowEnvId, sourceKey) => {
    setActionLoading(true);
    try {
      const route = await workspaceApi.shiftToShadowBase({
        shadowEnvironmentId: shadowEnvId,
        sourceDbKey: sourceKey
      });
      notify('success', 'Shifted to ShadowBase', `Active traffic now routed to '${route.shadowEnvironmentName}'.`);
      await refreshStats(true);
    } catch (err) {
      notify('error', 'Cutover Failed', extractErrorMessage(err));
    } finally {
      setActionLoading(false);
    }
  };

  const handleRollbackToOriginal = async () => {
    setActionLoading(true);
    try {
      const route = await workspaceApi.rollbackToOriginal('Operator rolled back from Dashboard');
      notify('warning', 'Rolled Back to Original DB', `Traffic restored to '${route.sourceDbKey}'.`);
      await refreshStats(true);
    } catch (err) {
      notify('error', 'Rollback Failed', extractErrorMessage(err));
    } finally {
      setActionLoading(false);
    }
  };

  const handleClearActions = async () => {
    try {
      await dashboardApi.clearActions();
      await refreshStats(true);
      notify('success', 'Activity Log Cleared', 'Tracked action history cleared.');
    } catch (err) {
      notify('error', 'Clear Failed', extractErrorMessage(err));
    }
  };

  const handleOpenInEditor = (sql) => {
    setEditorInitialSql(sql);
    setActivePage('sql-editor');
  };

  const handleCreateShadowForDb = (dbKey) => {
    setSelectedSourceDbKey(dbKey);
    setActivePage('shadow-creation');
  };

  const handleOpenBranchInEditor = (dbKey, shadowEnvId = null) => {
    if (dbKey) setSelectedSourceDbKey(dbKey);
    if (shadowEnvId) setSelectedShadowEnvId(shadowEnvId);
    setActivePage('sql-editor');
  };

  if (!started) {
    return (
      <>
        <StartPage
          stats={stats}
          onStart={() => {
            setStarted(true);
            setActivePage('dashboard');
          }}
        />
        <ToastBanner toasts={toasts} onDismiss={dismissToast} />
      </>
    );
  }

  const renderPage = () => {
    switch (activePage) {
      case 'dashboard':
        return (
          <DashboardPage
            stats={stats}
            loading={loadingStats}
            onNavigate={setActivePage}
            onQuickCreateShadow={handleQuickCreateShadow}
            onQuickReplayBurst={handleQuickReplayBurst}
            onShiftToShadow={handleShiftToShadow}
            onRollbackToOriginal={handleRollbackToOriginal}
            onClearActions={handleClearActions}
            actionLoading={actionLoading}
          />
        );
      case 'environments':
        return (
          <EnvironmentsPage
            onNotify={notify}
            onEnvironmentsChanged={() => refreshStats(true)}
            onCreateShadowForDb={handleCreateShadowForDb}
            onOpenBranchInEditor={handleOpenBranchInEditor}
          />
        );
      case 'shadow-creation':
        return (
          <ShadowCreationPage
            selectedSourceDbKey={selectedSourceDbKey}
            onSelectSourceDbKey={setSelectedSourceDbKey}
            onNotify={notify}
            onDataChanged={() => refreshStats(true)}
            onOpenSqlBranch={handleOpenBranchInEditor}
          />
        );
      case 'sql-editor':
        return (
          <SqlEditorPage
            onNotify={notify}
            initialSql={editorInitialSql}
            selectedSourceDbKey={selectedSourceDbKey}
            onSelectSourceDbKey={setSelectedSourceDbKey}
            selectedShadowEnvId={selectedShadowEnvId}
            onDataChanged={() => refreshStats(true)}
          />
        );
      case 'traffic-replay':
        return (
          <TrafficReplayPage
            onNotify={notify}
            onDataChanged={() => refreshStats(true)}
          />
        );
      case 'error-monitoring':
        return (
          <ErrorMonitoringPage
            onNotify={notify}
            onDataChanged={() => refreshStats(true)}
          />
        );
      case 'sql-analysis':
        return (
          <SqlAnalysisPage
            onNotify={notify}
            onSendToEditor={handleOpenInEditor}
          />
        );
      case 'migration-history':
        return (
          <MigrationHistoryPage
            onNotify={notify}
            onLoadIntoEditor={handleOpenInEditor}
          />
        );
      case 'settings':
        return (
          <SettingsPage
            onNotify={notify}
            onDataChanged={() => refreshStats(true)}
          />
        );
      default:
        return null;
    }
  };

  return (
    <div className="app-shell">
      <Sidebar
        activePage={activePage}
        onNavigate={setActivePage}
        errorCount={stats?.totalErrorsLogged || 0}
        open={mobileMenuOpen}
        onClose={() => setMobileMenuOpen(false)}
      />

      <div className="main-area">
        <TopBar
          activePage={activePage}
          systemStatus={stats}
          onRefresh={() => refreshStats(false)}
          refreshing={loadingStats}
          onOpenMobileMenu={() => setMobileMenuOpen((prev) => !prev)}
        />

        <main className="page-content">{renderPage()}</main>
      </div>

      <ToastBanner toasts={toasts} onDismiss={dismissToast} />
    </div>
  );
}
