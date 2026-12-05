import { useEffect, useState } from 'react'
import { ApiError, errorMessage, jiraApi } from '../api/client'
import type { JiraSpacePage } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { Icon } from './Icon'
import { Notice } from './Notice'

export function JiraSpaces({ workspaceId, onInvalid, canManage, selected, disabled, onToggle }: {
  workspaceId: string
  onInvalid: (message: string) => void
  canManage: boolean
  selected: string[]
  disabled: boolean
  onToggle: (id: string) => void
}) {
  const { authorized } = useAuth()
  const [page, setPage] = useState<JiraSpacePage | null>(null)
  const [startAt, setStartAt] = useState(0)
  const [history, setHistory] = useState<number[]>([])
  const [attempt, setAttempt] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  useEffect(() => {
    let active = true
    authorized(token => jiraApi.spaces(token, workspaceId, startAt)).then(result => {
      if (active) { setPage(result); setError(null) }
    }).catch(failure => {
      if (!active) return
      if (failure instanceof ApiError && ['JIRA_AUTH_FAILED', 'JIRA_ACCOUNT_INACTIVE', 'JIRA_NOT_CONNECTED'].includes(failure.code ?? '')) onInvalid(errorMessage(failure))
      else setError(errorMessage(failure))
    }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [authorized, workspaceId, startAt, attempt, onInvalid])

  return <div className="jira-spaces" aria-busy={loading}>
    <div className="jira-spaces-toolbar"><div><h3>Jira Space {!loading && !error && page && <span>{page.total}</span>}</h3>
      <p>{canManage ? 'Chọn Space cần đồng bộ. Lựa chọn được giữ khi chuyển trang.' : 'Các Space tài khoản kết nối có thể truy cập.'}</p></div>
      <button className="button button-outline button-small" disabled={loading || disabled} onClick={() => { setLoading(true); setAttempt(value => value + 1) }}><Icon name="refresh" className={loading ? 'spinning' : ''} />Tải lại Space</button></div>
    {loading ? <div className="jira-loading" role="status"><span className="spinner" />Đang lấy danh sách từ Jira…</div>
      : error ? <div className="jira-space-error"><Notice>{error}</Notice><button className="button button-outline" disabled={disabled} onClick={() => { setLoading(true); setAttempt(value => value + 1) }}>Thử lại danh sách Space</button></div>
        : page && page.values.length > 0 ? <div className="jira-space-list">{page.values.map(space => <div className={'jira-space-row' + (selected.includes(space.id) ? ' jira-space-selected' : '')} key={space.id}>
          {canManage && <input className="jira-checkbox" type="checkbox" aria-label={'Chọn Space ' + space.name} checked={selected.includes(space.id)}
            disabled={disabled || (!selected.includes(space.id) && selected.length >= 20)} onChange={() => onToggle(space.id)} />}
          <span className="jira-project-symbol"><Icon name="grid" /></span><div><h4>{space.name}</h4><span>{space.projectTypeKey === 'software' ? 'Phần mềm' : space.projectTypeKey === 'business' ? 'Nghiệp vụ' : space.projectTypeKey === 'service_desk' ? 'Dịch vụ' : 'Jira Space'}</span></div><code>{space.key}</code></div>)}</div>
          : <div className="jira-empty-spaces"><Icon name="grid" /><h4>Chưa có Space hiển thị.</h4><p>Kiểm tra tài khoản kết nối đã được cấp quyền vào Space trên Jira chưa.</p></div>}
    {!loading && !error && page && <div className="jira-pagination"><span>{page.values.length > 0 ? `${page.startAt + 1}–${page.startAt + page.values.length} / ${page.total} Space` : '0 Space trên trang này'}</span>
      <div><button className="button button-outline button-small" disabled={disabled || history.length === 0} onClick={() => { setLoading(true); setStartAt(history[history.length - 1]); setHistory(value => value.slice(0, -1)) }}>Trang trước</button>
        <button className="button button-outline button-small" disabled={disabled || page.isLast || page.values.length === 0} onClick={() => { setLoading(true); setHistory(value => [...value, startAt]); setStartAt(page.startAt + page.maxResults) }}>Trang sau</button></div></div>}
  </div>
}
