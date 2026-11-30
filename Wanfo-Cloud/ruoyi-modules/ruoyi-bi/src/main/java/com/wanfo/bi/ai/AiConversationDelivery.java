package com.wanfo.bi.ai;
import com.wanfo.bi.mapper.AiConversationDeliveryMapper;
import com.wanfo.bi.datasource.CredentialCipher;
import com.wanfo.bi.security.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
/** Durable admission and bounded metadata events. Uncertain work is never automatically repeated. */
@Service
public class AiConversationDelivery {
 private final AiConversationDeliveryMapper mapper;private final CredentialCipher cipher;
 private final CurrentActorProvider actors;private final CapabilityProvider caps;private final TransactionTemplate writes;
 private final ObjectMapper json=new ObjectMapper();
 public AiConversationDelivery(AiConversationDeliveryMapper mapper,CredentialCipher cipher,CurrentActorProvider actors,CapabilityProvider caps,PlatformTransactionManager transactions){this.mapper=mapper;this.cipher=cipher;this.actors=actors;this.caps=caps;this.writes=new TransactionTemplate(transactions);this.writes.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);}
 private BiActor actor(){caps.require("bi:ai:use");return actors.currentActor();}
 private void id(String id){try{if(!UUID.fromString(id).toString().equals(id))throw new IllegalArgumentException();}catch(Exception e){throw new IllegalArgumentException("请求编号必须为标准UUID");}}
 private boolean flag(Object value){return Boolean.TRUE.equals(value)||value instanceof Number n&&n.intValue()==1;}
 private void same(BiActor before){var now=actor();if(!Objects.equals(before.source(),now.source())||!Objects.equals(before.userId(),now.userId()))throw new BiAccessException(403,"执行身份已变化");}
 private String fingerprint(String session,Object command){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsString(List.of(session,command)).getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalArgumentException("请求暂不可读");}}
 private Map<String,Object> locked(String session,String id,BiActor a){if(mapper.lock(id,a.source(),a.userId(),session)==null)throw new BiAccessException(404,"请求记录不存在或无权访问；不会重发");return mapper.get(id,a.source(),a.userId(),session);}
 private void event(String session,String id,BiActor a){var row=mapper.get(id,a.source(),a.userId(),session);if(mapper.advanceEvent(id,((Number)row.get("eventSeq")).intValue())!=1||mapper.appendEvent(id)!=1)throw new IllegalStateException("请求进度记录未完成");same(a);}
 public boolean modelCancelled(String id){var a=actor();var row=mapper.ownedState(id,a.source(),a.userId());same(a);if(row==null||row.isEmpty())return false;if(flag(row.get("cancelRequested")))return true;if(!"RUNNING".equals(row.get("status")))throw new BiAccessException(409,"原请求已停止，不再调用模型");return false;}

 public void claim(String session,AiConversationService.Send command){claimOperation(session,command.request().id(),command);}
 public static String executionId(String ticket){if(ticket==null||ticket.isBlank()||ticket.length()>100)throw new IllegalArgumentException("缺少有效计划");return UUID.nameUUIDFromBytes(("ai-conversation-query:"+ticket).getBytes(StandardCharsets.UTF_8)).toString();}
 public void claimOperation(String session,String requestId,Object command){id(requestId);var a=actor();String hash=fingerprint(session,command);writes.executeWithoutResult(tx->{if(mapper.claim(requestId,a.source(),a.userId(),session,cipher.encrypt(hash))==1){locked(session,requestId,a);event(session,requestId,a);return;}var existing=mapper.get(requestId,a.source(),a.userId(),session);if(existing==null||existing.isEmpty())throw new BiAccessException(409,"请求编号已使用，不会重复执行");if(!MessageDigest.isEqual(hash.getBytes(StandardCharsets.UTF_8),cipher.decrypt((String)existing.get("fingerprint")).getBytes(StandardCharsets.UTF_8)))throw new BiAccessException(409,"请求编号对应内容已变化，不会执行");throw new BiAccessException(409,"请求已受理，请检查上次请求，不会重复执行");});}
 public void phase(String session,String id,String phase){if(!Set.of("accepted","context_ready","answering","saving","reading_evidence","generating_answer","rechecking_evidence","planning","querying").contains(phase))throw new IllegalArgumentException("不支持的执行阶段");var a=actor();writes.executeWithoutResult(tx->{var row=locked(session,id,a);if(!"RUNNING".equals(row.get("status"))||flag(row.get("cancelRequested")))throw new BiAccessException(409,"请求已取消或状态已变化，不再执行");if(phase.equals(row.get("phase")))return;if(mapper.phase(id,a.source(),a.userId(),session,phase)!=1)throw new BiAccessException(409,"请求状态已变化");event(session,id,a);});}
 private void finish(String session,String id,String status,String phase,boolean strict){var a=actor();writes.executeWithoutResult(tx->{var row=locked(session,id,a);String next=flag(row.get("cancelRequested"))&&"FAILED".equals(status)?"CANCELLED":status;if(mapper.finish(id,a.source(),a.userId(),session,next,phase)!=1){if(strict)throw new BiAccessException(409,"请求已取消或状态已变化，结果未保存");return;}event(session,id,a);});}
 public void planned(String session,String id){finish(session,id,"PLANNED","awaiting_confirmation",true);}
 public void committed(String session,String id){finish(session,id,"COMMITTED","saved",true);}
 public void failed(String session,String id){finish(session,id,"FAILED","stopped",false);}
 private Map<String,Object> summary(String session,String id,Map<String,Object> row){return Map.of("id",id,"conversationId",session,"status",row.get("status"),"phase",row.get("phase"),"eventCursor",row.get("eventSeq"),"cancelRequested",flag(row.get("cancelRequested")),"updateTime",Objects.toString(row.get("updateTime"),""),"automaticRetry",false);}
 private Map<String,Object> refresh(String session,String id,BiActor a){var row=locked(session,id,a);if(mapper.expire(id,a.source(),a.userId(),session)==1){event(session,id,a);row=mapper.get(id,a.source(),a.userId(),session);}same(a);return row;}
 public Map<String,Object> status(String session,String id){id(id);var a=actor();return writes.execute(tx->summary(session,id,refresh(session,id,a)));}
 public Map<String,Object> events(String session,String id,int after){id(id);if(after<0||after>64)throw new IllegalArgumentException("进度序号无效");var a=actor();return writes.execute(tx->{var row=refresh(session,id,a);int cursor=((Number)row.get("eventSeq")).intValue();if(after>cursor)throw new IllegalArgumentException("进度序号超出当前请求");var events=mapper.events(id,a.source(),a.userId(),session,after).stream().map(e->Map.<String,Object>of("sequence",e.get("sequence"),"status",e.get("status"),"phase",e.get("phase"),"cancelRequested",flag(e.get("cancelRequested")))).toList();same(a);return Map.of("id",id,"conversationId",session,"cursor",cursor,"events",events,"state",summary(session,id,row));});}
 public Map<String,Object> cancel(String session,String id){id(id);var a=actor();return writes.execute(tx->{locked(session,id,a);if(mapper.cancel(id,a.source(),a.userId(),session)==1)event(session,id,a);same(a);return summary(session,id,mapper.get(id,a.source(),a.userId(),session));});}
}
