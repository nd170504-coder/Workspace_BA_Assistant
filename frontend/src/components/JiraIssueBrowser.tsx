import { useEffect, useState } from 'react'
import { errorMessage, jiraProjectApi } from '../api/client'
import type { JiraIssuePage } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { Icon } from './Icon'
import { Notice } from './Notice'

export function JiraIssueBrowser({ workspaceId, projectId, name, onClose }: { workspaceId: string; projectId: string; name: string; onClose: () => void }) {
  const { authorized } = useAuth()
  const [page, setPage] = useState(0)
  const [data, setData] = useState<JiraIssuePage | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)
  useEffect(() => {
    let active = true
    authorized(token => jiraProjectApi.issues(token, workspaceId, projectId, page)).then(result => {
      if (active) { setData(result); setError(null) }
    }).catch(failure => { if (active) setError(errorMessage(failure)) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [authorized, workspaceId, projectId, page, attempt])

  return <section className="jira-issue-browser" aria-label={'Ticket của ' + name}>
    <header><div><span className="section-label">DỮ LIỆU ĐÃ LƯU</span><h3>Ticket · {name}</h3><p>Gồm các loại ticket đã đồng bộ. Mở từng ticket để xem mô tả.</p></div>
      <button type="button" className="icon-button" aria-label="Đóng danh sách ticket" onClick={onClose}><Icon name="close" /></button></header>
    {loading ? <div className="jira-loading" role="status"><span className="spinner" />Đang tải ticket…</div>
      : error ? <><Notice>{error}</Notice><button className="button button-outline" onClick={() => { setLoading(true); setAttempt(value => value + 1) }}>Thử lại ticket</button></>
        : data && data.content.length > 0 ? <div className="jira-ticket-list">{data.content.map(issue => <details key={issue.id} className="jira-ticket">
          <summary><span className="jira-ticket-heading"><code>{issue.key}</code><strong>{issue.summary}</strong></span>
            <span className="jira-ticket-tags"><span>{issue.issueType}</span><span>{issue.status}</span><Icon name="chevron" /></span></summary>
          <div className="jira-ticket-description"><p>{issue.descriptionText || 'Ticket chưa có mô tả.'}</p>
            {issue.parentJiraIssueId && <small>Ticket cha (Jira ID): {issue.parentJiraIssueId}</small>}</div></details>)}</div>
          : <div className="jira-empty-spaces"><Icon name="file" /><h4>Chưa có ticket được lưu.</h4><p>Đồng bộ Space để lấy các ticket mà tài khoản Jira có quyền xem.</p></div>}
    {!loading && !error && data && <div className="jira-pagination"><span>{data.totalElements} ticket · Trang {data.totalPages ? data.page + 1 : 0}/{data.totalPages}</span>
      <div><button className="button button-outline button-small" disabled={data.page === 0} onClick={() => { setLoading(true); setPage(value => value - 1) }}>Trang ticket trước</button>
        <button className="button button-outline button-small" disabled={data.last} onClick={() => { setLoading(true); setPage(value => value + 1) }}>Trang ticket sau</button></div></div>}
  </section>
}
