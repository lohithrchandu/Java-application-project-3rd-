import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { Client } from '@stomp/stompjs';
import { api } from '../../shared/api';
import {
  Button,
  Card,
  EmptyState,
  ErrorState,
  Modal,
  Skeleton,
  StatusBadge,
  useToast,
} from '../../shared/components';
import { formatDate } from '../../shared/lib/domain';
import { useApiResource } from '../../shared/hooks/useApiResource';

/** Partner screens use only profile, assignment, availability, and location APIs. */
export default function PartnerPage() {
  const loadPartnerData = useCallback(async () => {
    const [partner, orders] = await Promise.all([api.myPartner(), api.partnerOrders()]);
    return { partner, orders };
  }, []);
  const { data, setData, loading, error, reload } = useApiResource(loadPartnerData);
  const [busy, setBusy] = useState(false);
  const [busyOrder, setBusyOrder] = useState('');
  const toast = useToast();
  const location = useLocation();

  async function updateAvailability(available) {
    if (!data || busy) return;
    setBusy(true);
    try {
      const partner = await api.partnerStatus(available ? 'AVAILABLE' : 'OFFLINE');
      setData((current) => ({ ...current, partner: { ...current.partner, ...partner } }));
      toast('Availability updated.');
    } catch (cause) {
      toast(cause.message, 'error');
    } finally {
      setBusy(false);
    }
  }

  async function updateOrderStatus(orderId, status) {
    if (busyOrder) return;
    setBusyOrder(orderId);
    try {
      const orders = await api.partnerOrderStatus(orderId, status);
      setData((current) => ({ ...current, orders }));
      toast(status === 'PICKED_UP' ? 'Pickup confirmed.' : 'Delivery completed.');
    } catch (cause) {
      toast(cause.message, 'error');
    } finally {
      setBusyOrder('');
    }
  }

  if (loading) return <main className="page-content"><Skeleton lines={5} /></main>;
  if (error) return <main className="page-content"><ErrorState message={error} onRetry={reload} /></main>;
  if (!data) return null;

  const activeOrders = data.orders.filter((order) => ['ASSIGNED', 'PICKED_UP', 'DELAYED'].includes(order.status));

  return (
    <section className="page-content">
      <div className="section-heading">
        <div><span className="eyebrow">Your route, your rhythm</span><h1>{location.pathname.endsWith('/orders') ? 'Delivery queue' : 'Partner dashboard'}</h1></div>
        <Button variant="secondary" onClick={reload}>Refresh</Button>
      </div>
      <PartnerProfile partner={data.partner} busy={busy} onAvailability={updateAvailability} />
      <div className="dashboard-stats partner-stats">
        <Card><span className="eyebrow">Active deliveries</span><strong>{activeOrders.length}</strong></Card>
        <Card><span className="eyebrow">All assignments</span><strong>{data.orders.length}</strong></Card>
        <Card><span className="eyebrow">Vehicle category</span><strong>{data.partner.category}</strong></Card>
      </div>
      <nav className="feature-tabs" aria-label="Delivery partner sections">
        <Link aria-current={location.pathname.endsWith('/overview') ? 'page' : undefined} to="/app/partner/overview">Overview</Link>
        <Link aria-current={location.pathname.endsWith('/orders') ? 'page' : undefined} to="/app/partner/orders">Delivery history</Link>
      </nav>
      <Routes>
        <Route path="overview" element={
          <PartnerOrders orders={activeOrders} title="Assigned deliveries" onTransition={updateOrderStatus} busyOrder={busyOrder} />
        } />
        <Route path="orders" element={
          <PartnerOrders orders={data.orders} title="Delivery history" onTransition={updateOrderStatus} busyOrder={busyOrder} />
        } />
        <Route index element={<Navigate to="overview" replace />} />
        <Route path="*" element={<Navigate to="/app/partner/overview" replace />} />
      </Routes>
    </section>
  );
}

function PartnerProfile({ partner, busy, onAvailability }) {
  const online = partner.status !== 'OFFLINE';
  return (
    <Card className="partner-welcome">
      <div className="partner-avatar" aria-hidden="true">{partner.name.slice(0, 1).toUpperCase()}</div>
      <div className="partner-intro">
        <span className="eyebrow">Good to have you here</span>
        <h2>{partner.name}</h2>
        <span className="muted">{partner.category} · Rating {partner.rating}</span>
      </div>
      <StatusBadge status={partner.status} />
      <label className="availability-toggle">
        <span>{online ? 'Online' : 'Offline'}</span>
        <input
          type="checkbox"
          checked={online}
          disabled={busy}
          onChange={(event) => onAvailability(event.target.checked)}
          aria-label="Set delivery availability"
        />
      </label>
    </Card>
  );
}

function PartnerOrders({ orders, title, onTransition, busyOrder }) {
  return (
    <section className="partner-orders">
      <div className="section-heading"><h2>{title}</h2></div>
      {orders.length ? (
        <div className="order-list">
          {orders.map((order) => (
            <Card className="partner-order" key={order.id}>
              <div>
                <h3>Order {order.number}</h3>
                <StatusBadge status={order.status} />
                <p className="muted">Placed {formatDate(order.placedAt)}</p>
              </div>
              {['ASSIGNED', 'PICKED_UP', 'DELAYED'].includes(order.status)
                ? (
                  <div className="partner-order-actions">
                    <LocationShare orderId={order.id} />
                    {order.status === 'ASSIGNED' ? (
                      <Button
                        disabled={Boolean(busyOrder)}
                        loading={busyOrder === order.id}
                        onClick={() => onTransition(order.id, 'PICKED_UP')}
                      >
                        Confirm pickup
                      </Button>
                    ) : (
                      <Button
                        disabled={Boolean(busyOrder)}
                        loading={busyOrder === order.id}
                        onClick={() => onTransition(order.id, 'DELIVERED')}
                      >
                        Complete delivery
                      </Button>
                    )}
                  </div>
                )
                : null}
            </Card>
          ))}
        </div>
      ) : <EmptyState title="No deliveries assigned yet">New assignments will appear here when the backend assigns them.</EmptyState>}
    </section>
  );
}

function LocationShare({ orderId }) {
  const [prompt, setPrompt] = useState('');
  const [mode, setMode] = useState('');
  const [message, setMessage] = useState('');
  const watchRef = useRef(null);
  const timerRef = useRef(null);
  const inFlightRef = useRef(false);
  const progressRef = useRef(0);

  function stop() {
    if (watchRef.current != null) navigator.geolocation?.clearWatch(watchRef.current);
    if (timerRef.current != null) window.clearInterval(timerRef.current);
    watchRef.current = null;
    timerRef.current = null;
    setMode('');
  }

  async function sendLocation(latitude, longitude, source) {
    if (inFlightRef.current) return;
    inFlightRef.current = true;
    try {
      await api.shareLocation(orderId, latitude, longitude);
      setMessage(source === 'simulation'
        ? 'Simulated coordinates are being shared with the backend.'
        : 'Your GPS location is being shared with the backend.');
    } catch (cause) {
      setMessage(cause.message);
      stop();
    } finally {
      inFlightRef.current = false;
    }
  }

  function startGps() {
    setPrompt('');
    if (!navigator.geolocation) {
      setMessage('GPS is unavailable in this browser.');
      return;
    }
    setMode('gps');
    setMessage('Waiting for browser location permission…');
    watchRef.current = navigator.geolocation.watchPosition(
      (position) => sendLocation(position.coords.latitude, position.coords.longitude, 'gps'),
      (cause) => {
        setMessage(cause.code === 1 ? 'Location permission was denied.' : 'GPS location could not be read.');
        stop();
      },
      { enableHighAccuracy: true, maximumAge: 3000, timeout: 15000 },
    );
  }

  async function startSimulation() {
    setPrompt('');
    setMode('simulation');
    setMessage('Starting clearly labelled simulated location…');
    try {
      const tracking = await api.tracking(orderId);
      if (tracking.destinationLatitude == null || tracking.destinationLongitude == null) {
        throw new Error('The customer destination coordinates are unavailable for simulation.');
      }
      const destination = {
        latitude: tracking.destinationLatitude,
        longitude: tracking.destinationLongitude,
      };
      const start = {
        latitude: Math.max(-89.9, Math.min(89.9, destination.latitude + 0.018)),
        longitude: Math.max(-179.9, Math.min(179.9, destination.longitude - 0.018)),
      };
      const send = () => {
        const progress = (progressRef.current++ % 31) / 30;
        const latitude = start.latitude + (destination.latitude - start.latitude) * progress;
        const longitude = start.longitude + (destination.longitude - start.longitude) * progress;
        void sendLocation(latitude, longitude, 'simulation');
      };
      send();
      timerRef.current = window.setInterval(send, 4000);
    } catch (cause) {
      setMessage(cause.message);
      setMode('');
    }
  }

  useEffect(() => () => {
    if (watchRef.current != null) navigator.geolocation?.clearWatch(watchRef.current);
    if (timerRef.current != null) window.clearInterval(timerRef.current);
  }, []);

  return (
    <div className="location-share">
      {mode ? (
        <Button variant="danger" onClick={stop}>Stop sharing</Button>
      ) : (
        <div className="location-buttons">
          <Button variant="secondary" onClick={() => setPrompt('gps')}>Share live GPS</Button>
          <Button variant="soft" onClick={() => setPrompt('simulation')}>Use simulated location</Button>
        </div>
      )}
      <span className="field-note" role="status">{message || 'Location is shared only after you choose an option.'}</span>
      <Modal
        open={Boolean(prompt)}
        onClose={() => setPrompt('')}
        title={prompt === 'gps' ? 'Share your live location?' : 'Use a simulated location?'}
      >
        {prompt === 'gps' ? (
          <>
            <p>Your coordinates will be sent to the backend for this assigned order while sharing is active. Your browser will ask permission next.</p>
            <Button onClick={startGps}>Continue and request GPS permission</Button>
          </>
        ) : (
          <>
            <p>This demo sends generated coordinates based on the customer destination to the backend. It is not your real location.</p>
            <Button onClick={startSimulation}>Start simulated sharing</Button>
          </>
        )}
      </Modal>
    </div>
  );
}
