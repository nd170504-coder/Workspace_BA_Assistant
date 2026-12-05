import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { errorMessage, jiraApi } from '../api/client'
import type { JiraConnection, JiraTokenType } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { Icon } from './Icon'
import { Notice } from './Notice'

export function JiraConnectForm({ workspaceId, connection, onClose, onSaved }: {
  workspaceId: string
  connection: JiraConnection
  onClose: () => void
  onSaved: (value: JiraConnection) => void
}) {
  const { authorized } = useAuth()
  const dialog = useRef<HTMLDialogElement>(null)
  const siteInput = useRef<HTMLInputElement>(null)
  const pendingRef = useRef(false)
  const [siteUrl, setSiteUrl] = useState(connection.siteUrl ?? '')
  const [email, setEmail] = useState('')
  const [apiToken, setApiToken] = useState('')
  const [tokenType, setTokenType] = useState<JiraTokenType>(connection.tokenType ?? 'UNSCOPED')
  const [pending, setPending] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const reconnecting = Boolean(connection.id)
  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    siteInput.current?.focus()
    return () => element?.close()
  }, [])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pendingRef.current) return
    const site = siteUrl.trim().replace(/\/$/, '')
    if (!/^https:\/\/[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.atlassian\.net$/i.test(site)) {
      setError('Nhập địa chỉ gốc dạng https://ten-team.atlassian.net, không kèm đường dẫn.'); return
    }
    if (!apiToken.trim() || !/^[\x21-\x7E]+$/.test(apiToken.trim())) {
      setError('Token không được để trống hoặc chứa khoảng trắng ở giữa.'); return
    }
    pendingRef.current = true
    setPending(true)
    setError(null)
    try {
      const result = await authorized(token => jiraApi.connect(token, workspaceId, {
        siteUrl: site, email: email.trim(), apiToken: apiToken.trim(), tokenType,
      }))
      setApiToken('')
      onSaved(result)
    } catch (failure) { setError(errorMessage(failure)) }
    finally { pendingRef.current = false; setPending(false) }
  }

  return <dialog ref={dialog} className="workspace-dialog jira-dialog" aria-labelledby="jira-connect-title"
    onCancel={event => { event.preventDefault(); if (!pendingRef.current) onClose() }}>
    <div className="dialog-top"><span className="jira-logo" aria-hidden="true"><Icon name="link" /></span>
      <button type="button" className="icon-button" aria-label="Đóng" disabled={pending} onClick={onClose}><Icon name="close" /></button></div>
    <span className="section-label">DỮ LIỆU TỪ ĐỘI NGŨ CỦA BẠN</span>
    <h2 id="jira-connect-title">{reconnecting ? 'Kết nối lại Jira' : 'Kết nối Jira'}</h2>
    <p className="dialog-description">Liên kết một site Jira để xem các Space mà tài khoản của bạn có quyền truy cập.</p>
    <form className="workspace-form" onSubmit={submit} aria-label="Thông tin kết nối Jira">
      {error && <Notice>{error}</Notice>}
      <div className="field"><label htmlFor="jira-site">Địa chỉ Jira</label>
        <input ref={siteInput} id="jira-site" type="url" required maxLength={255} value={siteUrl} readOnly={Boolean(connection.siteUrl)} disabled={pending}
          placeholder="https://ten-team.atlassian.net" onChange={event => setSiteUrl(event.target.value)} aria-describedby="jira-site-help" />
        <small id="jira-site-help">{connection.siteUrl ? 'Workspace này đã gắn với site trên. Bạn có thể thay tài khoản hoặc token.' : 'Chỉ nhập địa chỉ site, không kèm /jira/…'}</small></div>
      <div className="field"><label htmlFor="jira-email">Email Atlassian</label>
        <input id="jira-email" type="email" required maxLength={255} autoComplete="off" value={email} disabled={pending}
          onChange={event => setEmail(event.target.value)} placeholder="ban@congty.com" aria-describedby="jira-email-help" />
        <small id="jira-email-help">Email của tài khoản tạo token; có thể khác email đăng nhập ứng dụng.</small></div>
      <div className="field"><label htmlFor="jira-token">API token Jira</label>
        <input id="jira-token" type="password" required maxLength={4096} autoComplete="new-password" spellCheck={false} value={apiToken} disabled={pending}
          onChange={event => setApiToken(event.target.value)} placeholder="Dán API token của bạn" />
        <a className="jira-token-link" href="https://id.atlassian.com/manage-profile/security/api-tokens" target="_blank" rel="noreferrer">Tạo token trên Atlassian ↗</a></div>
      <fieldset className="jira-token-types" disabled={pending}><legend>Loại API token</legend>
        <label className={tokenType === 'UNSCOPED' ? 'selected' : ''}><input type="radio" name="jira-token-type" value="UNSCOPED" checked={tokenType === 'UNSCOPED'} onChange={() => setTokenType('UNSCOPED')} /><span><strong>Token thường</strong><small>Tạo bằng “Create API token”</small></span></label>
        <label className={tokenType === 'SCOPED' ? 'selected' : ''}><input type="radio" name="jira-token-type" value="SCOPED" checked={tokenType === 'SCOPED'} onChange={() => setTokenType('SCOPED')} /><span><strong>Token có scopes</strong><small>Tạo bằng “Create API token with scopes”</small></span></label>
      </fieldset>
      <div className="workspace-form-note"><Icon name="lock" /><span>Token được mã hóa khi lưu trên máy chủ. Bạn cần nhập lại token mỗi lần thay thông tin kết nối.</span></div>
      <div className="dialog-actions"><button type="button" className="button button-outline" disabled={pending} onClick={onClose}>Hủy</button>
        <button type="submit" className="button button-primary" disabled={pending}>{pending ? <><span className="spinner" />Đang kiểm tra…</> : <><Icon name="link" />Kiểm tra và kết nối</>}</button></div>
    </form>
  </dialog>
}
