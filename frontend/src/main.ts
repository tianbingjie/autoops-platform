import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { ElAlert, ElAside, ElButton, ElCheckbox, ElCol, ElContainer, ElDatePicker, ElDescriptions,
  ElDescriptionsItem, ElDialog, ElDrawer, ElEmpty, ElForm, ElFormItem, ElInput, ElInputNumber,
  ElLoading, ElMain, ElMenu, ElMenuItem, ElOption, ElPagination, ElRadioButton, ElRadioGroup, ElRow, ElSelect, ElStep, ElSteps,
  ElSwitch, ElTabPane, ElTable, ElTableColumn, ElTabs, ElTag, ElTimePicker, ElTimeline,
  ElTimelineItem } from 'element-plus'
import 'element-plus/dist/index.css'
import './styles.css'
import App from './App.vue'
import router from './router'

const app=createApp(App).use(createPinia()).use(router).use(ElLoading)
for(const component of [ElAlert,ElAside,ElButton,ElCheckbox,ElCol,ElContainer,ElDatePicker,ElDescriptions,
  ElDescriptionsItem,ElDialog,ElDrawer,ElEmpty,ElForm,ElFormItem,ElInput,ElInputNumber,ElMain,ElMenu,
  ElMenuItem,ElOption,ElPagination,ElRadioButton,ElRadioGroup,ElRow,ElSelect,ElStep,ElSteps,ElSwitch,ElTabPane,ElTable,ElTableColumn,
  ElTabs,ElTag,ElTimePicker,ElTimeline,ElTimelineItem])
  app.component(component.name!,component)
app.mount('#app')
