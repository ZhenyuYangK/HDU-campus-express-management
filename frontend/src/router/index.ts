import { createRouter, createWebHistory } from 'vue-router'
import { account, loadSession } from '../stores/session'
import Workbench from '../layouts/Workbench.vue'
import LoginView from '../views/LoginView.vue'
import HomeView from '../views/HomeView.vue'
import PasswordView from '../views/PasswordView.vue'
import CreateAccountView from '../views/CreateAccountView.vue'
import AccountIdentityView from '../views/AccountIdentityView.vue'
import CompaniesView from '../views/CompaniesView.vue'
import LocationsView from '../views/LocationsView.vue'
import type { Role } from '../types/accounts'

const records = () => import('../views/inbound/RecordsView.vue')
const parcels = () => import('../views/StudentParcels.vue')
const studentShipmentSubmit = () => import('../views/shipment/StudentSubmitView.vue')
const studentShipments = () => import('../views/shipment/StudentShipmentsView.vue')
const shipments = () => import('../views/shipment/ShipmentsView.vue')
const statistics = () => import('../views/statistics/StatisticsView.vue')
const statisticDetail = () => import('../views/statistics/StatisticsDetailView.vue')
const statisticCheck = () => import('../views/statistics/StatisticsCheckView.vue')

export const home: Record<Role, string> = {
  student: '/student',
  staff: '/staff',
  admin: '/admin/accounts/create',
}

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: LoginView },
    {
      path: '/',
      component: Workbench,
      children: [
        { path: '', redirect: '/login' },
        { path: 'student', component: HomeView, meta: { role: 'student' } },
        { path: 'student/parcels', component: parcels, meta: { role: 'student' } },
        { path: 'student/pickup', component: parcels, props: { pickup: true }, meta: { role: 'student' } },
        { path: 'student/shipments/new', component: studentShipmentSubmit, meta: { role: 'student' } },
        { path: 'student/shipments', component: studentShipments, meta: { role: 'student' } },
        { path: 'staff', component: HomeView, meta: { role: 'staff' } },
        { path: 'staff/inbounds', component: () => import('../views/inbound/IntakeView.vue'), meta: { role: 'staff' } },
        { path: 'staff/pending', component: records, props: { page: 'pending' }, meta: { role: 'staff' } },
        { path: 'staff/returns', component: records, props: { page: 'returns' }, meta: { role: 'staff' } },
        { path: 'staff/corrections', component: records, props: { page: 'corrections' }, meta: { role: 'staff' } },
        { path: 'staff/records', component: records, props: { page: 'records' }, meta: { role: 'staff' } },
        { path: 'staff/shipments', component: shipments, meta: { role: 'staff' } },
        { path: 'staff/statistics', component: statistics, meta: { role: 'staff' } },
        { path: 'staff/statistics/check', component: statisticCheck, meta: { role: 'staff' } },
        { path: 'staff/statistics/:indicator', component: statisticDetail, meta: { role: 'staff' } },
        { path: 'admin/inbounds', component: records, props: { page: 'records' }, meta: { role: 'admin' } },
        { path: 'admin/shipments', component: shipments, meta: { role: 'admin' } },
        { path: 'admin/statistics', component: statistics, meta: { role: 'admin' } },
        { path: 'admin/statistics/check', component: statisticCheck, meta: { role: 'admin' } },
        { path: 'admin/statistics/:indicator', component: statisticDetail, meta: { role: 'admin' } },
        { path: 'password', component: PasswordView },
        { path: 'admin/accounts/create', component: CreateAccountView, meta: { role: 'admin' } },
        { path: 'admin/accounts/reset', component: AccountIdentityView, props: { mode: 'reset' }, meta: { role: 'admin' } },
        { path: 'admin/accounts/phone', component: AccountIdentityView, props: { mode: 'phone' }, meta: { role: 'admin' } },
        { path: 'admin/reference/companies', component: CompaniesView, meta: { role: 'admin' } },
        { path: 'admin/reference/locations', component: LocationsView, meta: { role: 'admin' } },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/login' },
  ],
})

router.beforeEach(async (to) => {
  await loadSession()
  const current = account.value
  if (!current) return to.path === '/login' ? true : '/login'
  const start = current.mustChangePassword ? '/password' : home[current.role]
  if (to.path === '/login' || (current.mustChangePassword && to.path !== '/password')) return start
  if (to.meta.role && to.meta.role !== current.role) return start
  return true
})

window.addEventListener('session-expired', () => {
  if (account.value) {
    account.value = null
    void router.replace('/login')
  }
})
