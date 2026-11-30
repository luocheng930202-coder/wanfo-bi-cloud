package com.wanfo.bi.ai;
import org.junit.jupiter.api.Test;import java.util.*;import static org.junit.jupiter.api.Assertions.*;
class AiSecretFilterTest {
 @Test void chineseCredentialKeysAreRedactedRecursively(){var value=new AiSecretFilter().sanitize(Map.of("数据库密码","synthetic-password","nested",List.of(Map.of("服务令牌","synthetic-token","学校","A"))));String text=value.toString();assertFalse(text.contains("synthetic-password"));assertFalse(text.contains("synthetic-token"));assertTrue(text.contains("A"));}
 @Test void chineseAssignmentsAreRedactedWithoutRemovingBusinessFacts(){String input="说明：密码：synthetic-pwd，学校=A；密钥 = synthetic-key; 金额=200\n口令=synthetic-pass";String value=(String)new AiSecretFilter().sanitize(input);assertFalse(value.contains("synthetic-pwd"));assertFalse(value.contains("synthetic-key"));assertFalse(value.contains("synthetic-pass"));assertTrue(value.contains("学校=A"));assertTrue(value.contains("金额=200"));}
 @Test void quotedAndEnglishCredentialsAndPlainDefinitionsRemainCompatible(){String value=(String)new AiSecretFilter().sanitize("api_key=synthetic-key 密码=\"synthetic two words\"; 定义：验收代号是金杉雪鹭");assertFalse(value.contains("synthetic-key"));assertFalse(value.contains("synthetic two words"));assertTrue(value.contains("金杉雪鹭"));}
}
