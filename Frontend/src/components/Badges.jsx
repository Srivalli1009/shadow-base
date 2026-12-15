import React from 'react';

export function RiskBadge({ level }) {
  const normalized = (level || 'SAFE').toUpperCase();
  const classMap = {
    SAFE: 'badge-success',
    LOW: 'badge-info',
    MEDIUM: 'badge-warning',
    HIGH: 'badge-danger',
    CRITICAL: 'badge-danger'
  };
  return <span className={`badge ${classMap[normalized] || 'badge-neutral'}`}>{normalized}</span>;
}

export function StatusBadge({ status }) {
  const normalized = (status || 'UNKNOWN').toUpperCase();
  const classMap = {
    RUNNING: 'badge-success',
    SUCCESS: 'badge-success',
    CONNECTED: 'badge-success',
    STOPPED: 'badge-warning',
    PENDING: 'badge-warning',
    SKIPPED: 'badge-warning',
    CREATING: 'badge-info',
    FAILED: 'badge-danger',
    ERROR: 'badge-danger',
    BLOCKED: 'badge-danger',
    DESTROYED: 'badge-neutral',
    MOCK_MODE: 'badge-purple',
    LIVE_KAFKA: 'badge-info',
    LIVE_KAFKA_DEBEZIUM: 'badge-info'
  };
  return <span className={`badge ${classMap[normalized] || 'badge-neutral'}`}>{normalized}</span>;
}
