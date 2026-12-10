<script setup lang="ts">
import { Cherry, Milk, Package, ShoppingBasket } from '@lucide/vue'
defineProps<{ code: string }>()
</script>

<template>
  <div :class="['sku-icon', code.startsWith('STRAWBERRY') ? 'rose' : code.startsWith('BLUEBERRY') ? 'violet' : code.startsWith('MILK') ? 'blue' : 'sand']" aria-hidden="true">
    <Cherry v-if="code.startsWith('STRAWBERRY') || code.startsWith('BLUEBERRY')" :size="18" />
    <Milk v-else-if="code.startsWith('MILK')" :size="18" />
    <ShoppingBasket v-else-if="code.startsWith('YOGURT')" :size="18" />
    <Package v-else :size="18" />
  </div>
</template>
