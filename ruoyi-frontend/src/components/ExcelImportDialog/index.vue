<template>
  <el-dialog :title="title" v-model="visible" :width="width" append-to-body @close="handleClose">
    <el-alert v-if="uploadError" type="error" :closable="false" show-icon class="import-error-alert">
      <template #title><span class="import-error-text">{{ uploadError }}</span></template>
    </el-alert>
    <el-upload ref="uploadRef" :limit="1" accept=".xlsx, .xls" :headers="headers" :action="uploadUrl" :disabled="isUploading" :on-progress="handleProgress" :on-change="handleFileChange" :on-remove="handleFileRemove" :on-success="handleSuccess" :on-error="handleError" :auto-upload="false" drag>
      <el-icon class="el-icon--upload"><upload-filled /></el-icon>
      <div class="el-upload__text">将文件拖到此处，或<em>点击上传</em></div>
      <template #tip>
        <div class="el-upload__tip text-center">
          <div v-if="showUpdateSupport" class="el-upload__tip">
            <el-checkbox v-model="updateSupport"> {{ updateSupportLabel }} </el-checkbox>
          </div>
          <span>仅允许导入xls、xlsx格式文件。</span>
          <el-link v-if="templateUrl" type="primary" underline="never" style="font-size: 12px; vertical-align: baseline" @click="handleDownloadTemplate">下载模板</el-link>
        </div>
      </template>
    </el-upload>
    <template #footer>
      <div class="dialog-footer">
        <el-button type="primary" @click="handleSubmit">确 定</el-button>
        <el-button @click="visible = false">取 消</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup>
import { getToken } from '@/utils/auth'

const { proxy } = getCurrentInstance()

const props = defineProps({
  // 对话框标题
  title: {
    type: String,
    default: '数据导入'
  },
  // 对话框宽度
  width: {
    type: String,
    default: '400px'
  },
  // 上传接口地址（必传）
  action: {
    type: String,
    required: true
  },
  // 模板下载接口地址，不传则不显示下载模板链接
  templateAction: {
    type: String,
    default: ''
  },
  // 模板文件名前缀
  templateFileName: {
    type: String,
    default: 'template'
  },
  // 覆盖更新勾选框的说明文字
  updateSupportLabel: {
    type: String,
    default: '是否更新已经存在的数据'
  },
  // 是否显示「覆盖更新」勾选框（单据导入整批原子、无覆盖语义时隐藏）
  showUpdateSupport: {
    type: Boolean,
    default: true
  }
})

const emit = defineEmits(['success'])

const uploadRef = ref(null)
const visible = ref(false)
const selectedFile = ref(null)
const isUploading = ref(false)
const updateSupport = ref(false)
const uploadError = ref('')
const headers = { Authorization: 'Bearer ' + getToken() }

const uploadUrl = computed(() => {
  return import.meta.env.VITE_APP_BASE_API + props.action + '?updateSupport=' + (updateSupport.value ? 1 : 0)
})

const templateUrl = computed(() => !!props.templateAction)

// 打开对话框（供父组件通过 ref 调用）
function open() {
  updateSupport.value = false
  isUploading.value = false
  uploadError.value = ''
  visible.value = true
  nextTick(() => {
    selectedFile.value = null
    uploadRef.value?.clearFiles()
  })
}

// 关闭时清理
function handleClose() {
  isUploading.value = false
  uploadError.value = ''
  selectedFile.value = null
  uploadRef.value?.clearFiles()
}

// 下载模板（templateFileName 已含扩展名时原样使用，支持"单证名称+动作+版本号"中文命名；否则沿用旧版时间戳命名）
function handleDownloadTemplate() {
  const name = props.templateFileName
  const file = /\.(xlsx|xls)$/i.test(name) ? name : `${name}_${new Date().getTime()}.xlsx`
  proxy.download(props.templateAction, {}, file)
}

// 上传进度
function handleProgress() {
  isUploading.value = true
}

/** 文件选择处理 */
const handleFileChange = (file, fileList) => {
  selectedFile.value = file
  uploadError.value = ''
}

/** 文件删除处理 */
const handleFileRemove = (file, fileList) => {
  selectedFile.value = null
}

// 上传返回：成功走结果弹窗并关闭；校验失败内联展示错误清单，保留已选文件便于修正后重传
function handleSuccess(response) {
  isUploading.value = false
  if (response.code === 200) {
    visible.value = false
    selectedFile.value = null
    uploadRef.value?.clearFiles()
    proxy.$alert("<div style='overflow:auto;overflow-x:hidden;max-height:70vh;padding:10px 20px 0;'>" + response.msg + '</div>', '导入结果', { dangerouslyUseHTMLString: true })
    emit('success')
  } else {
    uploadError.value = String(response.msg || '导入失败，请检查文件内容后重试').replace(/<br\s*\/?>/gi, '\n')
  }
}

// 网络/HTTP 层失败（含 401/500 非业务响应）
function handleError() {
  isUploading.value = false
  uploadError.value = '上传失败，请检查登录状态或网络后重试。'
}

// 提交上传
function handleSubmit() {
  const file = selectedFile.value
  if (!file || file.length === 0 || !file.name.toLowerCase().endsWith('.xls') && !file.name.toLowerCase().endsWith('.xlsx')) {
    proxy.$modal.msgError("请选择后缀为 “xls”或“xlsx”的文件。")
    return
  }
  uploadRef.value.submit()
}

defineExpose({ open })
</script>

<style scoped>
.import-error-alert {
  margin-bottom: 8px;
  height: auto;
}
.import-error-text {
  white-space: pre-line;
  word-break: break-all;
  display: inline-block;
  max-height: 40vh;
  overflow-y: auto;
}
</style>
