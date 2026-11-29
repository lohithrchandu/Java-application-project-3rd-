import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import App from './app/App.jsx';
import './styles/tokens.css';
import './styles/base.css';
import './styles/components.css';
import './styles/shell.css';
import './styles/auth.css';
import './styles/customer.css';
import './styles/restaurant.css';
import './styles/dashboards.css';

createRoot(document.getElementById('root')).render(
  <StrictMode><App /></StrictMode>,
);
