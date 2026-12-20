import { createRouter, createWebHistory } from 'vue-router'

import Login from '../views/Login.vue'
import ModeSelect from '../views/ModeSelect.vue'
import Home from '../views/Home.vue'
import LocationQuery from '../views/LocationQuery.vue'
import RouteDetail from '../views/RouteDetail.vue'
import RoutePlan from '../views/RoutePlan.vue'
import PathRecover from '../views/PathRecover.vue'
import PathComplete from '../views/PathComplete.vue'
import UserPathAnalysis from '../views/UserPathAnalysis.vue'
import TravelHome from '../views/TravelHome.vue'
import TravelCity from '../views/TravelCity.vue'
import TravelSpot from '../views/TravelSpot.vue'
import TravelAI from '../views/TravelAI.vue'
import AdminUsers from '../views/AdminUsers.vue'
import { authState, refreshAuth } from '../utils/auth'

const routes = [
  { path: '/', component: Login },
  { path: '/mode-select', component: ModeSelect },

  { path: '/academic', component: Home },
  { path: '/location-query', component: LocationQuery },
  { path: '/route-detail', component: RouteDetail },
  { path: '/route-plan', component: RoutePlan },
  { path: '/path-recover', component: PathRecover },
  { path: '/path-complete', component: PathComplete },
  { path: '/user-path-analysis', component: UserPathAnalysis },

  { path: '/travel', component: TravelHome },
  { path: '/travel-city', component: TravelCity },
  { path: '/travel-spot', component: TravelSpot },
  { path: '/travel-ai', component: TravelAI },

  { path: '/admin/users', component: AdminUsers }
]

const ACADEMIC_PATHS = new Set([
  '/academic',
  '/location-query',
  '/route-detail',
  '/route-plan',
  '/path-recover',
  '/path-complete',
  '/user-path-analysis'
])

const TOURISM_PATHS = new Set(['/travel', '/travel-city', '/travel-spot', '/travel-ai'])

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(async to => {
  if (to.path === '/') {
    return true
  }
  const auth = await refreshAuth()
  if (!auth.ok) {
    return { path: '/', query: { reason: auth.code } }
  }
  const user = authState.user
  const permissions = user?.permissions || []

  if (authState.systemEnabled === false && user?.role !== 'admin') {
    return { path: '/', query: { closed: '1' } }
  }
  if (to.path === '/admin/users') {
    if (user?.role !== 'admin' || !permissions.includes('user:list')) {
      return { path: '/travel', query: { denied: 'admin' } }
    }
    return true
  }
  if (ACADEMIC_PATHS.has(to.path) && !permissions.includes('mode:academic:access')) {
    return { path: '/travel', query: { denied: 'academic' } }
  }
  if (TOURISM_PATHS.has(to.path) && !permissions.includes('mode:tourism:access')) {
    return { path: '/', query: { reason: 'FORBIDDEN' } }
  }
  return true
})

export default router
