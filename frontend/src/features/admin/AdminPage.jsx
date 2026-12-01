import { useCallback, useMemo, useState } from 'react';
import { Link, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { api } from '../../shared/api';
import {
  Button,
  Card,
  DataTable,
  ErrorState,
  FormField,
  Skeleton,
  StatCard,
  StatusBadge,
  useToast,
} from '../../shared/components';
import { formatMoney } from '../../shared/lib/domain';
import { useApiResource } from '../../shared/hooks/useApiResource';

/** Admin views use live platform data and expose the domain strategy choices. */
export default function AdminPage() {
  const loadAdminData = useCallback(async () => {
    const [overview, restaurants, partners, customers, orders, payments, settings] = await Promise.all([
      api.adminOverview(),
      api.adminRestaurants(),
      api.partners(),
      api.adminCustomers(),
      api.adminOrders(),
      api.adminPayments(),
      api.adminSettings(),
    ]);
    return { overview, restaurants, partners, customers, orders, payments, settings };
  }, []);
  const { data, setData, loading, error, reload } = useApiResource(loadAdminData);
  const [busyPartner, setBusyPartner] = useState('');
  const [busyStrategy, setBusyStrategy] = useState('');
  const toast = useToast();
  const location = useLocation();

  async function updatePartner(id, status) {
    if (busyPartner) return;
    setBusyPartner(id);
    try {
      await api.adminStatus(id, status);
      setData((current) => ({
        ...current,
        partners: current.partners.map((partner) => partner.id === id ? { ...partner, status } : partner),
      }));
      toast('Partner availability updated.');
    } catch (cause) {
      toast(cause.message, 'error');
    } finally {
      setBusyPartner('');
    }
  }

  async function updateStrategy(kind, strategy) {
    if (busyStrategy) return;
    setBusyStrategy(kind);
    try {
      if (kind === 'allocationStrategy') await api.allocationStrategy(strategy);
      else await api.deliveryFeeStrategy(strategy);
      setData((current) => ({
        ...current,
        settings: { ...current.settings, [kind]: strategy },
      }));
      toast('Delivery strategy updated.');
    } catch (cause) {
      toast(cause.message, 'error');
    } finally {
      setBusyStrategy('');
    }
  }

  if (loading) return <main className="page-content"><Skeleton lines={5} /></main>;
  if (error) return <main className="page-content"><ErrorState message={error} onRetry={reload} /></main>;
  if (!data) return null;

  return (
    <section className="page-content">
      <div className="section-heading">
        <div><span className="eyebrow">The big picture</span><h1>Platform overview</h1></div>
        <Button variant="secondary" onClick={reload}>Refresh data</Button>
      </div>
      <nav className="feature-tabs" aria-label="Admin sections">
        <Link aria-current={location.pathname.endsWith('/overview') ? 'page' : undefined} to="/app/admin/overview">Overview</Link>
        <Link aria-current={location.pathname.endsWith('/restaurants') ? 'page' : undefined} to="/app/admin/restaurants">Restaurants</Link>
        <Link aria-current={location.pathname.endsWith('/partners') ? 'page' : undefined} to="/app/admin/partners">Partners</Link>
      </nav>
      <Routes>
        <Route path="overview" element={<AdminOverview data={data} onPartnerStatus={updatePartner} busyPartner={busyPartner} onStrategy={updateStrategy} busyStrategy={busyStrategy} />} />
        <Route path="restaurants" element={<AdminRestaurants restaurants={data.restaurants} />} />
        <Route path="partners" element={<AdminPartners partners={data.partners} onStatus={updatePartner} busyId={busyPartner} />} />
        <Route index element={<Navigate to="overview" replace />} />
        <Route path="*" element={<Navigate to="/app/admin/overview" replace />} />
      </Routes>
    </section>
  );
}
function AdminOverview({ data, onPartnerStatus, busyPartner, onStrategy, busyStrategy }) {
  return (
    <>
      <div className="admin-stats">
        <StatCard label="Customers" value={data.overview.customers} detail="Live count from backend" />
        <StatCard label="Restaurants" value={data.overview.restaurants} detail="Live count from backend" />
        <StatCard label="Delivery partners" value={data.overview.partners} detail="Live count from backend" />
        <StatCard label="Orders" value={data.overview.orders} detail="Live count from backend" />
      </div>
      <AdminRestaurants restaurants={data.restaurants} compact />
      <AdminPartners partners={data.partners} onStatus={onPartnerStatus} busyId={busyPartner} compact />
      <AdminStrategies settings={data.settings} onChange={onStrategy} busy={busyStrategy} />
      <AdminRecords customers={data.customers} orders={data.orders} payments={data.payments} />
    </>
  );
}

function AdminStrategies({ settings, onChange, busy }) {
  const allocationOptions = settings.allocationStrategies.split(',');
  const feeOptions = settings.feeStrategies.split(',');
  return (
    <section className="admin-table-section">
      <div className="section-heading">
        <div><span className="eyebrow">Domain configuration</span><h2>Delivery strategies</h2></div>
        <span className="field-note">Service area: {settings.locationCity}</span>
      </div>
      <div className="address-fields">
        <FormField label="Partner allocation strategy">
          {({ id }) => (
            <select id={id} value={settings.allocationStrategy} disabled={Boolean(busy)} onChange={(event) => onChange('allocationStrategy', event.target.value)}>
              {allocationOptions.map((option) => <option key={option} value={option}>{option.replaceAll('_', ' ')}</option>)}
            </select>
          )}
        </FormField>
        <FormField label="Delivery fee strategy">
          {({ id }) => (
            <select id={id} value={settings.feeStrategy} disabled={Boolean(busy)} onChange={(event) => onChange('feeStrategy', event.target.value)}>
              {feeOptions.map((option) => <option key={option} value={option}>{option.replaceAll('_', ' ')}</option>)}
            </select>
          )}
        </FormField>
      </div>
    </section>
  );
}

function AdminRecords({ customers, orders, payments }) {
  const customerColumns = [
    { key: 'name', label: 'Customer' },
    { key: 'email', label: 'Email' },
  ];
  const orderColumns = [
    { key: 'number', label: 'Order' },
    { key: 'customerEmail', label: 'Customer' },
    { key: 'restaurantName', label: 'Restaurant' },
    { key: 'status', label: 'Status', render: (row) => <StatusBadge status={row.status} /> },
    { key: 'amount', label: 'Amount', render: (row) => formatMoney(row.total + row.fee) },
  ];
  const paymentColumns = [
    { key: 'orderNumber', label: 'Checkout' },
    { key: 'status', label: 'Payment status' },
    { key: 'amount', label: 'Amount', render: (row) => formatMoney(row.amount / 100) },
    { key: 'failureDescription', label: 'Details', render: (row) => row.failureDescription || '—' },
  ];
  return (
    <section className="admin-table-section">
      <div className="section-heading"><h2>Customer directory</h2></div>
      <DataTable columns={customerColumns} rows={customers} emptyMessage="No customer accounts yet." />
      <div className="section-heading"><h2>Orders</h2></div>
      <DataTable columns={orderColumns} rows={orders} emptyMessage="No orders yet." />
      <div className="section-heading"><h2>Payment simulations</h2></div>
      <DataTable columns={paymentColumns} rows={payments} emptyMessage="No checkout attempts yet." />
    </section>
  );
}

function AdminRestaurants({ restaurants, compact = false }) {
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const pageSize = 8;
  const filtered = useMemo(() => restaurants.filter((restaurant) => (
    restaurant.name.toLocaleLowerCase().includes(search.trim().toLocaleLowerCase())
  )), [restaurants, search]);
  const pageCount = Math.max(1, Math.ceil(filtered.length / pageSize));
  const rows = filtered.slice(page * pageSize, (page + 1) * pageSize);
  const columns = [
    { key: 'name', label: 'Restaurant' },
    { key: 'location', label: 'Area coordinates', render: (row) => `${row.x}, ${row.y}` },
    { key: 'open', label: 'Status', render: (row) => <StatusBadge status={row.open ? 'AVAILABLE' : 'OFFLINE'} /> },
  ];

  return (
    <section className="admin-table-section">
      <div className="section-heading"><h2>{compact ? 'Restaurant listings' : 'Restaurants'}</h2></div>
      <SearchField label="Search restaurants" value={search} onChange={(value) => { setSearch(value); setPage(0); }} />
      <DataTable columns={columns} rows={rows} emptyMessage="No restaurants match this search." />
      <Pagination page={page} pageCount={pageCount} onChange={setPage} count={filtered.length} />
    </section>
  );
}

function AdminPartners({ partners, onStatus, busyId, compact = false }) {
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const pageSize = 8;
  const filtered = useMemo(() => partners.filter((partner) => (
    `${partner.name} ${partner.category} ${partner.status}`.toLocaleLowerCase()
      .includes(search.trim().toLocaleLowerCase())
  )), [partners, search]);
  const pageCount = Math.max(1, Math.ceil(filtered.length / pageSize));
  const rows = filtered.slice(page * pageSize, (page + 1) * pageSize);
  const columns = [
    { key: 'name', label: 'Partner' },
    { key: 'category', label: 'Category' },
    { key: 'rating', label: 'Rating', render: (row) => row.rating == null ? '—' : Number(row.rating).toFixed(1) },
    {
      key: 'status',
      label: 'Availability',
      render: (row) => (
        <FormField label={`Availability for ${row.name}`} className="table-select-field">
          {({ id }) => (
            <select id={id} value={row.status} disabled={Boolean(busyId)} onChange={(event) => onStatus(row.id, event.target.value)}>
              <option value="AVAILABLE">Available</option>
              <option value="BUSY">Busy</option>
              <option value="OFFLINE">Offline</option>
            </select>
          )}
        </FormField>
      ),
    },
  ];

  return (
    <section className="admin-table-section">
      <div className="section-heading"><h2>{compact ? 'Partner availability' : 'Delivery partners'}</h2></div>
      <SearchField label="Search delivery partners" value={search} onChange={(value) => { setSearch(value); setPage(0); }} />
      <DataTable columns={columns} rows={rows} emptyMessage="No partners match this search." />
      <Pagination page={page} pageCount={pageCount} onChange={setPage} count={filtered.length} />
    </section>
  );
}

function SearchField({ label, value, onChange }) {
  return (
    <FormField label={label} className="admin-search">
      {({ id }) => <input id={id} type="search" value={value} onChange={(event) => onChange(event.target.value)} />}
    </FormField>
  );
}

function Pagination({ page, pageCount, onChange, count }) {
  if (count <= 8) return <p className="field-note">{count} record{count === 1 ? '' : 's'}</p>;
  return (
    <div className="pagination">
      <span>Page {page + 1} of {pageCount}</span>
      <Button variant="secondary" disabled={page === 0} onClick={() => onChange(page - 1)}>Previous</Button>
      <Button variant="secondary" disabled={page + 1 >= pageCount} onClick={() => onChange(page + 1)}>Next</Button>
    </div>
  );
}

