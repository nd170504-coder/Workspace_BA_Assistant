import { useState } from 'react'
import { Link, NavLink, Outlet, useNavigate } from 'react-router'
import { useAuth } from '../auth/useAuth'
import { Brand } from './Brand'
import { Icon } from './Icon'
import '../workspace.css'

export function WorkspaceLayout() {
  const { session, logout } = useAuth()
  const [leaving, setLeaving] = useState(false)
  const navigate = useNavigate()
  const name = session?.user.displayName || 'Bạn'
  const initials = name.split(/\s+/).filter(Boolean).slice(-2).map(part => part[0]).join('').toUpperCase()

  async function signOut() {
    setLeaving(true)
    try { await logout() }
    catch { /* AuthProvider displays the remote logout failure on the login page. */ }
    finally { navigate('/login', { replace: true }) }
  }

  return <div className="workspace-app">
    <aside className="workspace-sidebar">
      <Brand light />
      <div className="sidebar-caption">KHÔNG GIAN LÀM VIỆC</div>
      <nav aria-label="Điều hướng chính">
        <NavLink to="/workspaces"><Icon name="grid" /> Workspace <Icon name="chevron" /></NavLink>
        <Link to="/profile"><Icon name="users" /> Tài khoản</Link>
      </nav>
      <div className="sidebar-note"><span className="sidebar-note-symbol"><Icon name="file" /></span>
        <h2>Rõ yêu cầu.<br />Vững quyết định.</h2>
        <p>Một không gian chung để cùng đội ngũ làm rõ điều cần xây dựng.</p>
        <span>WORKSPACE BA ASSISTANT</span>
      </div>
      <div className="sidebar-user"><span className="avatar avatar-small">{initials}</span>
        <div><strong>{name}</strong><span>Tài khoản cá nhân</span></div>
        <button type="button" className="sidebar-logout" aria-label="Đăng xuất" title="Đăng xuất" disabled={leaving} onClick={() => void signOut()}><Icon name="logout" /></button>
      </div>
    </aside>
    <div className="workspace-body">
      <header className="workspace-topbar"><div><span className="topbar-mark"><Icon name="grid" /></span> Không gian làm việc</div>
        <Link to="/profile" className="workspace-account"><span className="status-dot" /><span>{name}</span><span className="avatar avatar-small">{initials}</span></Link>
      </header>
      <main className="workspace-main"><Outlet /></main>
      <footer className="workspace-footer"><span>Workspace BA Assistant</span><span>Từ yêu cầu đến sự rõ ràng.</span></footer>
    </div>
  </div>
}
