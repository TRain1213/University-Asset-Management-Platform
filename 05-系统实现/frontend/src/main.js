import { createApp } from 'vue'

import OptionSelect from './components/OptionSelect.vue'
import AppPagination from './components/AppPagination.vue'
import App from './App.vue'
import router from './router'
import './styles/theme.css'

createApp(App)
  .component('OptionSelect', OptionSelect)
  .component('AppPagination', AppPagination)
  .use(router)
  .mount('#app')