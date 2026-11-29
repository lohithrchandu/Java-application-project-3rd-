import { createContext, useCallback, useContext, useEffect, useId, useRef, useState } from 'react';
import { nextCartQuantity, ORDER_STATUSES, PARTNER_STATUSES } from './lib/domain';

const ToastContext = createContext(null);

/** Reusable action button with variants and duplicate-submit protection. */
export function Button({
  children,
  variant = 'primary',
  loading = false,
  disabled = false,
  type = 'button',
  onClick,
  className = '',
  ...props
}) {
  const clickLock = useRef(false);

  async function handleClick(event) {
    if (!onClick || clickLock.current) return;
    clickLock.current = true;
    try {
      await onClick(event);
    } finally {
      clickLock.current = false;
    }
  }

  return (
    <button
      className={`button button-${variant} ${className}`.trim()}
      type={type}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      onClick={handleClick}
      {...props}
    >
      {loading ? <span className="button-spinner" aria-hidden="true" /> : null}
      {children}
    </button>
  );
}

/** Simple surface wrapper for related content. */
export function Card({ children, className = '', ...props }) {
  return <section className={`card ${className}`.trim()} {...props}>{children}</section>;
}

/** Compact label for non-order state. */
export function Badge({ children, tone = 'neutral', ...props }) {
  return <span className={`badge badge-${tone}`} {...props}>{children}</span>;
}

/** Friendly label and color for a backend order or partner status. */
export function StatusBadge({ status }) {
  const definition = ORDER_STATUSES[status] || PARTNER_STATUSES[status];
  return <Badge tone={definition?.tone || 'neutral'}>{definition?.label || status || 'Unknown'}</Badge>;
}

/** Accessible modal with Escape handling, focus trapping, and focus restoration. */
export function Modal({ open, onClose, title, children, className = '', backdropClassName = '' }) {
  const dialogRef = useRef(null);
  const returnFocusRef = useRef(null);
  const onCloseRef = useRef(onClose);
  const titleId = useId();
  onCloseRef.current = onClose;

  useEffect(() => {
    if (!open) return undefined;
    returnFocusRef.current = document.activeElement;
    const dialog = dialogRef.current;
    const focusable = dialog?.querySelectorAll(
      'button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), a[href], [tabindex]:not([tabindex="-1"])',
    );
    (focusable?.[0] || dialog)?.focus();

    function handleKeyDown(event) {
      if (event.key === 'Escape') {
        event.preventDefault();
        onCloseRef.current();
        return;
      }
      if (event.key !== 'Tab') return;
      const current = dialogRef.current;
      const items = current?.querySelectorAll(
        'button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), a[href], [tabindex]:not([tabindex="-1"])',
      );
      if (!items?.length) {
        event.preventDefault();
        current?.focus();
        return;
      }
      const first = items[0];
      const last = items[items.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }

    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('keydown', handleKeyDown);
      if (returnFocusRef.current instanceof HTMLElement) returnFocusRef.current.focus();
    };
  }, [open]);

  if (!open) return null;
  return (
    <div className={`modal-backdrop ${backdropClassName}`.trim()} onMouseDown={(event) => {
      if (event.target === event.currentTarget) onCloseRef.current();
    }}>
      <section
        ref={dialogRef}
        className={`modal card ${className}`.trim()}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex="-1"
      >
        <div className="modal-heading">
          <h2 id={titleId}>{title}</h2>
          <Button type="button" variant="icon" aria-label="Close dialog" onClick={onClose}>×</Button>
        </div>
        {children}
      </section>
    </div>
  );
}

/** Modal variant aligned to the side of the screen. */
export function Drawer({ open, onClose, title, children }) {
  return (
    <Modal open={open} onClose={onClose} title={title} className="drawer" backdropClassName="drawer-backdrop">
      {children}
    </Modal>
  );
}

/** App-level toast provider; call useToast from any feature. */
export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);
  const addToast = useCallback((message, tone = 'success') => {
    const id = `${Date.now()}-${Math.random()}`;
    setToasts((current) => [...current, { id, message, tone }]);
  }, []);

  return (
    <ToastContext.Provider value={addToast}>
      {children}
      <div className="toast-stack" aria-live="polite" aria-relevant="additions">
        {toasts.map((toast) => (
          <ToastItem key={toast.id} toast={toast} onDismiss={() => {
            setToasts((current) => current.filter((item) => item.id !== toast.id));
          }} />
        ))}
      </div>
    </ToastContext.Provider>
  );
}

function ToastItem({ toast, onDismiss }) {
  useEffect(() => {
    const timer = window.setTimeout(onDismiss, 4500);
    return () => window.clearTimeout(timer);
  }, [onDismiss]);

  return (
    <div className={`toast toast-${toast.tone}`} role={toast.tone === 'error' ? 'alert' : 'status'}>
      <span>{toast.message}</span>
      <button type="button" aria-label="Dismiss notification" onClick={onDismiss}>×</button>
    </div>
  );
}

export function useToast() {
  const context = useContext(ToastContext);
  if (!context) throw new Error('useToast must be used inside ToastProvider.');
  return context;
}

/** Reserved-space loading placeholder to reduce layout movement. */
export function Skeleton({ className = '', lines = 1 }) {
  return (
    <div className={`skeleton-group ${className}`.trim()} role="status" aria-label="Loading">
      {Array.from({ length: lines }, (_, index) => <span className="skeleton" key={index} />)}
    </div>
  );
}

/** Empty-result message with an optional next action. */
export function EmptyState({ title, children, action, className = '' }) {
  return (
    <div className={`empty-state ${className}`.trim()}>
      <span className="empty-art" aria-hidden="true">✦</span>
      <h2>{title}</h2>
      {children ? <p>{children}</p> : null}
      {action}
    </div>
  );
}

/** Error message with a retry action when one is available. */
export function ErrorState({ message, onRetry }) {
  return (
    <div className="error-state" role="alert">
      <strong>We couldn’t load this yet.</strong>
      <span>{message}</span>
      {onRetry ? <Button variant="secondary" onClick={onRetry}>Try again</Button> : null}
    </div>
  );
}

/** Label, control, and inline validation message. */
export function FormField({ label, error, hint, id, children, className = '' }) {
  const generatedId = useId();
  const fieldId = id || generatedId;
  const errorId = `${fieldId}-error`;
  const hintId = `${fieldId}-hint`;
  return (
    <div className={`form-field ${className}`.trim()}>
      <label htmlFor={fieldId}>{label}</label>
      {typeof children === 'function'
        ? children({ id: fieldId, 'aria-invalid': Boolean(error), 'aria-describedby': error ? errorId : hint ? hintId : undefined })
        : children}
      {hint ? <span className="field-hint" id={hintId}>{hint}</span> : null}
      {error ? <span className="field-error" id={errorId}>{error}</span> : null}
    </div>
  );
}

/** Semantic table that switches to labeled stacked cards on narrow screens. */
export function DataTable({ columns, rows, rowKey = (row) => row.id, emptyMessage = 'No records available.' }) {
  if (!rows.length) return <EmptyState title="Nothing to show">{emptyMessage}</EmptyState>;
  return (
    <div className="responsive-table-wrap">
      <table className="responsive-table">
        <thead><tr>{columns.map((column) => <th key={column.key} scope="col">{column.label}</th>)}</tr></thead>
        <tbody>
          {rows.map((row) => (
            <tr key={rowKey(row)}>
              {columns.map((column) => (
                <td key={column.key} data-label={column.label}>
                  {column.render ? column.render(row) : row[column.key]}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

/** Quantity control; callers decide which backend-supported changes are enabled. */
export function QuantityStepper({ value, onDecrease, onIncrease, canDecrease = true, disabled = false }) {
  const nextValue = nextCartQuantity(value, 1);
  return (
    <div className="quantity-stepper" role="group" aria-label={`Quantity ${value}`}>
      <button type="button" aria-label="Decrease quantity" disabled={disabled || !canDecrease} onClick={onDecrease}>−</button>
      <output aria-live="polite">{value}</output>
      <button type="button" aria-label="Increase quantity" disabled={disabled || nextValue === value} onClick={() => onIncrease(nextValue)}>+</button>
    </div>
  );
}

/** Keyboard-operable tab list for switching related dashboard views. */
export function Tabs({ tabs, value, onChange, label }) {
  return (
    <div className="tabs" role="tablist" aria-label={label}>
      {tabs.map((tab) => (
        <button
          key={tab.value}
          type="button"
          role="tab"
          aria-selected={value === tab.value}
          tabIndex={value === tab.value ? 0 : -1}
          onClick={() => onChange(tab.value)}
          onKeyDown={(event) => {
            const currentIndex = tabs.findIndex((item) => item.value === value);
            let nextIndex = currentIndex;
            if (event.key === 'ArrowRight') nextIndex = (currentIndex + 1) % tabs.length;
            else if (event.key === 'ArrowLeft') nextIndex = (currentIndex - 1 + tabs.length) % tabs.length;
            else if (event.key === 'Home') nextIndex = 0;
            else if (event.key === 'End') nextIndex = tabs.length - 1;
            else return;
            event.preventDefault();
            onChange(tabs[nextIndex].value);
            event.currentTarget.parentElement?.querySelectorAll('[role="tab"]')[nextIndex]?.focus();
          }}
        >
          {tab.label}
        </button>
      ))}
    </div>
  );
}

/** Ordered progress summary for statuses the API actually returns. */
export function Timeline({ status }) {
  const steps = ['PLACED', 'ASSIGNED', 'PICKED_UP', 'DELIVERED'];
  const normalizedStatus = status === 'DELAYED' ? 'PICKED_UP' : status === 'REASSIGNING' ? 'ASSIGNED' : status;
  const currentIndex = steps.indexOf(normalizedStatus);
  const cancelled = status === 'CANCELLED';
  return (
    <ol className="timeline" aria-label="Order progress">
      {steps.map((step, index) => {
        const definition = ORDER_STATUSES[step];
        const complete = !cancelled && currentIndex >= index;
        return (
          <li key={step} className={complete ? 'complete' : ''}>
            <span aria-hidden="true">{complete ? '✓' : index + 1}</span>
            <span>{definition.label}</span>
          </li>
        );
      })}
      {cancelled ? <li className="timeline-cancelled"><span>×</span><span>Cancelled</span></li> : null}
    </ol>
  );
}

/** Name-derived initials avatar without external image requests. */
export function Avatar({ name = '', className = '' }) {
  const hue = Array.from(name).reduce((total, character) => total + character.charCodeAt(0), 0) % 360;
  const initials = name.trim().split(/\s+/).slice(0, 2).map((part) => part[0]).join('').toUpperCase() || '?';
  return (
    <span
      className={`avatar ${className}`.trim()}
      style={{ '--avatar-hue': hue }}
      role="img"
      aria-label={name ? `Avatar for ${name}` : 'User avatar'}
    >
      {initials}
    </span>
  );
}

/** Compact stat card for data returned by an API. */
export function StatCard({ label, value, detail }) {
  return (
    <Card className="stat-card">
      <span>{label}</span>
      <strong>{value ?? '—'}</strong>
      {detail ? <small>{detail}</small> : null}
    </Card>
  );
}
