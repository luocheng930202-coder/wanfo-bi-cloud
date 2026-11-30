package com.wanfo.bi.ai;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.zip.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** Bounded text-only import preview. Never stores a file, publishes knowledge or calls a model. */
@Service
public class AiDocumentPreview {
    static final int MAX_FILE=2*1024*1024, MAX_TEXT=5000;
    private final AiKnowledgeAssetAccess shared;
    private final AiSecretFilter secrets;
    private AiLocalKnowledge localKnowledge;
    @org.springframework.beans.factory.annotation.Autowired public void configureLocalKnowledge(AiLocalKnowledge local){this.localKnowledge=local;}
    private AiPdfPreview pdf;
    @org.springframework.beans.factory.annotation.Autowired public void configurePdf(AiPdfPreview pdf){this.pdf=pdf;}
    private final Semaphore slots=new Semaphore(2);
    public AiDocumentPreview(AiKnowledgeAssetAccess shared,AiSecretFilter secrets){this.shared=shared;this.secrets=secrets;}
    private static final class InvalidDocument extends RuntimeException {InvalidDocument(String message){super(message);}}
    private static InvalidDocument invalid(String message){return new InvalidDocument(message);}
    public Map<String,Object> preview(String assetType,long assetId,MultipartFile file){
        return preview(assetType,assetId,file,false);
    }
    public Map<String,Object> previewChunks(String assetType,long assetId,MultipartFile file){return preview(assetType,assetId,file,true);}
    private Map<String,Object> preview(String assetType,long assetId,MultipartFile file,boolean chunked){
        shared.requireManage(assetType,assetId);
        if(!slots.tryAcquire())throw new IllegalStateException("正在处理其他文件，请稍后再试");
        try {
            if(file==null||file.isEmpty()||file.getSize()>MAX_FILE)throw invalid("请选择2MB以内的非空文件");
            String original=Objects.toString(file.getOriginalFilename(),"").replace('\\','/');
            String name=original.substring(original.lastIndexOf('/')+1);
            if(name.isBlank()||name.length()>150)throw invalid("文件名为空或过长");
            int dot=name.lastIndexOf('.');String format=dot<0?"":name.substring(dot+1).toLowerCase(Locale.ROOT);
            if(!Set.of("txt","md","docx").contains(format)&&!(chunked&&Set.of("pdf","png","jpg","jpeg").contains(format)))throw invalid("当前短文预览支持UTF-8 TXT、Markdown和DOCX；PDF或本机OCR图片请使用长文分块预览");
            byte[] bytes;try(var input=file.getInputStream()){bytes=input.readNBytes(MAX_FILE+1);}
            if(bytes.length==0||bytes.length>MAX_FILE)throw invalid("请选择2MB以内的非空文件");
            if(Set.of("png","jpg","jpeg").contains(format)){
                if(localKnowledge==null)throw invalid("本地OCR组件未就绪");
                var result=new LinkedHashMap<String,Object>(localKnowledge.ocr(bytes,secrets));shared.requireManage(assetType,assetId);result.put("fileName",secrets.sanitize(name));result.put("title",secrets.sanitize(name.substring(0,dot)));result.put("format",format);return Collections.unmodifiableMap(result);
            }
            if(format.equals("pdf")){
                if(pdf==null)throw invalid("PDF预览服务未就绪");
                Map<String,Object> parsed;try{parsed=pdf.preview(bytes,secrets);}catch(IllegalArgumentException rejected){throw invalid(rejected.getMessage());}
                var result=new LinkedHashMap<String,Object>(parsed);
                shared.requireManage(assetType,assetId);
                String title=(String)secrets.sanitize(name.substring(0,dot));if(title.length()>100)title=title.substring(0,100);
                result.put("fileName",secrets.sanitize(name));result.put("title",title);result.put("format",format);result.put("notice","仅PDF文字/OCR及页码分块预览，未保存、发布或调用回答模型，不保留原文件；缺少文字的页面在本机自动OCR。请核对文字和物理页码后再保存。");return Collections.unmodifiableMap(result);
            }
            String text;
            if("docx".equals(format)) {
                preflightDocx(bytes);
                try(var document=new XWPFDocument(new ByteArrayInputStream(bytes));var extractor=new XWPFWordExtractor(document)){text=extractor.getText();}
            } else text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
            if(text.startsWith("\uFEFF"))text=text.substring(1);
            text=text.replace("\r\n","\n").replace('\r','\n').strip();
            if(text.isBlank())throw invalid("文件没有可导入文字；图片和扫描文字需要另行识别");
            if(text.length()>(chunked?100000:MAX_TEXT))throw invalid(chunked?"提取文字超过100000字符，请拆分文件；本次未截断或保存":"提取文字超过5000字，请拆分为短资料后导入；本次未截断或保存");
            if(text.indexOf('\0')>=0)throw invalid("文件含不支持的文字编码或二进制内容");
            text=(String)secrets.sanitize(text);
            String title=(String)secrets.sanitize(name.substring(0,dot));if(title.length()>100)title=title.substring(0,100);
            shared.requireManage(assetType,assetId);
            if(chunked){var result=new LinkedHashMap<String,Object>(AiDocumentChunks.preview(text));result.put("fileName",secrets.sanitize(name));result.put("title",title);result.put("format",format);result.put("notice","仅长文分块预览，未保存、发布或调用模型；不保留原文件。可选择单个片段经核对后新建资料草稿；预览不会自动保存；TXT、Markdown及DOCX不提供原文件页码，扫描文字需另行OCR。");return Collections.unmodifiableMap(result);}
            return Map.of("fileName",secrets.sanitize(name),"title",title,"text",text,"format",format,"characters",text.length(),"notice","仅提取文字预览，尚未保存或发布，不保留原文件。请核对表格顺序；图片、OCR和原文件页码未导入。确认后可用文字新建草稿。");
        } catch(InvalidDocument invalid){throw new IllegalArgumentException(invalid.getMessage());}
          catch(com.wanfo.bi.security.BiAccessException denied){throw denied;}
          catch(Exception invalid){throw new IllegalArgumentException("文件无法解析，请检查格式、编码或文件是否受保护；本次未保存");}
        finally {slots.release();}
    }
    private static void preflightDocx(byte[] bytes)throws Exception {
        boolean document=false;int entries=0,total=0;var budget=new XmlBudget();
        try(var zip=new ZipInputStream(new ByteArrayInputStream(bytes))){ZipEntry entry;byte[] buffer=new byte[8192];
            while((entry=zip.getNextEntry())!=null){
                if(++entries>200)throw invalid("文件结构过于复杂，请拆分后导入");
                String name=entry.getName().replace('\\','/').toLowerCase(Locale.ROOT);
                if(name.startsWith("/")||Arrays.asList(name.split("/")).contains("..")||name.contains("/embeddings/")||name.contains("/activex/")||name.endsWith("vbaproject.bin"))throw invalid("文件含不支持的嵌入内容，请另存为普通DOCX后导入");
                boolean xml=name.endsWith(".xml")||name.endsWith(".rels");var content=xml?new ByteArrayOutputStream():null;int size=0,read;
                while((read=zip.read(buffer))!=-1){size+=read;total+=read;if(total>8*1024*1024||xml&&size>1024*1024)throw invalid("解压内容超过预览限制，请拆分后导入");if(xml)content.write(buffer,0,read);}
                if(xml)validateXml(content.toByteArray(),budget);
                if(name.equals("word/document.xml"))document=true;
                zip.closeEntry();
            }
        }
        if(!document)throw invalid("文件不是有效的DOCX文档");
    }
    private static final class XmlBudget {int elements,characters;}
    private static void validateXml(byte[] bytes,XmlBudget budget)throws Exception {
        var factory=SAXParserFactory.newInstance();factory.setNamespaceAware(true);factory.setXIncludeAware(false);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities",false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
        var reader=factory.newSAXParser().getXMLReader();
        var handler=new DefaultHandler(){int depth;
            @Override public void startElement(String uri,String local,String qName,Attributes attrs)throws SAXException{if(++depth>64||++budget.elements>50000)throw new SAXException("structure limit");}
            @Override public void endElement(String uri,String local,String qName){depth--;}
            @Override public void characters(char[] chars,int start,int length)throws SAXException{budget.characters+=length;if(budget.characters>2*1024*1024)throw new SAXException("text limit");}
            @Override public void error(SAXParseException error)throws SAXException{throw error;}
            @Override public void fatalError(SAXParseException error)throws SAXException{throw error;}
        };
        reader.setEntityResolver((publicId,systemId)->new InputSource(new StringReader("")));reader.setContentHandler(handler);reader.setErrorHandler(handler);
        reader.parse(new InputSource(new ByteArrayInputStream(bytes)));
    }
}
