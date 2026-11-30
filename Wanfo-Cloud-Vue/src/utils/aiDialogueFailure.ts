/** Display fixed local explanations only; never echo an arbitrary upstream error. */
export class AiConversationRejection extends Error {
 constructor(readonly code:403|404|409){super('AI会话请求被拒绝');Object.setPrototypeOf(this,AiConversationRejection.prototype)}
}
export function aiConversationRejection(url:unknown,code:unknown):AiConversationRejection|undefined{
 return typeof url==='string'&&/^\/bi\/ai\/conversations(?:\/|$)/.test(url)&&(code===403||code===404||code===409)?new AiConversationRejection(code):undefined
}
export function aiDialogueFailure(error:unknown){
 const fallback='未收到完整结果，已隐藏本地消息。请刷新会话核对是否已保存；不会自动重发或重新取数。'
 if(error instanceof AiConversationRejection){
  const reason=error.code===403?'当前权限不允许继续':error.code===409?'会话、计划或来源已变化':'会话或资料暂不可用'
  return `${reason}，已隐藏本地消息。请刷新会话并核对原请求状态；不会自动重发或重新取数。`
 }
 if(!(error instanceof Error))return fallback
 const match=/^AI请求失败（([A-Z_0-9]{1,40})），请检查模型连接或稍后重试$/.exec(error.message)
 const code=match?.[1]
 const descriptions:Record<string,string>={EMPTY_CONTENT:'模型未返回最终正文',REASONING_ONLY:'模型仅返回思考内容，没有最终正文',OUTPUT_LIMIT:'模型输出达到上限，答案未完成',CONTENT_FILTER:'模型未提供可用答案',UNSUPPORTED_TOOL_CALL:'模型返回了当前不支持的工具调用',TIMEOUT:'模型请求超时',NETWORK:'模型连接失败',RESPONSE_READ:'模型响应读取失败',INVALID_RESPONSE:'模型响应格式无效',RESPONSE_SIZE:'模型响应超过大小限制',HTTP_400:'模型服务拒绝了请求参数',HTTP_401:'模型服务认证失败',HTTP_403:'模型服务拒绝访问',HTTP_404:'模型接口或模型不可用',HTTP_429:'模型服务限流或额度不足',HTTP_500:'模型服务内部错误',HTTP_502:'模型服务暂不可用',HTTP_503:'模型服务暂不可用',HTTP_504:'模型服务响应超时'}
 return code&&descriptions[code]?`${descriptions[code]}（${code}）。${fallback}`:fallback
}
