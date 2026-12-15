import { test, expect } from '@playwright/test';

test.describe('BookMg End-to-End Platform Flows', () => {
  test('landing page loads and public resource catalog endpoint responds', async ({ page, request }) => {
    await page.goto('/');
    await expect(page).toHaveTitle(/BookMg|frontend/i);
    await expect(page.locator('body')).toContainText(/BookMg/i);

    const resourcesRes = await request.get('/api/v1/resources');
    expect(resourcesRes.status()).toBe(200);
    const resources = await resourcesRes.json();
    expect(Array.isArray(resources)).toBeTruthy();
    expect(resources.length).toBeGreaterThan(0);

    const unauthRes = await request.get('/api/v1/bookings/my');
    expect(unauthRes.status()).toBe(401);
  });

  test('user can sign in via /login and access the workspace dashboard', async ({ page }) => {
    await page.goto('/login');

    await page.getByLabel(/Work Email/i).fill('admin@bookmg.com');
    await page.getByLabel(/Password/i).fill('admin123');
    await page.getByRole('button', { name: /Sign In to Workspace/i }).click();

    await page.waitForURL(/\/app\/dashboard/, { timeout: 15_000 });
    await expect(page.locator('body')).toContainText(/Dashboard|Resources|Bookings/i);
  });
});
