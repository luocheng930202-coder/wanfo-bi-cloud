package com.wanfo.bi.ai;

/** Public read contract. Implementations must recheck asset rights and source versions on every use. */
public interface AiKnowledgeEvidence {
 AiPersonalContext.Bundle retrieve(String assetType,long assetId,String question);
 boolean valid(AiPersonalContext.Source source);
}
