import {useCallback, useEffect, useState} from 'react';
import {Navigate, NavLink, Route, Routes, useLocation, useNavigate} from 'react-router-dom';
import {api, getToken, portalMode, setToken, vnd, when} from './api';
import {PosScreen, ProductsPage} from './App';
import {QrPaymentDialog} from './QrPaymentDialog';

const admin = portalMode === 'ADMIN';
const adminMenu = [
    ['/dashboard', 'Tổng quan', 'speedometer2'], ['/alerts', 'Giám sát rủi ro', 'exclamation-triangle'],
    ['/refund-approvals', 'Duyệt hoàn tiền', 'arrow-counterclockwise'], ['/shifts', 'Quản lý ca & đối soát', 'cash-stack'],
    ['/products', 'Sản phẩm & kho', 'box-seam'], ['/staff', 'Nhân viên POS', 'people'], ['/audit', 'Nhật ký Audit', 'journal-text']
];
const posMenu = [['/sales', 'Bán hàng', 'shop'], ['/shift', 'Mở ca / Chốt ca', 'clock'], ['/orders', 'Đơn trong ca', 'receipt'], ['/refunds', 'Yêu cầu hoàn tiền', 'arrow-counterclockwise']];

function ErrorBox({error}) {
    return error ? <div role="alert" className="pos-error">{error}</div> : null;
}

function Status({value}) {
    return <span className={`state-tag state-${value}`}>{value || '—'}</span>;
}

function Heading({title, sub, children}) {
    return <div className="pos-page-head">
        <div><h1>{title}</h1>{sub && <p>{sub}</p>}</div>
        {children}</div>;
}

function useData(path) {
    const [data, setData] = useState(null), [error, setError] = useState('');
    const load = useCallback(async () => {
        try {
            const next = await api(path);
            setData(next);
            setError('');
            return next;
        } catch (e) {
            setError(e.message);
        }
    }, [path]);
    useEffect(() => {
        load();
    }, [load]);
    return {data, error, setError, load};
}

function Table({columns, rows, empty = 'Chưa có dữ liệu.'}) {
    return <div className="pos-panel table-responsive">
        <table className="table pos-table">
            <thead>
            <tr>{columns.map(([title], i) => <th key={i}>{title}</th>)}</tr>
            </thead>
            <tbody>{(rows || []).map((row, i) => <tr key={row.id || i}>{columns.map(([, render], j) => <td
                key={j}>{typeof render === 'function' ? render(row) : row[render] ?? '—'}</td>)}</tr>)}</tbody>
        </table>
        {!rows?.length && <div className="table-empty">{empty}</div>}</div>;
}

function Login({onLogin}) {
    const [code, setCode] = useState(''), [pin, setPin] = useState(''), [email, setEmail] = useState(''), [password, setPassword] = useState(''), [error, setError] = useState(''), [busy, setBusy] = useState(false);

    async function submit(e) {
        e.preventDefault();
        setBusy(true);
        setError('');
        try {
            const result = await api('/auth/login', {
                method: 'POST',
                body: JSON.stringify(admin ? {email, password} : {employeeCode: code, pin})
            });
            setToken(result.token);
            onLogin({username: result.username, full_name: result.fullName, role: result.role});
        } catch (e) {
            setError(e.message);
            setPin('');
        } finally {
            setBusy(false);
        }
    }

    return <div className="login-screen">
        <section className="login-box">
            <div className="login-logo"><i className={`bi bi-${admin ? 'shield-lock' : 'shop'}`}/></div>
            <div className="login-kicker">TIỆM NHÀ · {admin ? 'ADMIN PORTAL' : 'POS THU NGÂN'}</div>
            <h1>{admin ? 'Quản trị cửa hàng' : 'Đăng nhập thu ngân'}</h1>
            <p>{admin ? 'Đăng nhập bằng email và mật khẩu Admin.' : 'Nhập mã nhân viên và PIN gồm 6 chữ số.'}</p>
            <form onSubmit={submit}>{admin ? <><label>Email<input required type="email" autoComplete="username"
                                                                  value={email}
                                                                  onChange={e => setEmail(e.target.value)}/></label><label>Mật
                khẩu<input required type="password" autoComplete="current-password" value={password}
                           onChange={e => setPassword(e.target.value)}/></label></> : <><label>Mã nhân viên<input
                required autoComplete="username" value={code} onChange={e => setCode(e.target.value.toUpperCase())}
                placeholder="NV001"/></label><label>PIN 6 số<input required type="password" inputMode="numeric"
                                                                   pattern="[0-9]{6}" maxLength={6}
                                                                   autoComplete="current-password" value={pin}
                                                                   onChange={e => setPin(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}/></label>
                <div className="pin-numpad">{['1', '2', '3', '4', '5', '6', '7', '8', '9', 'Xóa', '0', '⌫'].map(key =>
                    <button type="button" key={key} disabled={busy}
                            onClick={() => setPin(p => key === 'Xóa' ? '' : key === '⌫' ? p.slice(0, -1) : (p + key).slice(0, 6))}>{key}</button>)}</div>
            </>}<ErrorBox error={error}/>
                <button className="btn btn-primary" disabled={busy}>{busy ? 'Đang đăng nhập…' : 'Đăng nhập'}</button>
            </form>
        </section>
    </div>;
}

function ShiftPage({shift, onChange}) {
    const [amount, setAmount] = useState(''), [result, setResult] = useState(null), [error, setError] = useState(''), [busy, setBusy] = useState(false);

    async function submit(e) {
        e.preventDefault();
        setBusy(true);
        setError('');
        try {
            const data = await api(shift?.id ? '/shift/close' : '/shift/open', {
                method: 'POST',
                body: JSON.stringify(shift?.id ? {actualCash: Number(amount)} : {openingCash: Number(amount)})
            });
            setResult(data);
            setAmount('');
            await onChange();
        } catch (e) {
            setError(e.message);
        } finally {
            setBusy(false);
        }
    }

    return <><Heading title={shift?.id ? 'Chốt ca làm việc' : 'Mở ca làm việc'}
                      sub="Phải mở ca và nhập tiền đầu ca trước khi vào bán hàng."/><ErrorBox error={error}/>{result &&
        <div className="shift-result pos-panel"><h2>Kết quả ca #{result.id} <Status value={result.status}/></h2><p>Tiền
            đầu ca: <b>{vnd(result.opening_cash)}</b>
        </p>{result.closed_at && (Number(result.pending_qr) > 0 || Number(result.pending_refunds) > 0) &&
            <p>Đã bàn giao: {result.pending_qr} đơn QR đang chờ và {result.pending_refunds} yêu cầu hoàn chờ Admin xử
                lý.</p>}{result.closed_at && <><p>Hệ thống tính: <b>{vnd(result.expected_cash)}</b></p><p>Thực
            kiểm: <b>{vnd(result.actual_cash)}</b></p><p
            className={Number(result.discrepancy) ? 'text-danger' : ''}>Chênh lệch: <b>{vnd(result.discrepancy)}</b>
        </p>{result.status === 'FLAGGED' && <p role="alert">Đã tạo cảnh báo CASH_DISCREPANCY để Admin đối soát.</p>}</>}
        </div>}
        <section className="pos-panel shift-card">{shift?.id && <><h2>Ca #{shift.id}</h2><p>Mở
            lúc {when(shift.opened_at)} · Tiền đầu ca <b>{vnd(shift.opening_cash)}</b>
        </p></>}{shift?.id && (Number(shift.pending_qr) > 0 || Number(shift.pending_refunds) > 0) &&
            <div className="pos-tip mb-3">
                <div><b>{shift.pending_qr} đơn QR chờ thanh toán · {shift.pending_refunds} yêu cầu hoàn chờ
                    Admin</b><span>Bạn vẫn có thể chốt ca và bàn giao tiền thực đếm. Các khoản đang chờ được xử lý riêng; yêu cầu hoàn tiền do Admin quyết định.</span>
                </div>
            </div>}
            <form className="expense-form" onSubmit={submit}>
                <label>{shift?.id ? 'Tiền mặt thực đếm trong két (VND)' : 'Tiền lẻ đầu ca trong két (VND)'}<input
                    required type="number" min="0" step="1" value={amount} onChange={e => setAmount(e.target.value)}
                    placeholder="0"/></label>
                <button className="btn btn-primary"
                        disabled={busy}>{busy ? 'Đang lưu…' : shift?.id ? 'Chốt ca & đối soát' : 'Mở ca'}</button>
            </form>
            {shift?.id && <NavLink className="btn btn-light border mt-3" to="/sales">Vào bán hàng</NavLink>}</section>
    </>;
}

function OrdersPage() {
    const {data, error, setError, load} = useData('/orders');
    const [qrSale, setQrSale] = useState(null), [selected, setSelected] = useState(null), [amount, setAmount] = useState(''), [reason, setReason] = useState('Khách đổi ý'), [message, setMessage] = useState(''), [busy, setBusy] = useState(false);

    async function refund(e) {
        e.preventDefault();
        setBusy(true);
        try {
            const r = await api('/refunds', {
                method: 'POST',
                body: JSON.stringify({saleId: selected.id, amount: Number(amount), reason})
            });
            setMessage(r.status === 'PENDING_APPROVAL' ? 'Yêu cầu đang chờ Admin phê duyệt' : 'Yêu cầu đã tự động được duyệt và ghi sổ cái.');
            setSelected(null);
            await load();
        } catch (e) {
            setError(e.message);
        } finally {
            setBusy(false);
        }
    }

    return <><Heading title="Đơn trong ca hiện tại" sub="Chỉ hiển thị hóa đơn trong ca đang mở của bạn.">
        <button className="btn btn-light border" onClick={load}>Làm mới</button>
    </Heading><ErrorBox error={error}/>{message && <div role="status" className="success-toast">{message}</div>}<Table
        rows={data} columns={[
        ['Mã đơn', 'code'], ['Thanh toán', 'paymentMethod'], ['Tổng', r => vnd(r.total)], ['Thời điểm', r => when(r.createdAt)], ['Trạng thái', r =>
            <Status value={r.status}/>], ['Thao tác', r => <>{r.status === 'PAID' &&
            <button className="mini-action" disabled={busy} onClick={() => {
                setSelected(r);
                setAmount('');
                setError('');
            }}>Yêu cầu hoàn</button>}{r.status === 'PENDING_PAYMENT' &&
            <button className="mini-action" disabled={busy} onClick={() => setQrSale(r)}><i
                className="bi bi-qr-code me-1"/>Mở lại QR</button>}</>]
    ]}/>{qrSale && <QrPaymentDialog key={qrSale.id} saleId={qrSale.id} initialSale={qrSale} onClose={() => {
        setQrSale(null);
        load();
    }} onUpdated={load}/>} {selected && <div className="pos-modal-bg">
        <section className="edit-dialog">
            <button aria-label="Đóng" className="dialog-close" disabled={busy} onClick={() => setSelected(null)}>×
            </button>
            <Heading title={`Hoàn tiền ${selected.code}`}
                     sub="Nhập số tiền thực hoàn; hệ thống kiểm tra hạn mức và quy tắc rủi ro."/><ErrorBox
            error={error}/>
            <form className="expense-form" onSubmit={refund}><label>Số tiền hoàn (VND)<input required type="number"
                                                                                             min="1"
                                                                                             max={selected.total}
                                                                                             value={amount}
                                                                                             onChange={e => setAmount(e.target.value)}/></label><label>Lý
                do<select value={reason}
                          onChange={e => setReason(e.target.value)}>{['Khách đổi ý', 'Hàng lỗi', 'Bấm nhầm', 'Sai giá', 'Khác'].map(x =>
                    <option key={x}>{x}</option>)}</select></label>
                <button className="btn btn-primary" disabled={busy}>Gửi yêu cầu hoàn tiền</button>
            </form>
        </section>
    </div>}</>;
}

function RefundsPage() {
    const {data, error, load} = useData('/refunds');
    return <><Heading title="Yêu cầu hoàn tiền trong ca">
        <button className="btn btn-light border" onClick={load}>Làm mới</button>
    </Heading><ErrorBox error={error}/><Table rows={data} columns={[
        ['Đơn', 'code'], ['Số tiền', r => vnd(r.amount)], ['Lý do', 'reason'], ['Trạng thái', r => <><Status
            value={r.status}/>{r.status === 'PENDING_APPROVAL' && <div className="sub-cell">Yêu cầu đang chờ Admin phê
            duyệt</div>}</>], ['Rule', 'rules'], ['Phản hồi', 'decision_reason'], ['Thời điểm', r => when(r.created_at)]
    ]}/></>;
}

function Dashboard() {
    const {data, error, load} = useData('/dashboard');
    return <><Heading title="Tổng quan cửa hàng">
        <button className="btn btn-light border" onClick={load}>Làm mới</button>
    </Heading><ErrorBox error={error}/>
        <div className="dashboard-boxes">{[
            ['Doanh thu hôm nay', vnd(data?.revenueToday), 'primary', 'cash-stack'], ['Tổng tiền hoàn hôm nay', vnd(data?.refundsToday), 'warning', 'arrow-counterclockwise'], ['Cảnh báo rủi ro đang mở', data?.openAlerts || 0, 'danger', 'exclamation-triangle'], ['Ca làm việc bị lệch két', data?.flaggedShifts || 0, 'info', 'safe']
        ].map(([label, value, color, icon]) => <div key={label} className={`small-box text-bg-${color}`}>
            <div className="inner"><h3>{value}</h3><p>{label}</p></div>
            <i className={`small-box-icon bi bi-${icon}`}/></div>)}</div>
        <h2 className="section-title">10 giao dịch gần nhất</h2><Table rows={data?.recentTransactions} columns={[
            ['Đơn', 'code'], ['Thu ngân', 'staff_username'], ['Loại', 'tx_type'], ['Phương thức', 'payment_method'], ['Số tiền', r =>
                <span
                    className={Number(r.amount) < 0 ? 'text-danger' : ''}>{vnd(r.amount)}</span>], ['Thời điểm', r => when(r.created_at)]
        ]}/></>;
}

function AlertsPage() {
    const [severity, setSeverity] = useState(''), [rule, setRule] = useState(''), [status, setStatus] = useState(''), [selected, setSelected] = useState(null), [busy, setBusy] = useState(false);
    const query = new URLSearchParams();
    if (severity) query.set('severity', severity);
    if (rule) query.set('rule', rule);
    if (status) query.set('status', status);
    const {data, error, setError, load} = useData(`/alerts?${query}`);

    async function update(row, next) {
        setBusy(true);
        try {
            await api(`/alerts/${row.id}`, {method: 'PATCH', body: JSON.stringify({status: next})});
            setSelected(null);
            await load();
        } catch (e) {
            setError(e.message);
        } finally {
            setBusy(false);
        }
    }

    async function lock(row) {
        setBusy(true);
        try {
            const staff = await api('/staff');
            const user = staff.find(s => s.username === row.staff_username);
            if (!user) throw new Error('Không tìm thấy thu ngân');
            await api(`/staff/${user.id}`, {method: 'PATCH', body: JSON.stringify({locked: true})});
            setSelected({...row, locked: true});
        } catch (e) {
            setError(e.message);
        } finally {
            setBusy(false);
        }
    }

    return <><Heading title="Trung tâm giám sát rủi ro"/>
        <div className="filter-bar"><label>Mức độ<select value={severity} onChange={e => setSeverity(e.target.value)}>
            <option value="">Tất cả</option>
            {['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'].map(x => <option key={x}>{x}</option>)}
        </select></label><label>Rule<select value={rule} onChange={e => setRule(e.target.value)}>
            <option value="">Tất cả</option>
            {['TRANSFER_THEN_REFUND', 'REFUND_REPEAT', 'DAILY_REFUND_RATIO', 'CASH_DISCREPANCY'].map(x => <option
                key={x}>{x}</option>)}</select></label><label>Trạng thái<select value={status}
                                                                                onChange={e => setStatus(e.target.value)}>
            <option value="">Tất cả</option>
            {['OPEN', 'INVESTIGATING', 'RESOLVED', 'DISMISSED'].map(x => <option key={x}>{x}</option>)}</select></label>
            <button className="btn btn-light border" onClick={load}>Làm mới</button>
        </div>
        <ErrorBox error={error}/><Table rows={data} columns={[
            ['Mức độ', r => <Status
                value={r.severity}/>], ['Rule', 'rule_code'], ['Thu ngân', 'staff_username'], ['Đơn', 'code'], ['Số tiền / lệch', r => vnd(r.amount)], ['Trạng thái', r =>
                <Status value={r.status}/>], ['Thời điểm', r => when(r.created_at)], ['', r => <button
                className="mini-action" onClick={() => setSelected(r)}>Chi tiết</button>]
        ]}/>{qrSale && <QrPaymentDialog key={qrSale.id} saleId={qrSale.id} initialSale={qrSale} onClose={() => {
            setQrSale(null);
            load();
        }} onUpdated={load}/>} {selected && <div className="pos-modal-bg">
            <section className="edit-dialog">
                <button aria-label="Đóng" className="dialog-close" onClick={() => setSelected(null)}>×</button>
                <h2>Cảnh báo #{selected.id}</h2><p><Status value={selected.severity}/> {selected.rule_code}</p><p>Thu
                ngân: <b>{selected.staff_username}</b> · Ca #{selected.shift_id}</p><p>Đơn: {selected.code || '—'} ·
                Hoàn tiền #{selected.refund_id || '—'}</p><p>Số tiền / chênh lệch: <b>{vnd(selected.amount)}</b></p>
                <p>{selected.detail}</p><p>{when(selected.created_at)}</p><ErrorBox error={error}/>
                <div className="action-row">
                    <button className="btn btn-primary" disabled={busy} onClick={() => update(selected, 'RESOLVED')}>Đã
                        xử lý
                    </button>
                    <button className="btn btn-light border" disabled={busy}
                            onClick={() => update(selected, 'INVESTIGATING')}>Đang điều tra
                    </button>
                    <button className="btn btn-light border" disabled={busy}
                            onClick={() => update(selected, 'DISMISSED')}>Bỏ qua
                    </button>
                    <button className="btn btn-danger" disabled={busy || selected.locked}
                            onClick={() => lock(selected)}>{selected.locked ? 'Đã khóa tài khoản' : 'Khóa tài khoản thu ngân'}</button>
                </div>
            </section>
        </div>}</>;
}

function ApprovalsPage() {
    const {data, error, setError, load} = useData('/refund-approvals?status=PENDING_APPROVAL');
    const [reject, setReject] = useState(null), [reason, setReason] = useState(''), [busy, setBusy] = useState(false);

    async function decide(id, approve) {
        setBusy(true);
        try {
            await api(`/refund-approvals/${id}/decision`, {
                method: 'POST',
                body: JSON.stringify({approve, reason: approve ? null : reason})
            });
            setReject(null);
            setReason('');
            await load();
        } catch (e) {
            setError(e.message);
        } finally {
            setBusy(false);
        }
    }

    return <><Heading title="Hàng đợi duyệt hoàn tiền">
        <button className="btn btn-light border" onClick={load}>Làm mới</button>
    </Heading><ErrorBox error={error}/><Table rows={data} empty="Không có yêu cầu đang chờ phê duyệt." columns={[
        ['Đơn', 'code'], ['Thu ngân', 'staff_username'], ['Số tiền', r => vnd(r.amount)], ['Phương thức', 'payment_method'], ['Ca / nguồn hoàn', r => <>Ca
            #{r.shift_id} · <Status value={r.shift_status}/>{r.shift_status !== 'OPEN' &&
                <div className="sub-cell">Admin hoàn ngoài ca; giữ nguyên tiền két đã
                    chốt.</div>}</>], ['Lý do', 'reason'], ['Rule kích hoạt', r => r.rules ? r.rules.split(',').map(x =>
            <span className="state-tag state-HIGH"
                  key={x}>{x}</span>) : 'Vượt hạn mức tự duyệt'], ['Thời điểm', r => when(r.created_at)], ['Thao tác', r =>
            <div className="action-row">
                <button className="mini-action" disabled={busy} onClick={() => decide(r.id, true)}>Duyệt</button>
                <button className="mini-action danger" disabled={busy} onClick={() => setReject(r.id)}>Từ chối</button>
            </div>]
    ]}/>{reject && <div className="pos-modal-bg">
        <section className="edit-dialog">
            <button aria-label="Đóng" className="dialog-close" onClick={() => setReject(null)}>×</button>
            <h2>Từ chối yêu cầu #{reject}</h2><ErrorBox error={error}/>
            <form className="expense-form" onSubmit={e => {
                e.preventDefault();
                decide(reject, false);
            }}><label>Lý do từ chối<textarea required maxLength={500} rows={3} value={reason}
                                             onChange={e => setReason(e.target.value)}/></label>
                <button className="btn btn-danger" disabled={busy || !reason.trim()}>Xác nhận từ chối</button>
            </form>
        </section>
    </div>}</>;
}

function ShiftsPage() {
    const {data, error, load} = useData('/shifts');
    return <><Heading title="Đối soát toàn bộ ca làm việc">
        <button className="btn btn-light border" onClick={load}>Làm mới</button>
    </Heading><ErrorBox error={error}/><Table rows={data} columns={[
        ['Ca', 'id'], ['Thu ngân', 'staff_username'], ['Tiền đầu ca', r => vnd(r.opening_cash)], ['Hệ thống tính', r => vnd(r.system_cash)], ['Thực kiểm', r => r.actual_cash == null ? 'Chưa chốt' : vnd(r.actual_cash)], ['Chênh lệch', r =>
            <b className={Number(r.discrepancy) ? 'text-danger' : ''}>{r.discrepancy == null ? '—' : vnd(r.discrepancy)}</b>], ['Trạng thái', r =>
            <Status
                value={r.status}/>], ['QR chờ', 'pending_qr'], ['Hoàn chờ Admin', 'pending_refunds'], ['Mở ca', r => when(r.opened_at)], ['Đóng ca', r => when(r.closed_at)]
    ]}/></>;
}

function StaffPage() {
    const {data, error, setError, load} = useData('/staff');
    const [form, setForm] = useState(null), [busy, setBusy] = useState(false);

    async function update(id, body) {
        setBusy(true);
        try {
            await api(`/staff/${id}`, {method: 'PATCH', body: JSON.stringify(body)});
            await load();
            setForm(null);
        } catch (e) {
            setError(e.message);
        } finally {
            setBusy(false);
        }
    }

    async function save(e) {
        e.preventDefault();
        if (form.id) return update(form.id, {pin: form.pin});
        setBusy(true);
        try {
            await api('/staff', {method: 'POST', body: JSON.stringify(form)});
            setForm(null);
            await load();
        } catch (e) {
            setError(e.message);
        } finally {
            setBusy(false);
        }
    }

    return <><Heading title="Nhân viên POS">
        <button className="btn btn-primary" onClick={() => setForm({employeeCode: '', fullName: '', pin: ''})}>Thêm thu
            ngân
        </button>
    </Heading><ErrorBox error={error}/><Table rows={data} columns={[
        ['Mã nhân viên', 'username'], ['Họ tên', 'full_name'], ['Trạng thái', r => <Status
            value={r.is_locked ? 'LOCKED' : 'ACTIVE'}/>], ['Số lần sai PIN', 'failed_attempts'], ['Thao tác', r => <div
            className="action-row">
            <button className="mini-action" disabled={busy}
                    onClick={() => setForm({id: r.id, employeeCode: r.username, pin: ''})}>Reset PIN
            </button>
            <button className="mini-action danger" disabled={busy}
                    onClick={() => update(r.id, {locked: !r.is_locked})}>{r.is_locked ? 'Mở khóa' : 'Khóa'}</button>
        </div>]
    ]}/>{form && <div className="pos-modal-bg">
        <section className="edit-dialog">
            <button aria-label="Đóng" className="dialog-close" onClick={() => setForm(null)}>×</button>
            <h2>{form.id ? `Reset PIN · ${form.employeeCode}` : 'Thêm nhân viên thu ngân'}</h2><ErrorBox error={error}/>
            <form className="expense-form" onSubmit={save}>{!form.id && <><label>Mã nhân viên<input required
                                                                                                    pattern="[A-Za-z0-9._-]{3,80}"
                                                                                                    value={form.employeeCode}
                                                                                                    onChange={e => setForm({
                                                                                                        ...form,
                                                                                                        employeeCode: e.target.value.toUpperCase()
                                                                                                    })}/></label><label>Họ
                và tên<input required maxLength={160} value={form.fullName}
                             onChange={e => setForm({...form, fullName: e.target.value})}/></label></>}<label>PIN mới 6
                số<input required type="password" inputMode="numeric" pattern="[0-9]{6}" maxLength={6} value={form.pin}
                         onChange={e => setForm({
                             ...form,
                             pin: e.target.value.replace(/[^0-9]/g, '').slice(0, 6)
                         })}/></label>
                <button className="btn btn-primary" disabled={busy}>Lưu</button>
            </form>
        </section>
    </div>}</>;
}

function AuditPage() {
    const {data, error, load} = useData('/audit');
    return <><Heading title="Nhật ký Audit" sub="Nhật ký bất biến, hiển thị 1.000 hoạt động mới nhất.">
        <button className="btn btn-light border" onClick={load}>Làm mới</button>
    </Heading><ErrorBox error={error}/><Table rows={data} columns={[
        ['Thời điểm', r => when(r.created_at)], ['Người thực hiện', 'actor'], ['Hành động', 'action'], ['Đối tượng', 'entity_type'], ['Mã', 'entity_id'], ['Chi tiết', 'detail']
    ]}/></>;
}

function Shell({user, onLogout}) {
    const location = useLocation();
    const [collapsed, setCollapsed] = useState(() => window.innerWidth <= 850), [redAlerts, setRedAlerts] = useState(0), [shift, setShift] = useState(null), [loading, setLoading] = useState(!admin), [error, setError] = useState('');
    const loadShift = useCallback(async () => {
        try {
            setShift(await api('/shift'));
            setError('');
        } catch (e) {
            setError(e.message);
        } finally {
            setLoading(false);
        }
    }, []);
    useEffect(() => {
        if (!admin) {
            loadShift();
            return;
        }
        let active = true;
        const poll = () => api('/dashboard').then(d => {
            if (active) setRedAlerts(d.redAlerts);
        }).catch(() => {
        });
        poll();
        const timer = setInterval(poll, 10000);
        return () => {
            active = false;
            clearInterval(timer);
        };
    }, [loadShift, location.pathname]);
    const gate = component => loading ? <div className="pos-loading">Đang kiểm tra ca…</div> : error ?
        <ErrorBox error={error}/> : shift?.id ? component : <Navigate to="/shift" replace/>;
    return <div
        className={`portal-shell ${admin ? 'admin-portal owner-shell' : 'cashier-portal'} ${collapsed ? 'sidebar-collapsed' : ''}`}>{admin &&
        <aside className="pos-sidebar"><NavLink className="pos-brand" to="/dashboard"><i className="bi bi-shop"/> <span>Tiệm Nhà Admin</span></NavLink>
            <div className="menu-caption">QUẢN TRỊ CỬA HÀNG</div>
            <nav>{adminMenu.map(([path, label, icon]) => <NavLink className="pos-nav" to={path} key={path}
                                                                  title={label}><i
                className={`bi bi-${icon}`}/><span>{label}</span></NavLink>)}</nav>
        </aside>}
        <div className="pos-body">
            <header className="pos-topbar">{admin ?
                <button className="toolbar-icon" aria-label="Thu gọn sidebar" onClick={() => setCollapsed(x => !x)}><i
                    className="bi bi-list"/></button> : <><b className="staff-brand">TIỆM NHÀ POS</b>
                    <nav className="staff-nav">{posMenu.map(([path, label, icon]) => <NavLink className="staff-nav-link"
                                                                                              key={path} to={path}
                                                                                              title={label}><i
                        className={`bi bi-${icon}`}/><span>{label}</span></NavLink>)}</nav>
                </>}
                <div className="topbar-spacer"/>
                {admin && <NavLink className="notification-bell" to="/alerts"
                                   aria-label={`${redAlerts} cảnh báo đỏ chưa xử lý`}><i
                    className="bi bi-bell"/>{redAlerts > 0 && <span>{redAlerts}</span>}</NavLink>}<span
                    className="portal-user">{user.full_name || user.username}</span>
                <button className="btn btn-light border logout-control" onClick={onLogout}><i
                    className="bi bi-box-arrow-right"/> <span>Đăng xuất</span></button>
            </header>
            <main className="pos-content"><Routes>{admin ? <><Route path="/dashboard" element={<Dashboard/>}/><Route
                path="/alerts" element={<AlertsPage/>}/><Route path="/refund-approvals"
                                                               element={<ApprovalsPage/>}/><Route path="/shifts"
                                                                                                  element={
                                                                                                      <ShiftsPage/>}/><Route
                path="/products" element={<ProductsPage/>}/><Route path="/staff" element={<StaffPage/>}/><Route
                path="/audit" element={<AuditPage/>}/></> : <><Route path="/shift" element={loading ?
                <div className="pos-loading">Đang tải…</div> : <ShiftPage shift={shift} onChange={loadShift}/>}/><Route
                path="/sales" element={gate(<PosScreen/>)}/><Route path="/orders" element={gate(<OrdersPage/>)}/><Route
                path="/refunds" element={gate(<RefundsPage/>)}/></>}<Route path="*" element={<Navigate
                to={admin ? '/dashboard' : '/shift'} replace/>}/></Routes></main>
            <footer className="pos-footer">Tiệm Nhà
                · {admin ? 'Admin Portal' : 'POS Thu ngân'} · {user.username}</footer>
        </div>
    </div>;
}

export default function PortalApp() {
    const [user, setUser] = useState(null), [checking, setChecking] = useState(!!getToken());
    const navigate = useNavigate();
    useEffect(() => {
        const logout = () => {
            setUser(null);
            navigate('/login', {replace: true});
        };
        window.addEventListener('taphoa:logout', logout);
        if (getToken()) api('/auth/me').then(setUser).catch(() => setToken(null)).finally(() => setChecking(false));
        return () => window.removeEventListener('taphoa:logout', logout);
    }, [navigate]);
    if (checking) return <div className="checking">Đang kiểm tra đăng nhập…</div>;
    if (!user) return <Routes><Route path="/login" element={<Login onLogin={u => {
        setUser(u);
        navigate(admin ? '/dashboard' : '/shift', {replace: true});
    }}/>}/><Route path="*" element={<Navigate to="/login" replace/>}/></Routes>;
    return <Shell user={user} onLogout={() => {
        setToken(null);
        setUser(null);
        navigate('/login', {replace: true});
    }}/>;
}
