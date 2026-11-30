import request from '@/utils/request'
import type { BiResult } from './response'
export interface AiMetricBinding { metricId: number; publishedVersion: number; aliases: string[] }
export interface AiSemanticDefinition { name: string; description: string; metrics: AiMetricBinding[] }
export interface AiSemanticDomain { id: number; code: string; lastRevision: number; publishedRevision?: number; status: string; definition: AiSemanticDefinition }
export interface AiSemanticHistory { revision: number; status: string; createdBy: number; publishedBy?: number; createTime: string; publishTime?: string; definition: AiSemanticDefinition }
export const listAiSemantics = (): Promise<BiResult<AiSemanticDomain[]>> => request({ url: '/bi/ai/semantics/management' })
export const saveAiSemanticDraft = (data: {domainId?: number; code: string; expectedRevision: number; definition: AiSemanticDefinition}) =>
  request({ url: '/bi/ai/semantics/drafts', method: 'post', data })
export const publishAiSemantic = (id: number, revision: number) => request({ url: `/bi/ai/semantics/${id}/revisions/${revision}/publish`, method: 'post', data: { expectedRevision: revision } })
export const aiSemanticHistory = (id: number): Promise<BiResult<AiSemanticHistory[]>> => request({ url: `/bi/ai/semantics/${id}/history` })
