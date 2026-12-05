import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { errorMessage } from '../api/client'
import { useAuth } from '../auth/useAuth'
import { AuthLayout } from '../components/AuthLayout'
import { Icon } from '../components/Icon'
import { Notice } from '../components/Notice'
import { PasswordField } from '../components/PasswordField'

export function LoginPage() {
  const { login, issue, notice: authNotice } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const notice = authNotice || (location.state as { notice?: string } | null)?.notice
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [pending, setPending] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return
    setError(null)
    setPending(true)
    try {
      await login({ email: email.trim(), password })
      setPassword('')
      navigate('/workspaces', { replace: true })
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setPending(false)
    }
  }

  return <AuthLayout>
    <header className="form-heading"><span className="section-label">KHÔNG GIAN CỦA BẠN</span>
      <h2>Chào mừng trở lại.</h2><p>Tiếp tục hành trình làm rõ yêu cầu cùng đội ngũ.</p></header>
    {notice && <Notice tone="info">{notice}</Notice>}
    {(error || issue) && <Notice>{error || issue}</Notice>}
    <form className="auth-form" onSubmit={submit} aria-label="Đăng nhập">
      <div className="field"><label htmlFor="email">Email</label>
        <input id="email" name="email" type="email" value={email} onChange={event => setEmail(event.target.value)}
          required maxLength={255} autoComplete="email" disabled={pending} placeholder="ban@congty.com" /></div>
      <PasswordField id="password" label="Mật khẩu" value={password} onChange={setPassword} disabled={pending} />
      <button className="button button-primary" type="submit" disabled={pending}>
        {pending ? <><span className="spinner" /> Đang đăng nhập…</> : <>Đăng nhập <Icon name="arrow" /></>}
      </button>
    </form>
    <p className="form-switch">Chưa có tài khoản? <Link to="/register">Bắt đầu tại đây <span aria-hidden="true">↗</span></Link></p>
    <div className="form-footnote"><span className="small-line" /> Mọi yêu cầu tốt đều bắt đầu từ một câu hỏi.</div>
  </AuthLayout>
}
