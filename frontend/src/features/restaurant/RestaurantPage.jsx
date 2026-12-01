import { useCallback, useEffect, useState } from 'react';
import { Link, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { api } from '../../shared/api';
import {
  Button,
  Card,
  EmptyState,
  ErrorState,
  FormField,
  Modal,
  Skeleton,
  StatusBadge,
  useToast,
} from '../../shared/components';
import { formatDate, formatMoney } from '../../shared/lib/domain';
import { useApiResource } from '../../shared/hooks/useApiResource';

/** Restaurant area fetches the owner’s restaurants and their selected menu. */
export default function RestaurantPage() {
  const loadRestaurants = useCallback(() => api.mine(), []);
  const { data: restaurants, setData: setRestaurants, loading, error, reload } = useApiResource(loadRestaurants);
  const [selectedId, setSelectedId] = useState('');
  const [menu, setMenu] = useState([]);
  const [menuLoading, setMenuLoading] = useState(false);
  const [menuError, setMenuError] = useState('');
  const [orders, setOrders] = useState([]);
  const [ordersLoading, setOrdersLoading] = useState(false);
  const [ordersError, setOrdersError] = useState('');
  const [busy, setBusy] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const toast = useToast();
  const location = useLocation();

  useEffect(() => {
    if (!restaurants?.length) {
      setSelectedId('');
      setMenu([]);
      return;
    }
    if (!restaurants.some((restaurant) => restaurant.id === selectedId)) {
      setSelectedId(restaurants[0].id);
    }
  }, [restaurants, selectedId]);

  const selected = restaurants?.find((restaurant) => restaurant.id === selectedId);

  const loadMenu = useCallback(async () => {
    if (!selectedId) return;
    setMenuLoading(true);
    setMenuError('');
    try {
      setMenu(await api.menu(selectedId));
    } catch (cause) {
      setMenuError(cause.message);
    } finally {
      setMenuLoading(false);
    }
  }, [selectedId]);

  useEffect(() => {
    void loadMenu();
  }, [loadMenu]);

  const loadOrders = useCallback(async () => {
    if (!selectedId) return;
    setOrdersLoading(true);
    setOrdersError('');
    try {
      const allOrders = await api.restaurantOrders();
      setOrders(allOrders.filter((order) => order.restaurantId === selectedId));
    } catch (cause) {
      setOrdersError(cause.message);
    } finally {
      setOrdersLoading(false);
    }
  }, [selectedId]);

  useEffect(() => {
    void loadOrders();
  }, [loadOrders]);

  async function createRestaurant(input) {
    if (busy) return;
    setBusy(true);
    try {
      await api.createRestaurant(input);
      reload();
      toast('Restaurant created.');
      return true;
    } catch (cause) {
      toast(cause.message, 'error');
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function updateRestaurant(input) {
    if (!selected || busy) return;
    setBusy(true);
    try {
      const saved = await api.updateRestaurant(selected.id, {
        name: selected.name,
        x: selected.x,
        y: selected.y,
        open: input.open,
      });
      setRestaurants((current) => current.map((restaurant) => (
        restaurant.id === saved.id ? saved : restaurant
      )));
      toast('Restaurant availability updated.');
    } catch (cause) {
      toast(cause.message, 'error');
    } finally {
      setBusy(false);
    }
  }

  async function addMenuItem(input) {
    if (!selected || busy) return;
    setBusy(true);
    try {
      await api.addMenu(selected.id, input);
      await loadMenu();
      toast('Menu item added.');
      return true;
    } catch (cause) {
      toast(cause.message, 'error');
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function updateMenuItem(item, changes) {
    if (!selected || busy) return;
    setBusy(true);
    try {
      await api.updateMenu(selected.id, item.id, {
        name: item.name,
        price: changes.price ?? item.price,
        available: changes.available ?? item.available,
      });
      await loadMenu();
      toast('Menu item updated.');
    } catch (cause) {
      toast(cause.message, 'error');
    } finally {
      setBusy(false);
    }
  }

  async function deleteMenuItem(item) {
    if (!selected || busy) return;
    setBusy(true);
    try {
      await api.deleteMenu(selected.id, item.id);
      await loadMenu();
      setDeleteTarget(null);
      toast('Menu item removed.');
    } catch (cause) {
      toast(cause.message, 'error');
    } finally {
      setBusy(false);
    }
  }

  async function deleteRestaurant() {
    if (!selected || busy) return;
    setBusy(true);
    try {
      await api.deleteRestaurant(selected.id);
      setDeleteTarget(null);
      reload();
      toast('Restaurant deleted.');
    } catch (cause) {
      toast(cause.message, 'error');
    } finally {
      setBusy(false);
    }
  }

  if (loading) return <main className="page-content"><Skeleton lines={5} /></main>;
  if (error) return <main className="page-content"><ErrorState message={error} onRetry={reload} /></main>;

  return (
    <section className="page-content">
      <div className="section-heading">
        <div><span className="eyebrow">Your kitchen</span><h1>{location.pathname.endsWith('/menu') ? 'Menu studio' : 'Restaurant dashboard'}</h1></div>
        {restaurants?.length ? (
          <FormField label="Restaurant">
            {({ id }) => (
              <select id={id} value={selectedId} onChange={(event) => setSelectedId(event.target.value)}>
                {restaurants.map((restaurant) => <option key={restaurant.id} value={restaurant.id}>{restaurant.name}</option>)}
              </select>
            )}
          </FormField>
        ) : null}
      </div>
      {!restaurants?.length ? (
        <CreateRestaurant onCreate={createRestaurant} busy={busy} />
      ) : (
        <>
          <RestaurantProfile
            restaurant={selected}
            busy={busy}
            onUpdate={updateRestaurant}
            onDelete={() => setDeleteTarget({ type: 'restaurant' })}
          />
          <nav className="feature-tabs" aria-label="Restaurant sections">
            <Link aria-current={location.pathname.endsWith('/overview') ? 'page' : undefined} to="/app/restaurant/overview">Overview</Link>
            <Link aria-current={location.pathname.endsWith('/menu') ? 'page' : undefined} to="/app/restaurant/menu">Menu manager</Link>
          </nav>
          <Routes>
            <Route path="overview" element={
              <RestaurantOverview menu={menu} menuLoading={menuLoading} menuError={menuError} onRetry={loadMenu} />
            } />
            <Route path="menu" element={
              <MenuManager
                menu={menu}
                loading={menuLoading}
                error={menuError}
                busy={busy}
                onRetry={loadMenu}
                onAdd={addMenuItem}
                onUpdate={updateMenuItem}
                onDelete={(item) => setDeleteTarget(item)}
              />
            } />
            <Route index element={<Navigate to="overview" replace />} />
            <Route path="*" element={<Navigate to="/app/restaurant/overview" replace />} />
          </Routes>
          <RestaurantOrders
            orders={orders}
            loading={ordersLoading}
            error={ordersError}
            onRefresh={loadOrders}
          />
          <DeleteDialog
            target={deleteTarget}
            busy={busy}
            onClose={() => setDeleteTarget(null)}
            onConfirm={deleteTarget?.type === 'restaurant' ? deleteRestaurant : () => deleteMenuItem(deleteTarget)}
          />
        </>
      )}
    </section>
  );
}

function RestaurantOrders({ orders, loading, error, onRefresh }) {
  return (
    <section className="restaurant-orders">
      <div className="section-heading">
        <div><span className="eyebrow">Kitchen queue</span><h2>Recent orders</h2></div>
        <Button variant="secondary" onClick={onRefresh}>Refresh orders</Button>
      </div>
      {error ? <p className="field-error" role="alert">{error}</p> : null}
      {loading ? <Skeleton lines={2} /> : orders.length ? (
        <div className="order-list">
          {orders.map((order) => (
            <Card className="restaurant-order" key={order.id}>
              <div>
                <h3>Order {order.number}</h3>
                <p className="muted">{order.customerEmail} · {formatDate(order.placedAt)}</p>
              </div>
              <StatusBadge status={order.status} />
              <strong>{formatMoney(order.total + order.fee)}</strong>
            </Card>
          ))}
        </div>
      ) : <Card className="empty-state"><h3>No orders for this restaurant</h3><p>Paid customer orders will appear here.</p></Card>}
    </section>
  );
}

function CreateRestaurant({ onCreate, busy }) {
  const [form, setForm] = useState({ name: '', x: '', y: '' });
  const [error, setError] = useState('');

  async function submit(event) {
    event.preventDefault();
    setError('');
    try {
      await onCreate({ name: form.name.trim(), x: Number(form.x), y: Number(form.y), open: true });
    } catch (cause) {
      setError(cause.message);
    }
  }

  return (
    <Card className="onboarding-panel">
      <span className="eyebrow">First things first</span>
      <h2>Add your restaurant listing</h2>
      <p className="muted">Enter a name and area coordinates used by the existing delivery-distance logic.</p>
      <form className="inline-form" onSubmit={submit}>
        <FormField label="Restaurant name">
          {({ id }) => <input id={id} value={form.name} maxLength="160" onChange={(event) => setForm({ ...form, name: event.target.value })} required />}
        </FormField>
        <FormField label="Area X">
          {({ id }) => <input id={id} type="number" step="any" value={form.x} onChange={(event) => setForm({ ...form, x: event.target.value })} required />}
        </FormField>
        <FormField label="Area Y">
          {({ id }) => <input id={id} type="number" step="any" value={form.y} onChange={(event) => setForm({ ...form, y: event.target.value })} required />}
        </FormField>
        {error ? <p className="field-error" role="alert">{error}</p> : null}
        <Button type="submit" loading={busy}>Create restaurant</Button>
      </form>
    </Card>
  );
}

function RestaurantProfile({ restaurant, busy, onUpdate, onDelete }) {
  if (!restaurant) return null;
  return (
    <Card className="restaurant-manage-card">
      <span className="profile-monogram" aria-hidden="true">{restaurant.name.slice(0, 1).toUpperCase()}</span>
      <div className="manage-copy">
        <span className="eyebrow">Restaurant profile</span>
        <h2>{restaurant.name}</h2>
        <span className="muted">Area {restaurant.x}, {restaurant.y}</span>
      </div>
      <label className="availability-toggle">
        <span>{restaurant.open ? 'Accepting orders' : 'Not accepting orders'}</span>
        <input
          type="checkbox"
          checked={Boolean(restaurant.open)}
          disabled={busy}
          onChange={(event) => onUpdate({ open: event.target.checked })}
        />
      </label>
      <Button variant="danger" disabled={busy} onClick={onDelete}>Delete restaurant</Button>
    </Card>
  );
}

function RestaurantOverview({ menu, menuLoading, menuError, onRetry }) {
  const availableCount = menu.filter((item) => item.available).length;
  return (
    <div className="dashboard-stats">
      <Card><span className="eyebrow">Menu items</span><strong>{menu.length}</strong></Card>
      <Card><span className="eyebrow">Available</span><strong>{menuLoading ? '…' : availableCount}</strong></Card>
      {menuError ? <ErrorState message={menuError} onRetry={onRetry} /> : null}
    </div>
  );
}

function MenuManager({ menu, loading, error, busy, onRetry, onAdd, onUpdate, onDelete }) {
  const [name, setName] = useState('');
  const [price, setPrice] = useState('');
  const [formError, setFormError] = useState('');

  async function submit(event) {
    event.preventDefault();
    const amount = Number(price);
    if (!name.trim() || !Number.isFinite(amount) || amount < 0) {
      setFormError('Enter an item name and a valid non-negative price.');
      return;
    }
    setFormError('');
    if (await onAdd({ name: name.trim(), price: amount, available: true })) {
      setName('');
      setPrice('');
    }
  }

  return (
    <section className="menu-manager">
      <div className="section-heading">
        <div><span className="eyebrow">The lineup</span><h2>Menu items</h2></div>
      </div>
      <form className="add-menu-form" onSubmit={submit}>
        <FormField label="New item name">
          {({ id }) => <input id={id} value={name} maxLength="160" onChange={(event) => setName(event.target.value)} required />}
        </FormField>
        <FormField label="Price (INR)">
          {({ id }) => <input id={id} type="number" min="0" step="0.01" value={price} onChange={(event) => setPrice(event.target.value)} required />}
        </FormField>
        <Button type="submit" loading={busy}>Add item</Button>
      </form>
      {formError ? <p className="field-error" role="alert">{formError}</p> : null}
      {error ? <ErrorState message={error} onRetry={onRetry} /> : null}
      {loading ? <Skeleton lines={5} /> : menu.length ? (
        <div className="menu-table">
          {menu.map((item) => (
            <MenuEditor key={item.id} item={item} busy={busy} onUpdate={onUpdate} onDelete={onDelete} />
          ))}
        </div>
      ) : <EmptyState title="Your menu is empty">Add your first item above.</EmptyState>}
      <p className="field-note">The current backend does not apply the item name during updates, so menu-item renaming is unavailable.</p>
    </section>
  );
}

function MenuEditor({ item, busy, onUpdate, onDelete }) {
  const [price, setPrice] = useState(String(item.price));
  const [error, setError] = useState('');

  useEffect(() => setPrice(String(item.price)), [item.price]);

  function savePrice() {
    const amount = Number(price);
    if (!Number.isFinite(amount) || amount < 0) {
      setError('Enter a non-negative price.');
      return;
    }
    setError('');
    void onUpdate(item, { price: amount });
  }

  return (
    <Card className="menu-row">
      <span className="menu-thumb" aria-hidden="true">{item.name.slice(0, 1).toUpperCase()}</span>
      <div className="menu-row-name">
        <strong>{item.name}</strong>
        <StatusBadge status={item.available ? 'AVAILABLE' : 'OFFLINE'} />
      </div>
      <FormField label={`Price for ${item.name}`}>
        {({ id }) => <input id={id} type="number" min="0" step="0.01" value={price} onChange={(event) => setPrice(event.target.value)} />}
      </FormField>
      <Button variant="secondary" disabled={busy} onClick={savePrice}>Save price</Button>
      <Button
        variant="soft"
        disabled={busy}
        onClick={() => onUpdate(item, { available: !item.available })}
      >
        {item.available ? 'Make unavailable' : 'Make available'}
      </Button>
      <Button variant="danger" disabled={busy} onClick={() => onDelete(item)}>Delete</Button>
      {error ? <span className="field-error" role="alert">{error}</span> : null}
    </Card>
  );
}

function DeleteDialog({ target, busy, onClose, onConfirm }) {
  return (
    <Modal open={Boolean(target)} onClose={onClose} title={target ? `Delete ${target.type === 'restaurant' ? 'restaurant' : target.name}?` : ''}>
      {target ? (
        <>
          <p>This action uses the existing delete endpoint and cannot be undone.</p>
          <div className="dialog-actions">
            <Button variant="secondary" disabled={busy} onClick={onClose}>Keep it</Button>
            <Button variant="danger" loading={busy} onClick={onConfirm}>Delete</Button>
          </div>
        </>
      ) : null}
    </Modal>
  );
}
