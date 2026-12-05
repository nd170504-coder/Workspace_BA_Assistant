import type { ReactNode } from 'react'
import { Icon } from './Icon'

export function Notice({ children, tone = 'error' }: {
  children: ReactNode
  tone?: 'error' | 'success' | 'info'
}) {
  return <div className={'notice notice-' + tone} role={tone === 'error' ? 'alert' : 'status'}>
    <Icon name={tone === 'success' ? 'check' : 'info'} /><div>{children}</div>
  </div>
}
