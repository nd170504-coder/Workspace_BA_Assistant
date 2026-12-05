import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { ApiError, errorMessage, workspaceApi } from '../api/client'
import type { Workspace } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { Icon } from './Icon'
import { Notice } from './Notice'

export function WorkspaceForm({ workspace, onClose, onSaved }: {
  workspace?: Workspace
  onClose: () => void
  onSaved: (value: Workspace) => void
}) {
  const { authorized } = useAuth()
  const dialog = useRef<HTMLDialogElement>(null)
  const nameInput = useRef<HTMLInputElement>(null)
  const [name, setName] = useState(workspace?.name ?? '')
  const [description, setDescription] = useState(workspace?.description ?? '')
  const [pending, setPending] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const editing = Boolean(workspace)

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    nameInput.current?.focus()
    return () => element?.close()
  }, [])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return
    if (!name.trim()) { setError('Vui lòng nhập tên Workspace.'); return }
    setError(null)
    setPending(true)
    try {
      const input = { name: name.trim(), description: description.trim() }
      const saved = await authorized(token => workspace
        ? workspaceApi.update(token, workspace.id, input) : workspaceApi.create(token, input))
      onSaved(saved)
    } catch (failure) {
      setError(failure instanceof ApiError && failure.status === 403
        ? 'Bạn không có quyền thực hiện thao tác này. Hãy kiểm tra quyền hoặc trạng thái tài khoản.' : errorMessage(failure))
    } finally { setPending(false) }
  }

  return <dialog ref={dialog} className="workspace-dialog" aria-labelledby="workspace-form-title"
    onCancel={event => { event.preventDefault(); if (!pending) onClose() }}>
    <div className="dialog-top"><span className="workspace-symbol"><Icon name={editing ? 'edit' : 'plus'} /></span>
      <button className="icon-button" type="button" aria-label="Đóng" disabled={pending} onClick={onClose}><Icon name="close" /></button></div>
    <span className="section-label">{editing ? 'THIẾT LẬP WORKSPACE' : 'BẮT ĐẦU MỘT KHÔNG GIAN MỚI'}</span>
    <h2 id="workspace-form-title">{editing ? 'Chỉnh sửa Workspace' : 'Tạo Workspace'}</h2>
    <p className="dialog-description">{editing ? 'Cập nhật thông tin để đội ngũ dễ nhận diện không gian của bạn.' : 'Đặt tên cho nơi tập hợp dự án và yêu cầu của đội ngũ.'}</p>
    <form onSubmit={submit} className="workspace-form">
      {error && <Notice>{error}</Notice>}
      <div className="field"><label htmlFor="workspace-name">Tên Workspace <span aria-hidden="true">*</span></label>
        <input ref={nameInput} id="workspace-name" required maxLength={150} value={name} disabled={pending}
          onChange={event => setName(event.target.value)} placeholder="Ví dụ: Đội ngũ sản phẩm" />
        <small>Tên ngắn gọn, dễ nhận biết. Tối đa 150 ký tự.</small></div>
      <div className="field"><label htmlFor="workspace-description">Mô tả <span className="optional-label">Không bắt buộc</span></label>
        <textarea id="workspace-description" rows={4} maxLength={10000} value={description} disabled={pending}
          onChange={event => setDescription(event.target.value)} placeholder="Không gian này dành cho dự án hoặc mục tiêu nào?" />
        <small className="character-count">{description.length.toLocaleString('vi-VN')} / 10.000</small></div>
      {!editing && <div className="workspace-form-note"><Icon name="lock" /><span>Bạn sẽ là chủ sở hữu Workspace này. Chỉ thành viên mới có thể truy cập.</span></div>}
      <div className="dialog-actions"><button type="button" className="button button-outline" disabled={pending} onClick={onClose}>Hủy</button>
        <button className="button button-primary" type="submit" disabled={pending}>
          {pending ? <><span className="spinner" />Đang lưu…</> : editing ? 'Lưu thay đổi' : <><Icon name="plus" />Tạo Workspace</>}
        </button></div>
    </form>
  </dialog>
}
