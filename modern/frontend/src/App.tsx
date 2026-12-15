import { useEffect, useState } from 'react';
import { BrowserRouter, Route, Routes } from 'react-router-dom';
import { apiGet } from './shared/api';
import { Layout } from './shared/Layout';
import type { RouteDescriptor } from './shared/types';

type RouteModule = {
  routes?: RouteDescriptor[];
  default?: RouteDescriptor[];
};

// Automatically discover module routes from src/modules/<name>/routes.{ts,tsx}
// so parallel feature modules never need to edit App.tsx.
const routeModules = import.meta.glob<RouteModule>('./modules/*/routes.{ts,tsx}', { eager: true });

const discoveredRoutes: RouteDescriptor[] = Object.values(routeModules)
  .flatMap((mod) => mod.routes ?? mod.default ?? [])
  .sort((a, b) => (a.order ?? 100) - (b.order ?? 100));

function DashboardHome({ routes }: { routes: RouteDescriptor[] }) {
  const [health, setHealth] = useState<string>('Checking...');

  useEffect(() => {
    apiGet<{ status: string }>('/api/health')
      .then((res) => setHealth(res.status))
      .catch(() => setHealth('Unavailable'));
  }, []);

  return (
    <section className="cd-card">
      <h1>CardDemo Application</h1>
      <p>
        Backend API status: <strong>{health}</strong>
      </p>
      <p>Registered feature routes: {routes.length}</p>
    </section>
  );
}

export function App() {
  return (
    <BrowserRouter>
      <Layout routes={discoveredRoutes}>
        <Routes>
          <Route path="/" element={<DashboardHome routes={discoveredRoutes} />} />
          {discoveredRoutes.map((route) => (
            <Route key={route.path} path={route.path} element={route.element} />
          ))}
        </Routes>
      </Layout>
    </BrowserRouter>
  );
}

export default App;
