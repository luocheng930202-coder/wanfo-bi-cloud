package com.wanfo.bi.ai;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AiDocumentRetrievalTest {
 private AiDocumentRetrieval.Passage passage(String id,String title,String text){return new AiDocumentRetrieval.Passage(id,title,text);}
 @Test void bodyEvidenceWinsOverTitleOnlyNoise(){
  var result=AiDocumentRetrieval.rank("银杉文档协议",List.of(passage("title","银杉文档协议","这段仅描述停车场。"),passage("evidence","业务说明","银杉文档协议以每月快照为准。")));
  assertEquals(List.of("evidence"),result.stream().map(AiDocumentRetrieval.Hit::id).toList());assertTrue(result.get(0).reasons().contains("正文完整短语"));
 }
 @Test void characterRecallFindsMisspellingWithoutPretendingSemanticVectors(){
  var result=AiDocumentRetrieval.rank("procuremnt",List.of(passage("purchase","Glossary","Procurement reconciles purchase invoices."),passage("unrelated","Glossary","Dormitories have weekly fire inspections.")));
  assertEquals("purchase",result.get(0).id());assertEquals(0.0,result.get(0).bm25());assertTrue(result.get(0).character()>0);assertTrue(AiDocumentRetrieval.METHOD.contains("非语义向量"));
  assertTrue(AiDocumentRetrieval.rank("reconcile",List.of(passage("weak","Roads","Forest roads run uphill."))).isEmpty());
 }
 @Test void exactPhraseSeparatesOppositeDefinitionsAndNormalizesWidth(){
  var corpus=List.of(passage("gross","采购规则","采购金额含税，使用含税发票。"),passage("net","采购规则","采购金额不含税，使用未税金额。"));assertEquals("net",AiDocumentRetrieval.rank("不含税",corpus).get(0).id());
  assertEquals("gmv",AiDocumentRetrieval.rank("ＧＭＶ",List.of(passage("gmv","指标说明","GMV means gross merchandise value."),passage("a","其他","Warehouse stock uses units."))).get(0).id());
 }
 @Test void titleIsFallbackWhenBodyHasNoRelevantCharacters(){
  var result=AiDocumentRetrieval.rank("银杉",List.of(passage("title","银杉","甲乙丙丁"),passage("other","蓝槐","戊己庚辛")));assertEquals(1,result.size());assertEquals("title",result.get(0).id());assertTrue(result.get(0).reasons().contains("标题关键词"));
 }
 @Test void stableTiesAreIndependentOfInputOrder(){
  var corpus=new ArrayList<>(List.of(passage("z","术语","银杉协议定义"),passage("a","术语","银杉协议定义")));var first=AiDocumentRetrieval.rank("银杉协议",corpus);Collections.reverse(corpus);assertEquals(first,AiDocumentRetrieval.rank("银杉协议",corpus));assertEquals("a",first.get(0).id());
 }
 @Test void duplicateFilterPreservesDifferentRules(){assertTrue(AiDocumentRetrieval.duplicate("GMV uses sales invoices.","ＧＭＶ uses sales invoices."));assertFalse(AiDocumentRetrieval.duplicate("采购金额含税。","采购金额不含税。"));}
 @Test void malformedAndEmptyQueriesHaveNoUnboundedFallback(){
  var corpus=List.of(passage("x","标题","采购金额"));for(String query:List.of("","  ","！？","x".repeat(2001),"zebra"))assertTrue(AiDocumentRetrieval.rank(query,corpus).isEmpty());assertThrows(IllegalArgumentException.class,()->AiDocumentRetrieval.rank("金额",Collections.nCopies(4001,corpus.get(0))));assertThrows(IllegalArgumentException.class,()->AiDocumentRetrieval.rank("金额",List.of(passage("bad","标题","甲".repeat(1201)))));
 }
 @Test void supplementaryHanAndEmojiDoNotBreakCharacterRecall(){assertEquals("unicode",AiDocumentRetrieval.rank("𠀀银杉",List.of(passage("unicode","文字说明","🙂𠀀银杉使用合成快照。"))).get(0).id());}
 @Test void fixedQuestionsSelectRelevantEvidenceAcrossBusinessTopics(){
  var corpus=List.of(passage("purchases","财务制度","采购净额不含税，不包含已取消订单。"),passage("refund","退款规则","退款金额按退款完成日期归属月份。"),passage("inventory","仓储规则","可用库存等于在库数量减去锁定数量。"),passage("freshness","数据更新","数据延迟十五分钟，更新失败显示上次成功时间。"),passage("privacy","安全制度","手机号展示需要脱敏，仅显示后四位。"),passage("budget","预算规则","预算金额按年度批准预算，不累计重复关联的预算。"));
  var questions=Map.of("采购净额","purchases","退款完成日期","refund","锁定数量","inventory","更新失败","freshness","手机号","privacy","年度批准预算","budget");for(var entry:questions.entrySet())assertEquals(entry.getValue(),AiDocumentRetrieval.rank(entry.getKey(),corpus).get(0).id(),entry.getKey());
 }
}
