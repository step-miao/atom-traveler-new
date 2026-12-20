import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import { installCsrf } from './utils/http'
import './style.css'

installCsrf()

createApp(App).use(router).mount('#app')
