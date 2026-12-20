import http from './http'

export { showError } from './http'

export const authApi = {
  login: (data) => http.post('/auth/login', data),
  register: (data) => http.post('/auth/register', data),
  me: () => http.get('/auth/me'),
  updateProfile: (data) => http.patch('/auth/profile', data)
}

export const resumeApi = {
  list: () => http.get('/resumes'),
  detail: (id) => http.get(`/resumes/${id}`),
  createText: (data) => http.post('/resumes/text', data),
  upload: (formData) => http.post('/resumes/upload', formData, { headers: { 'Content-Type': 'multipart/form-data' }, timeout: 120000 }),
  newVersion: (id, data) => http.post(`/resumes/${id}/versions`, data),
  setDefault: (id) => http.patch(`/resumes/${id}/default`),
  remove: (id) => http.delete(`/resumes/${id}`)
}

export const jobApi = {
  list: (params) => http.get('/jobs', { params }),
  detail: (id) => http.get(`/jobs/${id}`),
  create: (data) => http.post('/jobs', data, { timeout: 120000 }),
  update: (id, data) => http.put(`/jobs/${id}`, data),
  remove: (id) => http.delete(`/jobs/${id}`),
  reparse: (id) => http.post(`/jobs/${id}/parse`),
  saveRequirements: (id, requirements) => http.put(`/jobs/${id}/requirements`, { requirements }),
  analyze: (id, resumeId) => http.post(`/jobs/${id}/analyze`, { resumeId }),
  questions: (id) => http.get(`/jobs/${id}/questions`),
  generateQuestions: (id) => http.post(`/jobs/${id}/questions/generate`, {}, { timeout: 120000 })
}

export const analysisApi = {
  get: (id) => http.get(`/analyses/${id}`)
}

export const applicationApi = {
  kanban: () => http.get('/applications'),
  detail: (id) => http.get(`/applications/${id}`),
  changeStage: (id, data) => http.patch(`/applications/${id}/stage`, data),
  update: (id, data) => http.patch(`/applications/${id}`, data),
  addInterview: (id, data) => http.post(`/applications/${id}/interviews`, data)
}

export const interviewApi = {
  list: () => http.get('/interviews'),
  update: (id, data) => http.put(`/interviews/${id}`, data),
  remove: (id) => http.delete(`/interviews/${id}`)
}

export const questionApi = {
  updateMastery: (id, masteryStatus) => http.patch(`/questions/${id}`, { masteryStatus }),
  remove: (id) => http.delete(`/questions/${id}`)
}

export const dashboardApi = {
  workbench: () => http.get('/dashboard/workbench'),
  insights: () => http.get('/dashboard/insights')
}

export const adminApi = {
  skills: (q) => http.get('/admin/skills', { params: { q } }),
  addSkill: (data) => http.post('/admin/skills', data),
  updateSkill: (id, data) => http.put(`/admin/skills/${id}`, data),
  deleteSkill: (id) => http.delete(`/admin/skills/${id}`),
  aiLogs: (limit = 100) => http.get('/admin/ai-logs', { params: { limit } })
}
