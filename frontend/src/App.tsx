import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import { AuthProvider } from './auth/AuthProvider'
import { LoginPage } from './auth/LoginPage'
import { RegisterPage } from './auth/RegisterPage'
import { RequireRole } from './auth/RequireRole'
import { SetPasswordPage } from './auth/SetPasswordPage'
import { AreaNotReady } from './AreaNotReady'
import { ManagerHome } from './manager/ManagerHome'
import { TechnicianHome } from './technician/TechnicianHome'
import { UserHome } from './user/UserHome'

export function AppRoutes() {
  return (
    <AuthProvider>
      <Routes>
        <Route path="/entrar" element={<LoginPage />} />
        <Route path="/registo" element={<RegisterPage />} />
        <Route path="/set-password" element={<SetPasswordPage />} />
        <Route path="/" element={<RequireRole role="USER"><UserHome /></RequireRole>} />
        <Route path="/gestor/*" element={<RequireRole role="CLIENT_MANAGER"><ManagerHome /></RequireRole>} />
        <Route path="/tecnico" element={<RequireRole role="TECHNICIAN"><TechnicianHome /></RequireRole>} />
        <Route path="/admin" element={<RequireRole role="ADMIN"><AreaNotReady area="administração" /></RequireRole>} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </AuthProvider>
  )
}

export default function App() {
  return (
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  )
}
