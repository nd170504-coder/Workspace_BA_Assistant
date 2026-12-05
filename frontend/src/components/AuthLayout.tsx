import type { ReactNode } from 'react'
import { Link, useLocation } from 'react-router'
import { Brand } from './Brand'
import { Icon } from './Icon'

export function AuthLayout({ children, showTabs = true }: { children: ReactNode; showTabs?: boolean }) {
  const { pathname } = useLocation()
  return <main className="auth-layout">
    <aside className="auth-story">
      <Brand light />
      <div className="story-content">
        <span className="eyebrow"><span className="status-dot" /> TỪ YÊU CẦU ĐẾN QUYẾT ĐỊNH</span>
        <h1>Hiểu nghiệp vụ.<br /><span>Thấy toàn cảnh.</span></h1>
        <p className="story-description">Một nơi để kết nối yêu cầu, truy vết quy tắc và cùng làm rõ những điều còn bỏ ngỏ.</p>
        <div className="analysis-preview" aria-label="Minh họa phân tích nghiệp vụ">
          <div className="preview-top"><span><Icon name="file" /> Bản phân tích yêu cầu</span><span className="preview-label">MINH HỌA</span></div>
          <div className="preview-row"><span className="preview-node" /><div><strong>Quản lý lịch khám</strong><small>Nhóm chức năng · Đặt và hủy lịch</small></div></div>
          <div className="preview-connection" />
          <div className="preview-rule"><span className="rule-indicator" /><div><strong>Làm rõ điều kiện hủy lịch</strong><small>Đối chiếu quy tắc với yêu cầu gốc</small></div><span className="source-count">2 nguồn</span></div>
          <div className="preview-bottom"><span className="tiny-check"><Icon name="check" /></span> Mỗi nhận định đều có căn cứ.</div>
        </div>
        <div className="story-features"><span><Icon name="check" /> Truy vết nguồn</span><span><Icon name="check" /> Làm rõ yêu cầu</span></div>
      </div>
      <p className="story-footer">Workspace BA Assistant <span>Rõ yêu cầu. Vững quyết định.</span></p>
    </aside>
    <section className="auth-main">
      <div className="mobile-brand"><Brand /></div>
      <div className="auth-form-wrap">
        {showTabs && <nav className="auth-tabs" aria-label="Tài khoản">
          <Link className={pathname === '/login' ? 'active' : ''} to="/login">Đăng nhập</Link>
          <Link className={pathname === '/register' ? 'active' : ''} to="/register">Tạo tài khoản</Link>
        </nav>}
        {children}
      </div>
      <footer className="auth-footer"><Icon name="lock" /> Không gian riêng cho kiến thức của bạn.</footer>
    </section>
  </main>
}
