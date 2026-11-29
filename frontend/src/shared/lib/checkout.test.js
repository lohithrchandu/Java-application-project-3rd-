import { describe, expect, it } from 'vitest';
import { checkoutReducer, initialCheckoutState } from './checkout';

describe('checkout confirmation state', () => {
  it('moves through preparation and payment before backend confirmation', () => {
    const preparing = checkoutReducer(initialCheckoutState, { type: 'START' });
    const opening = checkoutReducer(preparing, {
      type: 'CHECKOUT_READY',
      order: { orderNumber: 'FD-1' },
    });
    const processing = checkoutReducer(opening, { type: 'PAYMENT_OPEN' });

    expect(preparing.status).toBe('preparing');
    expect(opening.status).toBe('opening');
    expect(processing.status).toBe('processing');
    expect(checkoutReducer(processing, {
      type: 'BACKEND_CONFIRMED',
      payment: { status: 'CAPTURED' },
    }).status).toBe('paid');
  });

  it('never marks an unconfirmed or failed payment as paid', () => {
    const processing = { ...initialCheckoutState, status: 'processing' };
    const unconfirmed = checkoutReducer(processing, {
      type: 'BACKEND_CONFIRMED',
      payment: { status: 'AUTHORIZED' },
    });
    const failed = checkoutReducer(processing, { type: 'FAILED', message: 'Declined by provider.' });

    expect(unconfirmed.status).toBe('failed');
    expect(unconfirmed.error).toMatch(/not confirmed/);
    expect(failed.status).toBe('failed');
    expect(failed.error).toBe('Declined by provider.');
  });

  it('preserves explicit cancellation and retry states', () => {
    const cancelled = checkoutReducer(initialCheckoutState, { type: 'CANCELLED' });
    const retried = checkoutReducer(cancelled, { type: 'RETRY' });
    expect(cancelled.status).toBe('cancelled');
    expect(retried.status).toBe('preparing');
  });
});
