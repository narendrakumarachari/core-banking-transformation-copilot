import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import Login from './Login'
import { AuthProvider } from '../context/AuthContext'

describe('Login page', () => {
  it('renders the banking login form with demo credentials', () => {
    render(
      <MemoryRouter>
        <AuthProvider>
          <Login />
        </AuthProvider>
      </MemoryRouter>,
    )

    expect(screen.getByRole('heading', { name: /ICBTC — ABC Bank/i })).toBeInTheDocument()
    expect(screen.getByLabelText(/Username/i)).toBeInTheDocument()
    expect(screen.getByLabelText(/Password/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Sign in/i })).toBeInTheDocument()
    expect(screen.getByText(/admin@abcbank\.demo/i)).toBeInTheDocument()
    expect(screen.getByText(/Demo credentials/i)).toBeInTheDocument()
    expect(screen.getByText(/Business Analyst/i)).toBeInTheDocument()
  })
})
