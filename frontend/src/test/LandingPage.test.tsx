import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { LandingPage } from '../pages/LandingPage';
import { App } from '../App';
import { extractMachineIdFromUrl } from '../utils/machine';
import * as api from '../services/api';

vi.mock('../services/api', () => ({
  getMachine: vi.fn(),
  getProductCatalog: vi.fn(),
  createOrder: vi.fn(),
  getOrder: vi.fn(),
  getOrderStatus: vi.fn(),
  API_BASE_URL: 'http://localhost:8080',
}));

describe('FreshVend Landing Page — Simplified Moss Island Design & Routing', () => {
  const mockMachine = {
    machineId: 'VM001',
    name: 'Máy bán hàng tầng 1',
    status: 'ACTIVE' as const,
    message: null,
  };

  beforeEach(() => {
    vi.clearAllMocks();
    if (typeof window !== 'undefined' && window.sessionStorage) {
      window.sessionStorage.clear();
    }
    vi.mocked(api.getMachine).mockResolvedValue(mockMachine);
    vi.mocked(api.getProductCatalog).mockResolvedValue({
      machineId: 'VM001',
      products: [],
    });
  });

  it('renders LandingPage with FreshVend brand identity and machine ID', async () => {
    const handleStart = vi.fn();

    render(
      <LandingPage
        machineId="VM001"
        onStartShopping={handleStart}
      />
    );

    // Verify Brand Logo
    expect(screen.getAllByText('FreshVend')[0]).toBeInTheDocument();

    // Verify Headline
    expect(screen.getByText(/^Vending Machine/)).toBeInTheDocument();
    expect(screen.getByText('Prototype')).toBeInTheDocument();

    // Verify Machine ID badge
    await waitFor(() => {
      expect(screen.getAllByText(/VM001/i).length).toBeGreaterThan(0);
    });

    // Verify chip tag
    expect(screen.getByText('Máy bán hàng tự động thông minh')).toBeInTheDocument();

    // Verify subtitle text
    expect(screen.getByText(/Quét mã QR/)).toBeInTheDocument();

    // Verify trust line
    expect(screen.getByText(/Thanh toán an toàn qua VietQR/)).toBeInTheDocument();
  });

  it('renders background and island images', () => {
    const handleStart = vi.fn();

    const { container } = render(
      <LandingPage
        machineId="VM001"
        onStartShopping={handleStart}
      />
    );

    // Background image query directly via attribute
    const bgImage = container.querySelector('img[src*="background.png"]');
    expect(bgImage).toBeTruthy();

    // Main island image
    const mainIsland = screen.getByAltText('Hòn đảo rêu FreshVend');
    expect(mainIsland).toBeInTheDocument();
  });

  it('renders machine status indicator', async () => {
    const handleStart = vi.fn();

    render(
      <LandingPage
        machineId="VM001"
        onStartShopping={handleStart}
      />
    );

    await waitFor(() => {
      expect(screen.getByText(/Sẵn sàng/)).toBeInTheDocument();
    });
  });

  it('triggers onStartShopping when clicking the Primary CTA button', () => {
    const handleStart = vi.fn();

    render(
      <LandingPage
        machineId="VM001"
        onStartShopping={handleStart}
      />
    );

    const startButton = screen.getByRole('button', { name: /BẮT ĐẦU MUA HÀNG NGAY/i });
    expect(startButton).toBeInTheDocument();
    fireEvent.click(startButton);

    expect(handleStart).toHaveBeenCalledTimes(1);
  });

  it('renders footer with admin link and support info', () => {
    const handleStart = vi.fn();

    render(
      <LandingPage
        machineId="VM001"
        onStartShopping={handleStart}
      />
    );

    expect(screen.getByText('FreshVend Prototype')).toBeInTheDocument();
    expect(screen.getByText('Quản trị')).toBeInTheDocument();
    expect(screen.getByText(/1900 8888/)).toBeInTheDocument();
  });

  it('shows maintenance status when machine is not ACTIVE', async () => {
    vi.mocked(api.getMachine).mockResolvedValue({
      ...mockMachine,
      status: 'MAINTENANCE',
    });

    const handleStart = vi.fn();

    render(
      <LandingPage
        machineId="VM001"
        onStartShopping={handleStart}
      />
    );

    await waitFor(() => {
      expect(screen.getByText(/Bảo trì/)).toBeInTheDocument();
    });
  });

  describe('extractMachineIdFromUrl helper', () => {
    it('extracts machineId from path /machine/VM002', () => {
      expect(extractMachineIdFromUrl('/machine/VM002', '')).toBe('VM002');
    });

    it('extracts machineId from path /machine/VM003/order', () => {
      expect(extractMachineIdFromUrl('/machine/VM003/order', '')).toBe('VM003');
    });

    it('extracts machineId from query string ?machineId=VM004', () => {
      expect(extractMachineIdFromUrl('/', '?machineId=VM004')).toBe('VM004');
    });

    it('extracts machineId from short query ?m=VM005', () => {
      expect(extractMachineIdFromUrl('/', '?m=VM005')).toBe('VM005');
    });

    it('falls back to default VM001 when missing', () => {
      expect(extractMachineIdFromUrl('/', '')).toBe('VM001');
    });
  });

  describe('App Routing Integration', () => {
    it('renders LandingPage at root path /', async () => {
      window.history.pushState({}, '', '/');

      render(<App />);

      expect(screen.getByRole('heading', { level: 1, name: /Vending Machine\s*Prototype/i })).toBeInTheDocument();
      expect(screen.queryByText('Danh mục sản phẩm')).not.toBeInTheDocument();
    });

    it('renders LandingPage at /machine/VM001 without order path', async () => {
      window.history.pushState({}, '', '/machine/VM001');

      render(<App />);

      expect(screen.getByRole('heading', { level: 1, name: /Vending Machine\s*Prototype/i })).toBeInTheDocument();
      expect(screen.queryByText('Danh mục sản phẩm')).not.toBeInTheDocument();
    });

    it('renders CustomerOrderPage directly when accessing /machine/VM001/order', async () => {
      window.history.pushState({}, '', '/machine/VM001/order');

      render(<App />);

      await waitFor(() => {
        expect(screen.getByText('Danh mục sản phẩm')).toBeInTheDocument();
      });
      expect(screen.queryByRole('heading', { level: 1, name: /Vending Machine\s*Prototype/i })).not.toBeInTheDocument();
    });

    it('renders CustomerOrderPage when query param ?view=order is present', async () => {
      window.history.pushState({}, '', '/?view=order');

      render(<App />);

      await waitFor(() => {
        expect(screen.getByText('Danh mục sản phẩm')).toBeInTheDocument();
      });
    });

    it('navigates from LandingPage to CustomerOrderPage when clicking Primary CTA', async () => {
      window.history.pushState({}, '', '/machine/VM001');

      render(<App />);

      expect(screen.getByRole('heading', { level: 1, name: /Vending Machine\s*Prototype/i })).toBeInTheDocument();

      // Click primary CTA
      const startButton = screen.getByRole('button', { name: /BẮT ĐẦU MUA HÀNG NGAY/i });
      fireEvent.click(startButton);

      // Should now show CustomerOrderPage catalog
      await waitFor(() => {
        expect(screen.getByText('Danh mục sản phẩm')).toBeInTheDocument();
      });
    });
  });
});
