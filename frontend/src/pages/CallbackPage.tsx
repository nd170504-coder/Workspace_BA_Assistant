import { Link } from 'react-router'
import type { CallbackResult } from '../auth/callback'
import { AuthLayout } from '../components/AuthLayout'
import { Icon } from '../components/Icon'
import { Notice } from '../components/Notice'

export function CallbackPage({ result }: { result: CallbackResult }) {
  const confirmed = result.status === 'confirmed'
  const failed = result.status === 'failed' || result.status === 'expired'
  return <AuthLayout showTabs={false}>
    <div className={'result-icon' + (failed ? ' result-icon-warning' : '')}><Icon name={confirmed ? 'check' : 'mail'} /></div>
    <header className="form-heading">
      <span className="section-label">XÁC NHẬN EMAIL</span>
      <h2>{confirmed ? 'Email đã được xác nhận.' : failed ? 'Liên kết chưa hợp lệ.' : 'Tiếp tục đăng nhập.'}</h2>
      <p>{confirmed
        ? 'Cảm ơn bạn đã xác nhận. Đăng nhập bằng email và mật khẩu để bắt đầu.'
        : result.status === 'expired'
          ? 'Liên kết có thể đã hết hạn hoặc được sử dụng. Hãy thử đăng nhập nếu bạn đã xác nhận trước đó.'
          : failed
            ? 'Không thể hoàn tất xác nhận qua liên kết này. Bạn có thể thử đăng nhập hoặc đăng ký lại.'
            : 'Nếu bạn vừa xác nhận email, hãy đăng nhập để kiểm tra và tiếp tục.'}</p>
    </header>
    {failed && <Notice tone="info">Bạn không cần sao chép bất kỳ token hay đường dẫn nào.</Notice>}
    <Link className="button button-primary" to="/login">Đến trang đăng nhập <Icon name="arrow" /></Link>
    {failed && <Link className="button button-quiet" to="/register">Về trang đăng ký</Link>}
  </AuthLayout>
}
