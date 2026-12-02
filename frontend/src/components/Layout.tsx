import NotificationBell from './NotificationBell'
import { useState } from 'react'
import {
  AppBar,
  Avatar,
  Box,
  Button,
  Chip,
  Collapse,
  CssBaseline,
  Drawer,
  IconButton,
  List,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Toolbar,
  Typography,
} from '@mui/material'
import AccountBalanceIcon from '@mui/icons-material/AccountBalance'
import AccountBalanceWalletIcon from '@mui/icons-material/AccountBalanceWallet'
import AdminPanelSettingsIcon from '@mui/icons-material/AdminPanelSettings'
import ApiIcon from '@mui/icons-material/Api'
import AssessmentIcon from '@mui/icons-material/Assessment'
import AutoAwesomeIcon from '@mui/icons-material/AutoAwesome'
import BugReportIcon from '@mui/icons-material/BugReport'
import BuildIcon from '@mui/icons-material/Build'
import ChatIcon from '@mui/icons-material/Chat'
import CheckCircleIcon from '@mui/icons-material/CheckCircle'
import CodeIcon from '@mui/icons-material/Code'
import CompareArrowsIcon from '@mui/icons-material/CompareArrows'
import CreditScoreIcon from '@mui/icons-material/CreditScore'
import DashboardIcon from '@mui/icons-material/Dashboard'
import ExpandLessIcon from '@mui/icons-material/ExpandLess'
import ExpandMoreIcon from '@mui/icons-material/ExpandMore'
import FactCheckIcon from '@mui/icons-material/FactCheck'
import FlagIcon from '@mui/icons-material/Flag'
import GavelIcon from '@mui/icons-material/Gavel'
import GroupAddIcon from '@mui/icons-material/GroupAdd'
import HistoryIcon from '@mui/icons-material/History'
import InsightsIcon from '@mui/icons-material/Insights'
import InventoryIcon from '@mui/icons-material/Inventory'
import LightbulbIcon from '@mui/icons-material/Lightbulb'
import LogoutIcon from '@mui/icons-material/Logout'
import MenuBookIcon from '@mui/icons-material/MenuBook'
import MenuIcon from '@mui/icons-material/Menu'
import MoveUpIcon from '@mui/icons-material/MoveUp'
import PeopleIcon from '@mui/icons-material/People'
import PlaylistAddCheckIcon from '@mui/icons-material/PlaylistAddCheck'
import SearchIcon from '@mui/icons-material/Search'
import SettingsIcon from '@mui/icons-material/Settings'
import StorageIcon from '@mui/icons-material/Storage'
import TerminalIcon from '@mui/icons-material/Terminal'
import WarningIcon from '@mui/icons-material/Warning'
import { Outlet, useLocation, useNavigate } from 'react-router-dom'
import { NAV_GROUPS, NAV_TOP } from '../types'
import type { NavItem } from '../types'
import { useAuth } from '../context/AuthContext'

const DRAWER_WIDTH = 280

const NAV_ICONS: Record<string, React.ReactNode> = {
  dashboard: <DashboardIcon />,
  copilot: <AutoAwesomeIcon />,
  knowledge: <ChatIcon />,
  approvals: <CheckCircleIcon />,
  customers: <PeopleIcon />,
  accounts: <AccountBalanceWalletIcon />,
  loans: <CreditScoreIcon />,
  applications: <InventoryIcon />,
  legacy: <CodeIcon />,
  'business-analysis': <MenuBookIcon />,
  recommendations: <LightbulbIcon />,
  'data-quality': <FactCheckIcon />,
  migration: <StorageIcon />,
  schemas: <CompareArrowsIcon />,
  'code-templates': <TerminalIcon />,
  apis: <ApiIcon />,
  testing: <BugReportIcon />,
  validations: <PlaylistAddCheckIcon />,
  risk: <WarningIcon />,
  readiness: <AssessmentIcon />,
  regulatory: <GavelIcon />,
  'ai-center': <InsightsIcon />,
  delegations: <GroupAddIcon />,
  audit: <HistoryIcon />,
  admin: <SettingsIcon />,
}

const GROUP_ICONS: Record<string, React.ReactNode> = {
  banking: <AccountBalanceIcon />,
  understand: <SearchIcon />,
  'move-data': <MoveUpIcon />,
  'build-test': <BuildIcon />,
  'go-live': <FlagIcon />,
  admin: <AdminPanelSettingsIcon />,
}

function isCurrent(item: NavItem, pathname: string): boolean {
  return pathname === item.path || (item.key === 'dashboard' && pathname === '/')
}

export default function Layout() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [mobileOpen, setMobileOpen] = useState(false)
  // Folders start closed, except the one holding the page you are on.
  const [openGroups, setOpenGroups] = useState<Record<string, boolean>>(() =>
    Object.fromEntries(
      NAV_GROUPS.map((g) => [g.key, g.items.some((item) => isCurrent(item, location.pathname))]),
    ),
  )
  // Arriving on a page through an in-page link opens that page's folder too
  // (state adjusted during render when the route changes - no effect needed).
  const [seenPath, setSeenPath] = useState(location.pathname)
  if (seenPath !== location.pathname) {
    setSeenPath(location.pathname)
    const current = NAV_GROUPS.find((g) => g.items.some((item) => isCurrent(item, location.pathname)))
    if (current && !openGroups[current.key]) setOpenGroups({ ...openGroups, [current.key]: true })
  }

  const handleLogout = () => {
    logout()
    navigate('/login', { replace: true })
  }

  const renderItem = (item: NavItem, nested: boolean) => (
    <ListItemButton
      key={item.key}
      selected={isCurrent(item, location.pathname)}
      onClick={() => {
        navigate(item.path)
        setMobileOpen(false)
      }}
      sx={{ pl: nested ? 4 : 2, py: 0.5 }}
    >
      <ListItemIcon sx={{ minWidth: 36 }}>{NAV_ICONS[item.key]}</ListItemIcon>
      <ListItemText
        primary={item.label}
        secondary={item.hint}
        sx={{
          my: 0.25,
          '& .MuiListItemText-primary': { fontSize: 14, fontWeight: 500 },
          '& .MuiListItemText-secondary': { fontSize: 11.5, lineHeight: 1.3 },
        }}
      />
      {!item.isLive && (
        <Chip label="Later phase" size="small" variant="outlined" sx={{ ml: 1, fontSize: 10 }} />
      )}
    </ListItemButton>
  )

  const drawerContent = (
    <Box sx={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
      {/* On desktop the app bar sits over the drawer: leave room for it. */}
      <Toolbar sx={{ display: { xs: 'none', md: 'flex' } }} />
      <Box sx={{ px: 2, py: 2, borderBottom: 1, borderColor: 'divider' }}>
        <Typography variant="subtitle1" sx={{ fontWeight: 700 }} color="primary">
          ABC Bank
        </Typography>
        <Typography variant="caption" color="text.secondary">
          Moving to a new core banking system
        </Typography>
      </Box>
      <List component="nav" aria-label="Main menu" sx={{ flexGrow: 1, py: 1 }}>
        {NAV_TOP.map((item) => renderItem(item, false))}
        {NAV_GROUPS.map((group) => {
          const open = openGroups[group.key] ?? false
          const holdsCurrent = group.items.some((item) => isCurrent(item, location.pathname))
          return (
            <Box key={group.key} sx={{ borderTop: 1, borderColor: 'divider', mt: 0.5, pt: 0.5 }}>
              <ListItemButton
                onClick={() => setOpenGroups((s) => ({ ...s, [group.key]: !open }))}
                aria-expanded={open}
                sx={{ py: 0.75 }}
              >
                <ListItemIcon sx={{ minWidth: 36, color: holdsCurrent ? 'primary.main' : undefined }}>
                  {GROUP_ICONS[group.key]}
                </ListItemIcon>
                <ListItemText
                  primary={group.label}
                  sx={{ '& .MuiListItemText-primary': { fontSize: 14, fontWeight: 700 } }}
                />
                {open ? <ExpandLessIcon fontSize="small" /> : <ExpandMoreIcon fontSize="small" />}
              </ListItemButton>
              <Collapse in={open} timeout="auto" unmountOnExit>
                <List disablePadding>{group.items.map((item) => renderItem(item, true))}</List>
              </Collapse>
            </Box>
          )
        })}
      </List>
      <Box sx={{ p: 2, borderTop: 1, borderColor: 'divider' }}>
        <Typography variant="caption" color="text.secondary">
          Signed in as
        </Typography>
        <Typography variant="body2" sx={{ fontWeight: 600 }} noWrap>
          {user?.username ?? '—'}
        </Typography>
        <Typography variant="caption" color="text.secondary">
          {user?.role ?? ''}
        </Typography>
      </Box>
    </Box>
  )

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh' }}>
      <CssBaseline />
      <AppBar
        position="fixed"
        // Above the permanent drawer on desktop; below the slide-out drawer on phones,
        // so the drawer's header is not hidden behind the bar.
        sx={(theme) => ({ zIndex: { md: theme.zIndex.drawer + 1 }, backgroundColor: 'primary.main' })}
      >
        <Toolbar sx={{ px: { xs: 1, sm: 2 } }}>
          <IconButton
            color="inherit"
            edge="start"
            onClick={() => setMobileOpen((open) => !open)}
            sx={{ mr: { xs: 0.5, sm: 2 }, display: { md: 'none' } }}
            aria-label="Open navigation"
          >
            <MenuIcon />
          </IconButton>
          <AccountBalanceIcon sx={{ mr: 1, display: { xs: 'none', sm: 'inline-block' } }} />
          <Typography
            variant="h6"
            component="div"
            noWrap
            sx={{ flexGrow: 1, minWidth: 0, fontWeight: 700, fontSize: { xs: '1.05rem', sm: '1.25rem' } }}
          >
            ICBTC<Box component="span" sx={{ display: { xs: 'none', sm: 'inline' } }}> — ABC Bank</Box>
          </Typography>
          <Chip
            label="Synthetic data"
            size="small"
            sx={{ mr: 2, backgroundColor: 'rgba(255,255,255,0.16)', color: '#fff', display: { xs: 'none', sm: 'flex' } }}
          />
          <NotificationBell />
          <Avatar sx={{ width: 32, height: 32, mr: 1, bgcolor: 'secondary.main', display: { xs: 'none', sm: 'flex' } }}>
            {(user?.username ?? '?').slice(0, 1).toUpperCase()}
          </Avatar>
          <Button
            color="inherit"
            startIcon={<LogoutIcon />}
            onClick={handleLogout}
            sx={{ display: { xs: 'none', sm: 'inline-flex' } }}
          >
            Sign out
          </Button>
          <IconButton
            color="inherit"
            onClick={handleLogout}
            aria-label="Sign out"
            sx={{ display: { xs: 'inline-flex', sm: 'none' } }}
          >
            <LogoutIcon />
          </IconButton>
        </Toolbar>
      </AppBar>

      <Box component="nav" sx={{ width: { md: DRAWER_WIDTH }, flexShrink: { md: 0 } }}>
        <Drawer
          variant="temporary"
          open={mobileOpen}
          onClose={() => setMobileOpen(false)}
          ModalProps={{ keepMounted: true }}
          sx={{ display: { xs: 'block', md: 'none' }, '& .MuiDrawer-paper': { width: DRAWER_WIDTH, maxWidth: '85vw' } }}
        >
          {drawerContent}
        </Drawer>
        <Drawer
          variant="permanent"
          sx={{
            display: { xs: 'none', md: 'block' },
            '& .MuiDrawer-paper': { width: DRAWER_WIDTH, boxSizing: 'border-box' },
          }}
          open
        >
          {drawerContent}
        </Drawer>
      </Box>

      <Box
        component="main"
        sx={{
          flexGrow: 1,
          // minWidth 0 lets this flex child shrink below its content width, so a wide
          // table scrolls inside its own container instead of widening the whole page.
          minWidth: 0,
          p: { xs: 1.5, sm: 2, md: 3 },
          pb: { xs: 'calc(16px + env(safe-area-inset-bottom))', md: 3 },
          width: { xs: '100%', md: `calc(100% - ${DRAWER_WIDTH}px)` },
          mt: { xs: 7, sm: 8 },
        }}
      >
        <Outlet />
      </Box>
    </Box>
  )
}
