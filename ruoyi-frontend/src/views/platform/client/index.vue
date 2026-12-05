<template>
  <div class="app-container">
    <el-form :inline="true">
      <el-form-item label="租户简码">
        <el-input v-model="tenantCode" placeholder="如 hntf" clearable style="width: 180px" @keyup.enter="getList" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="getList">查询</el-button>
      </el-form-item>
      <el-form-item>
        <el-button icon="Setting" @click="openGateway">平台默认网关</el-button>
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
      <el-table-column label="公钥指纹" min-width="180">
        <template #default="{ row }">
          <span v-if="row.sshKeyFingerprint" class="fp">{{ row.sshKeyFingerprint }}</span>
          <span v-else class="fp-none">未签发</span>
        </template>
      </el-table-column>
      <el-table-column label="最近客户端回执心跳" prop="lastHeartbeatTime" width="170">
        <template #default="{ row }">{{ row.lastHeartbeatTime || '暂无回执' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="280" align="center">
        <template #default="{ row }">
          <el-button link type="primary" @click="handleEdit(row)">配置隧道</el-button>
          <el-button link type="success" @click="handlePkg(row)">生成安装包</el-button>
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
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="建议登记装机情况，如：装2台，申报室01主机、财务室02备机" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="open = false">取消</el-button>
        <el-button type="primary" @click="submitEdit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 生成隧道安装包：参数确认 -->
    <el-dialog title="生成隧道安装包" v-model="pkgOpen" width="520px">
      <el-alert type="info" :closable="false" class="pkg-tip"
        title="每次生成新的 SSH 密钥对并打包客户端脚本（zip 含私钥，一次性交付）。生成后先在网关机用公钥建账号，再把包发给企业安装。" />
      <el-form :model="pkgForm" label-width="120px" style="margin-top: 12px">
        <el-form-item label="租户简码"><el-input v-model="pkgForm.tenantCode" disabled /></el-form-item>
        <el-form-item label="隧道网关地址">
          <el-input v-model="pkgForm.server" placeholder="如 saas.sunyunerp.com" />
        </el-form-item>
        <el-form-item label="网关 SSH 端口"><el-input-number v-model="pkgForm.sport" :min="1" :max="65535" /></el-form-item>
        <el-form-item label="网关 MySQL 端口"><el-input-number v-model="pkgForm.rport" :min="1" :max="65535" /></el-form-item>
        <el-form-item label="企业本地端口"><el-input-number v-model="pkgForm.lport" :min="1" :max="65535" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pkgOpen = false">取消</el-button>
        <el-button type="primary" :loading="pkgLoading" @click="submitPkg">生成并下载</el-button>
      </template>
    </el-dialog>

    <!-- 生成结果：公钥/指纹 + 下载 -->
    <el-dialog title="隧道安装包已生成" v-model="pkgResultOpen" width="640px">
      <el-alert type="warning" :closable="false" title="先建服务端账号，再交付 zip（顺序不能反）；zip 内含私钥，请勿再解包留档。"
        description="① 把下方公钥内容存为 .pub 文件传到网关机，执行提示中的 add-tunnel-user.sh 命令；② 把 zip 交给企业照包内 README.txt 安装。" />
      <el-descriptions :column="1" size="small" border style="margin-top: 12px">
        <el-descriptions-item label="安装包文件">{{ pkgResult.fileName }}</el-descriptions-item>
        <el-descriptions-item label="公钥指纹">
          <span class="fp">{{ pkgResult.fingerprint }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="下一步命令"><code class="pkg-hint">{{ pkgResult.hint }}</code></el-descriptions-item>
        <el-descriptions-item label="公钥内容">
          <div class="pub-wrap">
            <code class="pub-text">{{ pkgResult.publicKey }}</code>
          </div>
        </el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="copyPubKey">复制公钥</el-button>
        <el-button type="primary" @click="downloadZip">下载 zip 安装包</el-button>
      </template>
    </el-dialog>

    <!-- 平台默认隧道网关：配一次全平台生效 -->
    <el-dialog title="平台默认隧道网关" v-model="gwOpen" width="480px">
      <el-alert type="info" :closable="false" title="配置一次、全平台生效：各租户生成隧道安装包时的默认网关地址（租户台账里单独填写的值优先）。" />
      <el-form label-width="90px" style="margin-top: 12px">
        <el-form-item label="网关地址">
          <el-input v-model="gwServer" placeholder="域名或IP，可带端口，如 saas.sunyunerp.com" clearable />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="gwOpen = false">取消</el-button>
        <el-button type="primary" :loading="gwLoading" @click="submitGateway">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="PlatformClient">
import { listClients, updateClient, resetMirrorPassword, makeTunnelPackage, getTunnelDefault, saveTunnelDefault } from '@/api/platform/tenant'
import { ElMessage, ElMessageBox } from 'element-plus'

const loading = ref(false)
const tenantCode = ref('')
const clientList = ref([])
const open = ref(false)
const form = ref({})

const pkgOpen = ref(false)
const pkgLoading = ref(false)
const pkgResultOpen = ref(false)
const pkgForm = ref({})
const pkgRow = ref({})
const pkgResult = ref({})
// 平台默认网关地址（环境变量 SYYN_TUNNEL_HOST），租户台账没配时用它预填
const tunnelDefault = ref({})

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

// ---------- 隧道安装包 ----------
function handlePkg(row) {
  pkgRow.value = row
  pkgForm.value = {
    tenantCode: row.tenantCode,
    server: row.tunnelHost || tunnelDefault.value.server || '',
    sport: row.tunnelPort || 22,
    rport: 3307,
    lport: 3307
  }
  pkgOpen.value = true
}

function submitPkg() {
  if (!pkgForm.value.server) {
    ElMessage.warning('请填写隧道网关地址')
    return
  }
  pkgLoading.value = true
  makeTunnelPackage(pkgRow.value.tenantId, {
    server: pkgForm.value.server,
    sport: pkgForm.value.sport,
    rport: pkgForm.value.rport,
    lport: pkgForm.value.lport
  }).then(res => {
    pkgResult.value = res.data || {}
    pkgOpen.value = false
    pkgResultOpen.value = true
    getList()
  }).finally(() => { pkgLoading.value = false })
}

function downloadZip() {
  const bin = atob(pkgResult.value.zipBase64 || '')
  const bytes = new Uint8Array(bin.length)
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i)
  const blob = new Blob([bytes], { type: 'application/zip' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = pkgResult.value.fileName || 'tunnel-package.zip'
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  URL.revokeObjectURL(url)
}

async function copyPubKey() {
  try {
    await navigator.clipboard.writeText(pkgResult.value.publicKey || '')
    ElMessage.success('公钥已复制')
  } catch {
    ElMessage.warning('复制失败，请手动选择公钥内容复制')
  }
}

// ---------- 平台默认隧道网关 ----------
const gwOpen = ref(false)
const gwLoading = ref(false)
const gwServer = ref('')

function openGateway() {
  gwServer.value = tunnelDefault.value.server || ''
  gwOpen.value = true
}

function submitGateway() {
  gwLoading.value = true
  saveTunnelDefault({ server: gwServer.value }).then(() => {
    tunnelDefault.value = { server: (gwServer.value || '').trim() }
    ElMessage.success('已保存，各租户生成隧道包时自动带出')
    gwOpen.value = false
  }).finally(() => { gwLoading.value = false })
}

getList()
getTunnelDefault().then(res => { tunnelDefault.value = res.data || {} })
</script>

<style scoped>
.fp {
  font-family: monospace;
  font-size: 12px;
  word-break: break-all;
}
.fp-none {
  color: var(--el-text-color-placeholder);
}
.pkg-tip :deep(.el-alert__title) { white-space: normal; line-height: 1.6; }
.pkg-hint {
  font-size: 12px;
  word-break: break-all;
  white-space: normal;
}
.pub-wrap {
  max-height: 96px;
  overflow-y: auto;
  background: var(--el-fill-color-light);
  border-radius: 4px;
  padding: 6px 8px;
}
.pub-text {
  font-size: 12px;
  word-break: break-all;
  white-space: normal;
}
</style>
