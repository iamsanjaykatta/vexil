import React, { useState, useEffect, useRef } from 'react';

const API_BASE = 'http://localhost:8080/api/v1';

export default function App() {
  const [token, setToken] = useState(localStorage.getItem('vexil_token') || '');
  const [user, setUser] = useState(JSON.parse(localStorage.getItem('vexil_user') || 'null'));
  const [activeTab, setActiveTab] = useState('flags'); // 'flags', 'audit', 'logs'
  const [flags, setFlags] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);
  const [auditPage, setAuditPage] = useState(0);
  const [auditTotalPages, setAuditTotalPages] = useState(0);
  const [sseLogs, setSseLogs] = useState([]);
  const [sdkCount, setSdkCount] = useState(0);
  
  // Login credentials
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [loginError, setLoginError] = useState('');
  const [bootstrapMsg, setBootstrapMsg] = useState('');

  // Flag Modal States
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingFlag, setEditingFlag] = useState(null);
  const [flagForm, setFlagForm] = useState({
    key: '',
    name: '',
    description: '',
    enabled: false,
    defaultOnValue: 'true',
    defaultOffValue: 'false',
    rules: []
  });
  const [formError, setFormError] = useState('');

  useEffect(() => {
    if (token) {
      fetchFlags();
      fetchAuditLogs(0);
      fetchSdkConnections();
      startSseConnection();
    }
  }, [token]);

  const saveAuth = (newToken, newUser) => {
    setToken(newToken);
    setUser(newUser);
    localStorage.setItem('vexil_token', newToken);
    localStorage.setItem('vexil_user', JSON.stringify(newUser));
  };

  const logout = () => {
    setToken('');
    setUser(null);
    localStorage.removeItem('vexil_token');
    localStorage.removeItem('vexil_user');
  };

  const handleLogin = async (e) => {
    e.preventDefault();
    setLoginError('');
    try {
      const res = await fetch(`${API_BASE}/auth/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password })
      });
      if (!res.ok) {
        const err = await res.json();
        throw new Error(err.message || 'Login failed');
      }
      const data = await res.json();
      saveAuth(data.token, { username: data.username, role: data.role });
    } catch (err) {
      setLoginError(err.message);
    }
  };

  const handleBootstrap = async () => {
    setBootstrapMsg('');
    try {
      const res = await fetch(`${API_BASE}/auth/bootstrap`, { method: 'POST' });
      const data = await res.json();
      setBootstrapMsg(data.message || 'System bootstrapped successfully! Use admin/admin123 to log in.');
    } catch (err) {
      setLoginError('Failed to bootstrap DB. Ensure database is running.');
    }
  };

  const fetchFlags = async () => {
    try {
      const res = await fetch(`${API_BASE}/flags`, {
        headers: { 'Authorization': `Bearer ${token}` }
      });
      if (res.ok) {
        const data = await res.json();
        setFlags(data);
      }
    } catch (e) {
      console.error(e);
    }
  };

  const fetchAuditLogs = async (page) => {
    try {
      const res = await fetch(`${API_BASE}/audit-logs?page=${page}&size=10`, {
        headers: { 'Authorization': `Bearer ${token}` }
      });
      if (res.ok) {
        const data = await res.json();
        setAuditLogs(data.content);
        setAuditTotalPages(data.totalPages);
        setAuditPage(page);
      }
    } catch (e) {
      console.error(e);
    }
  };

  const fetchSdkConnections = async () => {
    try {
      const res = await fetch(`${API_BASE}/sdk/connections/count`, {
        headers: { 'Authorization': `Bearer ${token}` }
      });
      if (res.ok) {
        const data = await res.json();
        setSdkCount(data.connections);
      }
    } catch (e) {
      console.error(e);
    }
  };

  const startSseConnection = () => {
    // Standard event source fallback using developer key in URL
    const sdkKey = 'sdk_key_default_development_secret_123456';
    const eventSource = new EventSource(`${API_BASE}/sdk/stream?apiKey=${sdkKey}`);
    
    eventSource.addEventListener('connected', (e) => {
      addSseLog('SYSTEM', e.data);
    });

    const handleUpdate = (type, data) => {
      addSseLog(type, JSON.stringify(data));
      fetchFlags();
      fetchAuditLogs(0);
      fetchSdkConnections();
    };

    eventSource.addEventListener('flag_created', (e) => handleUpdate('CREATE', JSON.parse(e.data)));
    eventSource.addEventListener('flag_updated', (e) => handleUpdate('UPDATE', JSON.parse(e.data)));
    eventSource.addEventListener('flag_toggled', (e) => handleUpdate('TOGGLE', JSON.parse(e.data)));
    eventSource.addEventListener('flag_deleted', (e) => handleUpdate('DELETE', JSON.parse(e.data)));

    eventSource.onerror = () => {
      addSseLog('SYSTEM', 'SSE connection interrupted. Reconnecting...');
    };

    return () => eventSource.close();
  };

  const addSseLog = (type, message) => {
    const timestamp = new Date().toLocaleTimeString();
    setSseLogs(prev => [{ timestamp, type, message }, ...prev].slice(0, 50));
  };

  const handleToggle = async (flag) => {
    try {
      const res = await fetch(`${API_BASE}/flags/${flag.id}/toggle`, {
        method: 'PATCH',
        headers: {
          'Content-Type': 'application/json',
          'Authorization': `Bearer ${token}`
        },
        body: JSON.stringify({ enabled: !flag.enabled })
      });
      if (res.ok) {
        fetchFlags();
      }
    } catch (e) {
      console.error(e);
    }
  };

  const openCreateModal = () => {
    setEditingFlag(null);
    setFlagForm({
      key: '',
      name: '',
      description: '',
      enabled: false,
      defaultOnValue: 'true',
      defaultOffValue: 'false',
      rules: []
    });
    setFormError('');
    setIsModalOpen(true);
  };

  const openEditModal = (flag) => {
    setEditingFlag(flag);
    setFlagForm({
      key: flag.key,
      name: flag.name,
      description: flag.description || '',
      enabled: flag.enabled,
      defaultOnValue: flag.defaultOnValue,
      defaultOffValue: flag.defaultOffValue,
      rules: flag.rules ? flag.rules.map(r => ({ ...r })) : []
    });
    setFormError('');
    setIsModalOpen(true);
  };

  const handleSaveFlag = async (e) => {
    e.preventDefault();
    setFormError('');

    const url = editingFlag ? `${API_BASE}/flags/${editingFlag.id}` : `${API_BASE}/flags`;
    const method = editingFlag ? 'PUT' : 'POST';

    try {
      const res = await fetch(url, {
        method: method,
        headers: {
          'Content-Type': 'application/json',
          'Authorization': `Bearer ${token}`
        },
        body: JSON.stringify(flagForm)
      });

      if (!res.ok) {
        const err = await res.json();
        throw new Error(err.message || 'Failed to save flag configuration');
      }

      setIsModalOpen(false);
      fetchFlags();
    } catch (err) {
      setFormError(err.message);
    }
  };

  const handleDeleteFlag = async (id) => {
    if (!window.confirm('Are you sure you want to permanently delete this feature flag?')) return;
    try {
      const res = await fetch(`${API_BASE}/flags/${id}`, {
        method: 'DELETE',
        headers: { 'Authorization': `Bearer ${token}` }
      });
      if (res.ok) {
        fetchFlags();
      }
    } catch (e) {
      console.error(e);
    }
  };

  const handleAddRule = () => {
    setFlagForm(prev => ({
      ...prev,
      rules: [...prev.rules, { attribute: '', operator: 'EQUALS', value: '', priority: prev.rules.length + 1, serveValue: 'true' }]
    }));
  };

  const handleRemoveRule = (index) => {
    setFlagForm(prev => {
      const rules = prev.rules.filter((_, i) => i !== index);
      // Re-assign priorities
      const reordered = rules.map((r, i) => ({ ...r, priority: i + 1 }));
      return { ...prev, rules: reordered };
    });
  };

  const handleRuleChange = (index, field, value) => {
    setFlagForm(prev => {
      const rules = [...prev.rules];
      rules[index][field] = value;
      return { ...prev, rules };
    });
  };

  // Render Login view if unauthenticated
  if (!token) {
    return (
      <div className="login-container animated">
        <div className="login-card glass-panel">
          <h1 className="brand-title">🏳️ VEXIL</h1>
          <p className="brand-subtitle">Enterprise Feature Flag Control Panel</p>
          
          {bootstrapMsg && <div className="alert-box alert-success">{bootstrapMsg}</div>}
          {loginError && <div className="alert-box alert-error">{loginError}</div>}

          <form onSubmit={handleLogin}>
            <div className="form-group">
              <label className="form-label">Username</label>
              <input 
                type="text" 
                className="form-input" 
                value={username} 
                onChange={(e) => setUsername(e.target.value)} 
                placeholder="e.g. admin"
              />
            </div>
            <div className="form-group">
              <label className="form-label">Password</label>
              <input 
                type="password" 
                className="form-input" 
                value={password} 
                onChange={(e) => setPassword(e.target.value)} 
                placeholder="••••••••"
              />
            </div>
            <button type="submit" className="btn btn-primary" style={{ marginBottom: '16px' }}>Sign In</button>
          </form>

          <div style={{ borderTop: '1px solid var(--border-color)', paddingTop: '20px', marginTop: '20px' }}>
            <p style={{ fontSize: '0.85rem', color: 'var(--text-muted)', marginBottom: '12px' }}>
              First time setup? Seed the database with default accounts.
            </p>
            <button className="btn btn-secondary" style={{ width: '100%' }} onClick={handleBootstrap}>
              Bootstrap System Accounts
            </button>
          </div>
        </div>
      </div>
    );
  }

  const isAdmin = user?.role === 'ROLE_ADMIN';

  return (
    <div className="dashboard-grid">
      {/* Sidebar Navigation */}
      <aside className="sidebar">
        <div className="sidebar-brand">
          <span>🏳️ Vexil Engine</span>
        </div>
        <ul className="sidebar-menu">
          <li 
            className={`menu-item ${activeTab === 'flags' ? 'active' : ''}`}
            onClick={() => setActiveTab('flags')}
          >
            🕹️ Feature Flags
          </li>
          <li 
            className={`menu-item ${activeTab === 'audit' ? 'active' : ''}`}
            onClick={() => setActiveTab('audit')}
          >
            📜 Audit History
          </li>
          <li 
            className={`menu-item ${activeTab === 'logs' ? 'active' : ''}`}
            onClick={() => setActiveTab('logs')}
          >
            📡 Live SSE Stream
          </li>
        </ul>

        {/* User Identity widget */}
        <div className="user-profile">
          <div className="user-info">
            <div className="avatar">{user?.username[0].toUpperCase()}</div>
            <div className="user-details">
              <span className="user-name">{user?.username}</span>
              <span className="user-role">{user?.role === 'ROLE_ADMIN' ? 'Administrator' : 'Operator'}</span>
            </div>
          </div>
          <button className="btn btn-secondary" onClick={logout} style={{ width: '100%', padding: '8px 12px', fontSize: '0.85rem' }}>
            Sign Out
          </button>
        </div>
      </aside>

      {/* Main Dashboard Screen */}
      <main className="main-content animated">
        {activeTab === 'flags' && (
          <div>
            <div className="page-header">
              <div>
                <h1 className="page-title">Feature Flags</h1>
                <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>Deploy and target code modifications in real time.</p>
              </div>
              {isAdmin && (
                <button className="btn btn-primary" onClick={openCreateModal} style={{ width: 'auto' }}>
                  + Create Feature Flag
                </button>
              )}
            </div>

            {/* Metrics Row */}
            <div className="metric-grid">
              <div className="metric-card glass-panel">
                <span className="metric-title">Flags Created</span>
                <span className="metric-value">{flags.length}</span>
                <span className="metric-desc">Stored configurations</span>
              </div>
              <div className="metric-card glass-panel">
                <span className="metric-title">Active Flags</span>
                <span className="metric-value">{flags.filter(f => f.enabled).length}</span>
                <span className="metric-desc">Live evaluations returning true</span>
              </div>
              <div className="metric-card glass-panel">
                <span className="metric-title">SDK Connections</span>
                <span className="metric-value">{sdkCount}</span>
                <span className="metric-desc">Connected microservices (SSE)</span>
              </div>
            </div>

            {/* Flags List */}
            <div className="flag-list-grid">
              {flags.map(flag => (
                <div key={flag.id} className="flag-card glass-panel">
                  <div className="flag-identity">
                    <span className="flag-key-badge">{flag.key}</span>
                    <span className="flag-name">{flag.name}</span>
                    <span className="flag-desc">{flag.description || 'No description provided'}</span>
                  </div>

                  <div className="flag-defaults">
                    <div>ON value: <span className="badge badge-on">{flag.defaultOnValue}</span></div>
                    <div>OFF value: <span className="badge badge-off">{flag.defaultOffValue}</span></div>
                  </div>

                  <div className="flag-rules-count">
                    🎯 {flag.rules ? flag.rules.length : 0} targeting rules
                  </div>

                  <div style={{ display: 'flex', alignItems: 'center', gap: '16px', justifyContent: 'flex-end' }}>
                    <label className="switch">
                      <input 
                        type="checkbox" 
                        checked={flag.enabled} 
                        onChange={() => handleToggle(flag)}
                      />
                      <span className="slider"></span>
                    </label>

                    {isAdmin && (
                      <div style={{ display: 'flex', gap: '8px' }}>
                        <button className="btn btn-secondary" onClick={() => openEditModal(flag)} style={{ padding: '6px 12px', fontSize: '0.8rem' }}>
                          Edit
                        </button>
                        <button className="btn btn-danger" onClick={() => handleDeleteFlag(flag.id)} style={{ padding: '6px 12px', fontSize: '0.8rem' }}>
                          Delete
                        </button>
                      </div>
                    )}
                  </div>
                </div>
              ))}

              {flags.length === 0 && (
                <div className="glass-panel" style={{ padding: '40px', textAlign: 'center', color: 'var(--text-muted)' }}>
                  No feature flags found. Click "+ Create Feature Flag" to get started.
                </div>
              )}
            </div>
          </div>
        )}

        {activeTab === 'audit' && (
          <div>
            <div className="page-header">
              <div>
                <h1 className="page-title">Audit Trail</h1>
                <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>Compliance audit of system flag state updates.</p>
              </div>
            </div>

            <div className="glass-panel" style={{ padding: '24px' }}>
              <table className="audit-table">
                <thead>
                  <tr>
                    <th>Timestamp</th>
                    <th>Flag Key</th>
                    <th>Action</th>
                    <th>User</th>
                    <th>Change Snapshot (Old / New)</th>
                  </tr>
                </thead>
                <tbody>
                  {auditLogs.map(log => (
                    <tr key={log.id}>
                      <td style={{ color: 'var(--text-muted)' }}>{new Date(log.createdAt).toLocaleString()}</td>
                      <td style={{ fontWeight: '600', color: 'var(--color-accent-blue)' }}>{log.flagKey}</td>
                      <td>
                        <span className={`audit-action ${
                          log.action.startsWith('TOGGLE') ? 'action-toggle' :
                          log.action === 'CREATE' ? 'action-create' :
                          log.action === 'DELETE' ? 'action-delete' : 'action-update'
                        }`}>
                          {log.action}
                        </span>
                      </td>
                      <td>{log.modifiedBy}</td>
                      <td style={{ maxWidth: '400px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                        <div style={{ fontSize: '0.75rem', fontFamily: 'monospace', color: 'var(--text-muted)' }}>
                          {log.previousState && <span>OLD: {log.previousState.substring(0, 100)}... <br /></span>}
                          {log.newState && <span>NEW: {log.newState.substring(0, 100)}...</span>}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>

              {auditLogs.length === 0 && (
                <div style={{ padding: '40px', textAlign: 'center', color: 'var(--text-muted)' }}>
                  No historical logs recorded.
                </div>
              )}

              {/* Pagination controls */}
              {auditTotalPages > 1 && (
                <div style={{ display: 'flex', gap: '8px', justifyContent: 'center', marginTop: '20px' }}>
                  <button 
                    className="btn btn-secondary" 
                    disabled={auditPage === 0} 
                    onClick={() => fetchAuditLogs(auditPage - 1)}
                  >
                    Previous
                  </button>
                  <span style={{ display: 'flex', alignItems: 'center', padding: '0 16px' }}>
                    Page {auditPage + 1} of {auditTotalPages}
                  </span>
                  <button 
                    className="btn btn-secondary" 
                    disabled={auditPage >= auditTotalPages - 1} 
                    onClick={() => fetchAuditLogs(auditPage + 1)}
                  >
                    Next
                  </button>
                </div>
              )}
            </div>
          </div>
        )}

        {activeTab === 'logs' && (
          <div>
            <div className="page-header">
              <div>
                <h1 className="page-title">Live Server-Sent Events (SSE) stream</h1>
                <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>Real-time listener logs streaming from the active connection registry.</p>
              </div>
            </div>

            <div className="glass-panel" style={{ padding: '24px', fontFamily: 'monospace', background: '#04060b' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '1px solid var(--border-color)', paddingBottom: '12px', marginBottom: '16px' }}>
                <span style={{ color: 'var(--color-success)' }}>● Streaming Socket Connected</span>
                <span style={{ color: 'var(--text-muted)' }}>Total events cached: {sseLogs.length}</span>
              </div>
              <div style={{ maxHeight: '600px', overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: '8px' }}>
                {sseLogs.map((log, idx) => (
                  <div key={idx} style={{ padding: '6px 0', borderBottom: '1px solid rgba(255,255,255,0.02)', display: 'grid', gridTemplateColumns: '100px 100px 1fr', gap: '16px' }}>
                    <span style={{ color: 'var(--text-muted)' }}>[{log.timestamp}]</span>
                    <span style={{ color: log.type === 'SYSTEM' ? 'var(--color-warning)' : 'var(--color-accent-purple)', fontWeight: '700' }}>
                      {log.type}
                    </span>
                    <span style={{ color: '#fff', wordBreak: 'break-all' }}>{log.message}</span>
                  </div>
                ))}
                {sseLogs.length === 0 && (
                  <div style={{ color: 'var(--text-muted)', textAlign: 'center', padding: '40px' }}>
                    Listening for toggle updates. Turn a flag on/off to watch changes broadcast in real time...
                  </div>
                )}
              </div>
            </div>
          </div>
        )}
      </main>

      {/* CREATE / EDIT FLAG MODAL */}
      {isModalOpen && (
        <div className="modal-overlay">
          <div className="modal-content glass-panel animated">
            <div className="modal-header">
              <h2 className="modal-title">{editingFlag ? 'Modify Feature Flag' : 'New Feature Flag'}</h2>
              <button className="close-btn" onClick={() => setIsModalOpen(false)}>&times;</button>
            </div>

            {formError && <div className="alert-box alert-error">{formError}</div>}

            <form onSubmit={handleSaveFlag}>
              <div className="form-group">
                <label className="form-label">Flag Key (Unique ID)</label>
                <input 
                  type="text" 
                  className="form-input" 
                  disabled={!!editingFlag}
                  value={flagForm.key}
                  onChange={(e) => setFlagForm(p => ({ ...p, key: e.target.value }))}
                  placeholder="e.g. checkout-v2-rollout"
                  required
                />
              </div>

              <div className="form-group">
                <label className="form-label">Flag Name</label>
                <input 
                  type="text" 
                  className="form-input" 
                  value={flagForm.name}
                  onChange={(e) => setFlagForm(p => ({ ...p, name: e.target.value }))}
                  placeholder="e.g. Checkout Page Re-design"
                  required
                />
              </div>

              <div className="form-group">
                <label className="form-label">Description</label>
                <textarea 
                  className="form-input" 
                  rows="2"
                  value={flagForm.description}
                  onChange={(e) => setFlagForm(p => ({ ...p, description: e.target.value }))}
                  placeholder="Explain what features or variants this flag isolates..."
                />
              </div>

              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
                <div className="form-group">
                  <label className="form-label">Default Value (ON State)</label>
                  <input 
                    type="text" 
                    className="form-input" 
                    value={flagForm.defaultOnValue}
                    onChange={(e) => setFlagForm(p => ({ ...p, defaultOnValue: e.target.value }))}
                    placeholder="e.g. true"
                    required
                  />
                </div>
                <div className="form-group">
                  <label className="form-label">Default Value (OFF State)</label>
                  <input 
                    type="text" 
                    className="form-input" 
                    value={flagForm.defaultOffValue}
                    onChange={(e) => setFlagForm(p => ({ ...p, defaultOffValue: e.target.value }))}
                    placeholder="e.g. false"
                    required
                  />
                </div>
              </div>

              <div className="form-group" style={{ display: 'flex', alignItems: 'center', gap: '10px', margin: '20px 0' }}>
                <input 
                  type="checkbox" 
                  id="flagEnabled"
                  checked={flagForm.enabled}
                  onChange={(e) => setFlagForm(p => ({ ...p, enabled: e.target.checked }))}
                  style={{ width: '18px', height: '18px' }}
                />
                <label htmlFor="flagEnabled" className="form-label" style={{ margin: 0, cursor: 'pointer' }}>
                  Enable Flag Configuration immediately (Live)
                </label>
              </div>

              {/* TARGETING RULES BUILDER */}
              <div className="rules-builder-container">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
                  <label className="form-label" style={{ margin: 0 }}>Targeting Evaluation Rules</label>
                  <button type="button" className="btn btn-secondary" onClick={handleAddRule} style={{ padding: '6px 12px', fontSize: '0.8rem' }}>
                    + Add Rule
                  </button>
                </div>

                {flagForm.rules.map((rule, idx) => (
                  <div key={idx} className="rule-row">
                    {/* Attribute */}
                    <input 
                      type="text" 
                      className="form-input" 
                      style={{ padding: '8px' }}
                      value={rule.attribute}
                      onChange={(e) => handleRuleChange(idx, 'attribute', e.target.value)}
                      placeholder="Attribute (e.g. country)"
                      required
                    />

                    {/* Operator */}
                    <select 
                      className="form-input" 
                      style={{ padding: '8px' }}
                      value={rule.operator}
                      onChange={(e) => handleRuleChange(idx, 'operator', e.target.value)}
                    >
                      <option value="EQUALS">EQUALS</option>
                      <option value="NOT_EQUALS">NOT EQUALS</option>
                      <option value="IN">IN (CSV)</option>
                      <option value="NOT_IN">NOT IN (CSV)</option>
                      <option value="GREATER_THAN">GREATER THAN</option>
                      <option value="LESS_THAN">LESS THAN</option>
                      <option value="PERCENT">PERCENT ROLLOUT</option>
                    </select>

                    {/* Value */}
                    <input 
                      type="text" 
                      className="form-input" 
                      style={{ padding: '8px' }}
                      value={rule.value}
                      onChange={(e) => handleRuleChange(idx, 'value', e.target.value)}
                      placeholder="Value (e.g. US,CA or 30)"
                      required
                    />

                    {/* Serve Value */}
                    <input 
                      type="text" 
                      className="form-input" 
                      style={{ padding: '8px' }}
                      value={rule.serveValue}
                      onChange={(e) => handleRuleChange(idx, 'serveValue', e.target.value)}
                      placeholder="Serve Value"
                      required
                    />

                    {/* Delete rule button */}
                    <button 
                      type="button" 
                      className="btn btn-danger" 
                      onClick={() => handleRemoveRule(idx)}
                      style={{ padding: '6px', width: '32px', height: '32px', borderRadius: '50%', display: 'flex', justifyContent: 'center', alignItems: 'center' }}
                    >
                      &times;
                    </button>
                  </div>
                ))}

                {flagForm.rules.length === 0 && (
                  <p style={{ fontSize: '0.85rem', color: 'var(--text-muted)', textAlign: 'center', padding: '16px' }}>
                    No dynamic rules defined. Flag serves default values to everyone.
                  </p>
                )}
              </div>

              {/* Action buttons */}
              <div style={{ display: 'flex', gap: '12px', marginTop: '30px', borderTop: '1px solid var(--border-color)', paddingTop: '20px' }}>
                <button type="button" className="btn btn-secondary" onClick={() => setIsModalOpen(false)}>
                  Cancel
                </button>
                <button type="submit" className="btn btn-primary" style={{ width: 'auto', marginLeft: 'auto' }}>
                  Save Flag Configuration
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
