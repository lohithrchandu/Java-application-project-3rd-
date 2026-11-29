export const ORDER_STATUSES = {
  PAYMENT_PENDING: { label: 'Payment pending', tone: 'warning' },
  PLACED: { label: 'Order placed', tone: 'info' },
  ASSIGNED: { label: 'Courier assigned', tone: 'success' },
  PICKED_UP: { label: 'Picked up', tone: 'info' },
  DELIVERED: { label: 'Delivered', tone: 'success' },
  DELAYED: { label: 'Delayed', tone: 'warning' },
  REASSIGNING: { label: 'Finding another courier', tone: 'warning' },
  CANCELLED: { label: 'Cancelled', tone: 'danger' },
};

export const PARTNER_STATUSES = {
  AVAILABLE: { label: 'Available', tone: 'success' },
  BUSY: { label: 'Busy', tone: 'warning' },
  OFFLINE: { label: 'Offline', tone: 'neutral' },
};

export const CANCELABLE_ORDER_STATUSES = new Set([
  'PAYMENT_PENDING',
  'PLACED',
  'ASSIGNED',
  'REASSIGNING',
]);

const VALID_ROLES = new Set(['CUSTOMER', 'RESTAURANT', 'DELIVERY_PARTNER', 'ADMIN']);

export function formatMoney(value) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(Number(value || 0));
}

export function formatDate(value, options = { dateStyle: 'medium', timeStyle: 'short' }) {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return new Intl.DateTimeFormat(undefined, options).format(date);
}

export function nextCartQuantity(current, change) {
  return Math.max(0, Math.min(99, Number(current || 0) + change));
}

export function validatePassword(password) {
  if (password.length < 8) return 'Use at least 8 characters.';
  if (password.length > 100) return 'Use no more than 100 characters.';
  return '';
}

export function roleHomePath(role) {
  const paths = {
    CUSTOMER: '/app/customer/browse',
    RESTAURANT: '/app/restaurant/overview',
    DELIVERY_PARTNER: '/app/partner/overview',
    ADMIN: '/app/admin/overview',
  };
  return paths[role] || '/login';
}

export function canAccessRolePath(role, pathname) {
  const segment = {
    CUSTOMER: 'customer',
    RESTAURANT: 'restaurant',
    DELIVERY_PARTNER: 'partner',
    ADMIN: 'admin',
  }[role];
  if (!segment) return false;
  if (pathname === '/app' || pathname === '/app/') return true;
  return pathname.startsWith(`/app/${segment}/`) || pathname === `/app/${segment}`;
}

export function readSession(token) {
  if (!token) return null;
  try {
    const encoded = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    const padded = encoded.padEnd(Math.ceil(encoded.length / 4) * 4, '=');
    const claims = JSON.parse(decodeURIComponent(
      Array.from(atob(padded), (character) => `%${character.charCodeAt(0).toString(16).padStart(2, '0')}`).join(''),
    ));
    if (!claims.sub || !VALID_ROLES.has(claims.role)) return null;
    return { email: claims.sub, role: claims.role };
  } catch {
    return null;
  }
}
