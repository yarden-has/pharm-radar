'use client';

import { useEffect, useRef } from 'react';
import L from 'leaflet';
import type {
  BranchMultiAvailability,
  SplitPlan,
  UserLocation,
} from '@/lib/types';
import { formatDistanceHe } from '@/lib/geo';

interface PharmacyMapProps {
  location: UserLocation;
  branches: BranchMultiAvailability[];
  selectedBranchId: string | null;
  splitPlan: SplitPlan | null;
  showSplitRoute: boolean;
  onSelectBranch: (id: string) => void;
}

function escapeHtml(text: string): string {
  return text
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;');
}

export default function PharmacyMap({
  location,
  branches,
  selectedBranchId,
  splitPlan,
  showSplitRoute,
  onSelectBranch,
}: PharmacyMapProps) {
  const containerRef = useRef<HTMLDivElement>(null);
  const mapRef = useRef<L.Map | null>(null);
  const layerGroupRef = useRef<L.LayerGroup | null>(null);
  const markersRef = useRef<Map<string, L.Marker>>(new Map());

  // Initialize Leaflet map once
  useEffect(() => {
    if (!containerRef.current || mapRef.current) return;

    const map = L.map(containerRef.current, {
      center: [location.lat, location.lng],
      zoom: 13,
      zoomControl: true,
    });

    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
      maxZoom: 19,
    }).addTo(map);

    const group = L.layerGroup().addTo(map);
    const markers = markersRef.current;
    mapRef.current = map;
    layerGroupRef.current = group;

    const containerEl = containerRef.current;
    let rafId = 0;
    const resizeObserver =
      typeof ResizeObserver !== 'undefined'
        ? new ResizeObserver(() => {
            cancelAnimationFrame(rafId);
            rafId = requestAnimationFrame(() => {
              map.invalidateSize({ animate: false });
            });
          })
        : null;
    if (resizeObserver) {
      resizeObserver.observe(containerEl);
    }

    return () => {
      cancelAnimationFrame(rafId);
      resizeObserver?.disconnect();
      map.remove();
      mapRef.current = null;
      layerGroupRef.current = null;
      markers.clear();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Re-render markers, split-route polyline, and fit bounds when data changes
  useEffect(() => {
    const map = mapRef.current;
    const group = layerGroupRef.current;
    if (!map || !group) return;

    group.clearLayers();
    markersRef.current.clear();

    // User location marker
    const userIcon = L.divIcon({
      className: 'user-pin-wrapper',
      html: `<div style="width:16px;height:16px;border-radius:50%;background:#163B2D;border:3px solid #FAFAF8;box-shadow:0 2px 8px rgba(22,59,45,0.35);"></div>`,
      iconSize: [16, 16],
      iconAnchor: [8, 8],
    });
    L.marker([location.lat, location.lng], { icon: userIcon, zIndexOffset: 1000 })
      .bindPopup(`<strong>המיקום שנבחר</strong><br/>${escapeHtml(location.label)}`)
      .addTo(group);

    const splitIndexById = new Map<string, number>();
    splitPlan?.stops.forEach((s, idx) => {
      splitIndexById.set(s.branch.id, idx);
    });

    // Draw Orienteering purple course polyline when split route exists
    if (splitPlan && splitPlan.stops.length >= 2) {
      const routeCoords: L.LatLngExpression[] = [
        [location.lat, location.lng],
        ...splitPlan.stops.map((s) => [s.branch.lat, s.branch.lng] as [number, number]),
      ];
      L.polyline(routeCoords, {
        color: '#8E1F6B',
        weight: 3.5,
        dashArray: '7, 6',
        opacity: 0.9,
      }).addTo(group);
    }

    const boundsPoints: L.LatLngExpression[] = [[location.lat, location.lng]];

    for (const branch of branches) {
      const splitIdx = splitIndexById.get(branch.id);
      const isStop = splitIdx !== undefined;
      const isSelected = selectedBranchId === branch.id;
      const num = isStop ? splitIdx + 1 : branch.controlNumber;

      const chainColor = branch.chain === 'super-pharm' ? '#0D7A66' : '#1D4ED8';
      const bg = isStop || isSelected ? '#8E1F6B' : '#FFFFFF';
      const fg = isStop || isSelected ? '#FFFFFF' : chainColor;
      const border = isStop || isSelected ? '#163B2D' : chainColor;
      const size = isStop || isSelected ? 30 : 25;

      const icon = L.divIcon({
        className: 'isom-control-marker',
        html: `<div style="width:${size}px;height:${size}px;border-radius:50%;background:${bg};color:${fg};border:2.5px solid ${border};display:flex;align-items:center;justify-content:center;font-weight:800;font-size:12px;font-variant-numeric:tabular-nums;box-shadow:0 2px 6px rgba(22,59,45,0.28);">${num}</div>`,
        iconSize: [size, size],
        iconAnchor: [size / 2, size / 2],
      });

      const marker = L.marker([branch.lat, branch.lng], {
        icon,
        zIndexOffset: isStop || isSelected ? 900 : branch.isFullMatch ? 500 : 100,
      }).addTo(group);

      const statusText = `${branch.availableCount} מתוך ${branch.requestedCount} במלאי`;
      const chainLabel = branch.chain === 'super-pharm' ? 'סופר-פארם' : 'מכבי פארם';
      marker.bindPopup(
        `<div style="min-width:190px;font-family:Heebo,sans-serif;">
          <div style="font-size:11px;font-weight:800;color:${chainColor};">${chainLabel} · ${statusText}</div>
          <div style="font-size:14px;font-weight:800;color:#18221D;margin-top:2px;">${escapeHtml(branch.name)}</div>
          <div style="font-size:12px;color:#4A5A52;">${escapeHtml(branch.address)} · ${formatDistanceHe(branch.distanceMeters)}</div>
          <div style="margin-top:8px;">
            <a href="${escapeHtml(branch.wazeUrl)}" target="_blank" rel="noopener noreferrer" style="display:inline-block;background:#163B2D;color:#FFFFFF;padding:4px 10px;border-radius:4px;font-size:12px;font-weight:700;text-decoration:none;">ניווט Waze</a>
          </div>
        </div>`,
      );

      marker.on('click', () => {
        onSelectBranch(branch.id);
      });

      markersRef.current.set(branch.id, marker);
      if (isStop || boundsPoints.length < 16) {
        boundsPoints.push([branch.lat, branch.lng]);
      }
    }

    if (showSplitRoute && splitPlan && splitPlan.stops.length > 0) {
      const splitPts: L.LatLngExpression[] = [
        [location.lat, location.lng],
        ...splitPlan.stops.map((s) => [s.branch.lat, s.branch.lng] as [number, number]),
      ];
      map.fitBounds(L.latLngBounds(splitPts), { padding: [48, 48], maxZoom: 15 });
    } else if (boundsPoints.length > 1) {
      map.fitBounds(L.latLngBounds(boundsPoints), { padding: [40, 40], maxZoom: 15 });
    } else {
      map.setView([location.lat, location.lng], 13);
    }
  }, [location, branches, selectedBranchId, splitPlan, showSplitRoute, onSelectBranch]);

  // Pan and open popup when user clicks a branch row in the list
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !selectedBranchId) return;
    const marker = markersRef.current.get(selectedBranchId);
    if (marker) {
      map.flyTo(marker.getLatLng(), Math.max(map.getZoom(), 14), { duration: 0.35 });
      marker.openPopup();
    }
  }, [selectedBranchId]);

  return (
    <div
      ref={containerRef}
      className="h-full min-h-[380px] w-full"
      aria-label="מפת סניפי בתי מרקחת"
    />
  );
}
