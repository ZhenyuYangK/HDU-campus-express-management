import { request } from './http'
import type { AccountPage, Company, CurrentAccount, Identity, Role } from '../types/accounts'

type IdentityProof = Omit<Identity, 'accountId'> & { confirmed: boolean }

export const api = {
  current: () => request<CurrentAccount>('/sessions/current'),
  login: (identifier: string, password: string) => request<CurrentAccount>('/sessions', 'POST', { identifier, password }),
  logout: () => request<null>('/sessions/current', 'DELETE'),
  changePassword: (newPassword: string, oldPassword?: string) =>
    request<CurrentAccount>('/accounts/current/password', 'PUT', { newPassword, oldPassword }),
  createAccount: (form: { accountNo: string; accountName: string; boundPhone: string; role: Role; initialPassword: string }) =>
    request<CurrentAccount>('/accounts', 'POST', form),
  accounts: (page: number) => request<AccountPage>(`/accounts?page=${page}`),
  identity: (id: string) => request<Identity>(`/accounts/${id}/identity`),
  reset: (id: string, identity: IdentityProof, temporaryPassword: string) =>
    request<null>(`/accounts/${id}/password-reset`, 'POST', { identity, temporaryPassword }),
  changePhone: (id: string, identity: IdentityProof, newPhone: string) =>
    request<null>(`/accounts/${id}/bound-phone`, 'PUT', { identity, newPhone }),
  companies: () => request<{ items: Company[] }>('/courier-companies'),
  createCompany: (companyName: string) => request<Company>('/courier-companies', 'POST', { companyName }),
  renameCompany: (id: string, companyName: string) =>
    request<Company>(`/courier-companies/${id}`, 'PUT', { companyName }),
  checkDeletion: (id: string) =>
    request<{ confirmation: string }>(`/courier-companies/${id}/deletion-check`, 'POST'),
  deleteCompany: (id: string, confirmation: string) =>
    request<null>(`/courier-companies/${id}`, 'DELETE', undefined, { 'X-Delete-Confirmation': confirmation }),
  locations: () => request<{ items: string[] }>('/storage-locations'),
}
