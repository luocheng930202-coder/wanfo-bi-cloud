package com.wanfo.bi.ai;

/** Public authorization contract; document preview must not depend on organization storage. */
public interface AiKnowledgeAssetAccess {
 void requireRead(String assetType,long assetId);
 void requireManage(String assetType,long assetId);
 boolean canManage(String assetType,long assetId);
}
