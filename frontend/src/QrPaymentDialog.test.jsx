import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {act, cleanup, fireEvent, render, screen} from '@testing-library/react';
import {PendingQrOrders, QrPaymentDialog} from './QrPaymentDialog';
import {PosScreen} from './App';

const mocks = vi.hoisted(() => ({api: vi.fn()}));
vi.mock('./api', () => ({api: mocks.api, vnd: n => `${n} VND`}));
let stored, created;
const product = {
    id: 10,
    name: 'Nước suối',
    sku: 'WATER',
    category: 'Đồ uống',
    stockQuantity: 10,
    unit: 'chai',
    price: 7000
};

function makeSale() {
    return {
        id: 1,
        code: 'ORD001',
        status: 'PENDING_PAYMENT',
        paymentMethod: 'VIETQR',
        total: 7000,
        paymentReference: 'ORDREF001',
        qrImageUrl: 'https://example.test/qr.png'
    };
}

async function mount(element) {
    let view;
    await act(async () => {
        view = render(element);
    });
    return view;
}

async function click(element) {
    await act(async () => {
        fireEvent.click(element);
    });
}

function mutations() {
    return mocks.api.mock.calls.filter(([, opts]) => opts?.method === 'POST');
}

beforeEach(() => {
    vi.useFakeTimers();
    stored = makeSale();
    created = 0;
    mocks.api.mockReset();
    mocks.api.mockImplementation(async (path, options) => {
        if (path === '/api/products') return [product];
        if (path === '/orders') return stored.status === 'PENDING_PAYMENT' ? [{...stored}] : [];
        if (path === '/orders/1') return {...stored};
        if (path === '/sales' && options?.method === 'POST') {
            created++;
            return {...stored};
        }
        if (path === '/orders/1/cancel' && options?.method === 'POST') {
            stored = {...stored, status: 'CANCELLED', qrImageUrl: null};
            return {...stored};
        }
        throw new Error(`Unexpected request ${path}`);
    });
});
afterEach(() => {
    cleanup();
    vi.useRealTimers();
});

describe('QR close and resume', () => {
    it('closing the X never cancels; reopening fetches the same QR and payment reference', async () => {
        const onClose = vi.fn();
        const view = await mount(<QrPaymentDialog saleId={1} initialSale={stored} onClose={onClose}/>);
        expect(screen.getByRole('img').getAttribute('src')).toBe(stored.qrImageUrl);
        await click(screen.getByRole('button', {name: 'Đóng mã QR'}));
        expect(onClose).toHaveBeenCalledOnce();
        expect(mutations()).toEqual([]);
        expect(stored.status).toBe('PENDING_PAYMENT');
        view.unmount();
        await mount(<QrPaymentDialog saleId={1} onClose={vi.fn()}/>);
        expect(screen.getByRole('img').getAttribute('src')).toBe(stored.qrImageUrl);
        expect(screen.getByText('ORDREF001')).toBeTruthy();
        expect(created).toBe(0);
    });
    it('Escape and backdrop clicks only hide the dialog', async () => {
        const onClose = vi.fn();
        await mount(<QrPaymentDialog saleId={1} initialSale={stored} onClose={onClose}/>);
        fireEvent.keyDown(window, {key: 'Escape'});
        await click(screen.getByRole('dialog').parentElement);
        expect(onClose).toHaveBeenCalledTimes(2);
        expect(mutations()).toEqual([]);
    });
    it('cancels only after the explicit confirmation', async () => {
        const onClose = vi.fn(), onUpdated = vi.fn();
        await mount(<QrPaymentDialog saleId={1} initialSale={stored} onClose={onClose} onUpdated={onUpdated}/>);
        await click(screen.getByRole('button', {name: 'Hủy đơn QR'}));
        expect(mutations()).toEqual([]);
        await click(screen.getByRole('button', {name: 'Xác nhận hủy đơn'}));
        expect(mutations()).toHaveLength(1);
        expect(mutations()[0][0]).toBe('/orders/1/cancel');
        expect(onUpdated).toHaveBeenCalledWith(expect.objectContaining({status: 'CANCELLED'}));
        expect(onClose).toHaveBeenCalledOnce();
    });
    it('resumes polling every 3 seconds and shows payment without a second sale', async () => {
        const onUpdated = vi.fn();
        await mount(<QrPaymentDialog saleId={1} initialSale={stored} onClose={vi.fn()} onUpdated={onUpdated}/>);
        stored = {...stored, status: 'PAID', qrImageUrl: null};
        await act(async () => {
            await vi.advanceTimersByTimeAsync(3000);
        });
        expect(screen.getByText('Đã nhận thanh toán')).toBeTruthy();
        expect(screen.queryByRole('img')).toBeNull();
        expect(onUpdated).toHaveBeenCalledWith(expect.objectContaining({status: 'PAID'}));
        expect(mutations()).toEqual([]);
    });
    it('finds pending QR orders again after remount, without depending on local modal state', async () => {
        let view = await mount(<PendingQrOrders onOpen={vi.fn()} refreshKey={0}/>);
        expect(screen.getByRole('button', {name: /ORD001.*Mở lại QR/})).toBeTruthy();
        view.unmount();
        const onOpen = vi.fn();
        await mount(<PendingQrOrders onOpen={onOpen} refreshKey={0}/>);
        await click(screen.getByRole('button', {name: /ORD001.*Mở lại QR/}));
        expect(onOpen).toHaveBeenCalledWith(expect.objectContaining({id: 1, paymentReference: 'ORDREF001'}));
        expect(mutations()).toEqual([]);
    });
    it('moves the committed cart into its QR order and never clears a newer cart on late payment', async () => {
        await mount(<PosScreen/>);
        await click(screen.getByRole('button', {name: /Nước suối/}));
        await click(screen.getByRole('button', {name: 'Quét QR'}));
        expect(created).toBe(1);
        expect(screen.getByText('Chưa có mặt hàng')).toBeTruthy();
        await click(screen.getByRole('button', {name: 'Đóng mã QR'}));
        expect(stored.status).toBe('PENDING_PAYMENT');
        await click(screen.getByRole('button', {name: /Nước suối/}));
        await click(screen.getByRole('button', {name: /ORD001.*Mở lại QR/}));
        stored = {...stored, status: 'PAID', qrImageUrl: null};
        await act(async () => {
            await vi.advanceTimersByTimeAsync(3000);
        });
        await click(screen.getByRole('button', {name: 'Đóng mã QR'}));
        expect(screen.queryByText('Chưa có mặt hàng')).toBeNull();
        expect(screen.getByRole('button', {name: 'Tiền mặt'}).disabled).toBe(false);
        expect(created).toBe(1);
        expect(mutations().filter(([path]) => path.includes('/cancel'))).toHaveLength(0);
    });
});
