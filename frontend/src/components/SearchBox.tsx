import { TextField } from '@mui/material'

/**
 * Shared client-side search box. One consistent
 * search/filter control used by the list pages: Applications, Customers,
 * Accounts, Risks, Readiness, Test Cases, Migration, Api Plans, Audit.
 * Filtering itself is client-side in each page; this is only the input.
 */
export default function SearchBox({
  value,
  onChange,
  label = 'Search',
  placeholder,
}: {
  value: string
  onChange: (value: string) => void
  label?: string
  placeholder?: string
}) {
  return (
    <TextField
      label={label}
      placeholder={placeholder}
      value={value}
      onChange={(e) => onChange(e.target.value)}
      size="small"
      sx={{ minWidth: { xs: '100%', sm: 240 }, flexGrow: 1, maxWidth: 420 }}
    />
  )
}
