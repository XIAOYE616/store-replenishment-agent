<script setup lang="ts">
import { computed, ref } from 'vue'
import { ArrowRight, ChevronDown, TriangleAlert } from '@lucide/vue'
import { shortDate, type Suggestion } from '../api'

const props = defineProps<{ suggestion: Suggestion }>()
defineEmits<{ draft: [] }>()
const showEvidence = ref(false)
const sales = computed(() => props.suggestion.sales.slice(-7))
const salesPeak = computed(() => Math.max(1, ...sales.value.map(day => day.unitsSold)))
const shortage = computed(() => props.suggestion.sales.findLast(day => day.stockoutAt))
</script>

<template>
  <div class="evidence-body">
    <template v-if="suggestion.status === 'READY'">
      <div class="recommendation">
        <div><span>建议补货</span><div class="big-number">{{ suggestion.suggestedQuantity }} <small>件</small></div></div>
        <span v-if="suggestion.firstStockoutDate" class="status-pill warning"><TriangleAlert :size="13" /> {{ shortDate(suggestion.firstStockoutDate) }} 可能缺货</span>
        <span v-else class="status-pill good"><i></i> 周期内无缺货</span>
      </div>

      <dl class="formula">
        <div><dt>预计需求</dt><dd>{{ suggestion.expectedDemand }}</dd></div>
        <div><dt>安全库存</dt><dd>+ {{ suggestion.sku.safetyStock }}</dd></div>
        <div><dt>当前可售</dt><dd>− {{ suggestion.sku.availableQuantity }}</dd></div>
        <div><dt>周期内到货</dt><dd>− {{ suggestion.inboundWithinHorizon }}</dd></div>
      </dl>

      <div v-if="shortage" class="evidence-note"><TriangleAlert :size="16" /><span>{{ shortDate(shortage.salesDate) }} {{ shortage.stockoutAt?.slice(0, 5) }} 售罄，当天销量未计入需求估算。</span></div>
    </template>
    <div v-else class="evidence-note"><TriangleAlert :size="16" /><span>只有 {{ suggestion.validSalesDays }} 个有效营业日。至少需要 3 天销量才能计算建议。</span></div>

    <div v-if="sales.length" class="sales-chart">
      <div class="section-label"><strong>近期销量</strong><span>单位：件</span></div>
      <div class="sales-bars">
        <div v-for="day in sales" :key="day.salesDate" class="sale-bar" :title="shortDate(day.salesDate) + ' · ' + day.unitsSold + ' 件' + (day.stockoutAt ? ' · 售罄' : '')">
          <span>{{ day.unitsSold }}</span>
          <div><i :class="{ soldout: day.stockoutAt }" :style="{ height: Math.max(3, 100 * day.unitsSold / salesPeak) + '%' }"></i></div>
          <small>{{ day.salesDate.slice(5).replace('-', '/') }}</small>
        </div>
      </div>
    </div>

    <button type="button" class="text-button evidence-toggle" :aria-expanded="showEvidence" @click="showEvidence = !showEvidence">
      {{ showEvidence ? '收起到货明细' : '查看到货明细' }} <ChevronDown :size="15" :class="{ turned: showEvidence }" />
    </button>
    <ul v-if="showEvidence" class="inbound-list">
      <li v-for="item in suggestion.inbound" :key="item.reference">
        <span>{{ shortDate(item.expectedDate) }}<small>{{ item.reference }}</small></span><strong>{{ item.quantity }} 件</strong>
      </li>
      <li v-if="!suggestion.inbound.length">暂无在途货</li>
    </ul>

    <button type="button" class="button primary draft-button" :disabled="suggestion.suggestedQuantity === null" @click="$emit('draft')">
      创建补货草稿 <ArrowRight :size="16" />
    </button>
  </div>
</template>
