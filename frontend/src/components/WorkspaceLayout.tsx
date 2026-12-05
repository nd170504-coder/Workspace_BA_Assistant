import { useState } from 'react'
import { NavLink, Outlet, useMatch, useNavigate } from 'react-router'
import { useAuth } from '../auth/useAuth'
import { Brand } from './Brand'
import { Icon } from './Icon'
import '../workspace.css'

export function WorkspaceLayout() {
  const { session, logout } = useAuth()
  const [leaving, setLeaving] = useState(false)
  const navigate = useNavigate()
  const isProfile = Boolean(useMatch('/profile'))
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
        <NavLink to="/profile"><Icon name="users" /> Tài khoản <Icon name="chevron" /></NavLink>
      </nav>
      <div className="sidebar-user"><span className="avatar avatar-small">{initials}</span>
        <div><strong>{name}</strong><span>Tài khoản cá nhân</span></div>
        <button type="button" className="sidebar-logout" aria-label="Đăng xuất" title="Đăng xuất" disabled={leaving} onClick={() => void signOut()}><Icon name="logout" /></button>
      </div>
    </aside>
    <div className="workspace-body">
      <header className="workspace-topbar">
        <div className="topbar-identity"><span className="topbar-mark"><Icon name={isProfile ? 'users' : 'grid'} /></span>
          <div className="topbar-title"><span>WORKSPACE / BA</span><strong>{isProfile ? 'Tài khoản cá nhân' : 'Không gian làm việc'}</strong></div>
        </div>
        <div className="topbar-ornament" aria-hidden="true"><span /><i /><span /><i /><span /></div>
      </header>
      <main className="workspace-main"><Outlet /></main>
      <footer className="workspace-footer"><span>Workspace BA Assistant</span><span>Từ yêu cầu đến sự rõ ràng.</span></footer>
    </div>
  </div>
}
