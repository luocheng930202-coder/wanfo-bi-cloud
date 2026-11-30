package com.wanfo.bi.ai;

import com.wanfo.bi.domain.BiDatasetTableDO;
import com.wanfo.bi.domain.dataset.DatasetJoinModel;
import com.wanfo.bi.mapper.BiDatasetTableMapper;
import java.util.*;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/** Metadata preflight for an already authorized dataset. Does not certify cardinality or read source rows. */
@Service
public class AiDatasetRelations {
 private final BiDatasetTableMapper datasets;
 private static final ObjectMapper json=new ObjectMapper();
 public AiDatasetRelations(BiDatasetTableMapper datasets){this.datasets=datasets;}
 // Package-private: callers must first obtain the dataset's authorized query-field projection.
 Map<String,Object> assess(long id,List<Map<String,Object>> fields){return inspect(datasets.selectById(id),fields);}
 static Map<String,Object> inspect(BiDatasetTableDO row,List<Map<String,Object>> fields){
  if(row==null)throw new IllegalArgumentException("关联定义不可核验，请重新检查数据集");
  DatasetJoinModel model=new DatasetJoinModel();
  try{if(row.getModelJson()!=null&&!row.getModelJson().isBlank())model=json.readValue(row.getModelJson(),DatasetJoinModel.class);}
  catch(RuntimeException invalid){throw new IllegalArgumentException("关联定义不可核验，请由数据集维护者检查");}
  if(model==null)throw new IllegalArgumentException("关联定义不可核验，请由数据集维护者检查");
  var joins=model.normalizedJoins();if(joins.size()>8)throw new IllegalArgumentException("关联定义超出AI预检范围");
  var visible=new LinkedHashSet<String>();for(var f:fields){String name=Objects.toString(f.get("name"),"");if(!name.isBlank()&&!AiSecretFilter.sensitiveName(name)&&!AiSecretFilter.sensitiveName(Objects.toString(f.get("label"),"")))visible.add(name);}
  var items=new ArrayList<Map<String,Object>>();int remainingLabelChars=800;
  for(int i=0;i<joins.size();i++){
   var join=joins.get(i);if(join==null||join.getRightTable()==null||join.getRightTable().isBlank()||join.getLeftKey()==null||join.getLeftKey().isBlank()||join.getRightKey()==null||join.getRightKey().isBlank())throw new IllegalArgumentException("关联定义不完整，请由数据集维护者检查");
   String kind=join.getJoinType()==null?"LEFT":join.getJoinType().strip().toUpperCase(Locale.ROOT);
   if(!Set.of("LEFT","INNER","RIGHT").contains(kind))throw new IllegalArgumentException("关联类型超出AI预检范围");
   String prefix=DatasetJoinModel.fieldPrefix(i+1);
   var availableFields=visible.stream().filter(name->name.startsWith(prefix)&&(join.getRightFields()==null||join.getRightFields().isEmpty()||join.getRightFields().stream().anyMatch(field->name.equals(prefix+field)))).limit(200).toList();
   var joined=new ArrayList<String>();for(String name:availableFields){if(joined.size()>=6||name.length()>remainingLabelChars)continue;joined.add(name);remainingLabelChars-=name.length();}
   // Physical names, SQL, hidden keys and source definitions are deliberately absent.
   var item=new LinkedHashMap<String,Object>();item.put("step",i+1);item.put("joinType",kind);item.put("visibleFields",List.copyOf(joined));item.put("visibleFieldCount",availableFields.size());item.put("fieldsTruncated",joined.size()<availableFields.size());item.put("cardinality","UNVERIFIED");items.add(item);
  }
  boolean opaque="sql".equals(row.getType())||model.getSourceSql()!=null&&!model.getSourceSql().isBlank();
  var out=new LinkedHashMap<String,Object>();out.put("status",opaque?"OPAQUE_SOURCE":items.isEmpty()?"NO_STRUCTURED_JOINS":"REGISTERED_JOINS");out.put("registeredJoinCount",items.size());out.put("joins",List.copyOf(items));out.put("cardinalityVerified",false);out.put("grainVerified",false);out.put("automaticExpansionAllowed",false);
  out.put("notice",opaque?"该数据集含SQL来源，本预检不解析其内部关联，不能证明关联完整性或粒度安全。":items.isEmpty()?"未发现已登记的结构化关联，不代表底层SQL没有关联。":"当前只使用数据集已登记关联；唯一性、基数与业务粒度尚未认证，一对多可能放大SUM或COUNT，INNER/RIGHT可能改变保留范围。不能把成功编译当作金额或记录数口径已获认证。");
  out.put("boundary","不新增关联、不推断关联键、不跨资产拼表；来源核对沿用当前数据集授权，不表示取得物理表或其他数据集权限。");return Collections.unmodifiableMap(out);
 }
}
