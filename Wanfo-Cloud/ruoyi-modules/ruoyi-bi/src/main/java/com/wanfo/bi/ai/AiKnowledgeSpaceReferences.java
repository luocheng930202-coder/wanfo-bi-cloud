package com.wanfo.bi.ai;

import java.util.Objects;
import java.util.UUID;

/** Edition-independent reference scoping for saved conversations. */
public final class AiKnowledgeSpaceReferences {
 private AiKnowledgeSpaceReferences(){}
 public static void requireId(String id){try{if(!UUID.fromString(id).toString().equals(id))throw new IllegalArgumentException();}catch(Exception invalid){throw new IllegalArgumentException("请选择有效知识空间");}}
 public static String spaceId(String reference){if(reference==null)return null;String[] p=reference.split(":");return p.length>=3&&p[0].equals("shared")&&(p[1].equals("space")||p[1].equals("space-scope"))?p[2]:null;}
 public static boolean isSpaceSource(AiPersonalContext.Source source){return source!=null&&"shared".equals(source.kind())&&spaceId(source.id())!=null;}
 public static boolean historyAllowed(AiPersonalContext.Source source,String selected,boolean shared){if(!"shared".equals(source.kind()))return true;if(!shared)return false;String id=spaceId(source.id());return id==null?selected==null:Objects.equals(id,selected);}
}
