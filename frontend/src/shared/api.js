const BASE = (import.meta.env.VITE_API_URL || 'http://localhost:8080/api').replace(/\/$/, '');
let token = localStorage.getItem('food_token') || '';

export function setToken(value) {
  token = value || '';
  if (token) localStorage.setItem('food_token', token);
  else localStorage.removeItem('food_token');
}

export function getToken() {
  return token;
}

export async function request(path, options = {}) {
  const hadToken = Boolean(token);
  const headers = {
    ...(options.body ? { 'Content-Type': 'application/json' } : {}),
    ...options.headers,
  };
  if (token) headers.Authorization = `Bearer ${token}`;

  const response = await fetch(`${BASE}${path}`, { ...options, headers });
  if (response.status === 401 && hadToken) {
    window.dispatchEvent(new CustomEvent('auth:expired'));
  }
  if (response.status === 204) return null;

  const contentType = response.headers.get('content-type') || '';
  const payload = contentType.includes('json') ? await response.json() : await response.text();
  if (!response.ok) {
    const details = Array.isArray(payload?.details) ? ` ${payload.details.join(' ')}` : '';
    const message = typeof payload === 'string'
      ? payload
      : `${payload.message || payload.error || 'Something went wrong.'}${details}`;
    const error = new Error(message);
    error.status = response.status;
    throw error;
  }
  return payload;
}

export const api = {
  login: (data) => request('/auth/login', { method: 'POST', body: JSON.stringify(data) }),
  register: (kind, data) => request(
    `/auth/register${kind === 'CUSTOMER' ? '' : kind === 'RESTAURANT' ? '/restaurant' : '/partner'}`,
    { method: 'POST', body: JSON.stringify(data) },
  ),
  restaurants: () => request('/restaurants'),
  mine: () => request('/restaurants/mine'),
  restaurantOrders: () => request('/restaurants/mine/orders'),
  menu: (id) => request(`/restaurants/${id}/menu`),
  createRestaurant: (data) => request('/restaurants', { method: 'POST', body: JSON.stringify(data) }),
  updateRestaurant: (id, data) => request(`/restaurants/${id}`, { method: 'PUT', body: JSON.stringify(data) }),
  deleteRestaurant: (id) => request(`/restaurants/${id}`, { method: 'DELETE' }),
  addMenu: (id, data) => request(`/restaurants/${id}/menu`, { method: 'POST', body: JSON.stringify(data) }),
  updateMenu: (restaurantId, menuId, data) => request(
    `/restaurants/${restaurantId}/menu/${menuId}`,
    { method: 'PUT', body: JSON.stringify(data) },
  ),
  deleteMenu: (restaurantId, menuId) => request(`/restaurants/${restaurantId}/menu/${menuId}`, { method: 'DELETE' }),
  cart: () => request('/cart'),
  addCart: (menuItemId, quantity = 1) => request('/cart/items', {
    method: 'POST',
    body: JSON.stringify({ menuItemId, quantity }),
  }),
  removeCart: (id) => request(`/cart/items/${id}`, { method: 'DELETE' }),
  checkout: () => request('/checkout', { method: 'POST' }),
  simulatePayment: (data) => request('/payments/simulate', { method: 'POST', body: JSON.stringify(data) }),
  paymentRecords: (orderId) => request(`/orders/${orderId}/payment`),
  orders: () => request('/orders'),
  cancelOrder: (id) => request(`/orders/${id}/cancel`, { method: 'POST' }),
  deliveryAddress: () => request('/customers/me/delivery-address'),
  saveDeliveryAddress: (data) => request('/customers/me/delivery-address', {
    method: 'PUT',
    body: JSON.stringify(data),
  }),
  tracking: (id) => request(`/orders/${id}/tracking`),
  shareLocation: (id, latitude, longitude) => request(`/partners/me/orders/${id}/location`, {
    method: 'POST',
    body: JSON.stringify({ latitude, longitude }),
  }),
  partners: () => request('/partners'),
  myPartner: () => request('/partners/me'),
  partnerOrders: () => request('/partners/me/orders'),
  partnerStatus: (status) => request('/partners/me/status', {
    method: 'PATCH',
    body: JSON.stringify({ status }),
  }),
  partnerOrderStatus: (orderId, status) => request(`/partners/me/orders/${orderId}/status`, {
    method: 'PATCH',
    body: JSON.stringify({ status }),
  }),
  adminStatus: (id, status) => request(`/admin/partners/${id}/status`, {
    method: 'PATCH',
    body: JSON.stringify({ status }),
  }),
  adminRestaurants: () => request('/admin/restaurants'),
  adminCustomers: () => request('/admin/customers'),
  adminOrders: () => request('/admin/orders'),
  adminPayments: () => request('/admin/payments'),
  adminSettings: () => request('/admin/settings'),
  adminOverview: () => request('/admin/overview'),
  allocationStrategy: (strategy) => request('/admin/allocation-strategy', {
    method: 'PUT',
    body: JSON.stringify({ strategy }),
  }),
  deliveryFeeStrategy: (strategy) => request('/admin/delivery-fee-strategy', {
    method: 'PUT',
    body: JSON.stringify({ strategy }),
  }),
};
