import fs from 'node:fs'
import ts from 'typescript'
import assert from 'node:assert/strict'
const code=ts.transpileModule(fs.readFileSync(new URL('../src/utils/aiDialogueFailure.ts',import.meta.url),'utf8'),{compilerOptions:{module:ts.ModuleKind.ESNext}}).outputText
const {aiDialogueFailure,aiConversationRejection}=await import('data:text/javascript;base64,'+Buffer.from(code).toString('base64'))
for(const code of ['EMPTY_CONTENT','REASONING_ONLY','OUTPUT_LIMIT','TIMEOUT','HTTP_401','HTTP_429']){const text=aiDialogueFailure(new Error(`AI请求失败（${code}），请检查模型连接或稍后重试`));assert.ok(text.includes(code));assert.ok(text.includes('不会自动重发或重新取数'));assert.ok(text.includes('已隐藏本地消息'))}
for(const input of [new Error('private-provider-body sk-test-secret'),new Error('AI请求失败（PRIVATE_CODE），请检查模型连接或稍后重试'),new Error('AI请求失败（TIMEOUT），请检查模型连接或稍后重试 private-secret'),{message:'private-provider-body'},undefined]){const text=aiDialogueFailure(input);assert.ok(!text.includes('private'));assert.ok(!text.includes('PRIVATE_CODE'))}
console.log('PASS: fixed model failure descriptions, unknown/raw messages hidden, no automatic retry or unsafe history retained')

for(const code of [403,404,409]){const error=aiConversationRejection('/bi/ai/conversations/session/dialogue/execute',code);assert.ok(error instanceof Error);const text=aiDialogueFailure(error);assert.ok(text.includes('已隐藏本地消息'));assert.ok(text.includes('核对原请求状态'));assert.ok(text.includes('不会自动重发'));assert.ok(!text.includes('未执行'));assert.ok(!text.includes('NETWORK'))}
for(const [url,code] of [['/bi/ai/conversations/session',500],['/bi/ai/conversations/session',401],['/bi/ai/providers',403],['/bi/ai/conversations-evil',409],['/system/user',403],[undefined,403]])assert.equal(aiConversationRejection(url,code),undefined)
console.log('PASS: permission/version rejection retains a fixed explanation without claiming whether execution happened; unrelated endpoints and model failures retain original handling')
