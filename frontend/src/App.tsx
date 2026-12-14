import { NavLink, Route, Routes } from "react-router-dom";
import DashboardPage from "./pages/DashboardPage";
import DuplicatesPage from "./pages/DuplicatesPage";
import PairDetailPage from "./pages/PairDetailPage";
import DetectionPage from "./pages/DetectionPage";

function NavItem({ to, label }: { to: string; label: string }) {
  return (
    <NavLink
      to={to}
      className={({ isActive }) =>
        `px-3 py-2 rounded-md text-sm font-medium ${isActive ? "bg-slate-900 text-white" : "text-slate-700 hover:bg-slate-200"}`
      }
      end={to === "/"}
    >
      {label}
    </NavLink>
  );
}

export default function App() {
  return (
    <div className="min-h-screen">
      <header className="border-b bg-white">
        <div className="mx-auto max-w-7xl px-4 py-4 flex items-center justify-between gap-4">
          <div>
            <div className="text-lg font-semibold">Smart Duplicate Detection</div>
            <div className="text-sm text-slate-500">Review workflow (synthetic dataset demo)</div>
          </div>
          <nav className="flex gap-2">
            <NavItem to="/" label="Dashboard" />
            <NavItem to="/duplicates" label="Duplicates" />
            <NavItem to="/detect" label="Detection" />
          </nav>
        </div>
      </header>
      <main className="mx-auto max-w-7xl px-4 py-6">
        <Routes>
          <Route path="/" element={<DashboardPage />} />
          <Route path="/duplicates" element={<DuplicatesPage />} />
          <Route path="/duplicates/:id" element={<PairDetailPage />} />
          <Route path="/detect" element={<DetectionPage />} />
        </Routes>
      </main>
    </div>
  );
}
