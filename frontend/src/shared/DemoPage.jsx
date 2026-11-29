import { useState } from 'react';
import {
  Avatar,
  Badge,
  Button,
  Card,
  DataTable,
  EmptyState,
  ErrorState,
  Drawer,
  FormField,
  Modal,
  QuantityStepper,
  Skeleton,
  StatusBadge,
  Tabs,
  Timeline,
  useToast,
} from './components';

/** Development-only preview of the shared UI primitives. */
export default function DemoPage() {
  const [modalOpen, setModalOpen] = useState(false);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const toast = useToast();
  const columns = [
    { key: 'name', label: 'Component' },
    { key: 'state', label: 'Preview' },
  ];
  const rows = [
    { id: 'button', name: 'Button', state: 'Ready' },
    { id: 'badge', name: 'Status badge', state: 'Ready' },
  ];

  return (
    <main className="demo-page">
      <span className="eyebrow">COMPONENT PREVIEW</span>
      <h1>Gather design system</h1>
      <p className="muted">Preview the shared building blocks used throughout the app.</p>
      <div className="demo-grid">
        <Card><h2>Buttons and badges</h2><Button>Primary action</Button> <Button variant="secondary">Secondary</Button><p><Badge tone="success">Available</Badge> <StatusBadge status="PICKED_UP" /></p></Card>
        <Card><h2>Data entry</h2><FormField label="Example field"><input id="demo-field" placeholder="Type here" /></FormField></Card>
        <Card><h2>Identity and quantity</h2><Avatar name="Gather Kitchen" /><QuantityStepper value={2} onDecrease={() => {}} onIncrease={() => {}} /></Card>
        <Card><h2>Loading and empty</h2><Skeleton lines={2} /><EmptyState title="No items yet">Your data will appear here.</EmptyState></Card>
        <Card><h2>Navigation</h2><Tabs label="Demo tabs" tabs={[{ label: 'One', value: 'one' }, { label: 'Two', value: 'two' }]} value="one" onChange={() => {}} /></Card>
        <Card><h2>Order progress</h2><Timeline status="ASSIGNED" /></Card>
        <Card>
          <h2>Dialogs and notifications</h2>
          <div className="demo-actions">
            <Button variant="secondary" onClick={() => setModalOpen(true)}>Open modal</Button>
            <Button variant="secondary" onClick={() => setDrawerOpen(true)}>Open drawer</Button>
            <Button variant="soft" onClick={() => toast('Toast preview is working.')}>Show toast</Button>
          </div>
          <Modal open={modalOpen} onClose={() => setModalOpen(false)} title="Modal preview">
            <p>The dialog traps keyboard focus, closes with Escape, and returns focus to its opener.</p>
            <Button onClick={() => setModalOpen(false)}>Done</Button>
          </Modal>
          <Drawer open={drawerOpen} onClose={() => setDrawerOpen(false)} title="Drawer preview">
            <p>Drawers use the same accessible dialog behavior.</p>
            <Button onClick={() => setDrawerOpen(false)}>Close drawer</Button>
          </Drawer>
        </Card>
        <Card><h2>Responsive data table</h2><DataTable columns={columns} rows={rows} /></Card>
        <Card><h2>Error with retry</h2><ErrorState message="This is a preview of the retry state." onRetry={() => toast('Retry action previewed.')} /></Card>
      </div>
    </main>
  );
}
