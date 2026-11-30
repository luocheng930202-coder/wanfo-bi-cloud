/** Missing or invalid short-lived expiry must never become an unlimited link. */
export function shareExpiry(unit:string,value:unknown):{expireDays?:number;expireMinutes?:number}{
 if(typeof value!=='number'||!Number.isInteger(value))throw new Error('请填写完整的分享有效期')
 if(unit==='minutes'&&value>=1&&value<=1440)return {expireMinutes:value}
 if(unit==='days'&&value>=0&&value<=365)return {expireDays:value}
 throw new Error('分钟须为1～1440，天数须为0～365')
}
