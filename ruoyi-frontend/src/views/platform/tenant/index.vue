<template>
  <div class="app-container">
    <el-form :model="queryParams" ref="queryRef" :inline="true">
      <el-form-item label="租户简码">
        <el-input v-model="queryParams.tenantCode" placeholder="如 hntf" clearable style="width: 160px" @keyup.enter="getList" />
      </el-form-item>
      <el-form-item label="企业名称">
        <el-input v-model="queryParams.tenantName" placeholder="请输入企业名称" clearable style="width: 200px" @keyup.enter="getList" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="queryParams.status" placeholder="全部" clearable style="width: 120px">
          <el-option label="正常" value="0" />
          <el-option label="停用" value="1" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="getList">查询</el-button>
        <el-button type="success" icon="Plus" @click="handleAdd">一键开通企业</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="tenantList" border>
      <el-table-column label="租户简码" prop="tenantCode" width="120" />
      <el-table-column label="统一社会信用代码" prop="creditCode" width="190" />
      <el-table-column label="企业名称" prop="tenantName" min-width="180" show-overflow-tooltip />
      <el-table-column label="海关编码" prop="enterpCd" width="120" />
      <el-table-column label="业务库 / 镜像库" min-width="200">
        <template #default="{ row }">
          <div>业务：{{ row.bizDbName }}</div>
          <div>镜像：{{ row.mirrorDbName }}</div>
        </template>
      </el-table-column>
      <el-table-column label="账号配额" prop="maxUsers" width="90" align="center">
        <template #default="{ row }">{{ row.maxUsers > 0 ? row.maxUsers : '不限' }}</template>
      </el-table-column>
      <el-table-column label="到期时间" prop="expireTime" width="165">
        <template #default="{ row }">{{ row.expireTime || '永久有效' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === '0' ? 'success' : 'danger'">{{ row.status === '0' ? '正常' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="160" align="center">
        <template #default="{ row }">
          <el-button link type="primary" @click="handleEdit(row)">编辑</el-button>
          <el-button link :type="row.status === '0' ? 'danger' : 'success'" @click="handleToggleStatus(row)">
            {{ row.status === '0' ? '停用' : '启用' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 一键开通 / 编辑弹窗 -->
    <el-dialog :title="isEdit ? '编辑企业租户' : '一键开通新企业（自动建双库 + 海关镜像账号）'" v-model="open" width="560px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="135px">
        <el-form-item label="租户简码" prop="tenantCode">
          <el-input v-model="form.tenantCode" :disabled="isEdit" placeholder="3~16位小写字母数字，如 hntf" />
        </el-form-item>
        <el-form-item label="统一社会信用代码" prop="creditCode">
          <el-input v-model="form.creditCode" placeholder="18位统一社会信用代码" />
        </el-form-item>
        <el-form-item label="企业名称" prop="tenantName">
          <el-input v-model="form.tenantName" placeholder="请输入企业全称" />
        </el-form-item>
        <el-form-item label="海关企业编码" prop="enterpCd">
          <el-input v-model="form.enterpCd" placeholder="10位海关编码" />
        </el-form-item>
        <el-form-item label="最大账号配额" prop="maxUsers">
          <el-input-number v-model="form.maxUsers" :min="0" :max="10000" />
          <span style="margin-left: 8px; color: #909399; font-size: 12px">0 表示不限制</span>
        </el-form-item>
        <el-form-item label="服务到期时间" prop="expireTime">
          <el-date-picker v-model="form.expireTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" placeholder="留空为永久有效" style="width: 100%" />
        </el-form-item>
        <el-form-item v-if="!isEdit" label="初始管理员密码" prop="initAdminPassword">
          <el-input v-model="form.initAdminPassword" placeholder="留空自动生成12位随机强密码" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="open = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>

    <!-- 开通成功凭证展示弹窗（仅展示一次） -->
    <el-dialog title="企业开通成功 — 请妥善保存初始凭证" v-model="credOpen" width="560px">
      <el-alert type="warning" :closable="false" title="以下密码仅本次明文展示，请立即复制保存并交付企业！" style="margin-bottom: 12px" />
      <el-descriptions :column="1" border>
        <el-descriptions-item label="专属登录地址">{{ credInfo.loginPath }}</el-descriptions-item>
        <el-descriptions-item label="企业管理员账号">{{ credInfo.initAdminUser }}</el-descriptions-item>
        <el-descriptions-item label="企业管理员初始密码">{{ credInfo.initAdminPassword }}</el-descriptions-item>
        <el-descriptions-item label="海关镜像库名">{{ credInfo.mirrorDbName }}</el-descriptions-item>
        <el-descriptions-item label="镜像库最小权限账号">{{ credInfo.mirrorDbUser }}</el-descriptions-item>
        <el-descriptions-item label="镜像库账号密码">{{ credInfo.mirrorDbPassword }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button type="primary" @click="credOpen = false">我已保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="PlatformTenant">
import { listTenants, createTenant, updateTenant } from '@/api/platform/tenant'
import { ElMessage, ElMessageBox } from 'element-plus'

const loading = ref(false)
const submitting = ref(false)
const tenantList = ref([])
const open = ref(false)
const isEdit = ref(false)
const credOpen = ref(false)
const credInfo = ref({})
const formRef = ref(null)

const queryParams = ref({ tenantCode: '', tenantName: '', status: '' })
const form = ref({})

const rules = {
  tenantCode: [{ required: true, message: '请输入租户简码', trigger: 'blur' }],
  creditCode: [{ required: true, message: '请输入统一社会信用代码', trigger: 'blur' }],
  tenantName: [{ required: true, message: '请输入企业名称', trigger: 'blur' }]
}

function getList() {
  loading.value = true
  listTenants(queryParams.value).then(res => {
    tenantList.value = res.data || []
  }).finally(() => { loading.value = false })
}

function handleAdd() {
  isEdit.value = false
  form.value = { tenantCode: '', creditCode: '', tenantName: '', enterpCd: '', maxUsers: 0, expireTime: null, initAdminPassword: '', remark: '' }
  open.value = true
}

function handleEdit(row) {
  isEdit.value = true
  form.value = { ...row }
  open.value = true
}

function submitForm() {
  formRef.value.validate(valid => {
    if (!valid) return
    submitting.value = true
    const req = isEdit.value ? updateTenant(form.value) : createTenant(form.value)
    req.then(res => {
      open.value = false
      getList()
      if (!isEdit.value && res.data) {
        credInfo.value = res.data
        credOpen.value = true
      } else {
        ElMessage.success('操作成功')
      }
    }).finally(() => { submitting.value = false })
  })
}

function handleToggleStatus(row) {
  const nextStatus = row.status === '0' ? '1' : '0'
  const label = nextStatus === '1' ? '停用（将立即踢出该企业所有在线用户）' : '启用'
  ElMessageBox.confirm(`确认${label}企业【${row.tenantName}】？`, '提示', { type: 'warning' }).then(() => {
    updateTenant({ ...row, status: nextStatus }).then(() => {
      ElMessage.success('状态已更新')
      getList()
    })
  })
}

getList()
</script>
