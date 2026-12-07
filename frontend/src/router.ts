import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from './stores/auth'
const LoginView=()=>import('./views/LoginView.vue'),DashboardView=()=>import('./views/DashboardView.vue')
const AssetsView=()=>import('./views/AssetsView.vue'),TemplatesView=()=>import('./views/TemplatesView.vue')
const JobsView=()=>import('./views/JobsView.vue'),AuditView=()=>import('./views/AuditView.vue')
const UsersView=()=>import('./views/UsersView.vue'),RunnersView=()=>import('./views/RunnersView.vue')
const TerminalSessionsView=()=>import('./views/TerminalSessionsView.vue')
const MonitoringView=()=>import('./views/MonitoringView.vue')
const ApplicationsView=()=>import('./views/ApplicationsView.vue')
const SchedulesView=()=>import('./views/SchedulesView.vue')
const AccessRequestsView=()=>import('./views/AccessRequestsView.vue')
const WorkOrdersView=()=>import('./views/WorkOrdersView.vue')
const ApiTokensView=()=>import('./views/ApiTokensView.vue')
const QuickCommandsView=()=>import('./views/QuickCommandsView.vue')

const router = createRouter({ history:createWebHistory(), routes:[
  { path:'/login', component:LoginView, meta:{public:true} },
  { path:'/', component:DashboardView }, { path:'/assets', component:AssetsView },
  { path:'/templates', component:TemplatesView }, { path:'/jobs', component:JobsView },
  { path:'/quick-commands', component:QuickCommandsView },
  { path:'/audit', component:AuditView }, { path:'/users', component:UsersView }, {path:'/runners',component:RunnersView},
  {path:'/terminal-sessions',component:TerminalSessionsView},{path:'/monitoring',component:MonitoringView},{path:'/applications',component:ApplicationsView},{path:'/schedules',component:SchedulesView},{path:'/access-requests',component:AccessRequestsView},{path:'/work-orders',component:WorkOrdersView},{path:'/tokens',component:ApiTokensView}
]})
router.beforeEach(to => { if (!to.meta.public && !useAuthStore().authenticated) return '/login'; if (to.path==='/login' && useAuthStore().authenticated) return '/' })
export default router
