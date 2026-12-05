import { useCallback, useEffect, useRef, useState } from 'react'
import { errorMessage, jiraApi } from '../api/client'
import type { JiraConnection } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { JiraConnectForm } from './JiraConnectForm'
import { Icon } from './Icon'
import { Notice } from './Notice'
import { JiraProjectsPanel } from './JiraProjectsPanel'
import '../jira.css'

const connectionLabels = { CONNECTED: 'Đã kết nối', DISCONNECTED: 'Chưa kết nối', REAUTH_REQUIRED: 'Cần kết nối lại' }

function verifiedDate(value: string | null) {
  if (!value) return 'Chưa xác nhận'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : new Intl.DateTimeFormat('vi-VN', { dateStyle: 'short', timeStyle: 'short' }).format(date)
}

export function JiraConnectionPanel({ workspaceId, canManage }: { workspaceId: string; canManage: boolean }) {
  const { authorized } = useAuth()
  const [connection, setConnection] = useState<JiraConnection | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)
  const [editing, setEditing] = useState(false)
  const [disconnecting, setDisconnecting] = useState(false)
  const [projectBusy, setProjectBusy] = useState(false)
  const version = useRef(0)
  const disconnectPending = useRef(false)
  useEffect(() => {
    let active = true
    const generation = ++version.current
    authorized(token => jiraApi.status(token, workspaceId)).then(result => {
      if (active && generation === version.current) { setConnection(result); setError(null) }
    }).catch(failure => { if (active && generation === version.current) setError(errorMessage(failure)) })
      .finally(() => { if (active && generation === version.current) setLoading(false) })
    return () => { active = false }
  }, [authorized, workspaceId, attempt])

  const onInvalid = useCallback((message: string) => {
    ++version.current
    setConnection(current => current ? { ...current, status: 'REAUTH_REQUIRED' } : current)
    setError(message)
    setNotice(null)
  }, [])

  async function disconnect() {
    if (disconnectPending.current) return
    disconnectPending.current = true
    ++version.current
    setDisconnecting(true)
    setNotice(null)
    setError(null)
    try {
      await authorized(token => jiraApi.disconnect(token, workspaceId))
      ++version.current
      setConnection(current => current ? { ...current, status: 'DISCONNECTED' } : current)
      setNotice('Đã ngắt kết nối Jira khỏi Workspace.')
    } catch (failure) { setError(errorMessage(failure)) }
    finally { disconnectPending.current = false; setDisconnecting(false); setLoading(false) }
  }

  return <section className="jira-panel" aria-labelledby="jira-panel-title">
    <header className="jira-panel-heading"><div className="jira-heading-identity"><span className="jira-logo"><Icon name="link" /></span>
      <div><span className="section-label">TÍCH HỢP DỮ LIỆU</span><h2 id="jira-panel-title">Kết nối Jira</h2></div></div>
      {connection && <span className={'jira-status jira-status-' + connection.status.toLowerCase()}><span />{connectionLabels[connection.status]}</span>}
    </header>
    {notice && <Notice tone="success">{notice}</Notice>}
    {error && <Notice>{error}</Notice>}
    {loading ? <div className="jira-loading" role="status"><span className="spinner" />Đang tải kết nối Jira…</div>
      : !connection ? <div className="jira-load-error"><p>Chưa thể tải trạng thái kết nối.</p><button className="button button-outline" onClick={() => { setLoading(true); setAttempt(value => value + 1) }}>Thử lại kết nối Jira</button></div>
        : <>
          {connection.status === 'CONNECTED' ? <div className="jira-connected-site"><div className="jira-site-info"><span className="jira-site-symbol"><Icon name="check" /></span><div><strong>{connection.siteUrl}</strong><p>Lần xác nhận đã lưu: {verifiedDate(connection.lastVerifiedAt)}</p></div></div>
            <div className="jira-connection-actions">{canManage && <><button className="button button-outline button-small" disabled={disconnecting || projectBusy} onClick={() => setEditing(true)}><Icon name="edit" />Thay thông tin kết nối</button>
              <button className="button jira-disconnect button-small" disabled={disconnecting || projectBusy} onClick={() => void disconnect()}>{disconnecting ? <><span className="spinner" />Đang ngắt…</> : 'Ngắt kết nối'}</button></>}</div></div>
            : <div className="jira-disconnected"><span className="jira-empty-symbol"><Icon name="link" /></span><div><h3>{connection.status === 'REAUTH_REQUIRED' ? 'Kết nối Jira cần được xác nhận lại.' : 'Đưa dữ liệu Jira vào không gian của bạn.'}</h3>
              <p>{connection.status === 'REAUTH_REQUIRED' ? 'Thông tin xác thực không còn hợp lệ. Cập nhật token để tiếp tục xem các Space.' : 'Liên kết site Jira để xem các Space mà tài khoản kết nối có quyền truy cập.'}</p>
              {connection.siteUrl && <span className="jira-retained-site">Site đã liên kết: {connection.siteUrl}</span>}
              {canManage ? <button className="button button-primary" disabled={projectBusy} onClick={() => setEditing(true)}><Icon name="link" />{connection.id ? 'Kết nối lại Jira' : 'Kết nối Jira'}</button>
                : <div className="jira-member-note"><Icon name="lock" />Nhờ chủ sở hữu hoặc quản trị viên Workspace kết nối Jira.</div>}</div></div>}
          <JiraProjectsPanel workspaceId={workspaceId} canManage={canManage} connected={connection.status === 'CONNECTED' && !disconnecting}
            blocked={disconnecting || editing} liveKey={connection.updatedAt} onInvalid={onInvalid} onBusyChange={setProjectBusy} />
          {connection.status === 'CONNECTED' && <p className="jira-sharing-note"><Icon name="users" />Danh sách dùng quyền của tài khoản Jira đã kết nối, được chia sẻ trong Workspace.</p>}
          {editing && canManage && <JiraConnectForm workspaceId={workspaceId} connection={connection} onClose={() => setEditing(false)} onSaved={result => {
            ++version.current; setConnection(result); setLoading(false); setEditing(false); setError(null); setNotice('Đã xác nhận và lưu kết nối Jira.')
          }} />}
        </>}
  </section>
}
