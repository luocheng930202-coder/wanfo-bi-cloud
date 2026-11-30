package com.wanfo.bi.ai;

import java.util.Set;
import com.wanfo.bi.security.BiResourceAuthorizer;
import com.wanfo.bi.security.CapabilityProvider;
import org.springframework.stereotype.Service;

/** Asset permission checks remain available independently of organization storage. */
@Service
@org.springframework.context.annotation.Primary
public class AiDefaultKnowledgeAssetAccess implements AiKnowledgeAssetAccess {
 private static final Set<String> TYPES=Set.of("dataset","metric","chart","dashboard");
 private final CapabilityProvider caps;
 private final BiResourceAuthorizer resources;
 private final AiAssetTools assets;
 public AiDefaultKnowledgeAssetAccess(CapabilityProvider caps,BiResourceAuthorizer resources,AiAssetTools assets){this.caps=caps;this.resources=resources;this.assets=assets;}
 public void requireRead(String type,long id){caps.require("bi:ai:use");if(!TYPES.contains(type)||id<1)throw new IllegalArgumentException("请选择支持的资产");assets.evidence(type,id);resources.require(type,id,"view");}
 public void requireManage(String type,long id){requireRead(type,id);caps.require("bi:ai:manage");resources.require(type,id,"edit");}
 public boolean canManage(String type,long id){return caps.has("bi:ai:manage")&&resources.allowed(type,id,"edit");}
}
