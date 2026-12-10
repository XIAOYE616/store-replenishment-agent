<script setup lang="ts">
import { ref } from 'vue'
import { ArrowUp, Sparkles } from '@lucide/vue'
import { ApiError, errorMessage, post, type AssistantReply } from '../api'

const props = defineProps<{ skuId: number; days: number; enabled: boolean; skuName: string }>()
const question = ref('')
const messages = ref<{ question: string; answer?: AssistantReply; error?: string }[]>([])
const sending = ref(false)
const unavailable = ref(false)
const examples = ['为什么建议补货？', '哪批在途货能在计划期内到达？']

async function ask(text: string) {
  const prompt = text.trim()
  if (!prompt || sending.value || !(props.enabled && !unavailable.value)) return
  const index = messages.value.push({ question: prompt }) - 1
  question.value = ''
  sending.value = true
  try {
    messages.value[index] = { question: prompt, answer: await post<AssistantReply>('/assistant/chat', { skuId: props.skuId, days: props.days, question: prompt }) }
  } catch (error) {
    messages.value[index] = { question: prompt, error: errorMessage(error) }
    if (error instanceof ApiError && error.status === 503) unavailable.value = true
  } finally {
    sending.value = false
  }
}
</script>

<template>
  <div class="assistant-body">
    <div class="assistant-intro">
      <span class="assistant-icon"><Sparkles :size="22" /></span>
      <h3>问问补货助手</h3>
      <p>当前商品为 {{ skuName }}。可以查询销量、到货时间和补货建议。</p>
    </div>
    <div v-if="!enabled || unavailable" class="evidence-note">Agent 尚未启用。配置百炼后可在这里提问。</div>
    <template v-else>
      <div v-if="!messages.length" class="question-examples">
        <button v-for="example in examples" :key="example" class="text-button" type="button" @click="ask(example)">{{ example }}</button>
      </div>
      <div class="chat-log" aria-live="polite">
        <div v-for="(message, index) in messages" :key="index" class="message-pair">
          <div class="user-message">{{ message.question }}</div>
          <div v-if="message.answer || message.error" class="agent-message">
            {{ message.answer?.answer || message.error }}
            <p v-if="message.answer?.suggestion?.suggestedQuantity != null">系统建议量 {{ message.answer.suggestion.suggestedQuantity }} 件</p>
          </div>
          <div v-else class="agent-message">正在查询门店数据…</div>
        </div>
      </div>
      <form class="chat-form" @submit.prevent="ask(question)">
        <input v-model="question" :disabled="sending" maxlength="500" aria-label="向补货助手提问" placeholder="输入问题" />
        <button type="submit" class="button primary icon-button" aria-label="发送" :disabled="sending || !question.trim()"><ArrowUp :size="17" /></button>
      </form>
    </template>
  </div>
</template>
