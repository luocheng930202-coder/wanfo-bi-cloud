import type {Component} from 'vue'
/** Public extension contract. Community builds never import private implementations. */
export interface EnterprisePanel {id:string;component:Component;requiredPermissions:string[]}
export const enterprisePanels:EnterprisePanel[]=[]

export interface EnterpriseKnowledge {sharedKnowledge:Component|null;spaceSelector:Component|null;enabled:boolean}
export const enterpriseKnowledge:EnterpriseKnowledge={sharedKnowledge:null,spaceSelector:null,enabled:false}

export const enterpriseWorkflow:Component|null=null
