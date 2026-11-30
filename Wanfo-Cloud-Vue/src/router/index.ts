import { createWebHistory, createRouter, type RouteLocationGeneric, type RouteRecordRaw } from 'vue-router'
/* Layout */
import Layout from '@/layout/index.vue'

/**
 * Note: 路由配置项
 *
 * hidden: true                     // 当设置 true 的时候该路由不会再侧边栏出现 如401，login等页面，或者如一些编辑页面/edit/1
 * alwaysShow: true                 // 当你一个路由下面的 children 声明的路由大于1个时，自动会变成嵌套的模式--如组件页面
 *                                  // 只有一个时，会将那个子路由当做根路由显示在侧边栏--如引导页面
 *                                  // 若你想不管路由下面的 children 声明的个数都显示你的根路由
 *                                  // 你可以设置 alwaysShow: true，这样它就会忽略之前定义的规则，一直显示根路由
 * redirect: noRedirect             // 当设置 noRedirect 的时候该路由在面包屑导航中不可被点击
 * name:'router-name'               // 设定路由的名字，一定要填写不然使用<keep-alive>时会出现各种问题
 * query: '{"id": 1, "name": "ry"}' // 访问路由的默认传递参数
 * roles: ['admin', 'common']       // 访问路由的角色权限
 * permissions: ['a:a:a', 'b:b:b']  // 访问路由的菜单权限
 * meta : {
    noCache: true                   // 如果设置为true，则不会被 <keep-alive> 缓存(默认 false)
    title: 'title'                  // 设置该路由在侧边栏和面包屑中展示的名字
    icon: 'svg-name'                // 设置该路由的图标，对应路径src/assets/icons/svg
    breadcrumb: false               // 如果设置为false，则不会在breadcrumb面包屑中显示
    activeMenu: '/system/user'      // 当路由设置了该属性，则会高亮相对应的侧边栏。
  }
 */

// 公共路由
export type AppRoute = RouteRecordRaw & {hidden?:boolean;alwaysShow?:boolean;permissions?:string[];roles?:string[];query?:string;children?:AppRoute[]}
export const constantRoutes: AppRoute[] = [
  {
    path: '/bi-admin',
    component: Layout,
    hidden: true,
    children: [
      { path: 'workbench', name: 'BiWorkbench', component: () => import('@/views/bi/workbench/index.vue'), meta: { title: '工作台', noCache: true, activeMenu: '/bi-admin/workbench' } },
      { path: 'asset-evidence/:type/:id', name: 'BiAssetEvidence', component: () => import('@/views/bi/ai/AssetEvidence.vue'), meta: { title: '资产引用证据', noCache: true, activeMenu: '/bi-admin/ai-assistant' } },
      { path: 'ai-assistant', name: 'BiAiAssistant', component: () => import('@/views/bi/ai/Assistant.vue'), meta: { title: '数据资产助手', noCache: true, activeMenu: '/bi-admin/ai-assistant' } },
      { path: 'ai-semantics', name: 'BiAiSemantics', component: () => import('@/views/bi/ai/SemanticSettings.vue'), meta: { title: 'AI 业务语义', noCache: true, activeMenu: '/bi-admin/ai-semantics' } },
      { path: 'ai-settings', name: 'BiAiSettings', component: () => import('@/views/bi/ai/ProviderSettings.vue'), meta: { title: 'AI 模型配置', noCache: true, activeMenu: '/bi-admin/ai-settings' } },
      { path: 'query-monitor', name: 'BiQueryMonitor', component: () => import('@/views/bi/query-monitor/index.vue'), meta: { title: '查询监控', noCache: true, activeMenu: '/bi-admin/query-monitor' } },
      { path: 'catalog', name: 'BiCatalog', component: () => import('@/views/bi/catalog/index.vue'), meta: { title: '数据资产目录', noCache: true, activeMenu: '/bi-admin/catalog' } },
      { path: 'screen-lab', name: 'BiCanteen3DScreenLab', component: () => import('@/views/bi/dashboard/SmartCanteenScreen.vue'), meta: { title: '智慧食堂大屏原型', noCache: true, activeMenu: '/bi-admin/dashboard' } },
      { path: 'pipeline', name: 'BiPipeline', component: () => import('@/views/bi/pipeline/index.vue'), meta: { title: '数据加工流程', noCache: true, activeMenu: '/bi-admin/pipeline' } },
      { path: 'warehouse', name: 'BiWarehouse', component: () => import('@/views/bi/warehouse/index.vue'), meta: { title: '数仓装载', noCache: true, activeMenu: '/bi-admin/warehouse' } },
      { path: 'lineage', name: 'BiLineage', component: () => import('@/views/bi/lineage/index.vue'), meta: { title: '数据血缘', noCache: true, activeMenu: '/bi-admin/lineage' } },
      { path: 'data-api', name: 'BiDataApi', component: () => import('@/views/bi/data-api/index.vue'), meta: { title: '开放数据API', noCache: true, activeMenu: '/bi-admin/data-api' } },
      { path: 'glossary', name: 'BiGlossary', component: () => import('@/views/bi/glossary/index.vue'), meta: { title: '业务术语表', noCache: true, activeMenu: '/bi-admin/glossary' } },
      { path: 'field-standard', name: 'BiFieldStandard', component: () => import('@/views/bi/field-standard/index.vue'), meta: { title: '字段标准', noCache: true, activeMenu: '/bi-admin/field-standard' } },
      { path: 'backup-drills', name: 'BiBackupDrills', component: () => import('@/views/bi/backup-drill/index.vue'), meta: { title: '备份与演练', noCache: true, activeMenu: '/bi-admin/backup-drills' } },
      { path: 'metric-set', name: 'BiMetricSet', component: () => import('@/views/bi/metric-set/index.vue'), meta: { title: '指标集', noCache: true, activeMenu: '/bi-admin/metric-set' } },
      { path: 'access-requests', name: 'BiAccessRequests', component: () => import('@/views/bi/access-request/index.vue'), meta: { title: '访问申请', noCache: true, activeMenu: '/bi-admin/access-requests' } },
      { path: 'task-center', name: 'BiTaskCenter', component: () => import('@/views/bi/task-center/index.vue'), meta: { title: '统一任务池', noCache: true, activeMenu: '/bi-admin/task-center' } },
      { path: 'subscription', name: 'BiSubscription', component: () => import('@/views/bi/subscription/index.vue'), meta: { title: '报表订阅', noCache: true, activeMenu: '/bi-admin/subscription' } }
    ]
  },
  {
    path:'/bi-admin/dataset-workspace',component:Layout,hidden:true,
    children:[{path:':id(\\d+)/edit',name:'BiDatasetEdit',component:()=>import('@/views/bi/dataset/DatasetCreateWorkspace.vue'),meta:{title:'编辑数据集',noCache:true,workspaceEditor:true,activeMenu:'/bi-admin/dataset'}},{path:'new',name:'BiDatasetCreate',component:()=>import('@/views/bi/dataset/DatasetCreateWorkspace.vue'),meta:{title:'新建数据集',noCache:true,workspaceEditor:true,activeMenu:'/bi-admin/dataset'}},{path:':id(\\d+)/view',name:'BiDatasetWorkspace',component:()=>import('@/views/bi/dataset/DatasetWorkspace.vue'),meta:{title:'数据集工作区',noCache:true,workspaceEditor:true,activeMenu:'/bi-admin/dataset'}}]
  },
  {
    path:'/bi-admin/chart-workspace',component:Layout,hidden:true,
    children:[
      {path:'new',name:'BiChartCreate',component:()=>import('@/views/bi/chart/index.vue'),meta:{title:'新建图表',noCache:true,workspaceEditor:true,chartWorkspace:true,activeMenu:'/bi-admin/chart'}},
      {path:':id(\\d+)/:mode(view|edit)',name:'BiChartWorkspace',component:()=>import('@/views/bi/chart/index.vue'),meta:{title:'图表工作区',noCache:true,workspaceEditor:true,chartWorkspace:true,activeMenu:'/bi-admin/chart'}}
    ]
  },
  {
    path:'/bi-admin/dashboard-workspace',component:Layout,hidden:true,
    children:[
      {path:'new',name:'BiDashboardCreate',component:()=>import('@/views/bi/dashboard/DashboardDesigner.vue'),meta:{title:'新建看板',noCache:true,workspaceEditor:true,activeMenu:'/bi-admin/dashboard'}},
      {path:':id(\\d+)/edit',name:'BiDashboardDesigner',component:()=>import('@/views/bi/dashboard/DashboardDesigner.vue'),meta:{title:'看板设计器',noCache:true,workspaceEditor:true,activeMenu:'/bi-admin/dashboard'}},
      {path:':id(\\d+)/view',name:'BiDashboardView',component:()=>import('@/views/bi/dashboard/index.vue'),meta:{title:'查看看板',noCache:true,workspaceEditor:true,dashboardView:true,activeMenu:'/bi-admin/dashboard'}}
    ]
  },
  {path:'/bi-chart/new',redirect:(to:RouteLocationGeneric)=>({path:'/bi-admin/chart-workspace/new',query:to.query}),hidden:true},
  {path:'/bi-chart/:id(\\d+)/:mode(view|edit)',redirect:(to:RouteLocationGeneric)=>({path:`/bi-admin/chart-workspace/${to.params.id}/${to.params.mode}`,query:to.query}),hidden:true},
  {path:'/bi-designer/:id?',redirect:(to:RouteLocationGeneric)=>({path:to.params.id?`/bi-admin/dashboard-workspace/${to.params.id}/edit`:'/bi-admin/dashboard-workspace/new',query:to.query}),hidden:true},
  {path:'/bi-share/:token',name:'BiShareDashboard',component:()=>import('@/views/bi/dashboard/ShareDashboardView.vue'),hidden:true,meta:{title:'分享看板',noCache:true}},
  {
    path: '/redirect',
    component: Layout,
    hidden: true,
    children: [
      {
        path: '/redirect/:path(.*)',
        component: () => import('@/views/redirect/index.vue')
      }
    ]
  },
  {
    path: '/login',
    component: () => import('@/views/login.vue'),
    hidden: true
  },
  {
    path: '/register',
    component: () => import('@/views/register.vue'),
    hidden: true
  },
  {
    path: "/:pathMatch(.*)*",
    component: () => import('@/views/error/404.vue'),
    hidden: true
  },
  {
    path: '/401',
    component: () => import('@/views/error/401.vue'),
    hidden: true
  },
  {
    path: '',
    component: Layout,
    redirect: '/bi-admin/workbench',
    children: [
      {
        path: '/index',
        redirect: '/bi-admin/workbench',
        name: 'Index',
        meta: { title: '首页', icon: 'dashboard', affix: true }
      }
    ]
  },
  {
    path: '/lock',
    component: () => import('@/views/lock.vue'),
    hidden: true,
    meta: { title: '锁定屏幕' }
  },
  {
    path: '/user',
    component: Layout,
    hidden: true,
    redirect: 'noredirect',
    children: [
      {
        path: 'profile/:activeTab?',
        component: () => import('@/views/system/user/profile/index.vue'),
        name: 'Profile',
        meta: { title: '个人中心', icon: 'user' }
      }
    ]
  },

  // ======== BI 报表平台（静态注册，便于开发期直连 ruoyi-bi）========
  // BI 管理入口由 sys_menu 驱动；保留旧看板书签的重定向
  {
    path: '/bi',
    component: Layout,
    hidden: true,
    redirect: '/bi/dashboard',
    permissions: [],
    children: [
      {
        path: 'dashboard',
        name: 'BiDashboard',
        redirect: '/bi-admin/dashboard',
        meta: { title: 'BI 看板', icon: 'dashboard' }
      },

    ]
  },
]

// 动态路由，基于用户权限动态去加载
export const dynamicRoutes: AppRoute[] = [
  {
    path: '/system/user-auth',
    component: Layout,
    hidden: true,
    permissions: ['system:user:edit'],
    children: [
      {
        path: 'role/:userId(\\d+)',
        component: () => import('@/views/system/user/authRole.vue'),
        name: 'AuthRole',
        meta: { title: '分配角色', activeMenu: '/system/user' }
      }
    ]
  },
  {
    path: '/system/role-auth',
    component: Layout,
    hidden: true,
    permissions: ['system:role:edit'],
    children: [
      {
        path: 'user/:roleId(\\d+)',
        component: () => import('@/views/system/role/authUser.vue'),
        name: 'AuthUser',
        meta: { title: '分配用户', activeMenu: '/system/role' }
      }
    ]
  },
  {
    path: '/system/dict-data',
    component: Layout,
    hidden: true,
    permissions: ['system:dict:list'],
    children: [
      {
        path: 'index/:dictId(\\d+)',
        component: () => import('@/views/system/dict/data.vue'),
        name: 'Data',
        meta: { title: '字典数据', activeMenu: '/system/dict' }
      }
    ]
  },
  {
    path: '/monitor/job-log',
    component: Layout,
    hidden: true,
    permissions: ['monitor:job:list'],
    children: [
      {
        path: 'index/:jobId(\\d+)',
        component: () => import('@/views/monitor/job/log.vue'),
        name: 'JobLog',
        meta: { title: '调度日志', activeMenu: '/monitor/job' }
      }
    ]
  },
  {
    path: '/tool/gen-edit',
    component: Layout,
    hidden: true,
    permissions: ['tool:gen:edit'],
    children: [
      {
        path: 'index/:tableId(\\d+)',
        component: () => import('@/views/tool/gen/editTable.vue'),
        name: 'GenEdit',
        meta: { title: '修改生成配置', activeMenu: '/tool/gen' }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes: constantRoutes,
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) {
      return savedPosition
    }
    return { top: 0 }
  },
})

export default router
