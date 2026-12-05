import { Link } from 'react-router'

export function Brand({ light = false }: { light?: boolean }) {
  return <Link className={'brand' + (light ? ' brand-light' : '')} to="/" aria-label="Workspace BA Assistant - Trang chủ">
    <span className="brand-mark" aria-hidden="true"><span /><span /><span /><span /></span>
    <span>workspace<span className="brand-suffix"> / ba</span></span>
  </Link>
}
