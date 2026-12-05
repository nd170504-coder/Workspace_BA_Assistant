import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router'
import { authApi, errorMessage } from '../api/client'
import type { RegistrationResult } from '../api/types'
import { AuthLayout } from '../components/AuthLayout'
import { Icon } from '../components/Icon'
import { Notice } from '../components/Notice'
import { PasswordField } from '../components/PasswordField'

export function RegisterPage() {
  const [displayName, setDisplayName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [pending, setPending] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [result, setResult] = useState<RegistrationResult | null>(null)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return
    if (!displayName.trim()) { setError('Vui lòng nhập tên hiển thị.'); return }
    if (password !== confirmation) { setError('Mật khẩu xác nhận chưa khớp.'); return }
    setPending(true)
    setError(null)
    try {
      const response = await authApi.register({ displayName: displayName.trim(), email: email.trim(), password })
      setResult(response)
      setPassword('')
      setConfirmation('')
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setPending(false)
    }
  }

  if (result) return <AuthLayout showTabs={false}>
    <div className="result-icon"><Icon name={result.emailConfirmationRequired ? 'mail' : 'check'} /></div>
    <header className="form-heading">
      <span className="section-label">BƯỚC ĐẦU ĐÃ HOÀN TẤT</span>
      <h2>{result.emailConfirmationRequired ? 'Kiểm tra hộp thư nhé.' : 'Bạn đã sẵn sàng.'}</h2>
      <p>{result.emailConfirmationRequired
        ? <>Nếu địa chỉ hợp lệ, hướng dẫn xác nhận sẽ được gửi đến <strong>{email}</strong>. Mở email và chọn xác nhận để tiếp tục.</>
        : 'Yêu cầu đăng ký đã được tiếp nhận. Bạn có thể đăng nhập để tiếp tục.'}</p>
    </header>
    {result.emailConfirmationRequired && <Notice tone="info">Hãy kiểm tra cả thư mục Spam. Nếu đã có tài khoản, bạn có thể đăng nhập ngay.</Notice>}
    <Link className="button button-primary" to="/login">Đến trang đăng nhập <Icon name="arrow" /></Link>
    <button className="button button-quiet" type="button" onClick={() => setResult(null)}>Dùng email khác</button>
  </AuthLayout>

  return <AuthLayout>
    <header className="form-heading"><span className="section-label">BẮT ĐẦU CÙNG WORKSPACE BA</span>
      <h2>Tạo không gian cho ý tưởng.</h2><p>Tạo tài khoản để cùng biến yêu cầu thành hiểu biết.</p></header>
    {error && <Notice>{error}</Notice>}
    <form className="auth-form" onSubmit={submit} aria-label="Tạo tài khoản">
      <div className="field"><label htmlFor="displayName">Tên hiển thị</label>
        <input id="displayName" name="displayName" autoComplete="name" value={displayName}
          onChange={event => setDisplayName(event.target.value)} required maxLength={100}
          disabled={pending} placeholder="Tên của bạn" /></div>
      <div className="field"><label htmlFor="email">Email</label>
        <input id="email" name="email" type="email" autoComplete="email" value={email}
          onChange={event => setEmail(event.target.value)} required maxLength={255}
          disabled={pending} placeholder="ban@congty.com" /></div>
      <PasswordField id="password" label="Mật khẩu" value={password} onChange={setPassword} newPassword disabled={pending} />
      <PasswordField id="confirmPassword" label="Xác nhận mật khẩu" value={confirmation} onChange={setConfirmation} newPassword disabled={pending} />
      <button className="button button-primary" type="submit" disabled={pending}>
        {pending ? <><span className="spinner" /> Đang tạo tài khoản…</> : <>Tạo tài khoản <Icon name="arrow" /></>}
      </button>
    </form>
    <p className="form-switch">Đã có tài khoản? <Link to="/login">Đăng nhập</Link></p>
  </AuthLayout>
}
