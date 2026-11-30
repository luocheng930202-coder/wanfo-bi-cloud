import request from '@/utils/request'
import type { BiResult } from './response'

export interface AiProvider {
  id?: number
  name: string
  protocol: 'OPENAI_COMPATIBLE' | 'MOCK'
  endpoint: string
  model: string
  enabled: boolean
  timeoutSeconds: number
  maxOutputTokens: number
  version: number
  keyConfigured?: boolean | number
}
export const listAiProviders = (): Promise<BiResult<AiProvider[]>> => request({ url: '/bi/ai/providers', method: 'get' })
export const saveAiProvider = (config: AiProvider, apiKey: string, clearKey: boolean) =>
  request({ url: '/bi/ai/providers', method: 'post', data: { config, apiKey, clearKey } })
export const probeAiProvider = (id: number): Promise<BiResult<{text: string; simulated: boolean; inputTokens: number; outputTokens: number}>> => request({
  url: `/bi/ai/providers/${id}/probe`, method: 'post', timeout: 95000
})
