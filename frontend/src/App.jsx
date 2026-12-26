import {useEffect, useState} from 'react';
import {api, vnd} from './api';
import {PendingQrOrders, QrPaymentDialog} from './QrPaymentDialog';

function PageHead({title, sub, action}) {
    return <div className="pos-page-head">
        <div>
            <div className="pos-eyebrow">TIỆM NHÀ / OPERATIONS</div>
            <h1>{title}</h1><p>{sub}</p></div>
        {action}</div>
}

function ErrorBox({error, retry}) {
    return error ? <div className="pos-error"><i className="bi bi-exclamation-circle me-2"/>{error}{retry &&
        <button onClick={retry}>Thử lại</button>}</div> : null
}

export function PosScreen() {
    const [products, setProducts] = useState([]), [query, setQuery] = useState(''), [category, setCategory] = useState(''), [barcode, setBarcode] = useState(''), [cart, setCart] = useState([]), [discount, setDiscount] = useState(''), [error, setError] = useState(''), [busy, setBusy] = useState(false), [qrSale, setQrSale] = useState(null), [success, setSuccess] = useState(''), [qrRefresh, setQrRefresh] = useState(0);

    async function load() {
        try {
            setProducts(await api('/api/products'))
        } catch (e) {
            setError(e.message)
        }
    }

    useEffect(() => {
        load()
    }, []);
    const visible = products.filter(p => (!category || p.category === category) && `${p.name} ${p.sku} ${p.barcode || ''}`.toLowerCase().includes(query.toLowerCase()));
    const total = cart.reduce((s, l) => s + Number(l.price) * l.qty, 0);
    const payTotal = Math.max(0, total - Number(discount || 0));

    function add(p) {
        if (Number(p.stockQuantity) <= 0) {
            setError('Mặt hàng đã hết tồn kho.');
            return
        }
        setError('');
        setCart(old => {
            const found = old.find(x => x.id === p.id);
            if (found) {
                if (found.qty >= Number(p.stockQuantity)) return old;
                return old.map(x => x.id === p.id ? {...x, qty: x.qty + 1} : x)
            }
            return [...old, {
                id: p.id,
                name: p.name,
                unit: p.unit,
                price: Number(p.price),
                qty: 1,
                stock: Number(p.stockQuantity)
            }]
        })
    }

    function scan(e) {
        e.preventDefault();
        const code = barcode.trim().toLowerCase();
        if (!code) return;
        const found = products.find(p => p.sku.toLowerCase() === code || p.barcode?.toLowerCase() === code);
        if (found) add(found); else setError('Không tìm thấy mã hàng này.');
        setBarcode('')
    };

    function qty(id, delta) {
        setCart(old => old.map(x => x.id === id ? {
            ...x,
            qty: Math.max(0, Math.min(x.stock, x.qty + delta))
        } : x).filter(x => x.qty > 0))
    }

    async function checkout(method) {
        if (!cart.length) return;
        setBusy(true);
        setError('');
        try {
            const result = await api('/sales', {
                method: 'POST',
                body: JSON.stringify({
                    items: cart.map(x => ({productId: x.id, quantity: x.qty})),
                    paymentMethod: method,
                    discount: Number(discount || 0)
                })
            });
            setCart([]);
            setDiscount('');
            setQrRefresh(n => n + 1);
            await load();
            if (method === 'VIETQR') {
                setQrSale(result)
            } else {
                setSuccess(`Đã thanh toán ${result.code}`)
            }
        } catch (e) {
            setError(e.message)
        } finally {
            setBusy(false)
        }
    }

    function closeQr() {
        setQrSale(null);
        setQrRefresh(n => n + 1)
    }

    function qrUpdated(sale) {
        setQrRefresh(n => n + 1);
        load();
        if (sale.status === 'PAID') setSuccess(`Đã nhận thanh toán cho ${sale.code}`)
    };
    return <><PageHead title="Quầy bán hàng" sub="Quét mã vạch hoặc chọn hàng, kiểm tra giỏ rồi thanh toán."
                       action={<span className="cashier-live"><i/> Quầy đang mở</span>}/>{error &&
        <ErrorBox error={error}/ >}{success &&
            <div className="success-toast"><i className="bi bi-check-circle-fill"/>{success}
                <button onClick={() => setSuccess('')}><i className="bi bi-x"/></button>
            </div>}<PendingQrOrders onOpen={setQrSale} refreshKey={qrRefresh}/>
            <div className="pos-workspace">
                <section className="pos-catalog">
                    <div className="catalog-toolbar">
                        <form className="barcode-input" onSubmit={scan}><i className="bi bi-upc-scan"/><input
                            value={barcode} onChange={e => setBarcode(e.target.value)}
                            placeholder="Quét mã vạch hoặc nhập SKU rồi Enter" autoFocus/><kbd>ENTER</kbd></form>
                        <label className="catalog-search"><i className="bi bi-search"/><input value={query}
                                                                                              onChange={e => setQuery(e.target.value)}
                                                                                              placeholder="Tìm mặt hàng theo tên…"/></label>
                    </div>
                    <label className="category-filter">Danh mục<select value={category}
                                                                       onChange={e => setCategory(e.target.value)}>
                        <option value="">Tất cả danh mục</option>
                        {[...new Set(products.map(p => p.category))].sort().map(c => <option key={c}>{c}</option>)}
                    </select></label>
                    <div className="catalog-count">DANH SÁCH HÀNG HÓA <span>{visible.length} mặt hàng</span></div>
                    <div className="product-grid">{visible.map(p => <button className="product-tile" key={p.id}
                                                                            onClick={() => add(p)}
                                                                            disabled={Number(p.stockQuantity) <= 0}>
                        <div className={`product-art art-${p.id % 6}`}><i
                            className="bi bi-basket2"/><span>{p.category}</span></div>
                        <b>{p.name}</b><small>{p.sku} ·
                        còn {p.stockQuantity} {p.unit}</small><strong>{vnd(p.price)}</strong><span
                        className="add-product"><i className="bi bi-plus-lg"/></span></button>)}</div>
                </section>
                <aside className="cart-panel">
                    <div className="cart-title">
                        <div><h2>Giỏ hàng</h2><small>{cart.reduce((a, x) => a + x.qty, 0)} sản phẩm</small></div>
                        <button onClick={() => {
                            setCart([]);
                            setDiscount('')
                        }} disabled={!cart.length}>Xóa hết
                        </button>
                    </div>
                    <div className="cart-lines">{cart.length ? cart.map(x => <div className="cart-line" key={x.id}>
                            <div className="cart-line-main"><b>{x.name}</b><small>{vnd(x.price)} / {x.unit}</small></div>
                            <div className="qty-control">
                                <button onClick={() => qty(x.id, -1)}><i className="bi bi-dash"/></button>
                                <span>{x.qty}</span>
                                <button onClick={() => qty(x.id, 1)}><i className="bi bi-plus"/></button>
                            </div>
                            <b className="cart-line-total">{vnd(x.price * x.qty)}</b></div>) :
                        <div className="cart-empty"><i className="bi bi-cart3"/><b>Chưa có mặt hàng</b><small>Chọn hàng
                            hoặc quét mã để bắt đầu.</small></div>}</div>
                    <div className="cart-bottom"><label className="discount-input">Giảm giá<input type="number" min="0"
                                                                                                  max={total}
                                                                                                  value={discount}
                                                                                                  onChange={e => setDiscount(e.target.value)}
                                                                                                  placeholder="0"/></label>
                        <div className="cart-sum"><span>Tạm tính</span><b>{vnd(total)}</b></div>
                        <div className="cart-sum grand"><span>Khách cần trả</span><b>{vnd(payTotal)}</b></div>
                        <div className="pay-actions">
                            <button disabled={!cart.length || busy} onClick={() => checkout('CASH')}
                                    className="pay-cash"><i className="bi bi-cash-stack"/>Tiền mặt
                            </button>
                            <button disabled={!cart.length || busy} onClick={() => checkout('VIETQR')}
                                    className="pay-qr"><i className="bi bi-qr-code"/>Quét QR
                            </button>
                        </div>
                        <small className="stock-note"><i className="bi bi-box-seam"/> Tồn kho được cập nhật ngay khi tạo
                            hóa đơn.</small></div>
                </aside>
            </div>
            {qrSale && <QrPaymentDialog key={qrSale.id} saleId={qrSale.id} initialSale={qrSale} onClose={closeQr}
                                        onUpdated={qrUpdated}/>}</>}


    export function
    ProductsPage(){const[rows,setRows]=useState([]),[query,setQuery]=useState(''),[error,setError]=useState(''),[editing,setEditing]=useState(null),[saving,setSaving]=useState(false);async function load(q=query){setError('');try{setRows(await api(`/api/products${q?'?q='+encodeURIComponent(q):''}`))}catch(e){setError(e.message)}}useEffect(()=>{load('')},[]);const blank={sku:'',barcode:'',name:'',category:'Tạp hóa',unit:'gói',price:'',stockQuantity:'0',lowStockThreshold:'5',active:true};function edit(p){setEditing(p?{...p}:blank)}async function save(e){e.preventDefault();setSaving(true);setError('');try{const body={...editing,price:Number(editing.price),stockQuantity:Number(editing.stockQuantity),lowStockThreshold:Number(editing.lowStockThreshold)};await api(editing.id?`/api/products/${editing.id}`:'/api/products',{method:editing.id?'PUT':'POST',body:JSON.stringify(body)});setEditing(null);await load()}catch(e){setError(e.message)}finally{setSaving(false)}}return <><PageHead title="Hàng hóa và tồn kho" sub="Chủ cửa hàng cập nhật mã vạch, giá bán và lượng hàng còn lại." action={<button className="btn btn-primary" onClick={()=>edit(null)}>
    <i className="bi bi-plus-lg me-2"/>Thêm mặt hàng</button>
}/>
    <ErrorBox error={error}/>
    <section className="pos-panel">
        <div className="product-toolbar">
            <form onSubmit={e => {
                e.preventDefault();
                load()
            }}><i className="bi bi-search"/><input value={query} onChange={e => setQuery(e.target.value)}
                                                   placeholder="Tìm tên, mã SKU hoặc barcode"/>
                <button>Tìm</button>
            </form>
            <span>{rows.length} mặt hàng</span></div>
        <div className="table-responsive">
            <table className="table pos-table">
                <thead>
                <tr>
                    <th>MẶT HÀNG</th>
                    <th>SKU / BARCODE</th>
                    <th>NHÓM</th>
                    <th>GIÁ BÁN</th>
                    <th>TỒN KHO</th>
                    <th>NGƯỠNG THẤP</th>
                    <th/>
                </tr>
                </thead>
                <tbody>{rows.map(p => <tr key={p.id}>
                    <td><b>{p.name}</b></td>
                    <td><span className="code-cell">{p.sku}</span><small
                        className="sub-cell">{p.barcode || 'Chưa có barcode'}</small></td>
                    <td>{p.category}</td>
                    <td className="money-cell">{vnd(p.price)} / {p.unit}</td>
                    <td><b
                        className={Number(p.stockQuantity) <= Number(p.lowStockThreshold) ? 'stock-low' : ''}>{p.stockQuantity} {p.unit}</b>
                    </td>
                    <td>{p.lowStockThreshold} {p.unit}</td>
                    <td>
                        <button className="mini-action" onClick={() => edit(p)}>Sửa</button>
                    </td>
                </tr>)}</tbody>
            </table>
        </div>
    </section>
{
    editing && <div className="pos-modal-bg">
        <section className="edit-dialog">
            <div className="edit-dialog-head">
                <div><small>PRODUCT CATALOG</small><h2>{editing.id ? 'Sửa mặt hàng' : 'Thêm mặt hàng'}</h2></div>
                <button className="dialog-close" onClick={() => setEditing(null)}><i className="bi bi-x-lg"/></button>
            </div>
            <form className="product-form" onSubmit={save}><label>Tên mặt hàng<input required value={editing.name}
                                                                                     onChange={e => setEditing({
                                                                                         ...editing,
                                                                                         name: e.target.value
                                                                                     })}/></label><label>Mã SKU<input
                required value={editing.sku}
                onChange={e => setEditing({...editing, sku: e.target.value})}/></label><label>Mã vạch<input
                value={editing.barcode || ''}
                onChange={e => setEditing({...editing, barcode: e.target.value})}/></label><label>Nhóm hàng<input
                required value={editing.category}
                onChange={e => setEditing({...editing, category: e.target.value})}/></label><label>Đơn vị<input required
                                                                                                                value={editing.unit}
                                                                                                                onChange={e => setEditing({
                                                                                                                    ...editing,
                                                                                                                    unit: e.target.value
                                                                                                                })}/></label><label>Giá
                bán<input required type="number" min="0.01" value={editing.price}
                          onChange={e => setEditing({...editing, price: e.target.value})}/></label><label>Tồn kho<input
                required type="number" min="0" step="0.001" value={editing.stockQuantity}
                onChange={e => setEditing({...editing, stockQuantity: e.target.value})}/></label><label>Ngưỡng cảnh
                báo<input required type="number" min="0" step="0.001" value={editing.lowStockThreshold}
                          onChange={e => setEditing({...editing, lowStockThreshold: e.target.value})}/></label>
                <div className="form-actions">
                    <button type="button" className="btn btn-light border" onClick={() => setEditing(null)}>Hủy</button>
                    <button className="btn btn-primary"
                            disabled={saving}>{saving ? 'Đang lưu…' : 'Lưu mặt hàng'}</button>
                </div>
            </form>
        </section>
    </div>
}</>}
