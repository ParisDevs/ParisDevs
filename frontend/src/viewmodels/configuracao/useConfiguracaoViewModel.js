import { Building2, Landmark, Lock, Scale, ScrollText, Shield, SlidersHorizontal, Sparkles, User, Users } from 'lucide-react'
import { GROUP_NAME } from '@/models/fixtures'
import { canAccess, isAdministrador, podeGestaoOrganizacao } from '@/models/domain/configuracao'
import { cargoI18n, useI18n } from '@/lib/i18n'
import { useAppViewModel } from '@/viewmodels/AppViewModel'

export function useConfiguracaoViewModel() {
  const { t } = useI18n()
  const p = t.pages
  const s = t.shell
  const { session, usuario, filiais, logout } = useAppViewModel()
  const CONTA = [
    { to: '/configuracoes/perfil', title: s.myProfile, description: p.itemProfileDesc, Icon: User },
    { to: '/configuracoes/preferencias', title: s.preferences, description: p.itemPrefDesc, Icon: SlidersHorizontal },
    { to: '/configuracoes/seguranca', title: s.security, description: p.itemSecDesc, Icon: Shield },
  ]
  const ACESSO = [
    { to: '/configuracoes/usuarios', title: s.users, description: p.itemUsersDesc, Icon: Users },
    { to: '/configuracoes/permissoes', title: s.permissions, description: p.itemPermDesc, Icon: Lock },
  ]
  const ORGANIZACAO = [
    { to: '/configuracoes/organizacao', title: s.organization, description: p.itemOrgDesc, Icon: Building2 },
  ]
  const INTEGRACOES = [
    { to: '/configuracoes/open-finance', title: s.openFinance, description: p.itemOfDesc, Icon: Landmark },
    { to: '/configuracoes/ia', title: s.aiApi, description: p.itemAiDesc, Icon: Sparkles },
  ]
  const CONFORMIDADE = [
    { to: '/configuracoes/regras', title: s.financialRules, description: p.itemRulesDesc, Icon: Scale },
    { to: '/configuracoes/auditoria', title: s.audit, description: p.itemAuditDesc, Icon: ScrollText },
  ]
  const acesso = { cargo: usuario?.cargo, role: session?.role }
  const cargoAtual = usuario?.cargo ?? ''
  const admin = isAdministrador(acesso)
  const gestao = podeGestaoOrganizacao(acesso)
  const acessoItems = ACESSO.filter((item) => {
    if (item.to.includes('usuarios')) return canAccess(cargoAtual, 'usuarios')
    if (item.to.includes('permissoes')) return canAccess(cargoAtual, 'permissoes')
    return true
  })
  const orgItems = ORGANIZACAO.filter(() => canAccess(cargoAtual, 'organizacao'))
  const integracaoItems = INTEGRACOES.filter((item) => {
    if (item.to.includes('open-finance')) return canAccess(cargoAtual, 'openFinance')
    if (item.to.endsWith('/ia')) return canAccess(cargoAtual, 'iaConfig')
    return true
  })
  const conformidadeItems = CONFORMIDADE.filter((item) => {
    if (item.to.includes('regras')) return canAccess(cargoAtual, 'regras')
    if (item.to.includes('auditoria')) return canAccess(cargoAtual, 'auditoria')
    return true
  })
  const nome = usuario?.nome ?? session?.name ?? ''
  const email = usuario?.email ?? session?.email ?? ''
  const foto = usuario?.foto ?? ''
  const cargo = usuario?.cargo ?? ''
  const filialNome = usuario?.filial?.razaoSocial ?? ''

  const sections = [
    { id: 'conta', title: p.sectionAccount, items: CONTA },
    acessoItems.length ? { id: 'acesso', title: p.sectionAccess, items: acessoItems } : null,
    orgItems.length ? { id: 'organizacao', title: p.sectionOrg, items: orgItems } : null,
    integracaoItems.length ? { id: 'integracoes', title: p.sectionIntegrations, items: integracaoItems } : null,
    conformidadeItems.length ? { id: 'conformidade', title: p.sectionCompliance, items: conformidadeItems } : null,
  ].filter(Boolean)

  function encerrarSessao() {
    logout()
    window.location.assign('/login?motivo=logout')
  }

  return {
    admin,
    gestao,
    nome,
    email,
    foto,
    cargo,
    cargoNome: cargoI18n(t, cargo),
    filialNome,
    filiais: filiais ?? [],
    groupName: GROUP_NAME,
    sections,
    encerrarSessao,
  }
}
