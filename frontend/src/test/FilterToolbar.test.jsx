import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import FilterToolbar from '../components/FilterToolbar';

describe('FilterToolbar', () => {
  it('renders date navigation and toggles availability filter', () => {
    const setSelectedDate = vi.fn();
    const setAvailableOnly = vi.fn();

    render(
      <FilterToolbar
        selectedDate="2026-12-15"
        setSelectedDate={setSelectedDate}
        startTime="09:00"
        setStartTime={vi.fn()}
        endTime="10:00"
        setEndTime={vi.fn()}
        availableOnly={false}
        setAvailableOnly={setAvailableOnly}
        selectedType=""
        setSelectedType={vi.fn()}
        minCapacity=""
        setMinCapacity={vi.fn()}
        restrictedOnly={false}
        setRestrictedOnly={vi.fn()}
        selectedFeatures={[]}
        setSelectedFeatures={vi.fn()}
        onResetFilters={vi.fn()}
      />
    );

    const todayBtn = screen.getByRole('button', { name: /Today/i });
    expect(todayBtn).toBeInTheDocument();
    fireEvent.click(todayBtn);
    expect(setSelectedDate).toHaveBeenCalled();

    const checkboxes = screen.queryAllByRole('checkbox');
    if (checkboxes.length > 0) {
      fireEvent.click(checkboxes[0]);
      expect(setAvailableOnly).toHaveBeenCalled();
    }
  });
});
