import { useCallback, useEffect, useReducer, useState } from 'react';
import { Link, Navigate, Route, Routes, useNavigate, useParams } from 'react-router-dom';
import { api } from '../../shared/api';
import {
  Avatar,
  Button,
  Card,
  EmptyState,
  ErrorState,
  FormField,
  Modal,
  QuantityStepper,
  Skeleton,
  StatusBadge,
  Timeline,
  useToast,
} from '../../shared/components';
import { useOrderTracking } from '../../shared/hooks/useOrderTracking';
import { CANCELABLE_ORDER_STATUSES, formatDate, formatMoney } from '../../shared/lib/domain';
import { checkoutReducer, initialCheckoutState } from '../../shared/lib/checkout';
import TrackingMap from '../../TrackingMap';

/** Customer routes share API-backed cart, address, restaurant, and order state. */
export default function CustomerPage() {
  const [restaurants, setRestaurants] = useState([]);
  const [cart, setCart] = useState({ items: [], subtotal: 0 });
  const [orders, setOrders] = useState([]);
  const [address, setAddress] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [busyAction, setBusyAction] = useState('');
  const toast = useToast();

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [restaurantList, currentCart, currentOrders, currentAddress] = await Promise.all([
        api.restaurants(),
        api.cart(),
        api.orders(),
        api.deliveryAddress().catch((cause) => {
          if (cause.status === 404) return null;
          throw cause;
        }),
      ]);
      setRestaurants(restaurantList);
      setCart(currentCart);
      setOrders(currentOrders);
      setAddress(currentAddress);
      window.dispatchEvent(new CustomEvent('cart:updated', {
        detail: { count: currentCart.items.reduce((total, item) => total + item.quantity, 0) },
      }));
    } catch (cause) {
      setError(cause.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  async function addItem(menuItemId, quantity = 1) {
    if (busyAction) return;
    setBusyAction('cart');
    try {
      const updatedCart = await api.addCart(menuItemId, quantity);
      setCart(updatedCart);
      window.dispatchEvent(new CustomEvent('cart:updated', {
        detail: { count: updatedCart.items.reduce((total, item) => total + item.quantity, 0) },
      }));
      toast('Added to your cart.');
    } catch (cause) {
      setError(cause.message);
    } finally {
      setBusyAction('');
    }
  }

  async function removeItem(menuItemId) {
    if (busyAction) return;
    setBusyAction(`remove:${menuItemId}`);
    try {
      const updatedCart = await api.removeCart(menuItemId);
      setCart(updatedCart);
      window.dispatchEvent(new CustomEvent('cart:updated', {
        detail: { count: updatedCart.items.reduce((total, item) => total + item.quantity, 0) },
      }));
    } catch (cause) {
      setError(cause.message);
    } finally {
      setBusyAction('');
    }
  }

  async function saveAddress(value) {
    if (busyAction) return;
    setBusyAction('address');
    try {
      const saved = await api.saveDeliveryAddress(value);
      setAddress(saved);
      toast('Delivery address saved.');
    } finally {
      setBusyAction('');
    }
  }

  async function cancelOrder(orderId) {
    if (busyAction) return;
    setBusyAction(`cancel:${orderId}`);
    try {
      await api.cancelOrder(orderId);
      setOrders(await api.orders());
      toast('Order cancelled.');
    } catch (cause) {
      setError(cause.message);
    } finally {
      setBusyAction('');
    }
  }

  return (
    <Routes>
      <Route path="browse" element={
        <BrowsePage restaurants={restaurants} loading={loading} error={error} onRetry={load} onAdd={addItem} busy={busyAction === 'cart'} />
      } />
      <Route path="restaurants/:restaurantId" element={
        <RestaurantDetail loading={loading} error={error} onRetry={load} onAdd={addItem} busy={busyAction === 'cart'} />
      } />
      <Route path="cart" element={
        <CartPage
          cart={cart}
          address={address}
          loading={loading}
          error={error}
          onRetry={load}
          onSaveAddress={saveAddress}
          onRemove={removeItem}
          onAdd={addItem}
          busyAction={busyAction}
        />
      } />
      <Route path="checkout" element={
        <CheckoutPage cart={cart} address={address} loading={loading} error={error} onRetry={load} onReload={load} />
      } />
      <Route path="orders" element={
        <OrdersPage orders={orders} loading={loading} error={error} onRetry={load} onCancel={cancelOrder} busyAction={busyAction} />
      } />
      <Route path="orders/:orderId/tracking" element={<TrackingPage />} />
      <Route index element={<Navigate to="browse" replace />} />
      <Route path="*" element={<Navigate to="browse" replace />} />
    </Routes>
  );
}

function BrowsePage({ restaurants, loading, error, onRetry, onAdd, busy }) {
  const [search, setSearch] = useState('');
  const [openOnly, setOpenOnly] = useState(false);
  const normalizedSearch = search.trim().toLocaleLowerCase();
  const filtered = restaurants.filter((restaurant) => (
    restaurant.name.toLocaleLowerCase().includes(normalizedSearch)
    && (!openOnly || restaurant.open)
  ));

  return (
    <section className="page-content customer-home">
      <div className="welcome-hero">
        <div className="hero-copy">
          <span className="eyebrow">Good food, good mood</span>
          <h1>Something good is <em>cooking.</em></h1>
          <p>Find nearby restaurants and see what is on their menu.</p>
          <FormField label="Search restaurants" className="hero-search-field">
            {({ id }) => (
              <input
                id={id}
                type="search"
                value={search}
                onChange={(event) => setSearch(event.target.value)}
                placeholder="Restaurant name"
              />
            )}
          </FormField>
        </div>
        <div className="hero-art" aria-hidden="true"><span>◉</span></div>
      </div>
      <div className="section-heading browse-heading">
        <div>
          <span className="eyebrow">From the neighborhood</span>
          <h2>Restaurants</h2>
        </div>
        <label className="filter-checkbox">
          <input type="checkbox" checked={openOnly} onChange={(event) => setOpenOnly(event.target.checked)} />
          <span>Open now</span>
        </label>
      </div>
      {error ? <ErrorState message={error} onRetry={onRetry} /> : null}
      {loading ? <Skeleton className="restaurant-skeleton-grid" lines={6} /> : filtered.length ? (
        <div className="restaurant-grid">
          {filtered.map((restaurant) => (
            <RestaurantCard key={restaurant.id} restaurant={restaurant} />
          ))}
        </div>
      ) : (
        <EmptyState title={search ? 'No matching restaurants' : 'No restaurants available'}>
          {search ? 'Try another restaurant name.' : 'There are no open restaurants in the current API response.'}
        </EmptyState>
      )}
    </section>
  );
}

function RestaurantCard({ restaurant }) {
  return (
    <Link className="restaurant-card" to={`/app/customer/restaurants/${restaurant.id}`}>
      <div className={`restaurant-art artwork-${nameHue(restaurant.name) % 5}`}>
        <Avatar name={restaurant.name} className="restaurant-monogram" />
        <StatusBadge status={restaurant.open ? 'AVAILABLE' : 'OFFLINE'} />
      </div>
      <div className="restaurant-meta">
        <strong>{restaurant.name}</strong>
        <span>{restaurant.open ? 'Open now' : 'Closed'}</span>
      </div>
    </Link>
  );
}

function RestaurantDetail({ loading, error, onRetry, onAdd, busy }) {
  const { restaurantId } = useParams();
  const [restaurant, setRestaurant] = useState(null);
  const [menu, setMenu] = useState([]);
  const [menuLoading, setMenuLoading] = useState(true);
  const [menuError, setMenuError] = useState('');

  useEffect(() => {
    let active = true;
    setMenuLoading(true);
    setMenuError('');
    Promise.all([api.restaurants(), api.menu(restaurantId)])
      .then(([restaurants, items]) => {
        if (!active) return;
        setRestaurant(restaurants.find((item) => item.id === restaurantId) || {
          id: restaurantId,
          name: 'Restaurant',
          open: false,
        });
        setMenu(items);
      })
      .catch((cause) => {
        if (active) setMenuError(cause.message);
      })
      .finally(() => {
        if (active) setMenuLoading(false);
      });
    return () => { active = false; };
  }, [restaurantId]);

  if (loading && !restaurant) return <main className="page-content"><Skeleton lines={5} /></main>;
  if (error && !restaurant) return <main className="page-content"><ErrorState message={error} onRetry={onRetry} /></main>;

  return (
    <section className="page-content">
      <Link className="back-link" to="/app/customer/browse">← All restaurants</Link>
      <Card className="detail-hero">
        <Avatar name={restaurant?.name} className="detail-avatar" />
        <div>
          <span className="eyebrow">Restaurant</span>
          <h1>{restaurant?.name}</h1>
          <StatusBadge status={restaurant?.open ? 'AVAILABLE' : 'OFFLINE'} />
        </div>
      </Card>
      <div className="section-heading menu-heading"><h2>Menu</h2></div>
      {menuError ? <ErrorState message={menuError} onRetry={() => {
        setMenuError('');
        setMenuLoading(true);
        api.menu(restaurantId).then(setMenu).catch((cause) => setMenuError(cause.message)).finally(() => setMenuLoading(false));
      }} /> : null}
      {menuLoading ? <Skeleton lines={4} /> : menu.length ? (
        <div className="menu-grid">
          {menu.map((item, index) => (
            <MenuItem key={item.id} item={item} index={index} open={restaurant?.open} onAdd={onAdd} busy={busy} />
          ))}
        </div>
      ) : <EmptyState title="No menu items yet">This restaurant has not added items to its menu.</EmptyState>}
    </section>
  );
}

function MenuItem({ item, index, open, onAdd, busy }) {
  return (
    <Card className={`menu-item ${item.available ? '' : 'menu-item-unavailable'}`}>
      <div className={`menu-item-art art-${index % 4}`} aria-hidden="true">{item.name.slice(0, 1).toUpperCase()}</div>
      <div className="menu-item-copy">
        <strong>{item.name}</strong>
        <span>{formatMoney(item.price)}</span>
        {!item.available ? <StatusBadge status="OFFLINE" /> : null}
      </div>
      <Button
        variant="secondary"
        aria-label={`Add ${item.name} to cart`}
        disabled={!item.available || !open || busy}
        loading={busy}
        onClick={() => onAdd(item.id)}
      >
        Add
      </Button>
    </Card>
  );
}

function CartPage({ cart, address, loading, error, onRetry, onSaveAddress, onRemove, onAdd, busyAction }) {
  const [addressError, setAddressError] = useState('');
  const navigate = useNavigate();
  const items = cart?.items || [];
  return (
    <section className="page-content">
      <div className="section-heading"><div><span className="eyebrow">Your selection</span><h1>Your cart</h1></div></div>
      {error ? <ErrorState message={error} onRetry={onRetry} /> : null}
      {loading ? <Skeleton lines={5} /> : (
        <>
          <AddressEditor
            address={address}
            busy={busyAction === 'address'}
            error={addressError}
            onError={setAddressError}
            onSave={onSaveAddress}
          />
          {!items.length ? (
            <EmptyState title="Your cart is waiting">
              Browse restaurants and add an available menu item to get started.
              <Button onClick={() => navigate('/app/customer/browse')}>Browse restaurants</Button>
            </EmptyState>
          ) : (
            <div className="cart-layout">
              <Card className="cart-lines">
                {items.map((item) => (
                  <div className="cart-line" key={item.menuItemId}>
                    <Avatar name={item.name} />
                    <div className="cart-line-info">
                      <strong>{item.name}</strong>
                      <span>{formatMoney(item.unitPrice)} each</span>
                      <QuantityStepper
                        value={item.quantity}
                        canDecrease={item.quantity === 1}
                        disabled={busyAction !== ''}
                        onDecrease={() => onRemove(item.menuItemId)}
                        onIncrease={(nextValue) => onAdd(item.menuItemId, nextValue - item.quantity)}
                      />
                      {item.quantity > 1 ? <span className="field-note">The current API does not support decreasing a quantity; removing the item removes the full line.</span> : null}
                    </div>
                    <strong>{formatMoney(item.unitPrice * item.quantity)}</strong>
                    <Button
                      variant="icon"
                      aria-label={`Remove ${item.name} from cart`}
                      loading={busyAction === `remove:${item.menuItemId}`}
                      disabled={busyAction !== '' && busyAction !== `remove:${item.menuItemId}`}
                      onClick={() => onRemove(item.menuItemId)}
                    >
                      ×
                    </Button>
                  </div>
                ))}
              </Card>
              <Card className="checkout-card">
                <span className="eyebrow">Order summary</span>
                <div className="summary-total"><span>Subtotal</span><strong>{formatMoney(cart.subtotal)}</strong></div>
                <div className="summary-total"><span>Delivery fee</span><strong>Calculated at checkout</strong></div>
                <Button
                  className="button-wide"
                  disabled={!address || busyAction !== ''}
                  onClick={() => navigate('/app/customer/checkout')}
                >
                  Continue to checkout
                </Button>
                {!address ? <p className="field-note">Save a delivery address above before checkout.</p> : null}
              </Card>
            </div>
          )}
        </>
      )}
    </section>
  );
}

function AddressEditor({ address, busy, error, onError, onSave }) {
  const [draft, setDraft] = useState(() => addressToDraft(address));
  const [locationBusy, setLocationBusy] = useState(false);

  useEffect(() => setDraft(addressToDraft(address)), [address]);

  function update(event) {
    setDraft((current) => ({ ...current, [event.target.name]: event.target.value }));
  }

  function locate() {
    onError('');
    if (!navigator.geolocation) {
      onError('Location is unavailable in this browser. You can enter coordinates manually.');
      return;
    }
    setLocationBusy(true);
    navigator.geolocation.getCurrentPosition(
      (position) => {
        setDraft((current) => ({
          ...current,
          latitude: String(position.coords.latitude),
          longitude: String(position.coords.longitude),
        }));
        setLocationBusy(false);
      },
      (cause) => {
        onError(cause.code === 1
          ? 'Location permission was denied. You can enter coordinates manually.'
          : 'Could not read your location. You can enter coordinates manually.');
        setLocationBusy(false);
      },
      { enableHighAccuracy: true, timeout: 15000, maximumAge: 30000 },
    );
  }

  async function submit(event) {
    event.preventDefault();
    onError('');
    try {
      await onSave({
        ...draft,
        latitude: Number(draft.latitude),
        longitude: Number(draft.longitude),
      });
    } catch (cause) {
      onError(cause.message);
    }
  }

  return (
    <Card className="delivery-address-card">
      <div className="address-card-heading">
        <div>
          <span className="eyebrow">Delivery details</span>
          <h2>{address ? 'Your delivery address' : 'Where should we deliver?'}</h2>
        </div>
        <StatusBadge status={address ? 'AVAILABLE' : 'OFFLINE'} />
      </div>
      <form className="delivery-address-form" onSubmit={submit}>
        <div className="address-fields">
          <FormField label="Label">
            {({ id }) => <input id={id} name="label" maxLength="60" value={draft.label} onChange={update} required />}
          </FormField>
          <FormField label="Street address">
            {({ id }) => <input id={id} name="addressLine" maxLength="300" value={draft.addressLine} onChange={update} required />}
          </FormField>
          <FormField label="City">
            {({ id }) => <input id={id} name="city" maxLength="120" value={draft.city} onChange={update} required />}
          </FormField>
          <FormField label="Postal code (optional)">
            {({ id }) => <input id={id} name="postalCode" maxLength="20" value={draft.postalCode} onChange={update} />}
          </FormField>
        </div>
        <div className="address-pin-row">
          <p>Map pin coordinates are required for delivery tracking.</p>
          <Button type="button" variant="secondary" loading={locationBusy} onClick={locate}>Use current location</Button>
        </div>
        <details className="manual-pin">
          <summary>Enter map coordinates manually</summary>
          <div className="address-fields">
            <FormField label="Latitude">
              {({ id }) => <input id={id} name="latitude" type="number" min="-90" max="90" step="any" value={draft.latitude} onChange={update} required />}
            </FormField>
            <FormField label="Longitude">
              {({ id }) => <input id={id} name="longitude" type="number" min="-180" max="180" step="any" value={draft.longitude} onChange={update} required />}
            </FormField>
          </div>
        </details>
        {error ? <p className="field-error" role="alert">{error}</p> : null}
        <Button type="submit" loading={busy}>Save delivery address</Button>
      </form>
    </Card>
  );
}

function addressToDraft(address) {
  return address ? {
    label: address.label || 'Home',
    addressLine: address.addressLine || '',
    city: address.city || '',
    postalCode: address.postalCode || '',
    latitude: String(address.latitude),
    longitude: String(address.longitude),
  } : {
    label: 'Home',
    addressLine: '',
    city: '',
    postalCode: '',
    latitude: '',
    longitude: '',
  };
}

function CheckoutPage({ cart, address, loading, error, onRetry, onReload }) {
  const [checkout, dispatch] = useReducer(checkoutReducer, initialCheckoutState);
  const [localPaymentOpen, setLocalPaymentOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const navigate = useNavigate();
  const toast = useToast();
  const items = cart?.items || [];
  const checkoutTotal = checkout.order ? Number(checkout.order.amount) / 100 : null;

  async function refreshAfterPayment() {
    await onReload();
    navigate('/app/customer/orders');
  }

  async function startCheckout() {
    if (busy) return;
    setBusy(true);
    dispatch({ type: 'START' });
    try {
      const order = await api.checkout();
      dispatch({ type: 'CHECKOUT_READY', order });
      if (order.paymentMode === 'LOCAL_SIMULATION') {
        setLocalPaymentOpen(true);
        return;
      }

      await loadRazorpay();
      const widget = new window.Razorpay({
        key: order.keyId,
        amount: order.amount,
        currency: order.currency,
        name: 'Gather',
        description: `Food order ${order.orderNumber}`,
        order_id: order.razorpayOrderId,
        prefill: { email: localStorage.getItem('food_email') || '' },
        theme: { color: '#a94426' },
        handler: async (response) => {
          dispatch({ type: 'PAYMENT_OPEN' });
          try {
            const payment = await api.verifyPayment(response);
            dispatch({ type: 'BACKEND_CONFIRMED', payment });
            if (payment.status === 'CAPTURED') {
              toast(`Payment confirmed. Order ${order.orderNumber} is being prepared.`);
              await refreshAfterPayment();
            } else {
              dispatch({ type: 'FAILED', message: 'Payment was not confirmed by the backend.' });
            }
          } catch (cause) {
            dispatch({ type: 'FAILED', message: cause.message });
          }
        },
        modal: {
          ondismiss: async () => {
            try {
              await api.paymentFailure({
                razorpayOrderId: order.razorpayOrderId,
                errorCode: 'CHECKOUT_DISMISSED',
                errorDescription: 'Customer closed the Razorpay checkout window.',
              });
              dispatch({ type: 'CANCELLED' });
            } catch (cause) {
              dispatch({ type: 'FAILED', message: `Checkout was closed; payment status could not be recorded: ${cause.message}` });
            }
          },
        },
      });
      widget.on('payment.failed', async (event) => {
        const failure = event.error || {};
        const metadata = failure.metadata || {};
        try {
          await api.paymentFailure({
            razorpayOrderId: metadata.order_id || order.razorpayOrderId,
            razorpayPaymentId: metadata.payment_id,
            errorCode: failure.code,
            errorDescription: failure.description,
          });
          dispatch({ type: 'FAILED', message: failure.description || 'Payment failed. Your cart is still saved.' });
        } catch (cause) {
          dispatch({ type: 'FAILED', message: `Payment failed; the backend could not record the failure: ${cause.message}` });
        }
      });
      dispatch({ type: 'PAYMENT_OPEN' });
      widget.open();
    } catch (cause) {
      dispatch({ type: 'FAILED', message: cause.message });
    } finally {
      setBusy(false);
    }
  }

  async function finishLocalPayment(outcome) {
    if (!checkout.order || busy) return;
    setBusy(true);
    dispatch({ type: 'PAYMENT_OPEN' });
    try {
      const payment = await api.simulatePayment({
        providerOrderId: checkout.order.razorpayOrderId,
        outcome,
      });
      if (payment.status === 'CAPTURED') {
        dispatch({ type: 'BACKEND_CONFIRMED', payment });
        setLocalPaymentOpen(false);
        toast(`Simulated payment confirmed. Order ${checkout.order.orderNumber} is being prepared.`);
        await refreshAfterPayment();
      } else if (outcome === 'CANCELLED') {
        dispatch({ type: 'CANCELLED' });
        setLocalPaymentOpen(false);
      } else {
        dispatch({ type: 'FAILED', message: payment.failureDescription || 'The simulated payment failed.' });
        setLocalPaymentOpen(false);
      }
    } catch (cause) {
      dispatch({ type: 'FAILED', message: cause.message });
    } finally {
      setBusy(false);
    }
  }

  if (loading) return <main className="page-content"><Skeleton lines={4} /></main>;
  if (error) return <main className="page-content"><ErrorState message={error} onRetry={onRetry} /></main>;
  if (!items.length || !address) {
    return (
      <main className="page-content">
        <EmptyState title={!address ? 'Add a delivery address first' : 'Your cart is empty'}>
          Checkout needs items in your cart and a saved delivery address.
          <Button onClick={() => navigate('/app/customer/cart')}>Return to your cart</Button>
        </EmptyState>
      </main>
    );
  }

  return (
    <section className="page-content checkout-page">
      <div className="section-heading"><div><span className="eyebrow">Secure checkout</span><h1>Review and pay</h1></div></div>
      <Card className="checkout-summary">
        <h2>Order summary</h2>
        {items.map((item) => (
          <div className="summary-row" key={item.menuItemId}>
            <span>{item.quantity} × {item.name}</span>
            <strong>{formatMoney(item.quantity * item.unitPrice)}</strong>
          </div>
        ))}
        <div className="summary-row"><span>Subtotal</span><strong>{formatMoney(cart.subtotal)}</strong></div>
        <div className="summary-row">
          <span>Delivery fee</span>
          <strong>{checkoutTotal == null ? 'Calculated at checkout' : formatMoney(checkoutTotal - Number(cart.subtotal))}</strong>
        </div>
        {checkoutTotal != null ? (
          <div className="summary-total"><span>Total from backend</span><strong>{formatMoney(checkoutTotal)}</strong></div>
        ) : <p className="field-note">The backend calculates the delivery fee when checkout begins.</p>}
        <div className="checkout-address">
          <strong>Delivering to {address.label}</strong>
          <span>{address.addressLine}, {address.city}</span>
        </div>
        <Button loading={busy || checkout.status === 'processing'} onClick={startCheckout}>
          {checkout.status === 'failed' ? 'Retry payment' : 'Continue to payment'}
        </Button>
      </Card>
      <CheckoutStatus state={checkout} />
      <Modal
        open={localPaymentOpen}
        onClose={() => {
          if (!busy) void finishLocalPayment('CANCELLED');
        }}
        title="Simulated checkout"
      >
        <span className="eyebrow">Local demo · no money will be charged</span>
        <p>Order {checkout.order?.orderNumber} · {formatMoney(Number(checkout.order?.amount || 0) / 100)}</p>
        <p className="field-note">This local simulation asks the backend to record your selected outcome. It does not contact Razorpay.</p>
        <div className="payment-modal-actions">
          <Button variant="secondary" disabled={busy} onClick={() => finishLocalPayment('FAILURE')}>Simulate failure</Button>
          <Button loading={busy} onClick={() => finishLocalPayment('SUCCESS')}>Simulate successful payment</Button>
        </div>
        <Button variant="soft" disabled={busy} onClick={() => finishLocalPayment('CANCELLED')}>Cancel checkout</Button>
      </Modal>
    </section>
  );
}

function CheckoutStatus({ state }) {
  const labels = {
    idle: 'Your order is ready when you are.',
    preparing: 'Preparing checkout…',
    opening: 'Opening the payment window…',
    processing: 'Waiting for payment confirmation…',
    paid: 'Payment confirmed by the backend.',
    failed: state.error || 'Payment failed. Please retry.',
    cancelled: 'Checkout cancelled. Your cart is still saved.',
  };
  return (
    <div className={`checkout-status checkout-${state.status}`} role={state.status === 'failed' ? 'alert' : 'status'}>
      <span>{labels[state.status]}</span>
      {state.status === 'failed' ? <span className="field-note">A payment is only marked paid after the backend confirms it.</span> : null}
    </div>
  );
}

function OrdersPage({ orders, loading, error, onRetry, onCancel, busyAction }) {
  if (loading) return <main className="page-content"><Skeleton lines={5} /></main>;
  return (
    <section className="page-content">
      <div className="section-heading">
        <div><span className="eyebrow">The good stuff</span><h1>Your orders</h1></div>
        <Button variant="secondary" onClick={onRetry}>Refresh orders</Button>
      </div>
      {error ? <ErrorState message={error} onRetry={onRetry} /> : null}
      {orders.length ? (
        <div className="order-list">
          {orders.map((order) => {
            const total = Number(order.total) + Number(order.fee);
            const cancelAllowed = CANCELABLE_ORDER_STATUSES.has(order.status);
            return (
              <Card className="order-card" key={order.id}>
                <div className="order-main">
                  <div className="order-title">
                    <h2>Order {order.number}</h2>
                    <StatusBadge status={order.status} />
                  </div>
                  <span className="muted">Placed {formatDate(order.placedAt)}</span>
                  <strong>{formatMoney(total)}</strong>
                  <Timeline status={order.status} />
                </div>
                <div className="order-actions">
                  {order.assignedPartnerId && ['ASSIGNED', 'PICKED_UP', 'DELAYED'].includes(order.status) ? (
                    <Link className="button button-secondary" to={`/app/customer/orders/${order.id}/tracking`}>Track delivery</Link>
                  ) : null}
                  {cancelAllowed ? (
                    <Button
                      variant="danger"
                      loading={busyAction === `cancel:${order.id}`}
                      disabled={busyAction !== '' && busyAction !== `cancel:${order.id}`}
                      onClick={() => onCancel(order.id)}
                    >
                      Cancel order
                    </Button>
                  ) : null}
                </div>
              </Card>
            );
          })}
        </div>
      ) : <EmptyState title="No orders yet">Your orders will appear here after the backend confirms payment.</EmptyState>}
    </section>
  );
}

function TrackingPage() {
  const { orderId } = useParams();
  const { tracking, error, loading, setError, reload } = useOrderTracking(orderId);
  return (
    <section className="page-content tracking-section">
      <Link className="back-link" to="/app/customer/orders">← Your orders</Link>
      {loading ? <Skeleton lines={4} /> : null}
      {error ? <ErrorState message={error} onRetry={() => {
        setError('');
        reload();
      }} /> : null}
      {tracking ? (
        <Card className="tracking-panel">
          <div className="tracking-head">
            <div>
              <span className="eyebrow">Live delivery · Order {tracking.orderNumber}</span>
              <h1>{tracking.partnerName || 'Waiting for courier assignment'}</h1>
            </div>
            <span className="live-indicator"><i aria-hidden="true" /> Live updates</span>
          </div>
          {tracking.currentLocation && tracking.destinationLatitude != null
            ? <TrackingMap tracking={tracking} />
            : <div className="tracking-empty">
              {tracking.destinationLatitude == null
                ? 'Delivery coordinates are not available.'
                : 'Waiting for the delivery partner to share a location.'}
            </div>}
          <div className="tracking-foot">
            <span>{tracking.currentLocation ? `Last update ${formatDate(tracking.currentLocation.recordedAt)}` : 'No location update yet.'}</span>
            <span>Map © OpenStreetMap</span>
          </div>
        </Card>
      ) : null}
    </section>
  );
}

function nameHue(name = '') {
  return Array.from(name).reduce((total, character) => total + character.charCodeAt(0), 0);
}

function loadRazorpay() {
  if (window.Razorpay) return Promise.resolve();
  return new Promise((resolve, reject) => {
    const existing = document.querySelector('script[data-razorpay-checkout]');
    if (existing) {
      if (existing.dataset.loaded === 'true') return resolve();
      if (existing.dataset.failed === 'true') return reject(new Error('Could not load Razorpay Checkout.'));
      existing.addEventListener('load', resolve, { once: true });
      existing.addEventListener('error', () => reject(new Error('Could not load Razorpay Checkout.')), { once: true });
      return;
    }
    const script = document.createElement('script');
    script.src = 'https://checkout.razorpay.com/v1/checkout.js';
    script.async = true;
    script.dataset.razorpayCheckout = 'true';
    script.onload = () => {
      script.dataset.loaded = 'true';
      resolve();
    };
    script.onerror = () => {
      script.dataset.failed = 'true';
      reject(new Error('Could not load Razorpay Checkout. Check your internet connection.'));
    };
    document.body.appendChild(script);
  });
}
