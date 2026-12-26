export default {
 define:{'import.meta.env.VITE_PORTAL':JSON.stringify('ADMIN')},
 esbuild:{jsx:'automatic'},
 server:{port:5175,strictPort:true,fs:{allow:['..']},proxy:{'/api':process.env.API_PROXY_TARGET || 'http://localhost:8080'}}
};
