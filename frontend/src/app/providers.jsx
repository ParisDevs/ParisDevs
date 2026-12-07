import { LanguageProvider } from '@/lib/LanguageProvider'
import { AppViewModelProvider } from '@/viewmodels/AppViewModel'

export function AppProviders({ children }) {
  return (
    <LanguageProvider>
      <AppViewModelProvider>{children}</AppViewModelProvider>
    </LanguageProvider>
  )
}
