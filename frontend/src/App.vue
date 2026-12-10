<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import {
  ArrowDownToLine, ArrowRight, CalendarDays, Check, ChevronRight, CircleAlert, ClipboardList,
  LayoutGrid, Package, PackagePlus, RefreshCw, Search, Sparkles, Store, TriangleAlert, X,
} from '@lucide/vue'
import { ApiError, errorMessage, post, request, shortDate, type Order, type OrderSummary, type Sku, type Suggestion, type WarehouseStatus } from './api'
import AssistantPanel from './components/AssistantPanel.vue'
import EvidencePanel from './components/EvidencePanel.vue'
import SkuIcon from './components/SkuIcon.vue'

interface StockRow { sku: Sku; suggestion: Suggestion | null }
type RiskFilter = 'all' | 'risk' | 'replenish'

const view = ref<'stock' | 'orders'>('stock')
const stockRows = ref<StockRow[]>([])
const activeSku = ref<number | null>(null)
const days = ref(2)
const search = ref('')
const riskFilter = ref<RiskFilter>('all')
const stockLoading = ref(true)
const stockError = ref('')
const connected = ref(false)
const agentEnabled = ref(false)
const detailTab = ref<'evidence' | 'assistant'>('evidence')
const detailPanel = ref<HTMLElement | null>(null)
let stockRequest: AbortController | undefined

const orders = ref<OrderSummary[]>([])
const orderListLoading = ref(false)
const orderListError = ref('')

const orderDialog = ref<HTMLDialogElement | null>(null)
const draft = ref<Order | null>(null)
const pendingOrder = ref(false)
const orderError = ref('')
const replacement = ref<Suggestion | null>(null)
const quantity = ref<number | null>(null)
const confirmedBy = ref('')
const notice = ref('')
let noticeTimer: ReturnType<typeof setTimeout> | undefined
let dialogVersion = 0
const warehouse = ref<WarehouseStatus['status'] | 'UNAVAILABLE'>('PENDING')
const warehouseLabels: Record<typeof warehouse.value, string> = {
  NOT_REQUESTED: '这张单据未发起仓库派发',
  PENDING: '等待仓库处理',
  READY: '仓库待办已生成',
  UNAVAILABLE: '仓库状态暂不可用',
}
let warehouseTimer: ReturnType<typeof setTimeout> | undefined

const activeRow = computed(() => stockRows.value.find(row => row.sku.id === activeSku.value))
const activeSuggestion = computed(() => activeRow.value?.suggestion)
const currentDate = computed(() => stockRows.value.find(row => row.suggestion)?.suggestion?.asOf)
const riskCount = computed(() => stockRows.value.filter(row => row.suggestion?.firstStockoutDate).length)
const replenishCount = computed(() => stockRows.value.filter(row => (row.suggestion?.suggestedQuantity ?? 0) > 0).length)
const filteredRows = computed(() => {
  const term = search.value.trim().toLowerCase()
  return stockRows.value.filter(row => {
    if (term && !row.sku.name.toLowerCase().includes(term) && !row.sku.code.toLowerCase().includes(term)) return false
    if (riskFilter.value === 'risk') return Boolean(row.suggestion?.firstStockoutDate)
    if (riskFilter.value === 'replenish') return (row.suggestion?.suggestedQuantity ?? 0) > 0
    return true
  })
})
const tabs: { id: RiskFilter; title: string }[] = [
  { id: 'all', title: '全部商品' },
  { id: 'risk', title: '缺货风险' },
  { id: 'replenish', title: '建议补货' },
]

onMounted(() => { void loadStock() })

async function loadStock() {
  stockRequest?.abort()
  const controller = new AbortController()
  stockRequest = controller
  const currentDays = days.value
  stockLoading.value = true
  stockError.value = ''
  try {
    const options = { signal: controller.signal }
    const [skus, agent] = await Promise.all([
      request<Sku[]>('/skus', options),
      request<{ enabled: boolean }>('/assistant/status', options).catch(() => ({ enabled: false })),
    ])
    const rows = await Promise.all(skus.map(async sku => {
      try {
        const suggestion = await request<Suggestion>('/skus/' + sku.id + '/replenishment-suggestion?days=' + currentDays, options)
        return { sku, suggestion }
      } catch (error) {
        if (controller.signal.aborted) throw error
        return { sku, suggestion: null }
      }
    }))
    if (controller.signal.aborted) return
    stockRows.value = rows
    connected.value = true
    agentEnabled.value = agent.enabled
    if (!rows.some(row => row.sku.id === activeSku.value)) activeSku.value = rows[0]?.sku.id ?? null
  } catch (error) {
    if (controller.signal.aborted) return
    stockError.value = errorMessage(error)
    connected.value = false
  } finally {
    if (!controller.signal.aborted) stockLoading.value = false
  }
}

async function loadOrders() {
  orderListLoading.value = true
  orderListError.value = ''
  try {
    orders.value = await request<OrderSummary[]>('/replenishments')
  } catch (error) {
    orderListError.value = errorMessage(error)
  } finally {
    orderListLoading.value = false
  }
}

function showStock(tab: 'evidence' | 'assistant' = 'evidence') {
  view.value = 'stock'
  detailTab.value = tab
  if (tab === 'assistant') scrollToDetails()
}

function showOrders() {
  view.value = 'orders'
  void loadOrders()
}

function scrollToDetails() {
  if (window.matchMedia('(max-width: 1070px)').matches) {
    void nextTick(() => detailPanel.value?.scrollIntoView({ behavior: 'smooth', block: 'start' }))
  }
}

function selectSku(id: number) {
  activeSku.value = id
  detailTab.value = 'evidence'
  scrollToDetails()
}

function showNotice(message: string) {
  notice.value = message
  clearTimeout(noticeTimer)
  noticeTimer = setTimeout(() => { notice.value = '' }, 4000)
}

function openOrder(load: () => Promise<Order>) {
  dialogVersion++
  clearTimeout(warehouseTimer)
  warehouse.value = 'PENDING'
  draft.value = null
  orderError.value = ''
  replacement.value = null
  confirmedBy.value = ''
  quantity.value = null
  orderDialog.value?.showModal()
  void fetchOrder(load)
}

async function fetchOrder(load: () => Promise<Order>) {
  const version = dialogVersion
  pendingOrder.value = true
  try {
    const result = await load()
    if (version !== dialogVersion) return
    draft.value = result
    quantity.value = draft.value.confirmedQuantity ?? Math.max(1, draft.value.suggestion.suggestedQuantity ?? 1)
    confirmedBy.value = draft.value.confirmedBy ?? confirmedBy.value
    if (result.status === 'CONFIRMED') void checkWarehouse(result.id, version)
  } catch (error) {
    if (version === dialogVersion) orderError.value = errorMessage(error)
  } finally {
    if (version === dialogVersion) pendingOrder.value = false
  }
}

function createDraft() {
  const suggestion = activeSuggestion.value
  if (!suggestion || stockLoading.value || stockError.value) return
  openOrder(() => post<Order>('/replenishments/drafts', { skuId: suggestion.sku.id, days: suggestion.horizonDays }))
}

function openSavedOrder(id: string) {
  openOrder(() => request<Order>('/replenishments/' + id))
}

async function confirmDraft() {
  if (!draft.value || pendingOrder.value || replacement.value || !Number.isSafeInteger(quantity.value) || Number(quantity.value) < 1 || !confirmedBy.value.trim()) return
  const version = dialogVersion
  pendingOrder.value = true
  orderError.value = ''
  try {
    const result = await post<Order>('/replenishments/' + draft.value.id + '/confirm', { quantity: quantity.value, confirmedBy: confirmedBy.value.trim() })
    if (version !== dialogVersion) return
    draft.value = result
    void checkWarehouse(result.id, version)
    showNotice('补货单已确认')
    if (view.value === 'orders') void loadOrders()
  } catch (error) {
    if (version !== dialogVersion) return
    orderError.value = errorMessage(error)
    if (error instanceof ApiError && error.currentSuggestion) replacement.value = error.currentSuggestion
  } finally {
    if (version === dialogVersion) pendingOrder.value = false
  }
}

function replaceDraft() {
  const latest = replacement.value
  if (!latest || latest.suggestedQuantity === null) return
  replacement.value = null
  orderError.value = ''
  draft.value = null
  void fetchOrder(() => post<Order>('/replenishments/drafts', { skuId: latest.sku.id, days: latest.horizonDays }))
}

function closeOrder() {
  dialogVersion++
  clearTimeout(warehouseTimer)
  orderDialog.value?.close()
  if (view.value === 'orders') void loadOrders()
}

async function checkWarehouse(id: string, version: number, remaining = 12) {
  try {
    const result = await request<WarehouseStatus>('/replenishments/' + id + '/warehouse-task')
    if (version !== dialogVersion) return
    warehouse.value = result.status
  } catch {
    if (version !== dialogVersion) return
    warehouse.value = 'UNAVAILABLE'
  }
  if ((warehouse.value === 'PENDING' || warehouse.value === 'UNAVAILABLE') && remaining > 0) {
    warehouseTimer = setTimeout(() => { void checkWarehouse(id, version, remaining - 1) }, 1500)
  }
}
</script>

<template>
  <div class="app-shell">
    <aside class="sidebar">
      <div class="brand"><span class="brand-mark"><PackagePlus :size="22" /></span><div><strong>门店补货</strong><span>库存运营工作台</span></div></div>

      <div class="side-content">
        <div class="side-label">工作台</div>
        <nav aria-label="工作台导航">
          <button type="button" :class="{ active: view === 'stock' && detailTab === 'evidence' }" @click="showStock()"><LayoutGrid :size="18" /><span>库存总览</span></button>
          <button type="button" :class="{ active: view === 'orders' }" @click="showOrders"><ClipboardList :size="18" /><span>补货单</span></button>
          <button type="button" :class="{ active: view === 'stock' && detailTab === 'assistant' }" @click="showStock('assistant')"><Sparkles :size="18" /><span>补货助手</span></button>
        </nav>
      </div>

      <div class="store-card"><span class="store-mark"><Store :size="17" /></span><div><strong>演示门店</strong><span>单店 · 单仓</span></div></div>
    </aside>

    <div class="main-shell">
      <header class="topbar">
        <span class="breadcrumb">门店运营 <ChevronRight :size="13" /> <strong>{{ view === 'stock' ? '补货工作台' : '补货单' }}</strong></span>
        <span class="connection"><i :class="{ connected }"></i>{{ stockLoading && !connected ? '正在连接' : connected ? '服务已连接' : '服务未连接' }}</span>
      </header>

      <main>
        <template v-if="view === 'stock'">
          <div class="page-heading">
            <div><h1>库存与补货</h1><p>查看商品缺货风险、到货计划和建议补货量。</p></div>
            <div class="heading-actions">
              <label class="horizon-select"><CalendarDays :size="17" /><span>计划周期</span>
                <select v-model.number="days" aria-label="计划周期" @change="loadStock">
                  <option :value="1">1 天</option><option :value="2">2 天</option><option :value="3">3 天</option><option :value="7">7 天</option>
                </select>
              </label>
              <button class="button ghost icon-button" type="button" aria-label="刷新库存" title="刷新库存" :disabled="stockLoading" @click="loadStock"><RefreshCw :size="17" :class="{ spinning: stockLoading }" /></button>
            </div>
          </div>

          <div v-if="stockError" class="error-banner" role="alert"><CircleAlert :size="18" />{{ stockError }}<button type="button" class="text-button" @click="loadStock">重试</button></div>

          <section class="metrics" aria-label="库存概况">
            <div class="metric-card"><div class="metric-top"><span>商品规格</span><span class="metric-icon mint"><Package :size="18" /></span></div><strong>{{ stockLoading && !stockRows.length ? '—' : stockRows.length }}</strong><small>门店在册 SKU</small></div>
            <div class="metric-card"><div class="metric-top"><span>缺货风险</span><span class="metric-icon orange"><TriangleAlert :size="18" /></span></div><strong>{{ stockLoading && !stockRows.length ? '—' : riskCount }}</strong><small>周期内预计库存不足</small></div>
            <div class="metric-card"><div class="metric-top"><span>建议补货</span><span class="metric-icon jade"><ArrowDownToLine :size="18" /></span></div><strong>{{ stockLoading && !stockRows.length ? '—' : replenishCount }}</strong><small>建议补货量大于 0</small></div>
          </section>

          <div class="workspace">
            <section class="panel stock-panel" aria-labelledby="stock-heading">
              <div class="panel-heading"><div><h2 id="stock-heading">商品库存</h2><p>选择商品查看补货依据</p></div><span v-if="currentDate" class="data-date">{{ shortDate(currentDate) }} 数据</span></div>
              <div class="toolbar">
                <div class="filter-tabs" aria-label="筛选商品">
                  <button v-for="tab in tabs" :key="tab.id" type="button" :class="{ current: riskFilter === tab.id }" :aria-pressed="riskFilter === tab.id" @click="riskFilter = tab.id">{{ tab.title }}</button>
                </div>
                <label class="search-field"><Search :size="15" /><input v-model="search" aria-label="搜索商品" placeholder="搜索商品" /></label>
              </div>
              <div class="table-scroll">
                <table>
                  <thead><tr><th>商品 / SKU</th><th>当前可售</th><th>预计到货</th><th>补货建议</th><th>库存状态</th></tr></thead>
                  <tbody>
                    <tr v-for="row in filteredRows" :key="row.sku.id" :class="{ selected: activeSku === row.sku.id }" @click="selectSku(row.sku.id)">
                      <td><button class="item-button" type="button" @click.stop="selectSku(row.sku.id)"><SkuIcon :code="row.sku.code" /><span><strong>{{ row.sku.name }}</strong><small>{{ row.sku.code }}</small></span></button></td>
                      <td>{{ row.sku.availableQuantity ?? '—' }}</td>
                      <td>{{ row.suggestion?.inboundWithinHorizon ?? '—' }}</td>
                      <td><span :class="{ accent: (row.suggestion?.suggestedQuantity ?? 0) > 0 }">{{ row.suggestion?.suggestedQuantity ?? '—' }}</span></td>
                      <td>
                        <span v-if="row.suggestion?.firstStockoutDate" class="status-pill warning"><i></i> 缺货风险</span>
                        <span v-else-if="row.suggestion?.status === 'READY'" class="status-pill good"><i></i> 无缺货风险</span>
                        <span v-else class="status-pill neutral">待核对</span>
                      </td>
                    </tr>
                    <tr v-if="!filteredRows.length"><td colspan="5" class="empty-cell">{{ stockLoading ? '正在加载商品库存…' : '没有符合条件的商品' }}</td></tr>
                  </tbody>
                </table>
              </div>
              <div class="table-foot"><span>显示 {{ filteredRows.length }} / {{ stockRows.length }} 个商品</span><span>库存及建议单位：件</span></div>
            </section>

            <section ref="detailPanel" class="panel detail-panel" aria-label="补货详情">
              <div class="detail-tabs">
                <button type="button" :class="{ current: detailTab === 'evidence' }" :aria-pressed="detailTab === 'evidence'" @click="detailTab = 'evidence'"><Package :size="16" /> 补货详情</button>
                <button type="button" :class="{ current: detailTab === 'assistant' }" :aria-pressed="detailTab === 'assistant'" @click="detailTab = 'assistant'"><Sparkles :size="16" /> 补货助手</button>
              </div>
              <div v-if="activeRow" class="detail-product"><SkuIcon :code="activeRow.sku.code" /><div><h2>{{ activeRow.sku.name }}</h2><p>{{ activeRow.sku.code }}</p></div></div>
              <template v-if="activeRow && !stockLoading && !stockError">
                <AssistantPanel v-if="detailTab === 'assistant'" :key="activeRow.sku.id + '-' + days" :sku-id="activeRow.sku.id" :sku-name="activeRow.sku.name" :days="days" :enabled="agentEnabled" />
                <EvidencePanel v-else-if="activeSuggestion" :key="activeRow.sku.id" :suggestion="activeSuggestion" @draft="createDraft" />
                <div v-else class="detail-empty">这个商品暂时无法计算补货建议。</div>
              </template>
              <div v-else class="detail-empty">{{ stockLoading ? '正在读取补货依据…' : '请选择商品查看详情。' }}</div>
            </section>
          </div>
        </template>

        <template v-else>
          <div class="page-heading">
            <div><h1>补货单</h1><p>查看最近 100 张补货草稿和已确认单据。</p></div>
            <div class="heading-actions">
              <button class="button ghost" type="button" :disabled="orderListLoading" @click="loadOrders"><RefreshCw :size="17" :class="{ spinning: orderListLoading }" />刷新</button>
              <button class="button primary" type="button" @click="showStock()"><PackagePlus :size="17" />查看库存</button>
            </div>
          </div>
          <div v-if="orderListError" class="error-banner" role="alert"><CircleAlert :size="18" />{{ orderListError }}</div>
          <section class="panel orders-panel">
            <div class="panel-heading"><div><h2>单据列表</h2><p>{{ orders.length }} 张单据</p></div></div>
            <div class="table-scroll">
              <table>
                <thead><tr><th>商品</th><th>单号</th><th>状态</th><th>数量</th><th>确认人</th><th>创建时间</th><th></th></tr></thead>
                <tbody>
                  <tr v-for="order in orders" :key="order.id">
                    <td><strong>{{ order.skuName }}</strong></td><td :title="order.id"><code>{{ order.id.slice(0, 8) }}</code></td>
                    <td><span :class="['status-pill', order.status === 'DRAFT' ? 'neutral' : 'good']"><i></i>{{ order.status === 'DRAFT' ? '草稿' : '已确认' }}</span></td>
                    <td>{{ order.confirmedQuantity ?? '—' }}</td><td>{{ order.confirmedBy ?? '—' }}</td><td>{{ order.createdAt.replace('T', ' ').slice(0, 16) }}</td>
                    <td><button class="text-button" type="button" @click="openSavedOrder(order.id)">查看 <ChevronRight :size="15" /></button></td>
                  </tr>
                  <tr v-if="!orders.length"><td colspan="7" class="empty-cell">{{ orderListLoading ? '正在加载单据…' : '还没有补货单，在库存详情中创建一张草稿。' }}</td></tr>
                </tbody>
              </table>
            </div>
          </section>
        </template>
      </main>
    </div>

    <dialog ref="orderDialog" aria-labelledby="order-title" @cancel.prevent="closeOrder">
      <div class="dialog-heading"><div><h2 id="order-title">{{ draft?.status === 'CONFIRMED' ? '已确认补货单' : '补货草稿' }}</h2><p v-if="draft">{{ draft.suggestion.sku.name }}</p></div><button class="button ghost icon-button" type="button" aria-label="关闭" @click="closeOrder"><X :size="18" /></button></div>
      <div class="dialog-content">
        <p v-if="pendingOrder && !draft">正在读取单据…</p>
        <div v-if="orderError" class="error-banner dialog-error" role="alert"><CircleAlert :size="18" /><span>{{ orderError }}</span></div>
        <div v-if="replacement" class="stale-result"><span>最新建议 {{ replacement.suggestedQuantity ?? '待核对' }}{{ replacement.suggestedQuantity === null ? '' : ' 件' }}</span><button v-if="replacement.suggestedQuantity !== null" class="text-button" type="button" @click="replaceDraft">创建新草稿 <ArrowRight :size="15" /></button></div>
        <form v-if="draft?.status === 'DRAFT'" class="order-form" @submit.prevent="confirmDraft">
          <p class="order-reference">单号 <code>{{ draft.id }}</code></p>
          <p class="draft-suggestion">系统建议 {{ draft.suggestion.suggestedQuantity }} 件</p>
          <label>实际补货量 <input v-model.number="quantity" type="number" min="1" step="1" required /></label>
          <label>确认人 <input v-model="confirmedBy" maxlength="80" placeholder="填写姓名" required /></label>
          <button type="submit" class="button primary" :disabled="pendingOrder || !!replacement">{{ pendingOrder ? '正在确认…' : '确认补货' }} <Check :size="16" /></button>
        </form>
        <div v-else-if="draft?.status === 'CONFIRMED'" class="confirmed-order">
          <p class="order-reference">单号 <code>{{ draft.id }}</code></p>
          <dl><div><dt>补货数量</dt><dd>{{ draft.confirmedQuantity }} 件</dd></div><div><dt>确认人</dt><dd>{{ draft.confirmedBy }}</dd></div></dl>
          <p class="warehouse-status" aria-live="polite">
            <span :class="['status-pill', warehouse === 'READY' ? 'good' : 'neutral']"><i></i>
              {{ warehouseLabels[warehouse] }}
            </span>
          </p>
          <button class="button primary" type="button" @click="closeOrder">完成 <Check :size="16" /></button>
        </div>
      </div>
    </dialog>

    <div v-if="notice" class="toast" role="status"><Check :size="16" />{{ notice }}</div>
  </div>
</template>
