import axios from 'axios';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api';

const api = axios.create({
  baseURL: API_BASE_URL,
  timeout: 45000,
  headers: {
    'Content-Type': 'application/json'
  }
});

export function extractErrorMessage(err, fallback = 'An unexpected error occurred') {
  if (!err) return fallback;
  if (err.response?.data?.message) return err.response.data.message;
  if (err.response?.data?.error) return err.response.data.error;
  if (err.message) return err.message;
  return fallback;
}

export const dashboardApi = {
  getStats: () => api.get('/dashboard/stats').then((res) => res.data),
  getActions: () => api.get('/dashboard/actions').then((res) => res.data),
  clearActions: () => api.delete('/dashboard/actions').then((res) => res.data)
};

export const environmentApi = {
  list: () => api.get('/environments').then((res) => res.data),
  get: (id) => api.get(`/environments/${id}`).then((res) => res.data),
  create: (payload) => api.post('/environments', payload || {}).then((res) => res.data),
  start: (id) => api.post(`/environments/${id}/start`).then((res) => res.data),
  stop: (id) => api.post(`/environments/${id}/stop`).then((res) => res.data),
  activate: (id) => api.post(`/environments/${id}/activate`).then((res) => res.data),
  destroy: (id) => api.delete(`/environments/${id}`).then((res) => res.data),
  capabilities: () => api.get('/environments/capabilities').then((res) => res.data)
};

export const sqlApi = {
  analyze: (sqlContent) => api.post('/sql/analyze', { sqlContent }).then((res) => res.data)
};

export const migrationApi = {
  execute: (payload) => api.post('/migrations/execute', payload).then((res) => res.data),
  history: (environmentId) =>
    api
      .get('/migrations/history', { params: environmentId ? { environmentId } : {} })
      .then((res) => res.data)
};

export const scriptApi = {
  list: () => api.get('/scripts').then((res) => res.data),
  get: (id) => api.get(`/scripts/${id}`).then((res) => res.data),
  create: (payload) => api.post('/scripts', payload).then((res) => res.data),
  update: (id, payload) => api.put(`/scripts/${id}`, payload).then((res) => res.data),
  remove: (id) => api.delete(`/scripts/${id}`).then((res) => res.data),
  exportSql: async (id, fallbackName = 'migration.sql') => {
    const response = await api.get(`/scripts/${id}/export`, { responseType: 'blob' });
    const disposition = response.headers['content-disposition'];
    let filename = fallbackName;
    if (disposition) {
      const match = /filename="?([^"]+)"?/i.exec(disposition);
      if (match && match[1]) filename = match[1];
    }
    const url = window.URL.createObjectURL(new Blob([response.data], { type: 'application/sql' }));
    const link = document.createElement('a');
    link.href = url;
    link.setAttribute('download', filename);
    document.body.appendChild(link);
    link.click();
    link.remove();
    window.URL.revokeObjectURL(url);
  }
};

export const cdcApi = {
  status: () => api.get('/cdc/status').then((res) => res.data),
  events: () => api.get('/cdc/events').then((res) => res.data),
  generate: (payload) => api.post('/cdc/generate', payload || {}).then((res) => res.data),
  replayPayload: (payload) => api.post('/cdc/replay', payload).then((res) => res.data),
  replayExisting: (id, environmentId) =>
    api
      .post(`/cdc/events/${id}/replay`, null, {
        params: environmentId ? { environmentId } : {}
      })
      .then((res) => res.data),
  toggleAutoStream: (enabled) => api.post('/cdc/auto-stream', { enabled }).then((res) => res.data),
  registerDebezium: () => api.post('/cdc/debezium/register').then((res) => res.data),
  startKafka: () => api.post('/cdc/kafka/start').then((res) => res.data),
  stopKafka: () => api.post('/cdc/kafka/stop').then((res) => res.data),
  clearEvents: () => api.delete('/cdc/events').then((res) => res.data)
};

export const errorApi = {
  list: (params = {}) => api.get('/errors', { params }).then((res) => res.data),
  summary: () => api.get('/errors/summary').then((res) => res.data),
  clear: () => api.delete('/errors').then((res) => res.data)
};

export const settingsApi = {
  get: () => api.get('/settings').then((res) => res.data),
  update: (payload) => api.put('/settings', payload).then((res) => res.data)
};

export const sourceDbApi = {
  list: () => api.get('/source-databases').then((res) => res.data),
  allDetails: () => api.get('/source-databases/details').then((res) => res.data),
  detail: (key) => api.get(`/source-databases/${key}`).then((res) => res.data)
};

export const workspaceApi = {
  createShadowBase: (payload) => api.post('/workspace/shadowbase', payload).then((res) => res.data),
  listBranches: (sourceDbKey) =>
    api
      .get('/workspace/branches', { params: sourceDbKey ? { sourceDbKey } : {} })
      .then((res) => res.data),
  createBranch: (payload) => api.post('/workspace/branches', payload).then((res) => res.data),
  sampleQueries: () => api.get('/workspace/sample-queries').then((res) => res.data),
  routingStatus: () => api.get('/workspace/routing').then((res) => res.data),
  shiftToShadowBase: (payload) => api.post('/workspace/shift', payload || {}).then((res) => res.data),
  rollbackToOriginal: (reason) => api.post('/workspace/rollback', { reason }).then((res) => res.data)
};

export const pipelineApi = {
  listRuns: () => api.get('/pipeline/runs').then((res) => res.data),
  getRun: (runId) => api.get(`/pipeline/runs/${runId}`).then((res) => res.data),
  step1Analyze: (payload) => api.post('/pipeline/step1-analyze', payload).then((res) => res.data),
  step2CreateShadow: (runId, payload) =>
    api.post(`/pipeline/runs/${runId}/step2-create-shadow`, payload || {}).then((res) => res.data),
  step3MigrateData: (runId, batchSize) =>
    api.post(`/pipeline/runs/${runId}/step3-migrate-data`, { batchSize }).then((res) => res.data),
  step4SyncCdc: (runId, payload) =>
    api.post(`/pipeline/runs/${runId}/step4-sync-cdc`, payload || {}).then((res) => res.data),
  step5Validate: (runId) =>
    api.post(`/pipeline/runs/${runId}/step5-validate`).then((res) => res.data),
  step6Compatibility: (runId) =>
    api.post(`/pipeline/runs/${runId}/step6-compatibility`).then((res) => res.data),
  step7Cutover: (runId) =>
    api.post(`/pipeline/runs/${runId}/step7-cutover`).then((res) => res.data),
  step8Monitor: (runId) =>
    api.post(`/pipeline/runs/${runId}/step8-monitor`).then((res) => res.data),
  step8Rollback: (runId, reason) =>
    api.post(`/pipeline/runs/${runId}/step8-rollback`, { reason }).then((res) => res.data),
  step9Cleanup: (runId) =>
    api.post(`/pipeline/runs/${runId}/step9-cleanup`).then((res) => res.data)
};

export default api;
