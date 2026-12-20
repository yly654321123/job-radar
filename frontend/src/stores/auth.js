import { defineStore } from 'pinia'
import http from '../api/http'

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem('jr_token') || '',
    user: JSON.parse(localStorage.getItem('jr_user') || 'null')
  }),
  getters: {
    isLoggedIn: (s) => !!s.token,
    isAdmin: (s) => s.user?.role === 'ADMIN',
    displayName: (s) => s.user?.nickname || s.user?.username || '同学'
  },
  actions: {
    setAuth(payload) {
      this.token = payload.token
      this.user = payload.user
      localStorage.setItem('jr_token', payload.token)
      localStorage.setItem('jr_user', JSON.stringify(payload.user))
    },
    setUser(user) {
      this.user = user
      localStorage.setItem('jr_user', JSON.stringify(user))
    },
    async refreshMe() {
      if (!this.token) return null
      try {
        const res = await http.get('/auth/me')
        this.setUser(res)
        return res
      } catch (e) {
        this.logout()
        return null
      }
    },
    logout() {
      this.token = ''
      this.user = null
      localStorage.removeItem('jr_token')
      localStorage.removeItem('jr_user')
    }
  }
})
