import { useEffect, useState } from 'react'
import { BrowserRouter, Link, Navigate, Route, Routes } from 'react-router'
import { AuthProvider } from './auth/AuthProvider'
import { consumeEmailCallback } from './auth/callback'
import type { CallbackResult } from './auth/callback'
import { AuthLayout } from './components/AuthLayout'
import { GuestRoute, ProtectedRoute } from './components/RouteGuards'
import { CallbackPage } from './pages/CallbackPage'
import { LoginPage } from './pages/LoginPage'
import { ProfilePage } from './pages/ProfilePage'
import { RegisterPage } from './pages/RegisterPage'
import { WorkspaceLayout } from './components/WorkspaceLayout'
import { WorkspacesPage } from './pages/WorkspacesPage'
import { WorkspaceDetailPage } from './pages/WorkspaceDetailPage'
import './App.css'

export default function App({ callbackResult }: { callbackResult: CallbackResult }) {
  const [currentCallback, setCurrentCallback] = useState(callbackResult)
  useEffect(() => {
    const capture = () => {
      if (window.location.pathname === '/auth/callback'
        && (window.location.hash || window.location.search)) {
        setCurrentCallback(consumeEmailCallback())
      }
    }
    window.addEventListener('hashchange', capture)
    window.addEventListener('popstate', capture)
    return () => {
      window.removeEventListener('hashchange', capture)
      window.removeEventListener('popstate', capture)
    }
  }, [])
  return <BrowserRouter><AuthProvider><Routes>
    <Route path="/" element={<Navigate to="/workspaces" replace />} />
    <Route path="/login" element={<GuestRoute><LoginPage /></GuestRoute>} />
    <Route path="/register" element={<GuestRoute><RegisterPage /></GuestRoute>} />
    <Route path="/auth/callback" element={<CallbackPage result={currentCallback} />} />
    <Route path="/profile" element={<ProtectedRoute><ProfilePage /></ProtectedRoute>} />
    <Route path="/workspaces" element={<ProtectedRoute><WorkspaceLayout /></ProtectedRoute>}>
      <Route index element={<WorkspacesPage />} />
      <Route path=":id" element={<WorkspaceDetailPage />} />
    </Route>
    <Route path="*" element={<AuthLayout showTabs={false}>
      <header className="form-heading"><span className="section-label">404</span><h2>Trang này chưa có.</h2>
        <p>Quay lại để tiếp tục với không gian của bạn.</p></header>
      <Link className="button button-primary" to="/">Về trang chủ</Link>
    </AuthLayout>} />
  </Routes></AuthProvider></BrowserRouter>
}
