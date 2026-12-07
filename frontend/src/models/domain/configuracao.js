import { CARGOS } from '@/models/domain/usuario'

const LEVEL = { none: 0, view: 1, edit: 2 }

const ACCESS = {
  ADMINISTRADOR: {
    dashboard: 'edit',
    conexoes: 'edit',
    operacoes: 'edit',
    extratos: 'edit',
    conciliacao: 'edit',
    ia: 'edit',
    fluxo: 'edit',
    dre: 'edit',
    plano: 'edit',
    documentos: 'edit',
    usuarios: 'edit',
    permissoes: 'edit',
    organizacao: 'edit',
    contas: 'edit',
    openFinance: 'edit',
    iaConfig: 'edit',
    regras: 'edit',
    auditoria: 'view',
  },
  FINANCEIRO: {
    dashboard: 'view',
    conexoes: 'view',
    operacoes: 'edit',
    extratos: 'edit',
    conciliacao: 'edit',
    ia: 'view',
    fluxo: 'view',
    dre: 'view',
    plano: 'view',
    documentos: 'edit',
    usuarios: 'none',
    permissoes: 'none',
    organizacao: 'none',
    contas: 'edit',
    openFinance: 'none',
    iaConfig: 'none',
    regras: 'none',
    auditoria: 'none',
  },
  GERENTE: {
    dashboard: 'view',
    conexoes: 'view',
    operacoes: 'view',
    extratos: 'view',
    conciliacao: 'view',
    ia: 'view',
    fluxo: 'view',
    dre: 'view',
    plano: 'view',
    documentos: 'view',
    usuarios: 'none',
    permissoes: 'none',
    organizacao: 'edit',
    contas: 'edit',
    openFinance: 'none',
    iaConfig: 'none',
    regras: 'none',
    auditoria: 'none',
  },
  CONTADOR: {
    dashboard: 'view',
    conexoes: 'view',
    operacoes: 'view',
    extratos: 'view',
    conciliacao: 'view',
    ia: 'none',
    fluxo: 'view',
    dre: 'view',
    plano: 'view',
    documentos: 'view',
    usuarios: 'none',
    permissoes: 'none',
    organizacao: 'none',
    contas: 'view',
    openFinance: 'none',
    iaConfig: 'none',
    regras: 'none',
    auditoria: 'view',
  },
}

export const PERMISSION_CARGOS = CARGOS.filter((cargo) => ACCESS[cargo])

export const PERMISSION_MODULES = [
  { key: 'dashboard', label: 'Dashboard' },
  { key: 'conexoes', label: 'Conexões bancárias' },
  { key: 'extratos', label: 'Extratos' },
  { key: 'conciliacao', label: 'Conciliação' },
  { key: 'ia', label: 'Central de IA' },
  { key: 'fluxo', label: 'Fluxo de caixa' },
  { key: 'dre', label: 'DRE' },
  { key: 'plano', label: 'Plano de contas' },
  { key: 'documentos', label: 'Documentos' },
  { key: 'configuracoes', label: 'Configurações' },
  { key: 'auditoria', label: 'Auditoria' },
]

const CONFIG_KEYS = ['usuarios', 'permissoes', 'organizacao', 'openFinance', 'iaConfig', 'regras']

export function accessLevel(cargo, key) {
  if (key === 'configuracoes') {
    const levels = CONFIG_KEYS.map((item) => ACCESS[cargo]?.[item] ?? 'none')
    if (levels.includes('edit')) return 'edit'
    if (levels.includes('view')) return 'view'
    return 'none'
  }
  return ACCESS[cargo]?.[key] ?? 'none'
}

export function canAccess(cargo, key, min = 'view') {
  return (LEVEL[accessLevel(cargo, key)] ?? 0) >= (LEVEL[min] ?? 0)
}

export function permissionLevel(cargo, moduleIndex) {
  const mod = PERMISSION_MODULES[moduleIndex]
  return accessLevel(cargo, mod?.key)
}

export function permissionLabel(level) {
  if (level === 'edit') return 'Editar'
  if (level === 'view') return 'Ver'
  return '—'
}

export function isAdministrador({ cargo, role } = {}) {
  return cargo === 'ADMINISTRADOR' || role === 'administrador'
}

export function isGerente({ cargo, role } = {}) {
  return cargo === 'GERENTE' || role === 'gestor'
}

export function podeGestaoOrganizacao(user) {
  return canAccess(user?.cargo, 'organizacao', 'edit')
}

export function configStatusMeta(status) {
  if (status === 'configurado') return { tone: 'success', label: 'Configurado' }
  if (status === 'erro') return { tone: 'danger', label: 'Erro' }
  return { tone: 'neutral', label: 'Não configurado' }
}
