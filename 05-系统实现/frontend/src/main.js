import { createApp } from 'vue'

import AppPagination from './components/AppPagination.vue'
import App from './App.vue'
import router from './router'
import './styles/theme.css'

createApp(App).component('AppPagination', AppPagination).use(router).mount('#app')