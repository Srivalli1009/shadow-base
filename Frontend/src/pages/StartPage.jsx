import React from 'react';
import { Layers, ArrowRight, Database, GitBranch, Activity, ShieldCheck } from 'lucide-react';

export default function StartPage({ onStart, stats }) {
  return (
    <div
      style={{
        minHeight: '100vh',
        display: 'flex',
        flexDirection: 'column',
        alignItems: 'center',
        justifyContent: 'center',
        padding: '32px 20px',
        background:
          'radial-gradient(circle at 20% 20%, rgba(59, 130, 246, 0.16), transparent 40%), radial-gradient(circle at 80% 18%, rgba(139, 92, 246, 0.16), transparent 40%), var(--bg-canvas)'
      }}
    >
      <div
        className="card"
        style={{
          maxWidth: 920,
          width: '100%',
          padding: '38px 34px',
          borderColor: 'var(--border-accent)',
          background: 'linear-gradient(180deg, rgba(16, 23, 38, 0.96), rgba(11, 16, 29, 0.98))'
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: 14, marginBottom: 18 }}>
          <div className="brand-logo" style={{ width: 52, height: 52, borderRadius: 14 }}>
            <Layers size={28} />
          </div>
          <div>
            <span className="badge badge-purple" style={{ marginBottom: 6 }}>
              Zero-Downtime Schema Migration Platform
            </span>
            <h1 style={{ margin: 0, fontSize: 32, letterSpacing: '-0.03em' }}>ShadowBase</h1>
          </div>
        </div>

        <p style={{ fontSize: 15.5, color: 'var(--text-secondary)', lineHeight: 1.65, maxWidth: 740, margin: '0 0 26px' }}>
          Safely test database schema migrations without risking production. Inspect 5 pre-loaded databases,
          spin up isolated ShadowBase environments &amp; SQL branches, replay live CDC streams via Java Kafka
          consumers, detect risky SQL operations with JSqlParser, and shift traffic cleanly with zero downtime.
        </p>

        <div className="grid-3" style={{ marginBottom: 28 }}>
          <div style={{ background: 'var(--bg-terminal)', padding: 16, borderRadius: 12, border: '1px solid var(--border-subtle)' }}>
            <Database size={20} color="#60a5fa" style={{ marginBottom: 8 }} />
            <div style={{ fontWeight: 600, marginBottom: 4 }}>5 Open Source Databases</div>
            <div style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>
              Inspect schemas, columns, relationships, and sample rows across E-Commerce, Banking, Healthcare, Inventory, and HR databases.
            </div>
          </div>

          <div style={{ background: 'var(--bg-terminal)', padding: 16, borderRadius: 12, border: '1px solid var(--border-subtle)' }}>
            <GitBranch size={20} color="#c084fc" style={{ marginBottom: 8 }} />
            <div style={{ fontWeight: 600, marginBottom: 4 }}>ShadowBases &amp; SQL Branches</div>
            <div style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>
              Clone isolated ShadowBases, branch schemas in Monaco Editor, run safe or risky sample queries, and detect hazards via JSqlParser.
            </div>
          </div>

          <div style={{ background: 'var(--bg-terminal)', padding: 16, borderRadius: 12, border: '1px solid var(--border-subtle)' }}>
            <Activity size={20} color="#34d399" style={{ marginBottom: 8 }} />
            <div style={{ fontWeight: 600, marginBottom: 4 }}>Kafka CDC Replay &amp; Cutover</div>
            <div style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>
              Java Kafka consumer replays captured changes onto ShadowBases, monitors SQL compatibility errors, and shifts traffic cleanly.
            </div>
          </div>
        </div>

        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            flexWrap: 'wrap',
            gap: 14,
            paddingTop: 18,
            borderTop: '1px solid var(--border-subtle)'
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: 10, fontSize: 13, color: 'var(--text-secondary)' }}>
            <ShieldCheck size={17} color="#34d399" />
            <span>
              Backend Status:{' '}
              <strong style={{ color: stats ? '#6ee7b7' : '#fcd34d' }}>
                {stats ? 'Connected & Ready (5 Source DBs Loaded)' : 'Connecting to Spring Boot API...'}
              </strong>
            </span>
          </div>

          <button
            type="button"
            className="btn btn-primary"
            style={{ padding: '12px 26px', fontSize: 15, borderRadius: 10 }}
            onClick={onStart}
          >
            <span>Start ShadowBase</span>
            <ArrowRight size={18} />
          </button>
        </div>
      </div>
    </div>
  );
}
