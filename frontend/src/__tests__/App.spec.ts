import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'

import App from '../App.vue'
import router from '../router'

describe('App', () => {
  it('renders the login page for unauthenticated users', async () => {
    const pinia = createPinia()
    setActivePinia(pinia)
    await router.push('/login')
    await router.isReady()

    const wrapper = mount(App, {
      global: {
        plugins: [pinia, router, ElementPlus],
      },
    })

    expect(wrapper.text()).toContain('校园共享电动车运维调度管理系统')
    expect(wrapper.text()).toContain('登录')
  })
})
