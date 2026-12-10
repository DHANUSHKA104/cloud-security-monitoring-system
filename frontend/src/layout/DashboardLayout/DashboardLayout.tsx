import React from 'react';
import { Outlet, useLocation } from 'react-router-dom';
import { Sidebar } from '@/components/shared/Sidebar';
import { Header } from '@/components/shared/Header';
import { Footer } from '@/components/shared/Footer';
import { ROUTES } from '@/constants/routes.constants';

function resolvePageTitle(pathname: string): string {
  if (pathname === '/' || pathname === ROUTES.DASHBOARD) return 'Dashboard';
  if (pathname.startsWith(ROUTES.EVENTS)) return 'Log Explorer';
  if (pathname.startsWith(ROUTES.ALERTS)) return 'Alert Workbench';
  if (pathname.startsWith(`${ROUTES.INCIDENTS}/`)) return 'Incident Details';
  if (pathname.startsWith(ROUTES.INCIDENTS)) return 'Incidents';
  if (pathname.startsWith(ROUTES.VULNERABILITIES)) return 'Vulnerabilities';
  if (pathname.startsWith(ROUTES.RISK)) return 'Risk Scoring';
  if (pathname.startsWith(ROUTES.BLOCKLIST)) return 'Quarantine Blocklist';
  if (pathname.startsWith(ROUTES.ASSETS)) return 'Asset Inventory';
  if (pathname.startsWith(ROUTES.KNOWLEDGE_BASE)) return 'Knowledge Base';
  if (pathname.startsWith(ROUTES.WORKFLOWS)) return 'SLA & Workflows';
  if (pathname.startsWith(ROUTES.USERS)) return 'User Management';
  if (pathname.startsWith(ROUTES.PROFILE)) return 'My Profile';
  return 'Dashboard';
}

export const DashboardLayout: React.FC = () => {
  const { pathname } = useLocation();
  const pageTitle = resolvePageTitle(pathname);

  return (
    <div className="flex h-screen overflow-hidden bg-gray-950">
      <Sidebar />
      <div className="flex flex-col flex-1 min-w-0 overflow-hidden">
        <Header title={pageTitle} />
        <main className="flex-1 overflow-y-auto p-4 md:p-6 bg-gray-950">
          <Outlet />
        </main>
        <Footer />
      </div>
    </div>
  );
};
