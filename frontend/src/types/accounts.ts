export type Role = 'student' | 'staff' | 'admin'

export const roleLabels: Record<Role, string> = {
  student: '学生',
  staff: '工作人员',
  admin: '管理员',
}

export interface CurrentAccount {
  accountId: string
  accountNo: string
  role: Role
  mustChangePassword: boolean
}

export interface Identity {
  accountId: string
  accountNo: string
  accountName: string
  boundPhone: string
}

export interface AccountSummary extends Identity {
  role: Role
}

export interface AccountPage {
  items: AccountSummary[]
  page: number
  size: number
  total: number
}

export interface Company {
  companyId: string
  companyName: string
}
