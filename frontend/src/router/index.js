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
const routes = [
  {
    path: '/',
    component: Login
  },

  {
    path: '/mode-select',
    component: ModeSelect
  },
  {
    path: '/academic',
    component: Home
  },
  {
    path: '/location-query',
    component: LocationQuery
  },
  {
    path: '/route-detail',
    component: RouteDetail
  },
  {
    path: '/route-plan',
    component: RoutePlan
  },
  {
    path: '/path-recover',
    component: PathRecover
  },
  {
    path: '/path-complete',
    component: PathComplete
  },
  {
    path: '/user-path-analysis',
    component: UserPathAnalysis
  },
  {
    path: '/travel',
    component: TravelHome
  },
  {
  path: '/travel-city',
  component: TravelCity
  },{
  path: '/travel-spot',
  component: TravelSpot
  },
  {
  path: '/travel-ai',
  component: TravelAI
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(async to => {
  if (to.path === '/') return true
  try {
    const response = await fetch('/api/auth/me')
    if (!response.ok) return { path: '/' }
    const { user, systemEnabled } = await response.json()
    if (systemEnabled === false && user?.role !== 'admin') return { path: '/', query: { closed: '1' } }
    return true
  } catch {
    return { path: '/' }
  }
})

export default router
