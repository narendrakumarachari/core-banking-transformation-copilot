import { useCallback, useEffect, useState } from 'react'
import { Badge, Box, Button, Divider, IconButton, Menu, MenuItem, Typography } from '@mui/material'
import NotificationsIcon from '@mui/icons-material/Notifications'
import { useNavigate } from 'react-router-dom'
import type { NotificationItem } from '../services/api.ai'
import { markAllNotificationsRead, markNotificationRead, myNotifications } from '../services/api.ai'

/**
 * In-app notifications from the event-driven notification microservice
 * (Kafka consumer). Polls every 15 seconds - simple and robust through the
 * gateway, the Vite proxy and the dev tunnel.
 */
export default function NotificationBell() {
  const navigate = useNavigate()
  const [anchor, setAnchor] = useState<HTMLElement | null>(null)
  const [items, setItems] = useState<NotificationItem[]>([])
  const [unread, setUnread] = useState(0)

  const load = useCallback(() => {
    myNotifications()
      .then((r) => {
        setItems(r.items)
        setUnread(r.unread)
      })
      .catch(() => undefined)
  }, [])

  useEffect(() => {
    load()
    const t = window.setInterval(load, 15000)
    return () => window.clearInterval(t)
  }, [load])

  const open = (n: NotificationItem) => {
    void markNotificationRead(n.id).then(load)
    setAnchor(null)
    if (n.link) navigate(n.link)
  }

  return (
    <>
      <IconButton color="inherit" aria-label={`${unread} unread notifications`} onClick={(e) => setAnchor(e.currentTarget)}>
        <Badge badgeContent={unread} color="error">
          <NotificationsIcon />
        </Badge>
      </IconButton>
      <Menu anchorEl={anchor} open={Boolean(anchor)} onClose={() => setAnchor(null)} slotProps={{ paper: { sx: { width: 380, maxWidth: 'calc(100vw - 16px)', maxHeight: { xs: '70vh', sm: 480 } } } }}>
        <Box sx={{ px: 2, py: 1, display: 'flex', alignItems: 'center' }}>
          <Typography sx={{ flex: 1, fontWeight: 600 }}>Notifications</Typography>
          <Button size="small" onClick={() => void markAllNotificationsRead().then(load)}>Mark all read</Button>
        </Box>
        <Divider />
        {items.length === 0 && <MenuItem disabled>No notifications yet</MenuItem>}
        {items.slice(0, 15).map((n) => (
          <MenuItem key={n.id} onClick={() => open(n)} sx={{ whiteSpace: 'normal', alignItems: 'flex-start', opacity: n.read ? 0.6 : 1 }}>
            <Box>
              <Typography variant="body2" sx={{ fontWeight: n.read ? 400 : 700, color: n.severity === 'WARN' ? 'warning.main' : n.severity === 'ACTION' ? 'secondary.main' : 'inherit' }}>
                {n.title}
              </Typography>
              <Typography variant="caption" sx={{ display: 'block' }}>{n.message}</Typography>
              <Typography variant="caption" color="text.secondary">{new Date(n.createdAt).toLocaleString()} · {n.audience}</Typography>
            </Box>
          </MenuItem>
        ))}
      </Menu>
    </>
  )
}
