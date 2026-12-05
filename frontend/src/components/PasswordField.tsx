import { useState } from 'react'
import { Icon } from './Icon'

export function PasswordField({ id, label, value, onChange, newPassword = false, disabled = false }: {
  id: string
  label: string
  value: string
  onChange: (value: string) => void
  newPassword?: boolean
  disabled?: boolean
}) {
  const [visible, setVisible] = useState(false)
  return <div className="field">
    <label htmlFor={id}>{label}</label>
    <div className="password-input">
      <input id={id} name={id} type={visible ? 'text' : 'password'} value={value}
        onChange={event => onChange(event.target.value)} required minLength={newPassword ? 8 : undefined}
        maxLength={1024} autoComplete={newPassword ? 'new-password' : 'current-password'}
        disabled={disabled} placeholder={newPassword ? 'Ít nhất 8 ký tự' : 'Nhập mật khẩu của bạn'} />
      <button type="button" className="password-toggle" onClick={() => setVisible(!visible)}
        aria-label={(visible ? 'Ẩn ' : 'Hiện ') + label.toLowerCase()} aria-pressed={visible}>
        <Icon name={visible ? 'eyeOff' : 'eye'} />
      </button>
    </div>
  </div>
}
