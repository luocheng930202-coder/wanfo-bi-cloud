export interface AiQuestion {id:string;providerId:number;metricId?:number;assetType?:string;assetId?:number;question:string;useKnowledge?:boolean;useMemory?:boolean;useSharedKnowledge?:boolean;knowledgeSpaceId?:string}
/** The deployed legacy record requires its primitive metricId even for asset requests. */
export function toAiRunPayload(data:AiQuestion) {const {useKnowledge,useMemory,useSharedKnowledge,...base}=data;return {...base,metricId:data.metricId ?? 0,...(useKnowledge?{useKnowledge:true}:{}),...(useMemory?{useMemory:true}:{}),...(useSharedKnowledge?{useSharedKnowledge:true}:{})} }
