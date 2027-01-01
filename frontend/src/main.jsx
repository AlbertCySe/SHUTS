import React from 'react'
import ReactDOM from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import App from './App.jsx'
import './index.css'
import './ui/theme.css'

const queryClient = new QueryClient({ defaultOptions: { queries: { retry: 1 } } })

const show = (notice) => ReactDOM.createRoot(document.getElementById('root')).render(
    <React.StrictMode>
        <QueryClientProvider client={queryClient}>
            {notice}
            <App />
        </QueryClientProvider>
    </React.StrictMode>,
)

// `npm run build:preview` makes a website that needs no backend. A normal build leaves all of it out.
if (import.meta.env.MODE === 'preview') {
    Promise.all([import('./preview/Notice.jsx'), import('./preview/index.js')]).then(([{ default: Notice }]) => show(<Notice />))
} else {
    show()
}
