import { createTheme, responsiveFontSizes } from '@mui/material/styles'

/**
 * ICBTC professional banking theme.
 * Deep navy primary, teal accent — enterprise banking, not consumer fintech.
 */
const baseTheme = createTheme({
  palette: {
    mode: 'light',
    primary: {
      main: '#0b2a4a',
      dark: '#071d33',
      light: '#1d4a73',
      contrastText: '#ffffff',
    },
    secondary: {
      main: '#0e7c7b',
      dark: '#0a5e5d',
      light: '#2aa5a3',
      contrastText: '#ffffff',
    },
    background: {
      default: '#f4f6f8',
      paper: '#ffffff',
    },
    text: {
      primary: '#1a2733',
      secondary: '#5a6b7a',
    },
    success: { main: '#1b7a4d' },
    warning: { main: '#b7791f' },
    error: { main: '#b42318' },
    info: { main: '#1d4a73' },
  },
  typography: {
    fontFamily: [
      'Inter',
      '-apple-system',
      'BlinkMacSystemFont',
      '"Segoe UI"',
      'Roboto',
      '"Helvetica Neue"',
      'Arial',
      'sans-serif',
    ].join(','),
    h4: { fontWeight: 700 },
    h5: { fontWeight: 700 },
    h6: { fontWeight: 600 },
    button: { textTransform: 'none', fontWeight: 600 },
  },
  shape: { borderRadius: 10 },
  components: {
    MuiCard: {
      styleOverrides: {
        root: { boxShadow: '0 1px 3px rgba(11,42,74,0.10), 0 1px 2px rgba(11,42,74,0.06)' },
      },
    },
    MuiAppBar: {
      styleOverrides: { root: { boxShadow: 'none' } },
    },
  },
})

// Phone-friendly overrides (the panel joins from phones via the QR code): tighter card
// and table padding below 600px, and headings that scale down on small screens.
const sm = baseTheme.breakpoints.down('sm')
export const theme = responsiveFontSizes(
  createTheme(baseTheme, {
    components: {
      MuiCardContent: {
        styleOverrides: {
          root: { [sm]: { padding: 12, '&:last-child': { paddingBottom: 12 } } },
        },
      },
      MuiTableCell: {
        styleOverrides: {
          root: { [sm]: { padding: '6px 8px' } },
        },
      },
      MuiAccordionSummary: {
        styleOverrides: {
          content: { minWidth: 0 },
        },
      },
    },
  }),
)

export default theme
