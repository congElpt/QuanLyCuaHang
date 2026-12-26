export default {
    define: {'import.meta.env.VITE_PORTAL': JSON.stringify('POS')},
    esbuild: {jsx: 'automatic'},
    server: {
        port: 5174,
        strictPort: true,
        fs: {allow: ['..']},
        proxy: {'/api': process.env.API_PROXY_TARGET || 'http://localhost:8080'}
    }
};
