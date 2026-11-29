import { useEffect, useRef } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';

/** Leaflet map using only the coordinates returned by the tracking API. */
export default function TrackingMap({ tracking }) {
  const host = useRef(null);
  const mapRef = useRef(null);
  const layersRef = useRef(null);

  useEffect(() => {
    if (!host.current || mapRef.current) return undefined;
    const map = L.map(host.current, { scrollWheelZoom: false });
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
      maxZoom: 19,
    }).addTo(map);
    map.setView([20.5937, 78.9629], 5);
    mapRef.current = map;
    layersRef.current = L.layerGroup().addTo(map);
    return () => {
      map.remove();
      mapRef.current = null;
      layersRef.current = null;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    const layers = layersRef.current;
    if (!map || !layers) return;
    layers.clearLayers();

    const points = (tracking?.path || []).map((point) => [point.latitude, point.longitude]);
    const current = tracking?.currentLocation
      ? [tracking.currentLocation.latitude, tracking.currentLocation.longitude]
      : null;
    const destination = tracking?.destinationLatitude == null
      ? null
      : [tracking.destinationLatitude, tracking.destinationLongitude];

    if (points.length > 1) {
      L.polyline(points, { color: '#a94426', weight: 4, opacity: 0.8 }).addTo(layers);
    }
    if (current) {
      L.circleMarker(current, {
        radius: 8,
        color: '#fffefa',
        weight: 3,
        fillColor: '#a94426',
        fillOpacity: 1,
      }).bindPopup('Delivery partner’s last reported location').addTo(layers);
    }
    if (destination) {
      L.circleMarker(destination, {
        radius: 9,
        color: '#fffefa',
        weight: 3,
        fillColor: '#286341',
        fillOpacity: 1,
      }).bindPopup('Delivery destination').addTo(layers);
    }

    const bounds = [current, destination].filter(Boolean);
    if (points.length) bounds.push(...points);
    if (bounds.length > 1) map.fitBounds(L.latLngBounds(bounds).pad(0.2), { maxZoom: 15 });
    else if (bounds.length === 1) map.setView(bounds[0], 14);
  }, [tracking]);

  return <div className="tracking-map" ref={host} role="img" aria-label="Map showing the courier’s reported locations and delivery destination" />;
}
