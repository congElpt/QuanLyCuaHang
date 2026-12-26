const portal = import.meta.env.VITE_PORTAL || 'POS';
const storageKey = `taphoa.${portal}.token`;
export const getToken = () => sessionStorage.getItem(storageKey);
export const setToken = token => token ? sessionStorage.setItem(storageKey, token) : sessionStorage.removeItem(storageKey);
export const portalMode = portal;

export async function api(path, options = {}) {
    const prefix = `/api/v1/${portal.toLowerCase()}`;
    if (path.startsWith('/api/products')) path = path.replace('/api/products', `${prefix}/products`);
    else if (path.startsWith('/api/sales')) path = path.replace('/api/sales', `${prefix}/orders`);
    const token = getToken();
    const headers = {'Content-Type': 'application/json', ...options.headers};
    if (token) headers.Authorization = `Bearer ${token}`;
    const response = await fetch(path.startsWith('/api/') ? path : `${prefix}${path}`, {...options, headers});
    if (response.status === 401) {
        setToken(null);
        window.dispatchEvent(new Event('taphoa:logout'));
    }
    if (!response.ok) {
        let message = `Lỗi ${response.status}`;
        try {
            message = (await response.json()).message || message;
        } catch {
        }
        throw new Error(message);
    }
    if (response.status === 204 || response.headers.get('content-length') === '0') return null;
    const text = await response.text();
    return text ? JSON.parse(text) : null;
}

export const vnd = n => new Intl.NumberFormat('vi-VN', {
    style: 'currency',
    currency: 'VND',
    maximumFractionDigits: 0
}).format(Number(n || 0));
export const when = value => value ? new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'short',
    timeStyle: 'short'
}).format(new Date(value)) : '—';
