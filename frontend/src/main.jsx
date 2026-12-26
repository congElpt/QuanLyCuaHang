import React from 'react';
import {createRoot} from 'react-dom/client';
import {BrowserRouter} from 'react-router-dom';
import 'bootstrap/dist/css/bootstrap.min.css';
import 'bootstrap-icons/font/bootstrap-icons.css';
import 'admin-lte/dist/css/adminlte.min.css';
import './pos.css';
import App from './PortalApp.jsx';

createRoot(document.getElementById('root')).render(
    <React.StrictMode><BrowserRouter><App/></BrowserRouter></React.StrictMode>);
