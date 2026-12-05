import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { errorMessage } from '../api/client'
import type { User } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { Icon } from '../components/Icon'
import { Notice } from '../components/Notice'

export function ProfilePage() {
  const { session, profile } = useAuth()
  const [user, setUser] = useState<User | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    let active = true
    profile().then(value => {
      if (active) { setUser(value); setError(null) }
    }).catch(failure => {
      if (active) setError(errorMessage(failure))
    }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [profile])

  async function reload() {
    setLoading(true)
    setError(null)
    try { setUser(await profile()) }
    catch (failure) { setError(errorMessage(failure)) }
    finally { setLoading(false) }
  }

  const displayed = user ?? session?.user
  const name = displayed?.displayName || 'Bạn'
  const initials = name.split(/\s+/).filter(Boolean).slice(-2).map(part => part[0]).join('').toUpperCase()
  const joined = displayed?.createdAt && !Number.isNaN(Date.parse(displayed.createdAt))
    ? new Intl.DateTimeFormat('vi-VN', { dateStyle: 'long' }).format(new Date(displayed.createdAt)) : '—'

  return <div className="profile-content">
      <div className="workspace-breadcrumb">Không gian cá nhân <Icon name="chevron" /><span>Tài khoản</span></div>
      <div className="profile-heading"><div><span className="section-label">TÀI KHOẢN CỦA BẠN</span>
        <h1>Xin chào, {name}.</h1><p>Mọi hành trình rõ ràng bắt đầu từ một nền tảng tốt.</p></div>
        <span className="profile-number" aria-hidden="true">01 / TÀI KHOẢN</span>
      </div>
      {error && <Notice>{error}</Notice>}
      <section className="profile-card" aria-labelledby="profile-title">
        <div className="profile-card-top"><div><h2 id="profile-title">Hồ sơ cá nhân</h2><p>Thông tin tài khoản đang đăng nhập.</p></div>
          <button className="button button-outline button-small" onClick={() => void reload()} disabled={loading}>
            <Icon name="refresh" className={loading ? 'spinning' : ''} />{loading ? 'Đang tải…' : 'Làm mới hồ sơ'}
          </button></div>
        <div className="profile-identity"><span className="avatar avatar-large">{initials}</span>
          <div><h3>{name}</h3><p>{displayed?.email}</p></div>
          <span className="account-badge"><span className="status-dot" />{displayed?.status === 'ACTIVE' ? 'Đang hoạt động' : 'Tạm ngưng'}</span></div>
        <dl className="profile-fields">
          <div><dt>Tên hiển thị</dt><dd>{name}</dd></div>
          <div><dt>Địa chỉ email</dt><dd>{displayed?.email || '—'}</dd></div>
          <div><dt>Ngày tham gia</dt><dd>{joined}</dd></div>
          <div><dt>Bảo mật tài khoản</dt><dd><Icon name="lock" />Đăng nhập bằng email và mật khẩu</dd></div>
        </dl>
      </section>
      <div className="profile-next"><span className="next-symbol"><Icon name="file" /></span>
        <div><span className="section-label">KHÔNG GIAN CỦA BẠN</span><h2>Cùng đội ngũ, bắt đầu từ Workspace.</h2>
          <p>Tạo không gian làm việc và tập hợp các dự án của bạn.</p>
          <Link className="text-link" to="/workspaces">Mở Workspace →</Link></div></div>
  </div>
}
