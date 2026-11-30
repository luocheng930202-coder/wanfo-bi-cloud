import request from '@/utils/request'
import type {BiResult} from './response'
export interface AcceptanceCase {
 id:number;version:number;metric_version:number;title:string;period_label:string;baseline_kind:string
 baseline_reference:string;baseline_sha256:string;baseline_owner:string;baseline_unit:string;baseline_timezone:string
 query_json:string;expected_value:string;absolute_tolerance:string;relative_tolerance:string;required:boolean|number;active:boolean|number
}
export interface AcceptanceOverview {
 metric:{id:number;name:string;code:string;version:number;kind:string;datasetId:number;unit:string;timeZone:string}
 policy:null|{version:number;required:boolean|number;valid_minutes:number}
 cases:AcceptanceCase[]
 revisions:{id:number;case_id:number;version:number;payload_json:string;actor_source:string;actor_id:number;created_at:string}[]
 runs:{id:number;case_id:number;case_version:number;metric_version:number;status:string;expected_value:string;actual_value?:string;difference_value?:string;permitted_difference?:string;relative_difference?:string;error_code?:string;started_at:string;finished_at?:string}[]
 notice:string
}
export interface AcceptanceCaseInput {
 id?:number;expectedVersion:number;metricVersion:number;title:string;periodLabel:string;baselineKind:string
 baselineReference:string;baselineSha256:string;baselineOwner:string;baselineUnit:string;baselineTimeZone:string
 query:{dimensions:never[];filters:{field:string;op:string;value?:string}[];limit:number;timeoutSeconds:number}
 expected:string;absoluteTolerance:string;relativeTolerance:string;required:boolean;active:boolean;reason:string;confirmed:boolean
}
export const getMetricAcceptance=(id:number):Promise<BiResult<AcceptanceOverview>>=>request({url:`/bi/metric/${id}/acceptance`})
export const saveMetricAcceptancePolicy=(id:number,data:{expectedVersion:number;required:boolean;validMinutes:number;reason:string;confirmed:boolean}):Promise<BiResult<{metricId:number;version:number}>>=>request({url:`/bi/metric/${id}/acceptance/policy`,method:'post',data})
export const saveMetricAcceptanceCase=(id:number,data:AcceptanceCaseInput):Promise<BiResult<{id:number;version:number}>>=>request({url:`/bi/metric/${id}/acceptance/cases`,method:'post',data})
export const runMetricAcceptance=(id:number,caseId:number,expectedVersion:number):Promise<BiResult<{id:number;status:string}>>=>request({url:`/bi/metric/${id}/acceptance/cases/${caseId}/runs`,method:'post',data:{expectedVersion},timeout:60000})
