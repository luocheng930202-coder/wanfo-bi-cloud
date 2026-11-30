package com.wanfo.bi.ai;

import com.wanfo.bi.security.BiAccessException;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Calendar ranges for visible DATE fields only. Converts once to immutable bound values. */
@Service
public class AiDateRange {
 private final AiQueryPlanner planner;
 private final Clock clock;
 private final ZoneId zone;
 public record Adjustment(AiQueryPlanner.Request request,String notice){}
 private static final String FIELD="([\\p{L}_][\\p{L}\\p{N}_]{0,99})";
 @org.springframework.beans.factory.annotation.Autowired
 public AiDateRange(AiQueryPlanner planner,@Value("${bi.ai.business-zone:Asia/Shanghai}") String zone){this(planner,Clock.systemUTC(),ZoneId.of(zone));}
 AiDateRange(AiQueryPlanner planner,Clock clock,ZoneId zone){this.planner=planner;this.clock=clock;this.zone=zone;}
 public static boolean recognizes(String question){return question!=null&&question.strip().matches("(?s)^(?:请)?(?:日期范围|取消日期范围).*$");}
 public Adjustment adjust(AiQueryPlanner.Request base,String question){
  if(question==null||question.length()>500)return null;
  String text=question.strip().replaceFirst("^请","").replaceFirst("[。！!]+$","").strip();
  String field;LocalDate start=null,end=null;boolean clear=false;
  var removal=Pattern.compile("^取消日期范围\\s+"+FIELD+"$").matcher(text);
  var absolute=Pattern.compile("^日期范围\\s+"+FIELD+"\\s+([0-9]{4}-[0-9]{2}-[0-9]{2})\\s*(?:至|到)\\s*([0-9]{4}-[0-9]{2}-[0-9]{2})$").matcher(text);
  var relative=Pattern.compile("^日期范围\\s+"+FIELD+"\\s+(本月至今|今年至今|本月|上月|今年|去年|今天|昨天|最近([0-9]{1,3})天)$").matcher(text);
  try{
   if(removal.matches()){field=removal.group(1);clear=true;}
   else if(absolute.matches()){field=absolute.group(1);start=LocalDate.parse(absolute.group(2));var inclusive=LocalDate.parse(absolute.group(3));if(start.isAfter(inclusive))return null;end=inclusive.plusDays(1);}
   else if(relative.matches()){
    field=relative.group(1);String range=relative.group(2);LocalDate today=LocalDate.now(clock.withZone(zone));
    switch(range){
     case "今天"->{start=today;end=today.plusDays(1);}
     case "昨天"->{start=today.minusDays(1);end=today;}
     case "本月"->{start=today.withDayOfMonth(1);end=start.plusMonths(1);}
     case "上月"->{end=today.withDayOfMonth(1);start=end.minusMonths(1);}
     case "今年"->{start=today.withDayOfYear(1);end=start.plusYears(1);}
     case "去年"->{end=today.withDayOfYear(1);start=end.minusYears(1);}
     case "本月至今"->{start=today.withDayOfMonth(1);end=today.plusDays(1);}
     case "今年至今"->{start=today.withDayOfYear(1);end=today.plusDays(1);}
     default->{int days=Integer.parseInt(relative.group(3));if(days<1||days>366)return null;start=today.minusDays(days-1L);end=today.plusDays(1);}
    }
   }else return null;
   if(!clear&&(start.getYear()<1000||end.getYear()>9999||start.getYear()>9998))return null;
  }catch(DateTimeException|NumberFormatException invalid){return null;}
  var visible=planner.fields(base.datasetId()).stream().filter(f->field.equals(f.get("name"))).findFirst();
  if(visible.isEmpty())throw new BiAccessException(403,"日期字段不可用");
  if(!"DATE".equalsIgnoreCase(Objects.toString(visible.get().get("type"),"").strip()))return null;
  var filters=new ArrayList<>(base.filters());filters.removeIf(f->field.equals(f.field())&&Set.of("GTE","LT").contains(f.operator()));
  if(!clear){filters.add(new AiQueryPlanner.Filter(field,"GTE",start.toString()));filters.add(new AiQueryPlanner.Filter(field,"LT",end.toString()));}
  if(filters.size()>5)return null;
  String notice=clear?"仅取消该日期字段的用户GTE/LT范围，其他筛选及系统限制保留。":"日期字段 "+field+" 按自然日包含首尾："+start+" 至 "+end.minusDays(1)+"；执行边界为 >= "+start+" 且 < "+end+"。业务日历时区 "+zone+"，DATE值不做时区转换；本月/今年表示完整自然月/年，最近N天包含今天。确认后日期边界不会随时钟变化。";
  return new Adjustment(new AiQueryPlanner.Request(base.datasetId(),base.dimension(),base.measure(),base.aggregation(),base.limit(),filters,base.sortOrder(),base.dimensions(),base.measures(),base.sortMeasureIndex()),notice);
 }
}
