import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { api } from '../api'
import type { User } from '../types'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(sessionStorage.getItem('autoops_token') || '')
  const user = ref<User | null>(JSON.parse(sessionStorage.getItem('autoops_user') || 'null'))
  const authenticated = computed(() => Boolean(token.value))
  async function login(username:string, password:string) {
    const { data } = await api.post('/auth/login', { username, password })
    token.value = data.accessToken; user.value = data.user
    sessionStorage.setItem('autoops_token', token.value); sessionStorage.setItem('autoops_user', JSON.stringify(user.value))
  }
  function logout() { token.value=''; user.value=null; sessionStorage.clear() }
  return { token, user, authenticated, login, logout }
})
