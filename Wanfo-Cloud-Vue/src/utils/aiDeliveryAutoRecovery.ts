/** Poll only the original receipt. Never resubmit a business request. */
export function createDeliveryAutoRecovery(options:{check:()=>Promise<string>;blocked:()=>boolean;paused:()=>void;schedule?:(callback:()=>void,delay:number)=>unknown;cancel?:(handle:unknown)=>void}){
 const schedule=options.schedule||((callback:()=>void,delay:number)=>setTimeout(callback,delay))
 const cancel=options.cancel||((handle:unknown)=>clearTimeout(handle as ReturnType<typeof setTimeout>))
 let epoch=0,timer:unknown,key='',failures=0,inFlight=false
 function stop(){epoch++;key='';if(timer!==undefined)cancel(timer);timer=undefined}
 function start(identity:string){stop();if(!identity)return;key=identity;failures=0;const generation=epoch
  function next(delay:number){if(generation!==epoch||!key)return;timer=schedule(()=>{timer=undefined;void tick()},delay)}
  async function tick(){if(generation!==epoch||!key)return;if(options.blocked()||inFlight){next(2000);return}inFlight=true;let status='UNREADABLE';try{status=await options.check()}catch{/* Only receipt reads can be repeated. */}finally{inFlight=false}if(generation!==epoch||!key)return;if(['COMMITTED','PLANNED','FAILED','CANCELLED','INTERRUPTED'].includes(status)){stop();return}if(status==='RUNNING'){failures=0;next(2000);return}if(++failures>=3){stop();options.paused();return}next(2000*2**failures)}
  next(1000)
 }
 return {start,stop}
}
