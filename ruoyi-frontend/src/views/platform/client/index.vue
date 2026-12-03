<template>
  <div class="app-container">
    <el-form :inline="true">
      <el-form-item label="租户简码">
        <el-input v-model="tenantCode" placeholder="如 hntf" clearable style="width: 180px" @keyup.enter="getList" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="getList">查询</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="clientList" border>
      <el-table-column label="租户简码" prop="tenantCode" width="110" />
      <el-table-column label="海关镜像库" prop="mirrorDbName" width="170" />
      <el-table-column label="镜像库账号" prop="mirrorDbUser" width="140" />
      <el-table-column label="SSH隧道账号" prop="tunnelUser" width="140" />
      <el-table-column label="隧道网关" min-width="160">
        <template #default="{ row }">{{ row.tunnelHost ? `${row.tunnelHost}:${row.tunnelPort}` : '未配置' }}</template>
      </el-table-column>
      <el-table-column label="隧道状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.tunnelStatus === '1' ? 'success' : row.tunnelStatus === '2' ? 'danger' : 'info'">
            {{ row.tunnelStatus === '1' ? '已启用' : row.tunnelStatus === '2' ? '已吊销' : '未签发' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="最近客户端回执心跳" prop="lastHeartbeatTime" width="170">
        <template #default="{ row }">{{ row.lastHeartbeatTime || '暂无回执' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="210" align="center">
        <template #default="{ row }">
          <el-button link type="primary" @click="handleEdit(row)">配置隧道</el-button>
          <el-button link type="warning" @click="handleResetPwd(row)">重置镜像密码</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog title="配置海关客户端隧道信息" v-model="open" width="520px">
      <el-form :model="form" label-width="110px">
        <el-form-item label="租户简码"><el-input v-model="form.tenantCode" disabled /></el-form-item>
        <el-form-item label="隧道网关地址"><el-input v-model="form.tunnelHost" placeholder="如 saas.sunyunerp.com" /></el-form-item>
        <el-form-item label="SSH端口"><el-input-number v-model="form.tunnelPort" :min="1" :max="65535" /></el-form-item>
        <el-form-item label="公钥指纹"><el-input v-model="form.sshKeyFingerprint" placeholder="SHA256:..." /></el-form-item>
        <el-form-item label="隧道状态">
          <el-select v-model="form.tunnelStatus" style="width: 100%">
            <el-option label="未签发" value="0" />
            <el-option label="已启用" value="1" />
            <el-option label="已吊销" value="2" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="open = false">取消</el-button>
        <el-button type="primary" @click="submitEdit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="PlatformClient">
import { listClients, updateClient, resetMirrorPassword } from '@/api/platform/tenant'
import { ElMessage, ElMessageBox } from 'element-plus'

const loading = ref(false)
const tenantCode = ref('')
const clientList = ref([])
const open = ref(false)
const form = ref({})

function getList() {
  loading.value = true
  listClients({ tenantCode: tenantCode.value }).then(res => {
    clientList.value = res.data || []
  }).finally(() => { loading.value = false })
}

function handleEdit(row) {
  form.value = { ...row }
  open.value = true
}

function submitEdit() {
  updateClient(form.value).then(() => {
    ElMessage.success('已保存')
    open.value = false
    getList()
  })
}

function handleResetPwd(row) {
  ElMessageBox.confirm(`确认重置【${row.tenantCode}】镜像库账号 ${row.mirrorDbUser} 的密码？重置后需同步更新企业本地海关客户端配置。`, '安全警告', { type: 'warning' }).then(() => {
    resetMirrorPassword(row.tenantId).then(res => {
      const d = res.data
      ElMessageBox.alert(`镜像库：${d.mirrorDbName}\n账号：${d.mirrorDbUser}\n新密码：${d.mirrorDbPassword}`, '新密码已生效（请立即复制保存）')
    })
  })
}

getList()
</script>
