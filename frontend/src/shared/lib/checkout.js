export const initialCheckoutState = {
  status: 'idle',
  error: '',
  order: null,
};

export function checkoutReducer(state, event) {
  switch (event.type) {
    case 'START':
      return { status: 'preparing', error: '', order: null };
    case 'CHECKOUT_READY':
      return { status: 'opening', error: '', order: event.order };
    case 'PAYMENT_OPEN':
      return { ...state, status: 'processing' };
    case 'BACKEND_CONFIRMED':
      return event.payment?.status === 'CAPTURED'
        ? { ...state, status: 'paid', error: '' }
        : { ...state, status: 'failed', error: 'Payment was not confirmed by the server.' };
    case 'FAILED':
      return { ...state, status: 'failed', error: event.message || 'Payment failed. Please try again.' };
    case 'CANCELLED':
      return { ...state, status: 'cancelled', error: '' };
    case 'RETRY':
      return { ...state, status: 'preparing', error: '' };
    case 'RESET':
      return initialCheckoutState;
    default:
      return state;
  }
}
