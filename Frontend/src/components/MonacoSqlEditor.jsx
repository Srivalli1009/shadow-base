import React from 'react';
import Editor, { loader } from '@monaco-editor/react';
import * as monaco from 'monaco-editor';
import editorWorker from 'monaco-editor/esm/vs/editor/editor.worker?worker';

// Self-host Monaco editor workers cleanly via Vite without requiring CDN network access
if (typeof self !== 'undefined' && !self.MonacoEnvironment) {
  self.MonacoEnvironment = {
    getWorker() {
      return new editorWorker();
    }
  };
}

loader.config({ monaco });

export default function MonacoSqlEditor({
  value,
  onChange,
  height = '340px',
  language = 'sql',
  readOnly = false
}) {
  return (
    <div className="monaco-frame">
      <Editor
        height={height}
        language={language}
        theme="vs-dark"
        value={value}
        onChange={(val) => onChange && onChange(val ?? '')}
        options={{
          readOnly,
          minimap: { enabled: false },
          fontSize: 13.5,
          fontFamily: "'JetBrains Mono', ui-monospace, SFMono-Regular, monospace",
          lineNumbers: 'on',
          scrollBeyondLastLine: false,
          automaticLayout: true,
          tabSize: 2,
          wordWrap: 'on',
          padding: { top: 12, bottom: 12 }
        }}
      />
    </div>
  );
}
