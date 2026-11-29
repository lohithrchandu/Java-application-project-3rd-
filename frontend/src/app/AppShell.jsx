import { useEffect, useState } from 'react';
import { NavLink, useLocation } from 'react-router-dom';
import { Avatar, Button } from '../shared/components';

const NAVIGATION = {
  CUSTOMER: [
    { path: '/app/customer/browse', label: 'Discover', icon: '⌕' },
    { path: '/app/customer/cart', label: 'Your cart', icon: '+' },
    { path: '/app/customer/orders', label: 'Your orders', icon: '↗' },
  ],
  RESTAURANT: [
    { path: '/app/restaurant/overview', label: 'Overview', icon: '◫' },
    { path: '/app/restaurant/menu', label: 'Menu studio', icon: '▤' },
  ],
  DELIVERY_PARTNER: [
    { path: '/app/partner/overview', label: 'My dashboard', icon: '⌖' },
    { path: '/app/partner/orders', label: 'Delivery queue', icon: '↗' },
  ],
  ADMIN: [
    { path: '/app/admin/overview', label: 'Overview', icon: '◫' },
    { path: '/app/admin/restaurants', label: 'Restaurants', icon: '⌂' },
    { path: '/app/admin/partners', label: 'Delivery partners', icon: '⌖' },
  ],
};

/** Shared desktop sidebar and mobile bottom navigation. */
export default function AppShell({ session, onSignOut, children }) {
  const location = useLocation();
  const navigation = NAVIGATION[session.role] || [];
  const userName = localStorage.getItem('food_email') || session.email || 'User';
  const [cartCount, setCartCount] = useState(0);

  useEffect(() => {
    function updateCount(event) {
      setCartCount(event.detail?.count || 0);
    }
    window.addEventListener('cart:updated', updateCount);
    return () => window.removeEventListener('cart:updated', updateCount);
  }, []);

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <a className="sidebar-brand" href={navigation[0]?.path || '/login'} aria-label="Gather home">
          <span className="brand-mark" aria-hidden="true">g</span>
          <span>gather</span>
          <small>FOOD, FOUND.</small>
        </a>
        <span className="workspace-label">WORKSPACE</span>
        <nav className="side-nav" aria-label="Main navigation">
          {navigation.map((item) => (
            <NavLink
              key={item.path}
              to={item.path}
              className={({ isActive }) => isActive ? 'active' : ''}
              aria-current={location.pathname === item.path ? 'page' : undefined}
            >
              <span className="nav-icon" aria-hidden="true">{item.icon}</span>
              <span>{item.label}</span>
              {item.label === 'Your cart' && cartCount > 0 ? <span className="nav-count">{cartCount}</span> : null}
            </NavLink>
          ))}
        </nav>
        {import.meta.env.DEV ? <a className="demo-link" href="/__dev/components">Component preview</a> : null}
        <div className="sidebar-bottom">
          <div className="help-card">
            <span className="help-spark" aria-hidden="true">✳</span>
            <strong>Good food has a way of bringing us together.</strong>
            <small>Gather · Food, thoughtfully delivered</small>
          </div>
          <div className="side-user">
            <Avatar name={userName} />
            <div className="user-copy">
              <strong>{userName}</strong>
              <span>{session.role.replace(/_/g, ' ').toLowerCase()}</span>
            </div>
            <Button variant="icon" aria-label="Sign out" title="Sign out" onClick={onSignOut}>↗</Button>
          </div>
        </div>
      </aside>
      <main className="main-area">
        <header className="topbar">
          <div>
            <a className="mobile-brand" href={navigation[0]?.path || '/login'}>
              <span className="brand-mark" aria-hidden="true">g</span> gather
            </a>
            <span className="breadcrumb">{session.role.replace(/_/g, ' ')} <b>/</b> {pageTitle(location.pathname)}</span>
          </div>
          <div className="topbar-right">
            <span className="live-indicator"><i aria-hidden="true" /> Signed in</span>
            <Button variant="icon" aria-label="Sign out" title="Sign out" onClick={onSignOut}>
              <Avatar name={userName} className="top-avatar" />
            </Button>
          </div>
        </header>
        {children}
        <footer className="app-footer">
          <span>GATHER · GOOD FOOD, THOUGHTFULLY DELIVERED</span>
          <span>Food, found.</span>
        </footer>
      </main>
    </div>
  );
}

function pageTitle(path) {
  const last = path.split('/').filter(Boolean).pop() || 'overview';
  const titles = {
    browse: 'Discover',
    cart: 'Your cart',
    checkout: 'Checkout',
    orders: 'Your orders',
    overview: 'Overview',
    menu: 'Menu studio',
    restaurants: 'Restaurants',
    partners: 'Delivery partners',
  };
  return titles[last] || (last === 'customer' ? 'Discover' : 'Restaurant');
}
