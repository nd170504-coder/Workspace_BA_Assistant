import { useEffect, useState } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import { ApiError, errorMessage, workspaceApi } from '../api/client'
import type { Workspace } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { Icon } from '../components/Icon'
import { Notice } from '../components/Notice'
import { WorkspaceForm } from '../components/WorkspaceForm'

function dateLabel(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : new Intl.DateTimeFormat('vi-VN', { dateStyle: 'long', timeStyle: 'short' }).format(date)
}

export function WorkspaceDetailPage() {
  const { id = '' } = useParams()
  const { authorized } = useAuth()
  const location = useLocation()
  const [workspace, setWorkspace] = useState<Workspace | null>(null)
  const [loading, setLoading] = useState(true)
  const [failure, setFailure] = useState<{ message: string; status?: number } | null>(null)
  const [attempt, setAttempt] = useState(0)
  const [editing, setEditing] = useState(false)
  const [saved, setSaved] = useState(false)
  useEffect(() => {
    let active = true
    authorized(token => workspaceApi.get(token, id)).then(result => {
      if (active) { setWorkspace(result); setFailure(null) }
    }).catch(error => { if (active) setFailure({ message: errorMessage(error), status: error instanceof ApiError ? error.status : undefined }) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [authorized, id, attempt])
  const current = workspace?.id === id ? workspace : null
  const canEdit = current?.role === 'OWNER' || current?.role === 'ADMIN'

  return <>
    <div className="workspace-breadcrumb"><Link to="/workspaces">Workspace của tôi</Link><Icon name="chevron" /><span>Chi tiết Workspace</span></div>
    <Link to="/workspaces" className="workspace-back"><Icon name="back" />Tất cả Workspace</Link>
    {loading || (!current && !failure) ? <div className="workspace-loading" role="status"><span className="spinner" />Đang tải Workspace…</div>
      : failure ? <div className="workspace-error detail-error"><span className="workspace-symbol"><Icon name="lock" /></span><h1>{failure.status === 404 ? 'Workspace chưa thể truy cập.' : 'Chưa thể tải Workspace.'}</h1><Notice>{failure.message}</Notice>
        <button className="button button-outline" onClick={() => { setLoading(true); setAttempt(value => value + 1) }}>Thử lại</button></div>
      : current && <>
        <header className="workspace-heading detail-heading"><div className="detail-identity"><span className="workspace-symbol"><Icon name="grid" /></span><div><span className="section-label">KHÔNG GIAN LÀM VIỆC</span><h1>{current.name}</h1></div></div>
          {canEdit && <button className="button button-outline" onClick={() => setEditing(true)}><Icon name="edit" />Chỉnh sửa Workspace</button>}</header>
        {saved ? <Notice tone="success">Đã lưu thay đổi Workspace.</Notice> : (location.state as { created?: boolean } | null)?.created && <Notice tone="success">Workspace đã sẵn sàng. Bạn là chủ sở hữu của không gian này.</Notice>}
        <div className="workspace-detail-grid"><section className="workspace-information"><div className="detail-section-title"><Icon name="file" /><h2>Thông tin Workspace</h2></div>
          <span className="section-label">MÔ TẢ</span><p className={'workspace-description' + (current.description ? '' : ' muted')}>{current.description || 'Chưa có mô tả. Chủ sở hữu hoặc quản trị viên có thể bổ sung thông tin cho không gian này.'}</p>
          <dl className="workspace-metadata"><div><dt>Ngày tạo</dt><dd>{dateLabel(current.createdAt)}</dd></div><div><dt>Cập nhật gần nhất</dt><dd>{dateLabel(current.updatedAt)}</dd></div></dl></section>
          <aside className="workspace-access"><span className="workspace-symbol"><Icon name="lock" /></span><h2>Quyền của bạn</h2><span className={'role-badge role-' + current.role.toLowerCase()}>{current.role === 'OWNER' ? 'Chủ sở hữu' : current.role === 'ADMIN' ? 'Quản trị viên' : 'Thành viên'}</span>
            <p>{canEdit ? 'Bạn có thể xem và chỉnh sửa thông tin Workspace này.' : 'Bạn có thể xem thông tin Workspace này. Việc chỉnh sửa dành cho chủ sở hữu và quản trị viên.'}</p><div className="access-note"><Icon name="users" />Không gian dành riêng cho thành viên</div></aside></div>
        <section className="workspace-next-step"><div><span className="section-label">BƯỚC TIẾP THEO</span><h2>Kết nối dữ liệu. Làm rõ yêu cầu.</h2><p>Không gian đã có. Tiếp theo là đưa dữ liệu dự án vào hành trình phân tích.</p></div><span className="coming-badge">Đang phát triển</span>
          <div className="future-features"><div><Icon name="link" /><div><h3>Kết nối Jira</h3><p>Chọn dự án và đồng bộ yêu cầu từ Jira.</p></div><span>Sắp có</span></div><div><Icon name="file" /><div><h3>Phân tích cùng AI</h3><p>Nhận diện quy tắc, actor và điểm cần làm rõ.</p></div><span>Sắp có</span></div></div></section>
        {editing && <WorkspaceForm key={current.id} workspace={current} onClose={() => setEditing(false)} onSaved={value => { setWorkspace(value); setEditing(false); setSaved(true) }} />}
      </>}
  </>
}
