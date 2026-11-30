export interface DashboardNavigation {regions?:Record<string,number>;home?:number|null}
/** IDs only. No external URLs, filters, credentials, or authorization decisions. */
export function navigationTarget(value:DashboardNavigation|undefined,code?:string):number|undefined {
 const id=code===undefined?value?.home:/^\d{6}$/.test(code)?value?.regions?.[code]:undefined
 return typeof id==='number' && Number.isSafeInteger(id) && id>0?id:undefined
}
export function parseRegionTargets(text:string):Record<string,number>{
 const result:Record<string,number>={}
 for(const line of text.split(/\r?\n/).map(s=>s.trim()).filter(Boolean)){
  const match=/^(\d{6})\s*=\s*([1-9]\d*)$/.exec(line)
  if(!match || !Number.isSafeInteger(Number(match[2])) || Object.hasOwn(result,match[1]))throw Error('每行填写唯一的“六位地区编码=看板编号”')
  result[match[1]]=Number(match[2])
 }
 if(Object.keys(result).length>200)throw Error('最多配置200个地区')
 return result
}
