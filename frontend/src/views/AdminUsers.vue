<template>
  <div class="admin-page">
    <header class="admin-header">
      <div>
        <h1>账号管理</h1>
        <p>当前管理员：{{ authState.user?.username }}</p>
      </div>
      <div class="header-actions">
        <button class="secondary" @click="router.push('/mode-select')">返回模式选择</button>
      </div>
    </header>

    <div class="tabs">
      <button :class="{ active: tab === 'users' }" @click="switchTab('users')">账号列表</button>
      <button :class="{ active: tab === 'audit' }" @click="switchTab('audit')">操作审计</button>
    </div>

    <p v-if="message" :class="['message', { error: messageIsError }]">{{ message }}</p>

    <section v-if="tab === 'users'">
      <div class="toolbar">
        <input
          v-model.trim="filters.keyword"
          type="text"
          placeholder="搜索账号名"
          @keyup.enter="loadUsers"
        />
        <select v-model="filters.role">
          <option value="">全部类型</option>
          <option value="ADMIN">管理员</option>
          <option value="USER">普通用户</option>
        </select>
        <select v-model="filters.status">
          <option value="">全部状态</option>
          <option value="ACTIVE">正常</option>
          <option value="DISABLED">已停用</option>
        </select>
        <select v-model="filters.academicAccess">
          <option value="">全部学术权限</option>
          <option value="true">已开通（有效）</option>
          <option value="false">未开通或已过期</option>
        </select>
        <button class="primary" :disabled="loading" @click="loadUsers">搜索</button>
        <button class="secondary" @click="resetFilters">重置</button>
        <button class="primary create-button" :disabled="!hasPermission('user:create')" @click="openCreate">
          创建普通账号
        </button>
      </div>

      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>账号</th>
              <th>类型</th>
              <th>状态</th>
              <th>旅游模式</th>
              <th>学术模式</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="user in users" :key="user.id">
              <td class="username">{{ user.username }}</td>
              <td>{{ user.role === 'admin' ? '管理员' : '普通用户' }}</td>
              <td>
                <span :class="['status', user.status === 'ACTIVE' ? 'active' : 'disabled']">
                  {{ user.status === 'ACTIVE' ? '正常' : '已停用' }}
                </span>
              </td>
              <td>{{ user.tourismAccess ? '允许' : '不允许' }}</td>
              <td>{{ academicSummary(user) }}</td>
              <td class="row-actions">
                <template v-if="user.role !== 'admin'">
                  <button
                    :disabled="!hasPermission('user:academic-access:update')"
                    @click="openAcademic(user)"
                  >学术授权</button>
                  <button
                    :disabled="!hasPermission('user:status:update')"
                    @click="toggleStatus(user)"
                  >{{ user.status === 'ACTIVE' ? '停用' : '启用' }}</button>
                  <button
                    :disabled="!hasPermission('user:password:reset')"
                    @click="openReset(user)"
                  >重置密码</button>
                </template>
                <span v-else class="muted">管理员账号由角色管理</span>
              </td>
            </tr>
            <tr v-if="!users.length && !loading">
              <td colspan="6" class="empty">暂无符合条件的账号</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <section v-else>
      <div class="toolbar">
        <input v-model.trim="auditFilters.targetUsername" type="text" placeholder="目标账号" @keyup.enter="searchAudit" />
        <input v-model.trim="auditFilters.operatorUsername" type="text" placeholder="操作人账号" @keyup.enter="searchAudit" />
        <select v-model="auditFilters.action">
          <option value="">全部动作</option>
          <option value="CREATE_USER">创建账号</option>
          <option value="UPDATE_ACADEMIC_ACCESS">修改学术授权</option>
          <option value="UPDATE_STATUS">修改账号状态</option>
          <option value="RESET_PASSWORD">重置密码</option>
        </select>
        <label class="time-filter">开始时间<input v-model="auditFilters.from" type="datetime-local" /></label>
        <label class="time-filter">结束时间<input v-model="auditFilters.to" type="datetime-local" /></label>
        <button class="primary" @click="searchAudit">查询</button>
        <button class="secondary" @click="resetAuditFilters">重置</button>
        <button class="secondary" @click="loadAudit">刷新</button>
        <span class="muted">共 {{ audit.total }} 条审计记录</span>
      </div>
      <div class="table-wrap">
        <table class="audit-table">
          <thead>
            <tr>
              <th>时间</th>
              <th>操作人</th>
              <th>目标账号</th>
              <th>动作</th>
              <th>结果</th>
              <th>变更前</th>
              <th>变更后</th>
              <th>请求ID</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="log in audit.items" :key="log.id">
              <td class="nowrap">{{ formatTime(log.createdAt) }}</td>
              <td>{{ log.operatorUsername || log.operatorUserId }}</td>
              <td>{{ log.targetUsername || log.targetUserId }}</td>
              <td class="nowrap">{{ actionLabel(log.action) }}</td>
              <td class="nowrap">{{ resultLabel(log) }}</td>
              <td><code>{{ prettyValue(log.beforeValue) }}</code></td>
              <td><code>{{ prettyValue(log.afterValue) }}</code></td>
              <td><code>{{ log.requestId || '—' }}</code></td>
            </tr>
            <tr v-if="!audit.items.length">
              <td colspan="8" class="empty">暂无审计记录</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="pager">
        <button class="secondary" :disabled="audit.page <= 1" @click="changeAuditPage(-1)">上一页</button>
        <span>第 {{ audit.page }} / {{ totalPages }} 页</span>
        <button class="secondary" :disabled="audit.page >= totalPages" @click="changeAuditPage(1)">下一页</button>
      </div>
    </section>

    <div v-if="createOpen" class="modal-mask" @click.self="createOpen = false">
      <div class="modal">
        <h2>创建普通账号</h2>
        <p class="modal-tip">新账号初始状态为正常，默认只拥有旅游模式权限。</p>
        <label>
          账号
          <input v-model.trim="createForm.username" type="text" autocomplete="off" placeholder="3-60 个字符" />
        </label>
        <label>
          初始密码
          <input v-model="createForm.password" type="password" autocomplete="new-password" placeholder="至少 6 位" />
        </label>
        <p v-if="modalError" class="modal-error">{{ modalError }}</p>
        <div class="modal-actions">
          <button class="secondary" @click="createOpen = false">取消</button>
          <button class="primary" :disabled="submitting" @click="submitCreate">创建</button>
        </div>
      </div>
    </div>

    <div v-if="academicTarget" class="modal-mask" @click.self="academicTarget = null">
      <div class="modal">
        <h2>学术模式授权：{{ academicTarget.username }}</h2>
        <label class="check">
          <input v-model="academicForm.enabled" type="checkbox" />
          允许访问学术模式
        </label>
        <label>
          有效期
          <select v-model="academicForm.expiryMode" :disabled="!academicForm.enabled">
            <option value="permanent">永久</option>
            <option value="date">指定到期时间</option>
          </select>
        </label>
        <label v-if="academicForm.enabled && academicForm.expiryMode === 'date'">
          到期时间
          <input v-model="academicForm.expiresAt" type="datetime-local" />
        </label>
        <p class="modal-tip">关闭授权后，该用户下一次请求即无法使用学术模式；永久授权到期时间显示为“永久”。</p>
        <p v-if="modalError" class="modal-error">{{ modalError }}</p>
        <div class="modal-actions">
          <button class="secondary" @click="academicTarget = null">取消</button>
          <button class="primary" :disabled="submitting" @click="submitAcademic">保存</button>
        </div>
      </div>
    </div>

    <div v-if="resetTarget" class="modal-mask" @click.self="resetTarget = null">
      <div class="modal">
        <h2>重置密码：{{ resetTarget.username }}</h2>
        <p class="modal-tip">重置后该账号现有登录会话会立即失效。</p>
        <label>
          新密码
          <input v-model="resetForm.newPassword" type="password" autocomplete="new-password" placeholder="至少 6 位" />
        </label>
        <label>
          确认新密码
          <input v-model="resetForm.confirm" type="password" autocomplete="new-password" />
        </label>
        <p v-if="modalError" class="modal-error">{{ modalError }}</p>
        <div class="modal-actions">
          <button class="secondary" @click="resetTarget = null">取消</button>
          <button class="primary" :disabled="submitting" @click="submitReset">重置</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { authState, clearAuth, hasPermission } from '../utils/auth'

const router = useRouter()
const tab = ref('users')
const loading = ref(false)
const submitting = ref(false)
const message = ref('')
const messageIsError = ref(false)
const modalError = ref('')

const users = ref([])
const filters = reactive({ keyword: '', role: '', status: '', academicAccess: '' })

const audit = reactive({ items: [], total: 0, page: 1, size: 20 })
const auditFilters = reactive({ targetUsername: '', operatorUsername: '', action: '', from: '', to: '' })
const totalPages = computed(() => Math.max(1, Math.ceil(audit.total / audit.size)))

const createOpen = ref(false)
const createForm = reactive({ username: '', password: '' })
const academicTarget = ref(null)
const academicForm = reactive({ enabled: false, expiryMode: 'permanent', expiresAt: '' })
const resetTarget = ref(null)
const resetForm = reactive({ newPassword: '', confirm: '' })

const ACTION_LABELS = {
  CREATE_USER: '创建账号',
  UPDATE_ACADEMIC_ACCESS: '修改学术授权',
  UPDATE_STATUS: '修改账号状态',
  RESET_PASSWORD: '重置密码'
}

function showMessage(text, isError = false) {
  message.value = text
  messageIsError.value = isError
}

function formatTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { hour12: false })
}

function toLocalInput(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  const pad = number => String(number).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}

function academicSummary(user) {
  if (user.role === 'admin') return '永久（管理员）'
  if (user.academicAccess) {
    return user.academicAccessExpiresAt ? `有效至 ${formatTime(user.academicAccessExpiresAt)}` : '永久'
  }
  if (user.academicAccessExpiresAt) return `已过期（${formatTime(user.academicAccessExpiresAt)}）`
  return '未开通'
}

function actionLabel(action) {
  return ACTION_LABELS[action] || action
}

function resultLabel(log) {
  if (log.result === 'SUCCESS') return '成功'
  if (log.result === 'FAILURE') {
    return log.errorCode ? `失败（${log.errorCode}）` : '失败'
  }
  return log.result || '—'
}

function prettyValue(value) {
  if (value === null || value === undefined || value === '') return '—'
  try {
    return JSON.stringify(JSON.parse(value))
  } catch {
    return value
  }
}

async function requestJson(url, options = {}) {
  const response = await fetch(url, options)
  const data = await response.json().catch(() => ({}))
  if (response.status === 401) {
    clearAuth()
    router.replace({ path: '/', query: { reason: data.error || 'SESSION_INVALID' } })
    throw new Error(data.message || '登录状态已失效，请重新登录')
  }
  if (!response.ok) {
    const requestId = data.request_id ? `（请求ID: ${data.request_id}）` : ''
    throw new Error((data.message || `请求失败（${response.status}）`) + requestId)
  }
  return data
}

async function loadUsers() {
  loading.value = true
  try {
    const params = new URLSearchParams()
    if (filters.keyword) params.set('keyword', filters.keyword)
    if (filters.role) params.set('role', filters.role)
    if (filters.status) params.set('status', filters.status)
    if (filters.academicAccess) params.set('academicAccess', filters.academicAccess)
    const query = params.toString()
    const data = await requestJson(`/api/admin/users${query ? `?${query}` : ''}`)
    users.value = Array.isArray(data) ? data : []
  } catch (error) {
    showMessage(error instanceof Error ? error.message : '加载账号失败', true)
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.keyword = ''
  filters.role = ''
  filters.status = ''
  filters.academicAccess = ''
  loadUsers()
}

async function loadAudit() {
  try {
    const params = new URLSearchParams({ page: String(audit.page), size: String(audit.size) })
    if (auditFilters.targetUsername) params.set('targetUsername', auditFilters.targetUsername)
    if (auditFilters.operatorUsername) params.set('operatorUsername', auditFilters.operatorUsername)
    if (auditFilters.action) params.set('action', auditFilters.action)
    if (auditFilters.from) params.set('from', auditFilters.from)
    if (auditFilters.to) params.set('to', auditFilters.to)
    const data = await requestJson(`/api/admin/audit-logs?${params.toString()}`)
    audit.items = Array.isArray(data.items) ? data.items : []
    audit.total = Number(data.total) || 0
    audit.page = Number(data.page) || 1
    audit.size = Number(data.size) || audit.size
  } catch (error) {
    showMessage(error instanceof Error ? error.message : '加载审计记录失败', true)
  }
}

function searchAudit() {
  audit.page = 1
  loadAudit()
}

function resetAuditFilters() {
  auditFilters.targetUsername = ''
  auditFilters.operatorUsername = ''
  auditFilters.action = ''
  auditFilters.from = ''
  auditFilters.to = ''
  audit.page = 1
  loadAudit()
}

function switchTab(name) {
  tab.value = name
  if (name === 'audit') {
    audit.page = 1
    loadAudit()
  } else {
    loadUsers()
  }
}

function changeAuditPage(delta) {
  const next = audit.page + delta
  if (next < 1 || next > totalPages.value) return
  audit.page = next
  loadAudit()
}

function openCreate() {
  modalError.value = ''
  createForm.username = ''
  createForm.password = ''
  createOpen.value = true
}

async function submitCreate() {
  modalError.value = ''
  if (!createForm.username.trim() || !createForm.password) {
    modalError.value = '请填写账号和初始密码。'
    return
  }
  submitting.value = true
  try {
    await requestJson('/api/admin/users', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: createForm.username.trim(), password: createForm.password })
    })
    createOpen.value = false
    showMessage('普通账号创建成功。')
    await loadUsers()
  } catch (error) {
    modalError.value = error instanceof Error ? error.message : '创建失败'
  } finally {
    submitting.value = false
  }
}

function openAcademic(user) {
  modalError.value = ''
  academicTarget.value = user
  academicForm.enabled = Boolean(user.academicAccess)
  academicForm.expiryMode = user.academicAccess && user.academicAccessExpiresAt ? 'date' : 'permanent'
  academicForm.expiresAt = user.academicAccessExpiresAt ? toLocalInput(user.academicAccessExpiresAt) : ''
}

async function submitAcademic() {
  modalError.value = ''
  if (academicForm.enabled && academicForm.expiryMode === 'date' && !academicForm.expiresAt) {
    modalError.value = '请选择到期时间。'
    return
  }
  submitting.value = true
  try {
    const payload = {
      academicAccess: academicForm.enabled,
      expiresAt: academicForm.enabled && academicForm.expiryMode === 'date' ? academicForm.expiresAt : null
    }
    await requestJson(`/api/admin/users/${academicTarget.value.id}/academic-access`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    })
    academicTarget.value = null
    showMessage('学术模式授权已更新。')
    await loadUsers()
  } catch (error) {
    modalError.value = error instanceof Error ? error.message : '保存失败'
  } finally {
    submitting.value = false
  }
}

async function toggleStatus(user) {
  const nextStatus = user.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const actionText = nextStatus === 'DISABLED' ? '停用' : '启用'
  if (!window.confirm(`确定${actionText}账号“${user.username}”吗？`)) return
  try {
    await requestJson(`/api/admin/users/${user.id}/status`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ status: nextStatus })
    })
    showMessage(nextStatus === 'DISABLED' ? '账号已停用，现有登录会话已失效。' : '账号已启用。')
    await loadUsers()
  } catch (error) {
    showMessage(error instanceof Error ? error.message : '操作失败', true)
  }
}

function openReset(user) {
  modalError.value = ''
  resetTarget.value = user
  resetForm.newPassword = ''
  resetForm.confirm = ''
}

async function submitReset() {
  modalError.value = ''
  if (resetForm.newPassword.length < 6) {
    modalError.value = '新密码至少 6 位。'
    return
  }
  if (resetForm.newPassword !== resetForm.confirm) {
    modalError.value = '两次输入的密码不一致。'
    return
  }
  submitting.value = true
  try {
    await requestJson(`/api/admin/users/${resetTarget.value.id}/reset-password`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ newPassword: resetForm.newPassword })
    })
    resetTarget.value = null
    showMessage('密码已重置，该账号现有登录会话已失效。')
    await loadUsers()
  } catch (error) {
    modalError.value = error instanceof Error ? error.message : '重置失败'
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  if (!hasPermission('user:list') && !hasPermission('audit:read')) {
    router.replace('/mode-select')
    return
  }
  await loadUsers()
})
</script>

<style scoped>
.admin-page {
  min-height: 100vh;
  padding: 36px 44px 60px;
  background: linear-gradient(180deg, #edf5ef 0%, #faf4e8 100%);
  color: #2f3f36;
}

.admin-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 20px;
  margin-bottom: 20px;
}

.admin-header h1 {
  margin: 0 0 6px;
  font-size: 34px;
  color: #355847;
}

.admin-header p {
  margin: 0;
  color: #5b6b60;
}

.tabs {
  display: flex;
  gap: 10px;
  margin-bottom: 16px;
}

.tabs button {
  padding: 10px 20px;
  border: 1px solid #cfe0d4;
  border-radius: 999px;
  background: #ffffffb8;
  color: #3c5b4b;
  cursor: pointer;
  font-weight: 600;
}

.tabs button.active {
  background: #2f6b53;
  color: #fff;
  border-color: #2f6b53;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 16px;
}

.toolbar input,
.toolbar select,
.modal input,
.modal select {
  padding: 9px 11px;
  border: 1px solid #cbd8ce;
  border-radius: 8px;
  background: #fff;
  font-size: 14px;
  color: #2f3f36;
}

.toolbar input {
  min-width: 200px;
}

.time-filter {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 8px;
  border: 1px solid #dbe7de;
  border-radius: 8px;
  background: #fff;
  color: #5b6b60;
  font-size: 12px;
}

.time-filter input {
  min-width: 0;
  border: 0;
  padding: 9px 4px;
}

button {
  cursor: pointer;
  font-size: 14px;
}

button:disabled {
  opacity: .55;
  cursor: not-allowed;
}

.primary {
  padding: 9px 15px;
  border: 0;
  border-radius: 8px;
  background: #2f6b53;
  color: #fff;
}

.secondary {
  padding: 9px 15px;
  border: 1px solid #cbd8ce;
  border-radius: 8px;
  background: #fff;
  color: #355847;
}

.create-button {
  margin-left: auto;
}

.message {
  margin: 0 0 14px;
  padding: 10px 14px;
  border-radius: 10px;
  background: #e8f4ec;
  color: #256345;
  border: 1px solid #bfe0cb;
}

.message.error {
  background: #fff1ef;
  color: #a33a2c;
  border-color: #f0c3bc;
}

.table-wrap {
  overflow-x: auto;
  border: 1px solid #dbe7de;
  border-radius: 14px;
  background: #fff;
}

table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

th,
td {
  padding: 12px 14px;
  border-bottom: 1px solid #edf2ee;
  text-align: left;
  vertical-align: top;
}

th {
  background: #f4f9f5;
  color: #415c4d;
  font-weight: 700;
  white-space: nowrap;
}

tbody tr:last-child td {
  border-bottom: 0;
}

.username {
  font-weight: 700;
  color: #28493a;
}

.status {
  display: inline-block;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
}

.status.active {
  background: #e3f3e8;
  color: #247047;
}

.status.disabled {
  background: #fdeceb;
  color: #a43c2d;
}

.row-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.row-actions button {
  padding: 5px 10px;
  border: 1px solid #cbd8ce;
  border-radius: 7px;
  background: #fff;
  color: #355847;
}

.row-actions button:hover:not(:disabled) {
  background: #f0f7f2;
}

.muted {
  color: #829388;
  font-size: 13px;
}

.empty {
  text-align: center;
  color: #829388;
  padding: 28px;
}

.audit-table code {
  display: inline-block;
  max-width: 280px;
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 12px;
  color: #4e5d54;
}

.nowrap {
  white-space: nowrap;
}

.pager {
  display: flex;
  align-items: center;
  gap: 14px;
  justify-content: flex-end;
  margin-top: 14px;
  color: #5b6b60;
}

.modal-mask {
  position: fixed;
  inset: 0;
  z-index: 50;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  background: rgb(15 30 22 / 45%);
}

.modal {
  width: min(460px, 100%);
  padding: 26px;
  border-radius: 16px;
  background: #fff;
  box-shadow: 0 18px 50px rgb(20 45 30 / 20%);
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.modal h2 {
  margin: 0;
  font-size: 20px;
  color: #2f5a45;
}

.modal label {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 14px;
  color: #3e5648;
}

.modal label.check {
  flex-direction: row;
  align-items: center;
  gap: 8px;
}

.modal-tip {
  margin: 0;
  color: #718277;
  font-size: 13px;
  line-height: 1.6;
}

.modal-error {
  margin: 0;
  color: #b43d2e;
  font-size: 13px;
}

.modal-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 4px;
}
</style>
