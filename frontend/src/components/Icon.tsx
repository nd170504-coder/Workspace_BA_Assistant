const paths = {
  arrow: 'M5 12h14m-6-6 6 6-6 6',
  check: 'm5 12 4 4L19 6',
  mail: 'M4 5h16v14H4zM4 6l8 7 8-7',
  lock: 'M6 10h12v10H6zM8 10V7a4 4 0 0 1 8 0v3',
  logout: 'M9 4H4v16h5m5-13 5 5-5 5m-6-5h11',
  refresh: 'M20 7v5h-5M4 17v-5h5m10-4A8 8 0 0 0 5 6m0 10a8 8 0 0 0 14 2',
  file: 'M6 3h8l4 4v14H6zM14 3v5h4M9 12h6m-6 4h6',
  eye: 'M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12Zm13 0a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z',
  eyeOff: 'm3 3 18 18M10 5a12 12 0 0 1 2 0c6 0 10 7 10 7a19 19 0 0 1-4 4M6 6a22 22 0 0 0-4 6s4 7 10 7a13 13 0 0 0 4-1M10 10a3 3 0 0 0 4 4',
  info: 'M12 8h.01M12 11v6M22 12A10 10 0 1 1 2 12a10 10 0 0 1 20 0Z',
} as const

export function Icon({ name, className = '' }: { name: keyof typeof paths; className?: string }) {
  return <svg className={'icon ' + className} viewBox="0 0 24 24" fill="none" stroke="currentColor"
    strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
    <path d={paths[name]} />
  </svg>
}
