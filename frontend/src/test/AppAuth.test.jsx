import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import api, { authApi } from '../api/client';
import { AuthProvider } from '../context/AuthContext';
import AuthPage from '../pages/AuthPage';

describe('API client & AuthPage', () => {
  beforeEach(() => {
    sessionStorage.clear();
    localStorage.clear();
    vi.restoreAllMocks();
  });

  it('uses relative baseURL by default when VITE_API_URL is unset', () => {
    expect(api.defaults.baseURL).toBe('');
  });

  it('attaches Bearer token from sessionStorage on outgoing requests', async () => {
    sessionStorage.setItem('bookmg_token', 'jwt-test-token');
    const handler = api.interceptors.request.handlers[0].fulfilled;
    const config = await handler({ headers: {} });
    expect(config.headers.Authorization).toBe('Bearer jwt-test-token');
  });

  it('validates login form and authenticates via authApi.login', async () => {
    const loginSpy = vi.spyOn(authApi, 'login').mockResolvedValue({
      data: {
        accessToken: 'mock-jwt-123',
        user: { email: 'admin@bookmg.com', fullName: 'Admin User', role: 'ROLE_ADMIN', department: 'IT' },
      },
    });

    render(
      <MemoryRouter initialEntries={['/login']}>
        <AuthProvider>
          <AuthPage mode="login" />
        </AuthProvider>
      </MemoryRouter>
    );

    fireEvent.change(screen.getByLabelText(/Work Email/i), {
      target: { value: 'admin@bookmg.com' },
    });
    fireEvent.change(screen.getByLabelText(/Password/i), {
      target: { value: 'admin123' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Sign In to Workspace/i }));

    await waitFor(() => {
      expect(loginSpy).toHaveBeenCalledWith({
        email: 'admin@bookmg.com',
        password: 'admin123',
      });
    });
    expect(sessionStorage.getItem('bookmg_token')).toBe('mock-jwt-123');
  });
});
