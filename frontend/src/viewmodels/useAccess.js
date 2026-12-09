import { canAccess } from '@/models/domain/configuracao'
import { useAppViewModel } from '@/viewmodels/AppViewModel'

export function useAccess() {
  const { usuario } = useAppViewModel()
  const cargo = usuario?.cargo
  return {
    cargo,
    can: (key, min = 'view') => canAccess(cargo, key, min),
  }
}
