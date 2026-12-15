import React, { useEffect, useState } from 'react';
import {
  Play,
  Radio,
  Pause,
  Trash2,
  RotateCcw,
  Code,
  PlugZap
} from 'lucide-react';
import { cdcApi, environmentApi, sourceDbApi, extractErrorMessage } from '../services/api';
import { StatusBadge } from '../components/Badges';

const SAMPLE_CUSTOM_DEBEZIUM = `{
  "payload": {
    "before": null,
    "after": {
      "id": 9001,
      "customer_id": 1,
      "status": "CONFIRMED",
      "total_amount": 349.50,
      "shipping_address": "500 Howard St, San Francisco, CA",
      "notes": "Custom Debezium CDC event replay"
    },
    "source": {
      "connector": "postgresql",
      "db": "mock_production",
      "schema": "public",
      "table": "orders"
    },
    "op": "c"
  }
}`;

export default function TrafficReplayPage({ onNotify, onDataChanged }) {
  const [status, setStatus] = useState(null);
  const [events, setEvents] = useState([]);
  const [sourceDbs, setSourceDbs] = useState([]);
  const [environments, setEnvironments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [generating, setGenerating] = useState(false);
  const [selectedEvent, setSelectedEvent] = useState(null);

  const [sourceDbKey, setSourceDbKey] = useState('ecommerce_db');
  const [targetEnvId, setTargetEnvId] = useState('');
  const [count, setCount] = useState(5);
  const [tableName, setTableName] = useState('AUTO');
  const [operation, setOperation] = useState('AUTO');

  const [customModalOpen, setCustomModalOpen] = useState(false);
  const [customJson, setCustomJson] = useState(SAMPLE_CUSTOM_DEBEZIUM);

  const loadCdcData = async (silent = false) => {
    if (!silent) setLoading(true);
    try {
      const [s, ev, dbs, envs] = await Promise.all([
        cdcApi.status(),
        cdcApi.events(),
        sourceDbApi.list(),
        environmentApi.list()
      ]);
      setStatus(s);
      setEvents(ev);
      setSourceDbs(dbs);
      const running = envs.filter((e) => e.status === 'RUNNING');
      setEnvironments(running);
      if (!targetEnvId && running.length > 0) {
        const active = running.find((e) => e.activeTarget) || running[0];
        setTargetEnvId(String(active.id));
      }
    } catch (err) {
      if (!silent) onNotify('error', 'Failed to load CDC stream', extractErrorMessage(err));
    } finally {
      if (!silent) setLoading(false);
    }
  };

  useEffect(() => {
    loadCdcData(false);
  }, []);

  useEffect(() => {
    if (!status?.autoTrafficRunning) return undefined;
    const id = setInterval(() => {
      loadCdcData(true);
      onDataChanged && onDataChanged();
    }, 2500);
    return () => clearInterval(id);
  }, [status?.autoTrafficRunning]);

  const handleGenerate = async () => {
    setGenerating(true);
    try {
      const generated = await cdcApi.generate({
        count: Number(count),
        tableName,
        operation,
        sourceDbKey: sourceDbKey === 'MOCK_PROD' ? null : sourceDbKey,
        targetEnvironmentId: targetEnvId ? Number(targetEnvId) : null
      });
      const failedCount = generated.filter((e) => e.replayStatus === 'FAILED').length;
      if (failedCount > 0) {
        onNotify(
          'warning',
          `Java Consumer Replayed ${generated.length} Event(s) — ${failedCount} Failed`,
          'SQL compatibility errors detected on ShadowBase! Check Error Monitoring console.'
        );
      } else {
        onNotify(
          'success',
          `Java Consumer Replayed ${generated.length} CDC Event(s)`,
          'Captured changes replayed cleanly against the Shadow Database.'
        );
      }
      await loadCdcData(true);
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Traffic Replay Failed', extractErrorMessage(err));
    } finally {
      setGenerating(false);
    }
  };

  const handleToggleAutoStream = async () => {
    try {
      const next = !status?.autoTrafficRunning;
      const updated = await cdcApi.toggleAutoStream(next);
      setStatus(updated);
      onNotify(
        'success',
        next ? 'Auto-Stream Started' : 'Auto-Stream Paused',
        next ? 'Mock production DB will emit Debezium CDC events every 4s.' : 'Continuous streaming paused.'
      );
    } catch (err) {
      onNotify('error', 'Failed to toggle stream', extractErrorMessage(err));
    }
  };

  const handleReplayExisting = async (eventId) => {
    try {
      const res = await cdcApi.replayExisting(eventId, targetEnvId ? Number(targetEnvId) : null);
      onNotify(
        res.replayStatus === 'SUCCESS' ? 'success' : 'warning',
        `Re-replayed Event (${res.replayStatus})`,
        res.errorMessage || res.generatedSql
      );
      await loadCdcData(true);
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Replay Failed', extractErrorMessage(err));
    }
  };

  const handleReplayCustom = async () => {
    try {
      const res = await cdcApi.replayPayload({
        rawPayloadJson: customJson,
        environmentId: targetEnvId ? Number(targetEnvId) : null
      });
      setCustomModalOpen(false);
      onNotify(
        res.replayStatus === 'SUCCESS' ? 'success' : 'warning',
        `Custom CDC Payload: ${res.replayStatus}`,
        res.errorMessage || res.generatedSql
      );
      await loadCdcData(true);
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Invalid Payload', extractErrorMessage(err));
    }
  };

  const handleRegisterDebezium = async () => {
    try {
      const updated = await cdcApi.registerDebezium();
      setStatus(updated);
      onNotify('success', 'Debezium Connector Registered', 'PostgreSQL CDC connector registered & Java Kafka consumer started.');
    } catch (err) {
      onNotify('warning', 'Debezium Offline (Using Mock Mode)', extractErrorMessage(err));
    }
  };

  const handleClear = async () => {
    try {
      await cdcApi.clearEvents();
      setEvents([]);
      setSelectedEvent(null);
      onNotify('success', 'Event Log Cleared', 'All captured CDC history cleared.');
      onDataChanged && onDataChanged();
    } catch (err) {
      onNotify('error', 'Clear Failed', extractErrorMessage(err));
    }
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      <div className="page-header">
        <div>
          <h2>Traffic Replay — Java Kafka Consumer &amp; Debezium CDC</h2>
          <p>
            Java Kafka consumer (`CdcTrafficConsumer`) reads captured Debezium CDC events and replays them safely in your Shadow Database.
          </p>
        </div>
        <div className="header-actions">
          <button type="button" className="btn btn-secondary" onClick={() => setCustomModalOpen(true)}>
            <Code size={15} />
            <span>Test Custom CDC JSON</span>
          </button>
          <button
            type="button"
            className={`btn ${status?.autoTrafficRunning ? 'btn-warning' : 'btn-success'}`}
            onClick={handleToggleAutoStream}
          >
            {status?.autoTrafficRunning ? <Pause size={15} /> : <Radio size={15} />}
            <span>{status?.autoTrafficRunning ? 'Pause Auto-Stream' : 'Start Live Auto-Stream'}</span>
          </button>
        </div>
      </div>

      {/* Pipeline Status Strip */}
      <div className="card">
        <div className="card-header">
          <h3 className="card-title">
            <Radio size={17} color="#a855f7" />
            <span>Java Kafka Consumer &amp; Debezium CDC Status</span>
          </h3>
          <StatusBadge status={status?.cdcMode || 'MOCK_MODE'} />
        </div>

        <div className="grid-3">
          <div style={{ background: 'var(--bg-terminal)', padding: 12, borderRadius: 8, border: '1px solid var(--border-subtle)' }}>
            <div style={{ fontSize: 11.5, color: 'var(--text-muted)' }}>Java Kafka Consumer (`CdcTrafficConsumer`)</div>
            <div style={{ fontWeight: 600, marginTop: 4 }}>
              {status?.kafkaReachable ? 'Live Kafka Broker Connected' : 'Offline — Using Mock CDC Consumer Mode'}
            </div>
            <div className="mono-code" style={{ fontSize: 11, color: 'var(--text-secondary)', marginTop: 4 }}>
              Group: shadowbase-replay-consumer &bull; Listener: {status?.kafkaConsumerRunning ? 'RUNNING' : 'STANDBY'}
            </div>
          </div>

          <div style={{ background: 'var(--bg-terminal)', padding: 12, borderRadius: 8, border: '1px solid var(--border-subtle)' }}>
            <div style={{ fontSize: 11.5, color: 'var(--text-muted)' }}>Mock Production Database</div>
            <div style={{ fontWeight: 600, marginTop: 4 }}>{status?.mockProdMode || 'EMBEDDED_MOCK_PROD'}</div>
            <div className="mono-code" style={{ fontSize: 11, color: 'var(--text-secondary)', marginTop: 4, wordBreak: 'break-all' }}>
              {status?.mockProdJdbcUrl}
            </div>
          </div>

          <div style={{ background: 'var(--bg-terminal)', padding: 12, borderRadius: 8, border: '1px solid var(--border-subtle)' }}>
            <div style={{ fontSize: 11.5, color: 'var(--text-muted)' }}>Debezium Connect</div>
            <div style={{ fontWeight: 600, marginTop: 4 }}>{status?.connectorStatus || 'OFFLINE'}</div>
            <div style={{ marginTop: 8, display: 'flex', gap: 8 }}>
              <button type="button" className="btn btn-secondary btn-sm" onClick={handleRegisterDebezium}>
                <PlugZap size={13} />
                <span>Register Connector</span>
              </button>
            </div>
          </div>
        </div>
      </div>

      {/* Traffic Generator Controls */}
      <div className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">Capture &amp; Replay Production Changes into Shadow Database</h3>
            <p className="card-subtitle">
              Captures Debezium CDC changes from the selected Source Database and replays them into your ShadowBase
            </p>
          </div>
        </div>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(170px, 1fr))', gap: 12, alignItems: 'end' }}>
          <div className="form-group">
            <label className="form-label">Source Database</label>
            <select className="select" value={sourceDbKey} onChange={(e) => setSourceDbKey(e.target.value)}>
              {sourceDbs.map((db) => (
                <option key={db.key} value={db.key}>{db.displayName} ({db.key})</option>
              ))}
              <option value="MOCK_PROD">Default Mock Prod DB</option>
            </select>
          </div>

          <div className="form-group">
            <label className="form-label">Target Shadow Database</label>
            <select className="select" value={targetEnvId} onChange={(e) => setTargetEnvId(e.target.value)}>
              {environments.length === 0 && <option value="">No running Shadow DB</option>}
              {environments.map((env) => (
                <option key={env.id} value={env.id}>
                  {env.name} {env.sourceDbKey ? `(${env.sourceDbKey})` : ''}
                </option>
              ))}
            </select>
          </div>

          <div className="form-group">
            <label className="form-label">CDC Operation</label>
            <select className="select" value={operation} onChange={(e) => setOperation(e.target.value)}>
              <option value="AUTO">Mixed (INSERT / UPDATE / DELETE)</option>
              <option value="INSERT">INSERT (op: c)</option>
              <option value="UPDATE">UPDATE (op: u)</option>
              <option value="DELETE">DELETE (op: d)</option>
            </select>
          </div>

          <div className="form-group">
            <label className="form-label">Batch Size</label>
            <select className="select" value={count} onChange={(e) => setCount(e.target.value)}>
              <option value={1}>1 Event</option>
              <option value={5}>5 Events</option>
              <option value={10}>10 Events</option>
              <option value={25}>25 Events</option>
            </select>
          </div>

          <button type="button" className="btn btn-primary" onClick={handleGenerate} disabled={generating}>
            <Play size={15} />
            <span>{generating ? 'Replaying...' : 'Capture & Replay Traffic'}</span>
          </button>

          <button type="button" className="btn btn-danger" onClick={handleClear}>
            <Trash2 size={15} />
            <span>Clear Log</span>
          </button>
        </div>
      </div>

      {/* Captured & Replayed Events Table */}
      <div className="card">
        <div className="card-header">
          <h3 className="card-title">Captured CDC Event Stream ({events.length})</h3>
          <span style={{ fontSize: 12, color: 'var(--text-secondary)' }}>Click any row to inspect raw Debezium JSON payload</span>
        </div>
        {loading ? (
          <div style={{ padding: 24, textAlign: 'center', color: 'var(--text-secondary)' }}>Loading CDC stream...</div>
        ) : events.length === 0 ? (
          <div style={{ padding: 32, textAlign: 'center', color: 'var(--text-muted)', fontSize: 13 }}>
            No CDC events captured yet. Click <strong>Capture &amp; Replay Traffic</strong> to test your Shadow Database.
          </div>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Time</th>
                  <th>Table</th>
                  <th>Op</th>
                  <th>Consumer Mode</th>
                  <th>Target Shadow DB</th>
                  <th>Replay Status</th>
                  <th>Generated SQL</th>
                  <th>Latency</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {events.map((ev) => (
                  <tr
                    key={ev.id}
                    onClick={() => setSelectedEvent(ev)}
                    style={{
                      cursor: 'pointer',
                      background: selectedEvent?.id === ev.id ? 'rgba(59,130,246,0.1)' : undefined
                    }}
                  >
                    <td style={{ fontSize: 12, color: 'var(--text-secondary)', whiteSpace: 'nowrap' }}>
                      {new Date(ev.capturedAt).toLocaleTimeString()}
                    </td>
                    <td className="mono-code">{ev.tableName}</td>
                    <td><span className="badge badge-info">{ev.operation}</span></td>
                    <td><StatusBadge status={ev.sourceMode} /></td>
                    <td className="mono-code" style={{ fontSize: 11.5 }}>{ev.targetEnvironmentName || '-'}</td>
                    <td><StatusBadge status={ev.replayStatus} /></td>
                    <td className="mono-code" style={{ maxWidth: 320, fontSize: 11.5 }}>
                      <div>{ev.generatedSql}</div>
                      {ev.errorMessage && (
                        <div style={{ color: '#fca5a5', marginTop: 4 }}>{ev.errorMessage}</div>
                      )}
                    </td>
                    <td style={{ whiteSpace: 'nowrap', fontSize: 12 }}>{ev.executionTimeMs} ms</td>
                    <td>
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={(e) => {
                          e.stopPropagation();
                          handleReplayExisting(ev.id);
                        }}
                      >
                        <RotateCcw size={13} />
                        <span>Replay</span>
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {selectedEvent && (
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">Debezium CDC Envelope Inspector — Topic: {selectedEvent.topic}</h3>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => setSelectedEvent(null)}>
              Close
            </button>
          </div>
          <pre className="terminal-console" style={{ margin: 0, color: '#a5f3fc', whiteSpace: 'pre-wrap' }}>
            {(() => {
              try {
                return JSON.stringify(JSON.parse(selectedEvent.rawPayloadJson), null, 2);
              } catch {
                return selectedEvent.rawPayloadJson;
              }
            })()}
          </pre>
        </div>
      )}

      {customModalOpen && (
        <div className="modal-backdrop">
          <div className="modal-card">
            <div className="card-header">
              <h3 className="card-title">Replay Custom Debezium CDC Payload</h3>
            </div>
            <p style={{ fontSize: 13, color: 'var(--text-secondary)', marginTop: 0 }}>
              Submit a Debezium CDC event JSON envelope directly to the Java Replay Engine.
            </p>
            <textarea
              className="textarea mono"
              rows={14}
              value={customJson}
              onChange={(e) => setCustomJson(e.target.value)}
            />
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10, marginTop: 14 }}>
              <button type="button" className="btn btn-secondary" onClick={() => setCustomModalOpen(false)}>
                Cancel
              </button>
              <button type="button" className="btn btn-primary" onClick={handleReplayCustom}>
                Replay Against Shadow DB
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
