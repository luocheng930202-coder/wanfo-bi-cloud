package com.wanfo.bi.ai;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AiKnowledgeSpaceReferencesTest {
 private final String id=UUID.randomUUID().toString();
 private AiPersonalContext.Source source(String reference,String kind){return new AiPersonalContext.Source(reference,1,kind,"test");}
 @Test void requiresCanonicalSpaceSelection(){
  assertDoesNotThrow(()->AiKnowledgeSpaceReferences.requireId(id));
  for(String invalid:new String[]{null,"", "1-1-1-1-1", id.toUpperCase()})
   assertThrows(IllegalArgumentException.class,()->AiKnowledgeSpaceReferences.requireId(invalid));
 }
 @Test void savedSpaceEvidenceRequiresExplicitSameSpaceAndSharedOptIn(){
  for(String prefix:new String[]{"shared:space:","shared:space-scope:"}){
   var evidence=source(prefix+id,"shared");
   assertTrue(AiKnowledgeSpaceReferences.isSpaceSource(evidence));
   assertTrue(AiKnowledgeSpaceReferences.historyAllowed(evidence,id,true));
   assertFalse(AiKnowledgeSpaceReferences.historyAllowed(evidence,id,false));
   assertFalse(AiKnowledgeSpaceReferences.historyAllowed(evidence,null,true));
   assertFalse(AiKnowledgeSpaceReferences.historyAllowed(evidence,UUID.randomUUID().toString(),true));
  }
 }
 @Test void assetKnowledgeCannotLeakIntoSelectedSpaceHistory(){
  var evidence=source("shared:document:doc:chunk","shared");
  assertFalse(AiKnowledgeSpaceReferences.isSpaceSource(evidence));
  assertTrue(AiKnowledgeSpaceReferences.historyAllowed(evidence,null,true));
  assertFalse(AiKnowledgeSpaceReferences.historyAllowed(evidence,id,true));
  assertFalse(AiKnowledgeSpaceReferences.historyAllowed(evidence,null,false));
  assertFalse(AiKnowledgeSpaceReferences.isSpaceSource(source("shared:space:"+id,"personal")));
  assertFalse(AiKnowledgeSpaceReferences.isSpaceSource(null));
 }
}
