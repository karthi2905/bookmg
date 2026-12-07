import React, { useState, useMemo } from 'react';
import {
  ChevronLeft,
  ChevronRight,
  ArrowRight,
  SlidersHorizontal,
  Clock,
  X
} from 'lucide-react';

const COMMON_AMENITIES = [
  'Whiteboard',
  '4K TV & Video Conf',
  'Projector',
  'Fume hood',
  'Oscilloscope',
  'Soldering station',
  '3D printer',
  'GPU workstation',
  'Sound Isolation',
  'Dual Displays'
];

const BASE_TIME_OPTIONS = [];
for (let h = 7; h <= 21; h++) {
  for (const m of [0, 30]) {
    if (h === 21 && m === 30) continue;
    const hh = String(h).padStart(2, '0');
    const mm = String(m).padStart(2, '0');
    const value = `${hh}:${mm}`;
    const period = h >= 12 ? 'PM' : 'AM';
    const hour12 = h % 12 === 0 ? 12 : h % 12;
    const label = `${hour12}:${mm} ${period}`;
    BASE_TIME_OPTIONS.push({ value, label });
  }
}

function formatTimeOption(value) {
  if (!value) return '';
  const [hStr, mStr] = value.split(':');
  const h = Number(hStr);
  const m = Number(mStr);
  if (Number.isNaN(h) || Number.isNaN(m)) return value;
  const period = h >= 12 ? 'PM' : 'AM';
  const hour12 = h % 12 === 0 ? 12 : h % 12;
  return `${hour12}:${String(m).padStart(2, '0')} ${period}`;
}

export default function FilterToolbar({
  selectedDate,
  setSelectedDate,
  startTime,
  setStartTime,
  endTime,
  setEndTime,
  availableOnly,
  setAvailableOnly,
  // Detailed filter props
  selectedType,
  setSelectedType,
  minCapacity,
  setMinCapacity,
  restrictedOnly,
  setRestrictedOnly,
  selectedFeatures = [],
  setSelectedFeatures,
  onResetFilters
}) {
  const [drawerOpen, setDrawerOpen] = useState(false);

  const handlePrevDay = () => {
    const d = new Date(selectedDate);
    d.setDate(d.getDate() - 1);
    setSelectedDate(d.toISOString().split('T')[0]);
  };

  const handleNextDay = () => {
    const d = new Date(selectedDate);
    d.setDate(d.getDate() + 1);
    setSelectedDate(d.toISOString().split('T')[0]);
  };

  const handleToday = () => {
    setSelectedDate(new Date().toISOString().split('T')[0]);
  };

  const toggleFeature = (feat) => {
    if (!setSelectedFeatures) return;
    if (selectedFeatures.includes(feat)) {
      setSelectedFeatures(selectedFeatures.filter((f) => f !== feat));
    } else {
      setSelectedFeatures([...selectedFeatures, feat]);
    }
  };

  const timeOptions = useMemo(() => {
    const map = new Map(BASE_TIME_OPTIONS.map((opt) => [opt.value, opt]));
    if (startTime && !map.has(startTime)) {
      map.set(startTime, { value: startTime, label: formatTimeOption(startTime) });
    }
    if (endTime && !map.has(endTime)) {
      map.set(endTime, { value: endTime, label: formatTimeOption(endTime) });
    }
    return Array.from(map.values()).sort((a, b) => a.value.localeCompare(b.value));
  }, [startTime, endTime]);

  const activeFiltersCount =
    (selectedType ? 1 : 0) +
    (minCapacity ? 1 : 0) +
    (restrictedOnly ? 1 : 0) +
    (selectedFeatures?.length || 0);

  return (
    <div style={{ position: 'relative', marginBottom: '20px' }}>
      {/* Single White Rounded Bar */}
      <div
        className="card"
        style={{
          padding: '12px 16px',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          flexWrap: 'wrap',
          gap: '12px',
        }}
      >
        {/* Left: Today + Date Stepper Pill + Time Range Pill */}
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
          <button
            type="button"
            onClick={handleToday}
            className="btn btn-outline btn-sm"
            style={{ height: '38px', minHeight: '38px', padding: '0 14px', fontWeight: 600, borderRadius: 'var(--radius-input)' }}
          >
            Today
          </button>

          {/* Unified Date Stepper & Picker Group */}
          <div className="toolbar-control-group" style={{ overflow: 'hidden' }}>
            <button
              type="button"
              onClick={handlePrevDay}
              className="toolbar-step-btn"
              title="Previous Day"
              aria-label="Previous Day"
              style={{ borderRight: '1px solid var(--border)' }}
            >
              <ChevronLeft size={15} />
            </button>

            <input
              type="date"
              value={selectedDate}
              onChange={(e) => setSelectedDate(e.target.value)}
              aria-label="Select date"
              style={{
                border: 'none',
                background: 'transparent',
                color: 'var(--text-strong)',
                fontFamily: 'var(--font-family)',
                fontSize: '13px',
                fontWeight: 600,
                height: '100%',
                padding: '0 10px',
                outline: 'none',
                cursor: 'pointer',
                colorScheme: 'light',
              }}
            />

            <button
              type="button"
              onClick={handleNextDay}
              className="toolbar-step-btn"
              title="Next Day"
              aria-label="Next Day"
              style={{ borderLeft: '1px solid var(--border)' }}
            >
              <ChevronRight size={15} />
            </button>
          </div>

          {/* Unified Time Range Dropdown Group */}
          <div className="toolbar-control-group" style={{ paddingLeft: '10px', paddingRight: '4px', gap: '2px' }}>
            <Clock size={14} color="var(--text-muted)" style={{ flexShrink: 0 }} />

            <select
              value={startTime}
              onChange={(e) => {
                const nextStart = e.target.value;
                setStartTime?.(nextStart);
                if (endTime && nextStart >= endTime) {
                  const idx = timeOptions.findIndex((o) => o.value === nextStart);
                  if (idx !== -1 && idx + 2 < timeOptions.length) {
                    setEndTime?.(timeOptions[idx + 2].value);
                  } else if (idx !== -1 && idx + 1 < timeOptions.length) {
                    setEndTime?.(timeOptions[idx + 1].value);
                  }
                }
              }}
              aria-label="Start time"
              className="toolbar-inline-select"
            >
              {timeOptions.map((opt) => (
                <option key={`start-${opt.value}`} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>

            <ArrowRight size={13} color="var(--text-muted)" style={{ flexShrink: 0 }} />

            <select
              value={endTime}
              onChange={(e) => setEndTime?.(e.target.value)}
              aria-label="End time"
              className="toolbar-inline-select"
            >
              {timeOptions
                .filter((opt) => !startTime || opt.value > startTime)
                .map((opt) => (
                  <option key={`end-${opt.value}`} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
            </select>
          </div>
        </div>

        {/* Right: Available Toggle & More Filters */}
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap', marginLeft: 'auto' }}>
          {/* "Available only" Toggle Pill */}
          <button
            type="button"
            role="switch"
            aria-checked={availableOnly}
            onClick={() => setAvailableOnly(!availableOnly)}
            style={{
              height: '38px',
              padding: '0 12px',
              borderRadius: 'var(--radius-input)',
              border: '1px solid',
              borderColor: availableOnly ? 'var(--primary)' : 'var(--border)',
              backgroundColor: availableOnly ? 'var(--accent-lime-soft)' : 'var(--bg-subtle)',
              display: 'inline-flex',
              alignItems: 'center',
              gap: '8px',
              cursor: 'pointer',
              userSelect: 'none',
              fontFamily: 'var(--font-family)',
              fontSize: '13px',
              color: 'var(--text-strong)',
              fontWeight: availableOnly ? 600 : 500,
              transition: 'all var(--transition-fast)',
            }}
          >
            <span
              style={{
                width: '32px',
                height: '18px',
                borderRadius: '9999px',
                backgroundColor: availableOnly ? 'var(--primary)' : '#CBD5E1',
                position: 'relative',
                transition: 'background-color var(--transition-fast)',
                flexShrink: 0,
              }}
            >
              <span
                style={{
                  width: '14px',
                  height: '14px',
                  borderRadius: '50%',
                  backgroundColor: '#FFFFFF',
                  position: 'absolute',
                  top: '2px',
                  left: availableOnly ? '16px' : '2px',
                  transition: 'left var(--transition-fast)',
                  boxShadow: '0 1px 2px rgba(0,0,0,0.2)',
                }}
              />
            </span>
            <span>Available only</span>
          </button>

          {/* "More filters" Button */}
          <button
            type="button"
            onClick={() => setDrawerOpen(!drawerOpen)}
            className={`btn btn-outline btn-sm ${drawerOpen ? 'btn-secondary' : ''}`}
            style={{
              height: '38px',
              minHeight: '38px',
              padding: '0 14px',
              borderRadius: 'var(--radius-input)',
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              fontWeight: 600,
              backgroundColor: drawerOpen || activeFiltersCount > 0 ? 'var(--bg-subtle)' : '#FFFFFF',
              borderColor: drawerOpen || activeFiltersCount > 0 ? 'var(--primary)' : 'var(--border)',
            }}
          >
            <SlidersHorizontal size={14} />
            <span>More filters</span>
            {activeFiltersCount > 0 && (
              <span
                style={{
                  backgroundColor: 'var(--primary)',
                  color: '#FFFFFF',
                  fontSize: '10px',
                  fontWeight: 700,
                  width: '18px',
                  height: '18px',
                  borderRadius: '50%',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  lineHeight: 1,
                }}
              >
                {activeFiltersCount}
              </span>
            )}
          </button>
        </div>
      </div>

      {/* Filters Popover / Panel */}
      {drawerOpen && (
        <div
          className="card"
          style={{
            position: 'absolute',
            top: 'calc(100% + 8px)',
            right: 0,
            width: '100%',
            maxWidth: '460px',
            padding: '20px',
            zIndex: 60,
            boxShadow: '0 16px 40px rgba(11, 36, 32, 0.14), 0 4px 12px rgba(16, 24, 40, 0.06)',
            animation: 'fadeIn 120ms ease-out',
          }}
        >
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              marginBottom: '16px',
              paddingBottom: '10px',
              borderBottom: '1px solid var(--border)',
            }}
          >
            <div style={{ fontSize: '15px', fontWeight: 600, color: 'var(--text-strong)' }}>
              Filter Resources
            </div>
            <button
              type="button"
              onClick={() => setDrawerOpen(false)}
              className="btn-ghost"
              style={{ padding: '4px', border: 'none', cursor: 'pointer' }}
            >
              <X size={16} color="var(--text-muted)" />
            </button>
          </div>

          {/* Resource Type */}
          <div style={{ marginBottom: '16px' }}>
            <label className="form-label">Resource Type</label>
            <select
              value={selectedType}
              onChange={(e) => setSelectedType?.(e.target.value)}
              className="select-field"
            >
              <option value="">All Spaces &amp; Equipment</option>
              <option value="MEETING_ROOM">Meeting Rooms</option>
              <option value="LAB">Laboratories</option>
              <option value="EQUIPMENT">Specialized Equipment</option>
              <option value="CONFERENCE_HALL">Auditoriums &amp; Halls</option>
            </select>
          </div>

          {/* Minimum Capacity */}
          <div style={{ marginBottom: '16px' }}>
            <label className="form-label">Minimum Capacity</label>
            <select
              value={minCapacity}
              onChange={(e) => setMinCapacity?.(e.target.value)}
              className="select-field"
            >
              <option value="">Any Capacity</option>
              <option value="4">4+ People</option>
              <option value="8">8+ People</option>
              <option value="15">15+ People</option>
              <option value="50">50+ People</option>
            </select>
          </div>

          {/* Restricted Only */}
          <div style={{ marginBottom: '16px' }}>
            <label
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '8px',
                cursor: 'pointer',
                fontSize: '13px',
                color: 'var(--text-strong)',
              }}
            >
              <input
                type="checkbox"
                checked={restrictedOnly}
                onChange={(e) => setRestrictedOnly?.(e.target.checked)}
                style={{ accentColor: 'var(--primary)', width: '16px', height: '16px' }}
              />
              <span>Restricted only (requires approvals)</span>
            </label>
          </div>

          {/* Features Multiselect */}
          {setSelectedFeatures && (
            <div style={{ marginBottom: '20px' }}>
              <label className="form-label">Equipment &amp; Facilities</label>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px', marginTop: '6px' }}>
                {COMMON_AMENITIES.map((feat) => {
                  const isSelected = selectedFeatures.includes(feat);
                  return (
                    <button
                      key={feat}
                      type="button"
                      onClick={() => toggleFeature(feat)}
                      style={{
                        padding: '4px 10px',
                        borderRadius: 'var(--radius-pill)',
                        border: '1px solid',
                        borderColor: isSelected ? 'var(--primary)' : 'var(--border)',
                        backgroundColor: isSelected ? 'var(--accent-lime-soft)' : 'var(--bg-subtle)',
                        color: isSelected ? 'var(--text-strong)' : 'var(--text-body)',
                        fontSize: '12px',
                        fontWeight: isSelected ? 600 : 400,
                        cursor: 'pointer',
                        transition: 'all var(--transition-fast)',
                      }}
                    >
                      {feat}
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          {/* Filter Footer Actions */}
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              paddingTop: '12px',
              borderTop: '1px solid var(--border)',
            }}
          >
            <button
              type="button"
              onClick={onResetFilters}
              className="btn btn-ghost btn-sm"
              style={{ color: 'var(--text-muted)' }}
            >
              Reset Filters
            </button>

            <button
              type="button"
              onClick={() => setDrawerOpen(false)}
              className="btn btn-primary btn-sm"
            >
              Done
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
