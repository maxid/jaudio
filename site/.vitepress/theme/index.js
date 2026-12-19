import DefaultTheme from 'vitepress/theme'
import PerformanceSummary from './components/PerformanceSummary.vue'
import StressReport from './components/StressReport.vue'
import ConcurrencyReport from './components/ConcurrencyReport.vue'
import SystemLoadReport from './components/SystemLoadReport.vue'
import EncodeStressReport from './components/EncodeStressReport.vue'
import EncodeConcurrencyReport from './components/EncodeConcurrencyReport.vue'
import './custom.css'

export default {
  extends: DefaultTheme,
  enhanceApp({ app }) {
    app.component('PerformanceSummary', PerformanceSummary)
    app.component('StressReport', StressReport)
    app.component('ConcurrencyReport', ConcurrencyReport)
    app.component('SystemLoadReport', SystemLoadReport)
    app.component('EncodeStressReport', EncodeStressReport)
    app.component('EncodeConcurrencyReport', EncodeConcurrencyReport)
  }
}
