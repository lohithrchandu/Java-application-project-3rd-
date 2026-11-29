import { describe, expect, it } from 'vitest';
import {
  canAccessRolePath,
  CANCELABLE_ORDER_STATUSES,
  ORDER_STATUSES,
  formatDate,
  formatMoney,
  nextCartQuantity,
  readSession,
  roleHomePath,
  validatePassword,
} from './domain';

describe('shared app domain rules', () => {
  it('validates the password limits used by the registration API', () => {
    expect(validatePassword('short')).toMatch(/8 characters/);
    expect(validatePassword('a'.repeat(101))).toMatch(/100 characters/);
    expect(validatePassword('long-enough-password')).toBe('');
  });

  it('keeps cart quantities between zero and the backend maximum', () => {
    expect(nextCartQuantity(2, 1)).toBe(3);
    expect(nextCartQuantity(98, 1)).toBe(99);
    expect(nextCartQuantity(99, 1)).toBe(99);
    expect(nextCartQuantity(1, -1)).toBe(0);
  });

  it('routes each backend role to its own allowed dashboard entry', () => {
    expect(roleHomePath('CUSTOMER')).toBe('/app/customer/browse');
    expect(roleHomePath('RESTAURANT')).toBe('/app/restaurant/overview');
    expect(roleHomePath('DELIVERY_PARTNER')).toBe('/app/partner/overview');
    expect(roleHomePath('ADMIN')).toBe('/app/admin/overview');
    expect(roleHomePath('UNKNOWN')).toBe('/login');
  });

  it('prevents a valid session from entering a different role route', () => {
    expect(canAccessRolePath('CUSTOMER', '/app/customer/orders')).toBe(true);
    expect(canAccessRolePath('CUSTOMER', '/app/admin/overview')).toBe(false);
    expect(canAccessRolePath('ADMIN', '/app/admin/overview')).toBe(true);
    expect(canAccessRolePath('UNKNOWN', '/app/admin/overview')).toBe(false);
  });

  it('accepts a supported JWT role and rejects malformed or unsupported sessions', () => {
    const payload = btoa(JSON.stringify({ sub: 'person@example.com', role: 'CUSTOMER' }));
    expect(readSession(`header.${payload}.signature`)).toEqual({
      email: 'person@example.com',
      role: 'CUSTOMER',
    });
    const unsupported = btoa(JSON.stringify({ sub: 'person@example.com', role: 'UNKNOWN' }));
    expect(readSession(`header.${unsupported}.signature`)).toBeNull();
    expect(readSession('not-a-token')).toBeNull();
  });

  it('keeps every backend order state in one friendly-label map', () => {
    expect(Object.keys(ORDER_STATUSES).sort()).toEqual([
      'ASSIGNED',
      'CANCELLED',
      'DELAYED',
      'DELIVERED',
      'PAYMENT_PENDING',
      'PICKED_UP',
      'PLACED',
      'REASSIGNING',
    ]);
    expect(ORDER_STATUSES.PICKED_UP.label).toBe('Picked up');
    expect(CANCELABLE_ORDER_STATUSES.has('DELIVERED')).toBe(false);
    expect(CANCELABLE_ORDER_STATUSES.has('PLACED')).toBe(true);
  });

  it('formats INR and user-locale dates without throwing on missing values', () => {
    expect(formatMoney(1234.5)).toContain('1,234.5');
    expect(formatDate('2026-01-02')).not.toBe('—');
    expect(formatDate('not-a-date')).toBe('—');
    expect(formatDate(null)).toBe('—');
  });
});
