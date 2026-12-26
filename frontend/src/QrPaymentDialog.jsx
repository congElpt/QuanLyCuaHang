import {useEffect, useRef, useState} from 'react';
import {api, vnd} from './api';

export function QrPaymentDialog({saleId, initialSale, onClose, onUpdated}) {
    const [sale, setSale] = useState(initialSale || null);
    const [error, setError] = useState('');
    const [busy, setBusy] = useState(false);
    const [confirmCancel, setConfirmCancel] = useState(false);
    const callbacks = useRef({onClose, onUpdated});
    callbacks.current = {onClose, onUpdated};

    useEffect(() => {
        let active = true, timer;
        let previousStatus = initialSale?.status;

        async function refresh() {
            try {
                const current = await api(`/orders/${saleId}`);
                if (!active) return;
                setSale(current);
                setError('');
                if (previousStatus && previousStatus !== current.status) callbacks.current.onUpdated?.(current);
                previousStatus = current.status;
                if (current.status !== 'PENDING_PAYMENT') return;
            } catch (e) {
                if (!active) return;
                setError(e.message);
            }
            if (active) timer = setTimeout(refresh, 3000);
        }

        refresh();
        return () => {
            active = false;
            clearTimeout(timer);
        };
    }, [saleId]);

    useEffect(() => {
        function escape(event) {
            if (event.key === 'Escape' && !busy) callbacks.current.onClose();
        }

        window.addEventListener('keydown', escape);
        return () => window.removeEventListener('keydown', escape);
    }, [busy]);

    async function cancel() {
        setBusy(true);
        try {
            const current = await api(`/orders/${saleId}/cancel`, {method: 'POST'});
            setSale(current);
            setConfirmCancel(false);
            setError('');
            callbacks.current.onUpdated?.(current);
            callbacks.current.onClose();
        } catch (e) {
            setError(e.message);
        } finally {
            setBusy(false);
        }
    }

    const pending = sale?.status === 'PENDING_PAYMENT';
    const paid = sale?.status === 'PAID';
    return <div className="pos-modal-bg" onClick={e => {
        if (e.target === e.currentTarget && !busy) onClose();
    }}>
        <section className="qr-dialog" role="dialog" aria-modal="true" aria-labelledby="qr-dialog-title">
            <button autoFocus type="button" aria-label="Đóng mã QR" className="dialog-close" disabled={busy}
                    onClick={onClose}><i className="bi bi-x-lg"/></button>
            <div className="qr-mark"><i className="bi bi-qr-code"/></div>
            <h2 id="qr-dialog-title">{!sale ? 'Đang tải thanh toán' : paid ? 'Đã nhận thanh toán' : pending ? 'Khách quét mã để trả' : 'Đơn không còn chờ thanh toán'}</h2>
            {error && <div role="alert" className="pos-error">{error}</div>}
            {sale && <>
                <p>Hóa đơn <b>{sale.code}</b></p>
                <strong className="qr-amount">{vnd(sale.total)}</strong>
                {pending && (sale.qrImageUrl ?
                    <img className="vietqr-image" src={sale.qrImageUrl} alt={`Mã VietQR thanh toán ${sale.code}`}/> :
                    <p>Chưa tải được mã QR cho đơn này.</p>)}
                <div
                    className={`qr-status ${paid ? 'done' : ''}`}>{paid ? 'Đã đối soát, hóa đơn đã thanh toán' : pending ? 'Đang chờ thông báo xác nhận thanh toán' : sale.status === 'CANCELLED' ? 'Đơn đã hủy' : sale.status}</div>
                {pending && <>
                    <small className="qr-reference">Nội dung chuyển khoản: <b>{sale.paymentReference}</b></small>
                    <p className="qr-close-note">Đóng mã không hủy đơn. Có thể mở lại tại Đơn QR đang chờ hoặc Đơn trong
                        ca.</p>
                </>}
            </>}
            <button type="button" className="btn btn-primary w-100 mt-3" disabled={busy}
                    onClick={onClose}>{pending ? 'Đóng, giữ đơn chờ thanh toán' : 'Đóng'}</button>
            {pending && !confirmCancel &&
                <button type="button" className="btn btn-light border w-100 mt-2" disabled={busy}
                        onClick={() => setConfirmCancel(true)}>Hủy đơn QR</button>}
            {pending && confirmCancel && <div className="qr-cancel-confirm">
                <p>Hủy đơn trong hệ thống và trả lại tồn kho. Chỉ hủy khi khách chưa chuyển tiền.</p>
                <div className="action-row">
                    <button type="button" className="btn btn-danger" disabled={busy} onClick={cancel}>Xác nhận hủy đơn
                    </button>
                    <button type="button" className="btn btn-light border" disabled={busy}
                            onClick={() => setConfirmCancel(false)}>Giữ đơn
                    </button>
                </div>
            </div>}
        </section>
    </div>;
}

export function PendingQrOrders({onOpen, refreshKey}) {
    const [orders, setOrders] = useState([]), [error, setError] = useState('');
    useEffect(() => {
        let active = true, timer;

        async function refresh() {
            try {
                const rows = await api('/orders');
                if (!active) return;
                setOrders(rows.filter(row => row.paymentMethod === 'VIETQR' && row.status === 'PENDING_PAYMENT'));
                setError('');
            } catch (e) {
                if (active) setError(e.message);
            }
            if (active) timer = setTimeout(refresh, 10000);
        }

        refresh();
        return () => {
            active = false;
            clearTimeout(timer);
        };
    }, [refreshKey]);
    if (error) return <div role="alert" className="pos-error">Không tải được đơn QR đang chờ: {error}</div>;
    if (!orders.length) return null;
    return <section className="pos-panel pending-qr-panel" aria-label="Đơn QR đang chờ">
        <div className="panel-head"><h2>Đơn QR đang chờ ({orders.length})</h2><small>Chọn đơn để mở lại mã thanh
            toán</small></div>
        <div className="pending-qr-list">{orders.map(order => <button type="button" className="mini-action"
                                                                      key={order.id} onClick={() => onOpen(order)}><i
            className="bi bi-qr-code"/> {order.code} · {vnd(order.total)} · Mở lại QR</button>)}</div>
    </section>;
}
