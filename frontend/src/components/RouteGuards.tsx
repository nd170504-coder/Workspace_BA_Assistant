import type { ReactNode } from 'react'
import { Link, Navigate } from 'react-router'
import { useAuth } from '../auth/useAuth'
import { Brand } from './Brand'
import { Notice } from './Notice'

export function LoadingScreen() {
  return <main className="loading-screen"><Brand /><span className="spinner" /><p>Đang kiểm tra phiên đăng nhập…</p></main>
}

export function GuestRoute({ children }: { children: ReactNode }) {
  const { status } = useAuth()
  if (status === 'loading') return <LoadingScreen />
  if (status === 'authenticated') return <Navigate to="/workspaces" replace />
  return children
}

export function ProtectedRoute({ children }: { children: ReactNode }) {
  const { status, issue, retry } = useAuth()
  if (status === 'loading') return <LoadingScreen />
  if (status === 'unavailable') {
    return <main className="loading-screen"><Brand />
      <div className="connection-card">
        <h1>Chưa thể khôi phục phiên</h1>
        <Notice>{issue || 'Không thể kết nối máy chủ.'}</Notice>
        <button className="button button-primary" onClick={() => void retry()}>Thử lại</button>
        <Link className="text-link" to="/login">Về trang đăng nhập</Link>
      </div>
    </main>
  }
  if (status !== 'authenticated') return <Navigate to="/login" replace />
  return children
}
