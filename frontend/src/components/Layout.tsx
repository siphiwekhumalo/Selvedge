import { NavLink, Outlet } from 'react-router-dom';
import { useAuth } from '../lib/auth';
import { Avatar, NavIcon } from './ui';

export function Layout() {
  const { user, logout, can } = useAuth();
  if (!user) return null;
  return (
    <div className="shell">
      <aside className="sidebar">
        <div className="brand">
          <span className="brand-mark">S</span>
          <span>
            <div className="brand-name">Selvedge</div>
            <div className="brand-product">Advice</div>
          </span>
        </div>
        <nav className="nav" aria-label="Main">
          <NavLink to="/clients">
            <NavIcon name="clients" /> Clients
          </NavLink>
          <NavLink to="/households">
            <NavIcon name="households" /> Households
          </NavLink>
          {(can('AUDIT_READ') || can('USER_MANAGE')) && <div className="nav-section">Practice</div>}
          {can('AUDIT_READ') && (
            <NavLink to="/audit">
              <NavIcon name="audit" /> Audit log
            </NavLink>
          )}
          {can('USER_MANAGE') && (
            <NavLink to="/team">
              <NavIcon name="team" /> Team
            </NavLink>
          )}
        </nav>
        <div className="sidebar-foot">
          <div className="firm-name">{user.firmName}</div>
          <div className="who">
            <Avatar name={user.fullName} />
            <div style={{ minWidth: 0, flex: 1 }}>
              <div className="who-name">{user.fullName}</div>
              <div className="who-role">{user.roleLabel}</div>
            </div>
          </div>
          <button
            className="btn btn-sm"
            style={{ marginTop: 12, width: '100%', justifyContent: 'center', background: 'transparent', color: '#dbe4f0', borderColor: 'rgba(255,255,255,.2)' }}
            onClick={logout}
          >
            Sign out
          </button>
        </div>
      </aside>
      <main className="main">
        <Outlet />
      </main>
    </div>
  );
}
