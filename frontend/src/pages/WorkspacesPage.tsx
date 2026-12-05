import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { errorMessage, workspaceApi } from '../api/client'
import type { Workspace } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { Icon } from '../components/Icon'
import { Notice } from '../components/Notice'
import { WorkspaceForm } from '../components/WorkspaceForm'

const roleLabels = { OWNER: 'Chủ sở hữu', ADMIN: 'Quản trị viên', MEMBER: 'Thành viên' }
export function WorkspacesPage() {
  const { authorized } = useAuth()
  const navigate = useNavigate()
  const [items, setItems] = useState<Workspace[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)
  const [query, setQuery] = useState('')
  const [creating, setCreating] = useState(false)
  useEffect(() => {
    let active = true
    authorized(workspaceApi.list).then(result => {
      if (active) { setItems(result); setError(null) }
    }).catch(failure => { if (active) setError(errorMessage(failure)) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [authorized, attempt])
  const visible = items.filter(item => (item.name + ' ' + (item.description ?? '')).toLocaleLowerCase('vi-VN').includes(query.trim().toLocaleLowerCase('vi-VN')))

  return <>
    <div className="workspace-breadcrumb">Không gian làm việc <Icon name="chevron" /><span>Workspace của tôi</span></div>
    <header className="workspace-heading"><div><span className="section-label">CÙNG ĐỘI NGŨ, TỪ ĐÂY</span>
      <h1>Workspace của bạn<span>.</span></h1><p>Tập hợp dự án. Kết nối yêu cầu. Cùng làm rõ điều cần xây dựng.</p></div>
      <button className="button button-primary" onClick={() => setCreating(true)}><Icon name="plus" />Tạo Workspace</button></header>
    <section className="workspace-intro" aria-label="Hành trình làm việc">
      <div className="intro-copy"><span className="intro-label"><span className="status-dot" /> MỖI DỰ ÁN, MỘT KHỞI ĐẦU RÕ RÀNG</span>
        <h2>Không gian cho những <br />ý tưởng thành yêu cầu.</h2><p>Bắt đầu bằng một Workspace. Những bước tiếp theo sẽ kết nối dữ liệu và hỗ trợ đội ngũ phân tích.</p></div>
      <ol className="workspace-steps"><li className="current"><span>01</span><div><strong>Tạo Workspace</strong><small>Nền tảng cho đội ngũ của bạn</small></div><Icon name="check" /></li>
        <li><span>02</span><div><strong>Kết nối Jira</strong><small>Liên kết site và xem Jira Space</small></div><Icon name="link" /></li>
        <li><span>03</span><div><strong>Phân tích yêu cầu</strong><small>Sắp có · Từ dữ liệu đến sự rõ ràng</small></div><Icon name="file" /></li></ol>
    </section>
    <section className="workspace-collection" aria-labelledby="collection-title" aria-busy={loading}>
      <div className="collection-toolbar"><div><h2 id="collection-title">Tất cả Workspace {!loading && !error && <span>{items.length}</span>}</h2><p>Những không gian bạn đang tham gia.</p></div>
        <div className="collection-controls"><label className="workspace-search"><Icon name="search" /><input aria-label="Tìm Workspace" placeholder="Tìm Workspace…" value={query} onChange={event => setQuery(event.target.value)} /></label>
          <button className="icon-button" title="Làm mới danh sách" aria-label="Làm mới danh sách" disabled={loading} onClick={() => { setLoading(true); setAttempt(value => value + 1) }}><Icon name="refresh" className={loading ? 'spinning' : ''} /></button></div></div>
      {loading ? <div className="workspace-loading" role="status"><span className="spinner" />Đang tải Workspace…</div>
        : error ? <div className="workspace-error"><Notice>{error}</Notice><button className="button button-outline" onClick={() => { setLoading(true); setAttempt(value => value + 1) }}>Thử lại</button></div>
        : items.length === 0 ? <div className="workspace-empty"><div className="empty-art" aria-hidden="true"><span /><span /><span><Icon name="grid" /></span></div>
          <span className="section-label">MỘT KHÔNG GIAN, NHIỀU KHẢ NĂNG</span><h3>Workspace đầu tiên đang chờ bạn.</h3><p>Tạo nơi làm việc chung cho dự án của bạn.<br />Mọi yêu cầu rõ ràng đều bắt đầu từ đây.</p>
          <button className="button button-primary" onClick={() => setCreating(true)}><Icon name="plus" />Tạo Workspace đầu tiên</button><small><Icon name="lock" />Chỉ thành viên có quyền truy cập</small></div>
        : visible.length === 0 ? <div className="workspace-no-results"><Icon name="search" /><h3>Chưa tìm thấy Workspace phù hợp</h3><p>Thử tên hoặc từ khóa khác.</p><button className="button button-outline" onClick={() => setQuery('')}>Xóa tìm kiếm</button></div>
        : <div className="workspace-grid">{visible.map((item, index) => <Link key={item.id} className="workspace-card" to={'/workspaces/' + encodeURIComponent(item.id)}>
          <div className="workspace-card-top"><span className={'workspace-symbol symbol-' + index % 3}><Icon name="grid" /></span><span className={'role-badge role-' + item.role.toLowerCase()}>{roleLabels[item.role]}</span></div>
          <h3>{item.name}</h3><p>{item.description || 'Chưa có mô tả cho Workspace này.'}</p>
          <div className="workspace-card-bottom"><span>Tạo ngày {formatDate(item.createdAt)}</span><span aria-label="Mở Workspace"><Icon name="arrow" /></span></div>
        </Link>)}<button className="workspace-add-card" onClick={() => setCreating(true)}><span><Icon name="plus" /></span><strong>Thêm không gian mới</strong><small>Cho dự án tiếp theo của bạn</small></button></div>}
    </section>
    {creating && <WorkspaceForm onClose={() => setCreating(false)} onSaved={item => { setCreating(false); navigate('/workspaces/' + encodeURIComponent(item.id), { state: { created: true } }) }} />}
  </>
}

function formatDate(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : new Intl.DateTimeFormat('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' }).format(date)
}
