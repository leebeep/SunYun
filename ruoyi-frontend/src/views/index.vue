<template>
  <!-- 首页按身份分流：平台管理员看全平台运营看板，企业账号看本企业业务工作台 -->
  <PlatformHome v-if="isPlatform" />
  <TenantHome v-else />
</template>

<script setup name="Index">
import PlatformHome from './index/PlatformHome.vue'
import TenantHome from './index/TenantHome.vue'
import useUserStore from '@/store/modules/user'

const userStore = useUserStore()
// 平台管理员登录后 getInfo 返回 roles=['platform_admin']
const isPlatform = computed(() => userStore.roles.includes('platform_admin'))
</script>
