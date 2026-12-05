import { useEffect, useRef, useState } from 'react'
import { ApiError, errorMessage, jiraErrorMessage, jiraProjectApi } from '../api/client'
import type { JiraProject, JiraSyncResponse } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { Icon } from './Icon'
import { Notice } from './Notice'
import { JiraSpaces } from './JiraSpaces'
import { JiraIssueBrowser } from './JiraIssueBrowser'

const statusLabels = { NOT_SYNCED: 'Chưa đồng bộ', SUCCEEDED: 'Đồng bộ thành công', FAILED: 'Đồng bộ thất bại' }

function lastSync(value: string | null) {
  if (!value) return 'Chưa có lần đồng bộ thành công'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : 'Thành công gần nhất: ' + new Intl.DateTimeFormat('vi-VN', { dateStyle: 'short', timeStyle: 'short' }).format(date)
}

export function JiraProjectsPanel({ workspaceId, canManage, connected, blocked, liveKey, onInvalid, onBusyChange }: {
  workspaceId: string
  canManage: boolean
  connected: boolean
  blocked: boolean
  liveKey: string | null
  onInvalid: (message: string) => void
  onBusyChange: (busy: boolean) => void
}) {
  const { authorized } = useAuth()
  const [projects, setProjects] = useState<JiraProject[]>([])
  const [draft, setDraft] = useState<string[]>([])
  const [loaded, setLoaded] = useState(false)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [operation, setOperation] = useState<'save' | 'sync' | null>(null)
  const [attempt, setAttempt] = useState(0)
  const [result, setResult] = useState<JiraSyncResponse | null>(null)
  const [openedProject, setOpenedProject] = useState<string | null>(null)
  const [cacheVersion, setCacheVersion] = useState(0)
  const pending = useRef(false)
  const dirtyRef = useRef(false)
  const revision = useRef(0)
  const mounted = useRef(true)
  const busy = operation !== null
  const enabled = projects.filter(project => project.syncEnabled).map(project => project.jiraProjectId)
  const dirty = draft.length !== enabled.length || draft.some(id => !enabled.includes(id))
  const selectedProject = projects.find(project => project.id === openedProject)

  useEffect(() => { onBusyChange(busy) }, [busy, onBusyChange])
  useEffect(() => {
    mounted.current = true
    return () => { mounted.current = false; onBusyChange(false) }
  }, [onBusyChange])
  useEffect(() => {
    let active = true
    const generation = revision.current
    authorized(token => jiraProjectApi.list(token, workspaceId)).then(values => {
      if (!active || generation !== revision.current || pending.current) return
      setProjects(values)
      if (!dirtyRef.current) setDraft(values.filter(project => project.syncEnabled).map(project => project.jiraProjectId))
      setLoaded(true)
      setLoadError(null)
    }).catch(failure => { if (active && generation === revision.current && !pending.current) setLoadError(errorMessage(failure)) })
    return () => { active = false }
  }, [authorized, workspaceId, attempt])

  function toggle(id: string) {
    if (pending.current || blocked || !loaded || loadError) return
    dirtyRef.current = true
    setNotice(null)
    setError(null)
    setDraft(current => current.includes(id) ? current.filter(value => value !== id) : current.length < 20 ? [...current, id] : current)
  }

  function reportFailure(failure: unknown, action: 'save' | 'sync') {
    if (failure instanceof ApiError && ['JIRA_AUTH_FAILED', 'JIRA_ACCOUNT_INACTIVE', 'JIRA_NOT_CONNECTED'].includes(failure.code ?? '')) onInvalid(errorMessage(failure))
    setError(failure instanceof ApiError && failure.status === 0
      ? `Chưa nhận được kết quả ${action === 'sync' ? 'đồng bộ' : 'lưu lựa chọn'}. Hãy tải lại dữ liệu đã lưu để kiểm tra trước khi thử lại.`
      : errorMessage(failure))
  }

  async function save() {
    if (pending.current || !loaded || loadError || !dirty) return
    pending.current = true
    ++revision.current
    setOperation('save'); setError(null); setNotice(null)
    try {
      const values = await authorized(token => jiraProjectApi.select(token, workspaceId, draft))
      if (!mounted.current) return
      ++revision.current
      setProjects(values); setDraft(values.filter(project => project.syncEnabled).map(project => project.jiraProjectId))
      dirtyRef.current = false
      setLoaded(true); setLoadError(null); setResult(null)
      setNotice(draft.length ? 'Đã lưu danh sách Space được chọn.' : 'Đã tạm dừng đồng bộ tất cả Space. Ticket đã lưu được giữ lại.')
    } catch (failure) { if (mounted.current) reportFailure(failure, 'save') }
    finally { pending.current = false; if (mounted.current) setOperation(null) }
  }

  async function sync() {
    if (pending.current || dirty || !connected || !enabled.length) return
    pending.current = true
    ++revision.current
    setOperation('sync'); setError(null); setNotice(null); setResult(null)
    try {
      const response = await authorized(token => jiraProjectApi.sync(token, workspaceId))
      if (!mounted.current) return
      ++revision.current
      setResult(response)
      setCacheVersion(value => value + 1)
      const authFailure = response.projects.find(project => ['JIRA_AUTH_FAILED', 'JIRA_ACCOUNT_INACTIVE'].includes(project.errorCode ?? ''))
      if (authFailure) onInvalid(jiraErrorMessage(authFailure.errorCode))
      try {
        const values = await authorized(token => jiraProjectApi.list(token, workspaceId))
        if (!mounted.current) return
        setProjects(values); setDraft(values.filter(project => project.syncEnabled).map(project => project.jiraProjectId))
        dirtyRef.current = false
        setLoadError(null); setLoaded(true)
      } catch (failure) {
        if (mounted.current) setLoadError('Đã nhận kết quả đồng bộ nhưng chưa tải lại được dữ liệu: ' + errorMessage(failure))
      }
    } catch (failure) { if (mounted.current) reportFailure(failure, 'sync') }
    finally { pending.current = false; if (mounted.current) setOperation(null) }
  }

  return <div className="jira-projects-panel">
    {connected && <JiraSpaces key={liveKey} workspaceId={workspaceId} canManage={canManage} selected={draft}
      disabled={busy || blocked || !loaded || Boolean(loadError)} onToggle={toggle} onInvalid={onInvalid} />}
    {canManage && loaded && !loadError && <div className="jira-selection-bar">
      <div><strong>{draft.length}/20 Space được chọn</strong><p>{dirty ? 'Có thay đổi chưa lưu. Lưu lựa chọn trước khi đồng bộ.' : 'Chỉ những Space đã chọn mới được đồng bộ ticket.'}</p></div>
      <div className="jira-selection-actions">{dirty && <button className="button button-outline button-small" disabled={busy || blocked} onClick={() => { setDraft(enabled); dirtyRef.current = false; setError(null) }}>Hủy thay đổi lựa chọn</button>}
        <button className="button button-outline button-small" disabled={busy || blocked || !dirty || (!connected && draft.some(id => !enabled.includes(id)))} onClick={() => void save()}>
          {operation === 'save' ? <><span className="spinner" />Đang lưu lựa chọn…</> : 'Lưu lựa chọn'}</button>
        <button className="button button-primary button-small" disabled={busy || blocked || dirty || !connected || enabled.length === 0} onClick={() => void sync()}>
          {operation === 'sync' ? <><span className="spinner" />Đang đồng bộ…</> : <><Icon name="refresh" />Đồng bộ Space đã chọn</>}</button></div>
    </div>}
    {operation === 'sync' && <Notice tone="info">Đang lấy toàn bộ ticket có quyền xem trong các Space đã chọn. Thao tác có thể mất khoảng một phút.</Notice>}
    {notice && <Notice tone="success">{notice}</Notice>}
    {error && <Notice>{error}</Notice>}
    {result && <section className={'jira-sync-results result-' + result.status.toLowerCase()} aria-label="Kết quả đồng bộ">
      <Notice tone={result.status === 'SUCCEEDED' ? 'success' : result.status === 'PARTIAL_FAILURE' ? 'info' : 'error'}>
        {result.status === 'SUCCEEDED' ? 'Đồng bộ hoàn tất.' : result.status === 'PARTIAL_FAILURE' ? 'Đồng bộ hoàn tất một phần. Kiểm tra các Space chưa thành công bên dưới.' : 'Chưa đồng bộ được các Space đã chọn. Dữ liệu cũ được giữ lại.'}
      </Notice>
      {result.projects.map(project => <div className="jira-sync-result" key={project.projectId}><strong>{project.key}</strong>
        {project.status === 'SUCCEEDED' ? <span>{project.fetched} ticket đọc được · {project.created} mới · {project.updated} cập nhật</span>
          : <span className="jira-sync-result-error">{jiraErrorMessage(project.errorCode)}</span>}
        <Icon name={project.status === 'SUCCEEDED' ? 'check' : 'info'} /></div>)}
    </section>}
    <section className="jira-saved-projects" aria-labelledby="saved-spaces-title">
      <header className="jira-spaces-toolbar"><div><h3 id="saved-spaces-title">Space đã lưu <span>{projects.length}</span></h3><p>Theo dõi đồng bộ và xem ticket của từng Space.</p></div>
        <button className="button button-outline button-small" disabled={busy || blocked} onClick={() => { ++revision.current; setAttempt(value => value + 1); setCacheVersion(value => value + 1) }}><Icon name="refresh" />Tải lại dữ liệu đã lưu</button></header>
      {loadError ? <Notice>{loadError}</Notice> : !loaded ? <div className="jira-loading" role="status"><span className="spinner" />Đang tải Space đã lưu…</div>
        : projects.length === 0 ? <div className="jira-saved-empty"><Icon name="file" /><p>{canManage ? 'Chọn Space ở trên rồi lưu lựa chọn để bắt đầu.' : 'Chủ sở hữu hoặc quản trị viên chưa chọn Space để đồng bộ.'}</p></div>
          : <div className="jira-saved-list">{projects.map(project => <article className="jira-saved-project" key={project.id}>
            <div className="jira-saved-project-main">{canManage && <input className="jira-checkbox" type="checkbox" aria-label={'Đồng bộ ' + project.key}
              checked={draft.includes(project.jiraProjectId)} disabled={busy || blocked || (!connected && !draft.includes(project.jiraProjectId)) || (!draft.includes(project.jiraProjectId) && draft.length >= 20)} onChange={() => toggle(project.jiraProjectId)} />}
              <div><strong>{project.name}</strong><div className="jira-saved-project-meta"><code>{project.key}</code><span>{project.issueCount} ticket đã lưu</span><span className={'jira-sync-badge sync-' + project.syncStatus.toLowerCase()}>{statusLabels[project.syncStatus]}</span>
                {!project.syncEnabled && <span className="jira-paused-badge">Đã tạm dừng</span>}</div><small>{lastSync(project.lastSyncedAt)}</small></div>
              <button className="button button-outline button-small" disabled={busy} aria-expanded={openedProject === project.id} onClick={() => setOpenedProject(value => value === project.id ? null : project.id)}>Xem ticket <Icon name="chevron" /></button></div>
            {project.lastSyncError && <p className="jira-saved-project-error"><Icon name="info" />{jiraErrorMessage(project.lastSyncError.split(':')[0])}</p>}
          </article>)}</div>}
      {!connected && projects.length > 0 && <p className="jira-cache-note">Kết nối Jira đang tạm ngừng. Bạn vẫn có thể xem ticket đã lưu.</p>}
    </section>
    {selectedProject && <JiraIssueBrowser key={selectedProject.id + '-' + cacheVersion} workspaceId={workspaceId} projectId={selectedProject.id} name={selectedProject.name} onClose={() => setOpenedProject(null)} />}
    <div className="jira-import-note"><Icon name="info" />Đồng bộ lấy toàn bộ loại ticket có quyền xem. Bỏ chọn Space sẽ ngừng đồng bộ tiếp và giữ ticket đã lưu.</div>
  </div>
}
