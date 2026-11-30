package com.wanfo.bi.ai;

/** Optional organization knowledge provider. Missing providers must reject space requests. */
public interface AiKnowledgeSpaceEvidence {
 AiPersonalContext.Bundle conversation(String id,String question);
 boolean valid(AiPersonalContext.Source source);
}
