import React, { useEffect, useState } from 'react';
import { Save, Settings } from 'lucide-react';
import { settingsApi, extractErrorMessage } from '../services/api';

export default function SettingsPage({ onNotify, onDataChanged }) {
  const [settings, setSettings] = useState(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  const loadSettings = async () => {
    setLoading(true);
    try {
      const data = await settingsApi.get();
      setSettings(data);
    } catch (err) {
      onNotify('error', 'Failed to load settings', extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadSettings();
  }, []);

  const handleSave = async () => {
    setSaving(true);
    try {
      const updated = await settingsApi.update(settings);
      setSettings(updated);
      onNotify('success', 'Settings Saved', updated.activeModeSummary);
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Save Failed', extractErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  if (loading || !settings) {
    return <div className="card">Loading configuration...</div>;
  }

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      <div className="page-header">
        <div>
          <h2>Platform Settings &amp; Infrastructure Config</h2>
          <p>Configure Testcontainers, CDC streaming mode, JSqlParser safety gates, and environment endpoints.</p>
        </div>
        <button type="button" className="btn btn-primary" onClick={handleSave} disabled={saving}>
          <Save size={15} />
          <span>{saving ? 'Saving...' : 'Save Configuration'}</span>
        </button>
      </div>

      <div className="banner banner-info">
        <span>Active Mode: <strong>{settings.activeModeSummary}</strong></span>
      </div>

      <div className="grid-2">
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">
              <Settings size={17} color="#60a5fa" />
              <span>Execution &amp; CDC Controls</span>
            </h3>
          </div>

          <div className="switch-row">
            <div>
              <div style={{ fontWeight: 600, fontSize: 13.5 }}>Mock CDC Demonstration Mode</div>
              <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                Use local Mock Production DB + Debezium envelope generator when Kafka/Debezium is offline
              </div>
            </div>
            <button
              type="button"
              className={`toggle-btn ${settings.mockModeEnabled ? 'on' : ''}`}
              onClick={() => setSettings({ ...settings, mockModeEnabled: !settings.mockModeEnabled })}
            >
              <span className="toggle-knob" />
            </button>
          </div>

          <div className="switch-row">
            <div>
              <div style={{ fontWeight: 600, fontSize: 13.5 }}>Auto-Stream Production Traffic</div>
              <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                Continuously emit and replay mock Debezium CDC changes every 4 seconds
              </div>
            </div>
            <button
              type="button"
              className={`toggle-btn ${settings.autoStreamEnabled ? 'on' : ''}`}
              onClick={() => setSettings({ ...settings, autoStreamEnabled: !settings.autoStreamEnabled })}
            >
              <span className="toggle-knob" />
            </button>
          </div>

          <div className="switch-row">
            <div>
              <div style={{ fontWeight: 600, fontSize: 13.5 }}>Require Confirmation on High-Risk SQL</div>
              <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                Prompt confirmation modal before executing DROP TABLE, DROP COLUMN, or NOT NULL hazards
              </div>
            </div>
            <button
              type="button"
              className={`toggle-btn ${settings.blockHighRiskWithoutConfirmation ? 'on' : ''}`}
              onClick={() =>
                setSettings({
                  ...settings,
                  blockHighRiskWithoutConfirmation: !settings.blockHighRiskWithoutConfirmation
                })
              }
            >
              <span className="toggle-knob" />
            </button>
          </div>

          <div className="switch-row">
            <div>
              <div style={{ fontWeight: 600, fontSize: 13.5 }}>Prefer Docker Testcontainers</div>
              <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                Provision real PostgreSQL containers when Docker daemon is running (falls back cleanly otherwise)
              </div>
            </div>
            <button
              type="button"
              className={`toggle-btn ${settings.testcontainersEnabled ? 'on' : ''}`}
              onClick={() => setSettings({ ...settings, testcontainersEnabled: !settings.testcontainersEnabled })}
            >
              <span className="toggle-knob" />
            </button>
          </div>
        </div>

        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Container &amp; Streaming Endpoints</h3>
          </div>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div className="form-group">
              <label className="form-label">Testcontainers PostgreSQL Docker Image</label>
              <input
                className="input mono"
                value={settings.postgresImage || ''}
                onChange={(e) => setSettings({ ...settings, postgresImage: e.target.value })}
              />
            </div>

            <div className="form-group">
              <label className="form-label">Kafka Bootstrap Servers (from env)</label>
              <input className="input mono" value={settings.kafkaBootstrapServers || ''} readOnly />
            </div>

            <div className="form-group">
              <label className="form-label">Debezium Connect URL (from env)</label>
              <input className="input mono" value={settings.debeziumConnectUrl || ''} readOnly />
            </div>

            <div className="form-group">
              <label className="form-label">Configured Mock Production DB URL (from env)</label>
              <input className="input mono" value={settings.mockProdJdbcUrl || ''} readOnly />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
